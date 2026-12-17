package com.example.kpkn.services.workout

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.asStateFlow

class WorkoutTtsManager(context: Context) {

    private class CompletionGroup(var remaining: Int, val callback: () -> Unit)

    private val appContext = context.applicationContext
    private val ttsLock = Any()
    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var _isInitialized = false
    @Volatile private var _initError: String? = null
    private val completionGroups = ConcurrentHashMap<String, CompletionGroup>()
    private val completionIds = ConcurrentHashMap<String, String>()
    @Volatile private var openGroupKey: String? = null
    @Volatile private var latestGroupKey: String? = null
    private var groupCounter = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val utteranceCounter = AtomicLong(0)
    @Volatile private var initializationStarted = false
    private val readyCallbacks = mutableListOf<() -> Unit>()
    private val errorCallbacks = mutableListOf<(String) -> Unit>()

    // Modo Voz como capa (v-speak): el texto que el motor está diciendo AHORA, tal cual se le pasó a `speak`. Se publica al empezar la
    // locución (onStart) y se retira al terminar, fallar o interrumpirse, así el subtítulo de la cápsula coincide con lo que se oye.
    private val utteranceTexts = ConcurrentHashMap<String, String>()
    @Volatile private var speakingUtteranceId: String? = null
    private val _speakingText = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** Lo que KPKN dice en este momento; nulo cuando calla. Solo lectura. */
    val speakingText: kotlinx.coroutines.flow.StateFlow<String?> = _speakingText.asStateFlow()

    private fun utteranceStarted(utteranceId: String?) {
        val id = utteranceId ?: return
        val text = utteranceTexts[id] ?: return
        speakingUtteranceId = id
        _speakingText.value = text
    }

    private fun utteranceEnded(utteranceId: String?) {
        val id = utteranceId ?: return
        utteranceTexts.remove(id)
        if (speakingUtteranceId == id) {
            speakingUtteranceId = null
            _speakingText.value = null
        }
    }

    val isInitialized: Boolean get() = _isInitialized
    val initError: String? get() = _initError

    fun initialize(onReady: (() -> Unit)? = null, onError: ((String) -> Unit)? = null) {
        synchronized(ttsLock) {
            if (_isInitialized) {
                onReady?.let { mainHandler.post(it) }
                return
            }
            onReady?.let(readyCallbacks::add)
            onError?.let(errorCallbacks::add)
            if (initializationStarted) return
            initializationStarted = true
        }

        val createdRef = java.util.concurrent.atomic.AtomicReference<TextToSpeech?>(null)
        lateinit var handleInit: (Int) -> Unit
        handleInit = { status ->
            val ttsEngine = tts ?: createdRef.get()
            if (status == TextToSpeech.SUCCESS && ttsEngine == null) {
                mainHandler.post { handleInit(status) }
            } else {
                when (status) {
                    TextToSpeech.SUCCESS -> {
                        val activeEngine = ttsEngine!!
                        activeEngine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                utteranceStarted(utteranceId)
                            }
                            override fun onDone(utteranceId: String?) {
                                utteranceEnded(utteranceId)
                                complete(utteranceId)
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                utteranceEnded(utteranceId)
                                complete(utteranceId)
                            }
                            override fun onError(utteranceId: String?, errorCode: Int) {
                                utteranceEnded(utteranceId)
                                complete(utteranceId)
                            }
                            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                utteranceEnded(utteranceId)
                                complete(utteranceId)
                            }
                        })
                        activeEngine.language = Locale("es", "CL")
                        val langResult = activeEngine.setLanguage(Locale("es", "CL"))
                        val primaryOk = langResult != TextToSpeech.LANG_MISSING_DATA &&
                            langResult != TextToSpeech.LANG_NOT_SUPPORTED
                        val languageOk = if (primaryOk) {
                            true
                        } else {
                            activeEngine.language = Locale("es", "ES")
                            val fallback = activeEngine.setLanguage(Locale("es", "ES"))
                            fallback != TextToSpeech.LANG_MISSING_DATA &&
                                fallback != TextToSpeech.LANG_NOT_SUPPORTED
                        }
                        if (!languageOk) {
                            val message = "TTS language unavailable"
                            val callbacks = synchronized(ttsLock) {
                                _isInitialized = false
                                _initError = message
                                initializationStarted = false
                                val snapshot = errorCallbacks.toList()
                                readyCallbacks.clear()
                                errorCallbacks.clear()
                                snapshot
                            }
                            callbacks.forEach { callback -> mainHandler.post { callback(message) } }
                        } else {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                                activeEngine.setAudioAttributes(
                                    AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                        .build()
                                )
                            }
                            val callbacks = synchronized(ttsLock) {
                                _isInitialized = true
                                _initError = null
                                initializationStarted = false
                                val snapshot = readyCallbacks.toList()
                                readyCallbacks.clear()
                                errorCallbacks.clear()
                                snapshot
                            }
                            callbacks.forEach { callback -> mainHandler.post(callback) }
                        }
                    }
                    else -> {
                        val message = "TTS init error: $status"
                        val callbacks = synchronized(ttsLock) {
                            _isInitialized = false
                            _initError = message
                            initializationStarted = false
                            val snapshot = errorCallbacks.toList()
                            readyCallbacks.clear()
                            errorCallbacks.clear()
                            snapshot
                        }
                        callbacks.forEach { callback -> mainHandler.post { callback(message) } }
                    }
                }
            }
        }
        val engine = TextToSpeech(appContext) { status -> handleInit(status) }
        createdRef.set(engine)
        tts = engine
    }

    /**
     * Vincula el callback de completado al grupo de utterances que se hablen a
     * continuación: el callback corre cuando TODAS terminan (no en la primera).
     * Si otro grupo más nuevo se crea antes, el viejo queda superseded y nunca
     * dispara — así una preempción no reanuda el ASR a mitad de la última voz.
     */
    fun setOnUtteranceComplete(callback: (() -> Unit)?) = synchronized(ttsLock) {
        if (callback == null) {
            openGroupKey = null
            return
        }
        val key = "g${groupCounter++}"
        completionGroups[key] = CompletionGroup(remaining = 0, callback = callback)
        openGroupKey = key
        latestGroupKey = key
    }

    fun setSpeechRate(rate: Float) {
        tts?.setSpeechRate(rate.coerceIn(0.7f, 1.3f))
    }

    fun speakSuggestedWeight(weightKg: Double, exerciseName: String) {
        val rounded = formatWeight(weightKg)
        speak("Carga sugerida para $exerciseName: $rounded.", queueFlush = true)
    }

    fun speakSetConfirmation(
        weightKg: Double?,
        metricValue: Double?,
        metricLabel: String,
        rpe: Double?,
        rir: Int?,
        reachedFailure: Boolean,
        romPercent: Int?,
        tagName: String?,
        advancedDetails: List<String> = emptyList(),
    ) {
        val parts = mutableListOf<String>()
        if (weightKg != null) parts.add(formatWeight(weightKg))
        if (metricValue != null) parts.add("${formatDecimal(metricValue)} $metricLabel")
        if (rpe != null) parts.add("RPE ${formatDecimal(rpe)}")
        if (rir != null) parts.add("RIR $rir")
        if (reachedFailure) parts.add("al fallo")
        if (romPercent != null) parts.add("ROM $romPercent por ciento")
        if (!tagName.isNullOrBlank()) parts.add("etiqueta $tagName")
        parts.addAll(advancedDetails.filter(String::isNotBlank))
        speak("${parts.joinToString(", ")}. ¿Lo registro?", queueFlush = true)
    }
    fun speakSetRegistered(
        weightKg: Double?,
        reps: Double?,
        metricLabel: String,
        trailingText: String? = null,
    ) {
        val summary = buildString {
            if (weightKg != null) append("${formatWeight(weightKg)}, ")
            if (reps != null) append("${formatDecimal(reps)} $metricLabel. ")
        }
        val base = "Serie registrada${if (summary.isNotBlank()) ": $summary" else "."}"
        speak(listOfNotNull(base, trailingText?.trim()?.takeIf(String::isNotBlank)).joinToString(" "), queueFlush = true)
    }

    fun speakAutoConfirmed() {
        speak("Serie confirmada automáticamente.", queueFlush = false)
    }

    fun speakAutoConfirmedWithUndo(weightKg: Double?, reps: Int?, isTimeMode: Boolean) {
        val summary = buildString {
            if (weightKg != null) append(formatWeight(weightKg).replace(" kilos", ""))
            if (weightKg != null && reps != null) append(" por ")
            if (reps != null) append(if (isTimeMode) "$reps segundos" else "$reps")
        }
        val body = if (summary.isNotBlank()) "Serie registrada: $summary." else "Serie registrada."
        speak("$body Di corregir para deshacer.", queueFlush = true)
    }

    fun speakRestAdaptiveSuggestion(plannedSeconds: Int, suggestedSeconds: Int) {
        speak(
            "Descanso programado: ${formatRestSecondsLabel(plannedSeconds)}. " +
                "Sugerido: ${formatRestSecondsLabel(suggestedSeconds)}. Di usar sugerido.",
            queueFlush = false,
        )
    }

    fun speakTenSecondsLeft() {
        speak("Diez segundos.", queueFlush = true)
    }

    fun speakRestSkipped(setIndex: Int, totalSets: Int, exerciseName: String) {
        speak("Descanso omitido. Serie ${setIndex + 1} de $totalSets, $exerciseName.", queueFlush = true)
    }

    fun speakRestRemaining(minutes: Int, seconds: Int) {
        val text = when {
            minutes > 0 && seconds > 0 -> "Descansas $minutes minutos $seconds segundos."
            minutes > 0 -> "Descansas $minutes minutos."
            else -> "Descansas $seconds segundos."
        }
        speak(text, queueFlush = true)
    }

    fun speakNextExercise(name: String, restSeconds: Int?) {
        val restText = restSeconds?.let { formatRestTime(it) }.orEmpty()
        val prefix = if (restText.isNotBlank()) ", $restText" else ""
        speak("Siguiente: $name$prefix.", queueFlush = false)
    }

    fun speakRestComplete(exerciseName: String, suggestedWeight: Double?) {
        val weightText = suggestedWeight?.let { w -> " Carga sugerida: ${formatWeight(w)}." }.orEmpty()
        speak("Descanso completo. $exerciseName.$weightText", queueFlush = true)
    }

    fun speakCurrentExercise(
        name: String,
        setNumber: Int,
        totalSets: Int,
        round: Int? = null,
        prefix: String = "",
    ) {
        val roundPrefix = if (round != null) "Superserie ronda $round. " else ""
        speak("$prefix$roundPrefix$name, serie $setNumber de $totalSets.", queueFlush = true)
    }

    fun speakRestStarted(totalSeconds: Int) {
        val restText = formatRestTime(totalSeconds)
        speak("Descanso iniciado por $restText.", queueFlush = false)
    }

    fun speakRestStartedContextual(seconds: Int, isTransition: Boolean) {
        val restText = formatRestTime(seconds)
        val text = if (isTransition) {
            "Descanso de transición por $restText."
        } else {
            "Ronda completada. Descanso de ronda por $restText."
        }
        speak(text, queueFlush = false)
    }

    fun speakAskTechnicalQuality() {
        speak("¿Cómo estuvo la técnica? Del 1 al 10.", queueFlush = false)
    }

    fun speakAskDiscomfort() {
        speak("¿Sientes alguna molestia o dolor?", queueFlush = false)
    }

    fun speakFeedbackSaveHint() {
        speak("Di guardar cuando termines.", queueFlush = false)
    }

    fun speakUnilateralSideRegistered(completedSide: String, pendingSide: String) {
        val comp = if (completedSide == "left") "izquierdo" else "derecho"
        val pend = if (pendingSide == "left") "izquierdo" else "derecho"
        speak("Lado $comp registrado. Siguiente: Lado $pend.", queueFlush = true)
    }

    fun speakSessionSaved() {
        speak("Entrenamiento guardado con éxito. ¡Felicitaciones por completar tu sesión!", queueFlush = true)
    }

    fun speakError(message: String) {
        speak(message, queueFlush = true)
    }

    // ── Clarificación guiada (Fase 3) ──────────────────────────────────────
    fun speakAskReps() {
        speak("¿Cuántas repeticiones hiciste?", queueFlush = true)
    }

    fun speakAskRirValue() {
        speak("Dime solo el número de repeticiones en reserva.", queueFlush = true)
    }

    fun speakAskWeight() {
        speak("¿Qué carga usaste?", queueFlush = true)
    }

    fun speakAskPlannedReps(plannedReps: Int) {
        speak("¿Pudiste hacer las $plannedReps repeticiones que programaste?", queueFlush = true)
    }

    fun speakAskSuggestedWeight(suggestedWeight: Double, plannedReps: Double?) {
        val repsText = plannedReps?.let { " por ${it.toInt()} repeticiones" }.orEmpty()
        speak("¿Usaste los ${formatWeight(suggestedWeight)} kilos$repsText?", queueFlush = true)
    }

    fun speakSuggestedForSet(suggestedWeight: Double, plannedReps: Double?) {
        val repsText = plannedReps?.let { " por ${it.toInt()} repeticiones" }.orEmpty()
        speak(
            "Para esta serie te recomiendo ${formatWeight(suggestedWeight)} kilos$repsText. " +
                "Di sugerencia aplicada o dime tus números.",
            queueFlush = true,
        )
    }

    fun speakVoiceOn() {
        speak("Voz activada. Puedes dictar series y comandos.", queueFlush = true)
    }

    fun speakVoiceOff() {
        speak("Voz desactivada.", queueFlush = true)
    }

    fun speak(text: String, queueFlush: Boolean = false) {
        val engine = tts
        if (text.isBlank() || engine == null || !_isInitialized) {
            val callbackToInvoke = synchronized(ttsLock) {
                val key = openGroupKey
                openGroupKey = null
                if (key != null) {
                    val group = completionGroups.remove(key)
                    if (key == latestGroupKey) group?.callback else null
                } else {
                    null
                }
            }
            callbackToInvoke?.invoke()
            return
        }

        val queueMode = if (queueFlush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val utteranceId = "kpkn-tts-${utteranceCounter.incrementAndGet()}"
        utteranceTexts[utteranceId] = text
        synchronized(ttsLock) {
            openGroupKey?.let { key ->
                completionGroups[key]?.let { group ->
                    group.remaining += 1
                    completionIds[utteranceId] = key
                }
            }
        }

        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            engine.speak(text, queueMode, params, utteranceId)
        } else {
            @Suppress("DEPRECATION")
            engine.speak(
                text,
                queueMode,
                hashMapOf(
                    TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID to utteranceId,
                    TextToSpeech.Engine.KEY_PARAM_VOLUME to "1.0",
                ),
            )
        }
        if (result != TextToSpeech.SUCCESS) {
            utteranceEnded(utteranceId)
            complete(utteranceId)
        }
    }

    fun stop() {
        synchronized(ttsLock) {
            openGroupKey = null
            latestGroupKey = null
            completionGroups.clear()
            completionIds.clear()
        }
        tts?.stop()
        utteranceTexts.clear()
        speakingUtteranceId = null
        _speakingText.value = null
    }

    fun shutdown() {
        synchronized(ttsLock) {
            openGroupKey = null
            latestGroupKey = null
            completionGroups.clear()
            completionIds.clear()
            readyCallbacks.clear()
            errorCallbacks.clear()
            initializationStarted = false
            _isInitialized = false
        }
        tts?.stop()
        tts?.shutdown()
        tts = null
        utteranceTexts.clear()
        speakingUtteranceId = null
        _speakingText.value = null
    }

    private fun complete(utteranceId: String?) {
        val id = utteranceId ?: return
        val callbackToPost = synchronized(ttsLock) {
            val key = completionIds.remove(id) ?: return
            val group = completionGroups[key] ?: return
            group.remaining -= 1
            if (group.remaining <= 0) {
                completionGroups.remove(key)
                if (key == latestGroupKey) {
                    latestGroupKey = null
                    openGroupKey = null
                    group.callback
                } else {
                    null
                }
            } else {
                null
            }
        }
        if (callbackToPost != null) {
            mainHandler.post(callbackToPost)
        }
    }

    private fun formatWeight(kg: Double): String {
        return if (kg == kg.toLong().toDouble()) {
            "${kg.toLong()} kilos"
        } else {
            "${"%.1f".format(kg).replace(',', '.')} kilos"
        }
    }

    private fun formatDecimal(value: Double): String {
        return if (value == value.toLong().toDouble()) {
            value.toLong().toString()
        } else {
            "%.1f".format(value).replace(',', '.')
        }
    }

    private fun formatRestTime(totalSeconds: Int): String {
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return when {
            mins > 0 && secs > 0 -> "descansas $mins minutos $secs segundos"
            mins > 0 -> "descansas $mins minutos"
            else -> "descansas $secs segundos"
        }
    }

    private fun formatRestSecondsLabel(totalSeconds: Int): String {
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return when {
            mins > 0 && secs == 0 -> if (mins == 1) "1 minuto" else "$mins minutos"
            mins > 0 -> "$mins minutos $secs segundos"
            else -> "$secs segundos"
        }
    }
}
