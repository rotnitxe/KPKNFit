package com.example.kpkn.screens.workout

import com.example.kpkn.data.diagnostics.KpknDiagnosticLogger
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.isCardio
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.services.workout.WorkoutVoiceController

/**
 * Rest-timer orchestration: UI state, voice cues, and finish policy (advance/skip/feedback/finish).
 * Tick/alerts live in [RestTimerController].
 */
class WorkoutRestTimerOrchestrator(
    private val repository: ProgramRepository,
    private val restTimer: RestTimerController,
    private val voiceController: WorkoutVoiceController,
    private val getState: () -> WorkoutUiState,
    private val updateState: ((WorkoutUiState) -> WorkoutUiState) -> Unit,
    private val ports: Ports,
) {
    private var resumeAdvanceOnFinish: Boolean = false

    interface Ports {
        fun visibleExercises(state: WorkoutUiState): List<Exercise>
        fun nextIncompleteStepAfter(state: WorkoutUiState, includeCurrent: Boolean = false): WorkoutStep?
        fun persistOngoingState()
        fun nextSet(stopRest: Boolean)
        fun openFinishSheet()
        fun skipExercise(exerciseId: String)
        fun buildPostExerciseFeedbackTarget(state: WorkoutUiState, exercise: Exercise): PostExerciseFeedbackTarget?
        fun missingFeedbackExerciseIds(target: PostExerciseFeedbackTarget, state: WorkoutUiState): List<String>
        fun getWeightSuggestionWithAutoRegulation(
            exercise: Exercise,
            setIdx: Int,
            activeTag: String?,
            side: String? = null,
        ): WeightSuggestion?
    }

    fun start(
        seconds: Int,
        advanceOnFinish: Boolean = false,
        lastSet: CompletedSet? = null,
        advancedFeedback: SetAdvancedFeedback? = null,
        preserveElapsed: Boolean = false,
        kind: RestTimerKind = RestTimerKind.STANDARD,
    ) {
        if (seconds <= 0) return
        val stateAtStart = getState()
        val restoredContinuation = stateAtStart.restModalState?.continuation
        val recordedOrigin = stateAtStart.setJustLoggedKey?.takeIf { key ->
            lastSet != null && stateAtStart.completedSets[key] == lastSet
        }
        val finalRecordedSet = recordedOrigin != null &&
            ports.nextIncompleteStepAfter(stateAtStart, includeCurrent = true) == null
        val continuation = if (preserveElapsed) {
            restoredContinuation ?: when {
                advanceOnFinish -> WorkoutRestContinuation.ADVANCE_SET
                stateAtStart.pendingPostExerciseIdx == -2 || finalRecordedSet -> WorkoutRestContinuation.FINISH_SESSION
                else -> WorkoutRestContinuation.KEEP_POSITION
            }
        } else if (advanceOnFinish) {
            WorkoutRestContinuation.ADVANCE_SET
        } else if (stateAtStart.pendingPostExerciseIdx == -2 || finalRecordedSet) {
            WorkoutRestContinuation.FINISH_SESSION
        } else {
            WorkoutRestContinuation.KEEP_POSITION
        }
        resumeAdvanceOnFinish = continuation == WorkoutRestContinuation.ADVANCE_SET
        val originStepKey = if (preserveElapsed) {
            stateAtStart.restModalState?.originStepKey ?: stateAtStart.setJustLoggedKey ?: stateAtStart.activeStepKey
        } else {
            recordedOrigin ?: stateAtStart.activeStepKey
        }
        val effectiveKind = if (preserveElapsed) stateAtStart.restModalState?.kind ?: kind else kind
        restTimer.cancelJob()
        if (!preserveElapsed) {
            restTimer.setReferences(lastSet, advancedFeedback)
        }
        val state = getState()
        val sessionName = state.session?.name ?: "Entrenamiento"
        val warmupSetId = lastSet?.id
            ?.substringAfter("_warmup_", "")
            ?.takeIf { effectiveKind == RestTimerKind.WARMUP && it.isNotBlank() }
        val nextExerciseName = ports.visibleExercises(state)
            .getOrNull(state.currentExerciseIdx)
            ?.let(::displayWorkoutExerciseName)
            ?: "Siguiente serie"

        val now = System.currentTimeMillis()
        val previousEndsAtMs = state.restModalState?.endsAtMs
        val restStartMs = restTimer.keepRestStartOrNow(
            preserveElapsed = preserveElapsed,
            previousEndsAtMs = previousEndsAtMs,
            nowMs = now,
        )
        val endMs = if (preserveElapsed && previousEndsAtMs != null && previousEndsAtMs > now) {
            previousEndsAtMs
        } else {
            now + (seconds * 1000L)
        }
        // Cuándo empezó el descanso entero: un ajuste de ±15 s lo conserva, así el total del reloj sigue siendo uno solo (LV6).
        val startedAtMs = if (preserveElapsed) {
            state.restModalState?.restEventStartedAtMs()?.takeIf { it > 0L } ?: restStartMs
        } else {
            restStartMs
        }
        val alertCapability = restTimer.capability(soundsEnabled = repository.settings.value.soundsEnabled)

        updateState {
            val nextVisible = ports.visibleExercises(it).getOrNull(it.currentExerciseIdx)
            val overlayName = when (effectiveKind) {
                RestTimerKind.SUPERSET_INTRA,
                RestTimerKind.SUPERSET_ROUND,
                RestTimerKind.STANDARD,
                -> nextVisible?.let(::displayWorkoutExerciseName) ?: nextExerciseName
                else -> {
                    val anchorExerciseId = it.setJustLoggedKey?.let(::parseCompletedSetKey)?.exerciseId
                    val anchorExercise = anchorExerciseId?.let { id ->
                        ports.visibleExercises(it).firstOrNull { exercise -> exercise.id == id }
                    } ?: nextVisible
                    anchorExercise?.let(::displayWorkoutExerciseName) ?: nextExerciseName
                }
            }
            val overlayExercise = when (effectiveKind) {
                RestTimerKind.SUPERSET_INTRA,
                RestTimerKind.SUPERSET_ROUND,
                RestTimerKind.STANDARD,
                -> nextVisible
                else -> {
                    val anchorExerciseId = it.setJustLoggedKey?.let(::parseCompletedSetKey)?.exerciseId
                    anchorExerciseId?.let { id ->
                        ports.visibleExercises(it).firstOrNull { exercise -> exercise.id == id }
                    } ?: nextVisible
                }
            }
            val pendingForStart = it.pendingRestSuggestion
            val initialPlannedSeconds = pendingForStart?.plannedSeconds?.takeIf { s -> s > 0 } ?: seconds
            val initialSuggestedSeconds = pendingForStart?.adaptiveSeconds?.takeIf { s -> s > 0 } ?: seconds
            val initialSuggestedReason = pendingForStart?.reason
            it.copy(
                restTimerTotal = seconds,
                isRestTimerRunning = true,
                isRestMinimized = false,
                restModalState = it.restModalState?.copy(
                    exerciseId = if (preserveElapsed) it.restModalState?.exerciseId ?: overlayExercise?.id else overlayExercise?.id,
                    exerciseName = if (preserveElapsed) it.restModalState?.exerciseName ?: overlayName else overlayName,
                    kind = effectiveKind,
                    warmupSetId = if (effectiveKind == RestTimerKind.WARMUP) {
                        warmupSetId ?: it.restModalState?.warmupSetId
                    } else null,
                    plannedSeconds = if (preserveElapsed) it.restModalState.plannedSeconds else initialPlannedSeconds,
                    suggestedSeconds = if (preserveElapsed) it.restModalState.suggestedSeconds else initialSuggestedSeconds,
                    suggestedReason = if (preserveElapsed) it.restModalState.suggestedReason else initialSuggestedReason,
                    activeSeconds = seconds,
                    endsAtMs = endMs,
                    isManualOverride = preserveElapsed || it.restModalState.isManualOverride,
                    notificationsEnabled = alertCapability.notificationsEnabled,
                    exactAlarmGranted = alertCapability.exactAlarmGranted,
                    soundReady = alertCapability.soundReady,
                    startedAtMs = startedAtMs,
                    pausedRemainingSeconds = null,
                    originStepKey = originStepKey,
                    continuation = continuation,
                ) ?: WorkoutRestModalState(
                    exerciseId = overlayExercise?.id,
                    exerciseName = overlayName,
                    kind = effectiveKind,
                    warmupSetId = warmupSetId,
                    plannedSeconds = initialPlannedSeconds,
                    suggestedSeconds = initialSuggestedSeconds,
                    suggestedReason = initialSuggestedReason,
                    activeSeconds = seconds,
                    endsAtMs = endMs,
                    isManualOverride = preserveElapsed,
                    notificationsEnabled = alertCapability.notificationsEnabled,
                    exactAlarmGranted = alertCapability.exactAlarmGranted,
                    soundReady = alertCapability.soundReady,
                    startedAtMs = startedAtMs,
                    originStepKey = originStepKey,
                    continuation = continuation,
                ),
                // Un descanso nuevo (también «+30 s») reemplaza la capa de «Descanso cumplido» (LV6).
                restOverrun = null,
            )
        }
        updateState { state -> state.copy(restModalState = state.restModalState?.let { restTimer.stampDeadline(it, now) }) }
        ports.persistOngoingState()
        KpknDiagnosticLogger.event(
            namespace = "workout",
            name = "rest_timer_started",
            fields = mapOf(
                "exerciseName" to nextExerciseName,
                "seconds" to seconds,
                "kind" to effectiveKind.name,
            ),
        )
        if (voiceController.isEnabled()) {
            val pendingFeedback = getState().voicePendingFeedbackExerciseIds
            if (pendingFeedback.isNotEmpty()) {
                updateState { it.copy(voicePendingFeedbackExerciseIds = emptySet()) }
                voiceController.onVoicePendingFeedbackPrompt(pendingFeedback)
            }
            val pending = getState().pendingRestSuggestion
            val adaptiveDelta = pending?.let { kotlin.math.abs(it.adaptiveSeconds - it.plannedSeconds) } ?: 0
            when {
                effectiveKind == RestTimerKind.SUPERSET_INTRA || effectiveKind == RestTimerKind.SUPERSET_ROUND -> {
                    voiceController.onRestTimerStartedContextual(seconds, isTransition = (effectiveKind == RestTimerKind.SUPERSET_INTRA))
                }
                pending != null && adaptiveDelta >= 15 -> {
                    voiceController.onRestTimerStartedWithAdaptiveHint(
                        plannedSeconds = pending.plannedSeconds,
                        suggestedSeconds = pending.adaptiveSeconds,
                    )
                }
                else -> {
                    voiceController.onRestTimerStarted(seconds)
                }
            }
        }
        restTimer.scheduleAndTick(
            seconds = seconds,
            endMs = endMs,
            restStartMs = startedAtMs,
            sessionName = sessionName,
            exerciseName = nextExerciseName,
            preserveElapsed = preserveElapsed,
            onNaturalFinish = { handleNaturalFinish(resumeAdvanceOnFinish) },
        )
    }

    fun restore(saved: WorkoutRestModalState) {
        val now = System.currentTimeMillis()
        val rest = restTimer.projectWallDeadline(saved, now)
        val paused = rest.pausedRemainingSeconds
        val remaining = paused ?: ((rest.endsAtMs - now + 999L) / 1_000L).toInt().coerceAtLeast(0)
        resumeAdvanceOnFinish = rest.continuation == WorkoutRestContinuation.ADVANCE_SET
        updateState { state -> state.copy(
            restTimerTotal = rest.totalRestSeconds(),
            isRestTimerRunning = true,
            restModalState = rest,
        ) }
        when {
            paused != null -> restTimer.setPausedRemaining(paused)
            remaining == 0 -> {
                restTimer.abortHard()
                handleNaturalFinish(resumeAdvanceOnFinish, announce = false)
            }
            else -> {
                val state = getState()
                val lastSet = rest.originStepKey?.let { state.completedSets[it] }
                restTimer.setReferences(lastSet, null)
                reschedule(rest, remaining, rest.endsAtMs, rest.restEventStartedAtMs(now))
            }
        }
    }

    fun addTime(seconds: Int) {
        if (!getState().isRestTimerRunning || getState().restModalState == null) return
        val pausedState = getState()
        val pausedRest = pausedState.restModalState
        val pausedRemaining = pausedRest?.pausedRemainingSeconds
        if (pausedRest != null && pausedRemaining != null) {
            // Con el reloj en pausa, ±15 s congela el nuevo tiempo y reanuda, como en el prototipo.
            val total = pausedRest.totalRestSeconds()
            val newRemaining = (pausedRemaining + seconds).coerceAtLeast(0)
            if (newRemaining <= 0) {
                stop()
                return
            }
            val newTotal = (total + seconds).coerceAtLeast(newRemaining)
            updateState {
                it.copy(
                    restTimerTotal = newTotal,
                    restModalState = it.restModalState?.withRestEventIdentity()?.copy(
                        activeSeconds = newTotal,
                        endsAtMs = it.restModalState.restEventStartedAtMs() + newTotal * 1000L,
                        pausedRemainingSeconds = newRemaining,
                        isManualOverride = true,
                    )
                )
            }
            ports.persistOngoingState()
            resume()
            return
        }
        restTimer.cancelJob()
        val baseSeconds = if (restTimer.remaining.value > 0) {
            restTimer.remaining.value
        } else {
            getState().restModalState?.activeSeconds ?: 0
        }
        val newTotal = (baseSeconds + seconds).coerceAtLeast(0)
        if (newTotal <= 0) {
            stop()
            return
        }
        val now = System.currentTimeMillis()
        val currentRest = getState().restModalState?.let { restTimer.projectWallDeadline(it, now) } ?: return
        val currentEndsAtMs = restTimer.wallDeadline(now)?.takeIf { it > now }
        val newEndsAtMs = if (currentEndsAtMs != null) {
            currentEndsAtMs + (seconds * 1000L)
        } else {
            now + (newTotal * 1000L)
        }
        updateState {
            it.copy(
                restModalState = currentRest.withRestEventIdentity().copy(
                    activeSeconds = newTotal,
                    endsAtMs = newEndsAtMs,
                    isManualOverride = true,
                )
            )
        }
        start(
            seconds = newTotal,
            lastSet = restTimer.restReferenceSet,
            advancedFeedback = restTimer.restReferenceAdvanced,
            preserveElapsed = true,
            kind = getState().restModalState?.kind ?: RestTimerKind.STANDARD,
        )
    }

    /**
     * Congela el descanso conservando sus segundos, su forma, la sugerencia y el borrador de feedback. La tarjeta y la pantalla
     * completa leen el mismo estado: minimizar o expandir no reanuda ni reinicia nada.
     */
    fun pause() {
        val state = getState()
        if (!state.isRestTimerRunning) return
        val rest = state.restModalState ?: return
        if (rest.pausedRemainingSeconds != null) return
        val remaining = restTimer.pause() ?: restTimer.remaining.value.coerceAtLeast(0)
        updateState {
            it.copy(
                restModalState = it.restModalState?.withRestEventIdentity()?.copy(
                    pausedRemainingSeconds = remaining,
                )
            )
        }
        ports.persistOngoingState()
    }

    fun resume() {
        val state = getState()
        if (!state.isRestTimerRunning) return
        val rest = state.restModalState ?: return
        val remaining = rest.pausedRemainingSeconds ?: return
        val now = System.currentTimeMillis()
        if (remaining <= 0) {
            updateState { it.copy(restModalState = it.restModalState?.copy(pausedRemainingSeconds = null)) }
            restTimer.setPausedRemaining(0)
            handleNaturalFinish(resumeAdvanceOnFinish)
            return
        }
        val total = rest.totalRestSeconds()
        val elapsed = (total - remaining).coerceAtLeast(0)
        val newStartedAt = now - elapsed * 1000L
        val newEndsAt = now + remaining * 1000L
        updateState {
            it.copy(
                restTimerTotal = total,
                restModalState = it.restModalState?.copy(
                    activeSeconds = total,
                    endsAtMs = newEndsAt,
                    startedAtMs = newStartedAt,
                    pausedRemainingSeconds = null,
                ),
            )
        }
        ports.persistOngoingState()
        reschedule(rest, remaining, newEndsAt, newStartedAt)
    }

    fun togglePause() {
        if (getState().restModalState?.pausedRemainingSeconds != null) resume() else pause()
    }

    /**
     * «Descanso sugerido»: el tiempo transcurrido no se reinicia. Si el descanso corre, sigue corriendo con el nuevo total; si
     * está en pausa, sigue en pausa. [suggestedSeconds] es el total sugerido, no los segundos restantes.
     */
    fun applySuggestion(
        suggestedSeconds: Int,
        lastSet: CompletedSet? = null,
        advancedFeedback: SetAdvancedFeedback? = null,
    ) {
        if (suggestedSeconds <= 0) return
        val state = getState()
        val rest = state.restModalState ?: return
        val now = System.currentTimeMillis()
        val pausedRemaining = rest.pausedRemainingSeconds
        val elapsed = (rest.totalRestSeconds() - (pausedRemaining ?: restTimer.remainingAt())).coerceAtLeast(0)
        val newRemaining = RestClockMath.remainingAfterSuggestion(
            totalSeconds = rest.totalRestSeconds(),
            remainingSeconds = pausedRemaining ?: restTimer.remainingAt(),
            suggestedSeconds = suggestedSeconds,
        )
        val newStartedAt = now - elapsed * 1000L
        val newEndsAt = now + newRemaining * 1000L
        restTimer.cancelJob()
        if (lastSet != null) restTimer.setReferences(lastSet, advancedFeedback)
        updateState {
            it.copy(
                restTimerTotal = suggestedSeconds,
                pendingRestSuggestion = null,
                restModalState = it.restModalState?.withRestEventIdentity()?.copy(
                    activeSeconds = suggestedSeconds,
                    endsAtMs = newEndsAt,
                    startedAtMs = newStartedAt,
                    isManualOverride = false,
                    pausedRemainingSeconds = if (pausedRemaining != null) newRemaining else null,
                ),
            )
        }
        ports.persistOngoingState()
        when {
            pausedRemaining != null -> restTimer.setPausedRemaining(newRemaining)
            newRemaining <= 0 -> {
                restTimer.setPausedRemaining(0)
                handleNaturalFinish(resumeAdvanceOnFinish)
            }
            else -> reschedule(rest, newRemaining, newEndsAt, newStartedAt)
        }
    }

    private fun reschedule(
        rest: WorkoutRestModalState,
        remaining: Int,
        endMs: Long,
        restStartMs: Long,
    ) {
        val sessionName = getState().session?.name ?: "Entrenamiento"
        updateState { state -> state.copy(restModalState = state.restModalState?.let {
            restTimer.stampDeadline(it, System.currentTimeMillis())
        }) }
        ports.persistOngoingState()
        restTimer.scheduleAndTick(
            seconds = remaining,
            endMs = endMs,
            restStartMs = restStartMs,
            sessionName = sessionName,
            exerciseName = rest.exerciseName.ifBlank { "Siguiente serie" },
            preserveElapsed = true,
            onNaturalFinish = { handleNaturalFinish(resumeAdvanceOnFinish) },
        )
    }

    fun stop() {
        restTimer.cancelJob()
        restTimer.cancelAlerts()
        // Cerrar el descanso (o navegar, que también lo para) deja sin sentido la capa de «Descanso cumplido» (LV6).
        updateState { if (it.restOverrun != null) it.copy(restOverrun = null) else it }
        val stateAtStop = getState()
        val hasPendingNext = stateAtStop.pendingPostExerciseId != null || stateAtStop.pendingPostExerciseIdx >= 0
        val pending = stateAtStop.pendingPostExerciseIdx
        val currentExIdx = stateAtStop.currentExerciseIdx
        val skipExercise = stateAtStop.restModalState?.skipCurrentExerciseOnFinish == true
        val skipExerciseId = stateAtStop.restModalState?.skipExerciseIdOnFinish ?: stateAtStop.restModalState?.exerciseId
        restTimer.clearActiveTimerId()
        restTimer.clearReferences()
        when {
            skipExercise -> {
                updateState { state ->
                    state.copy(
                        isRestTimerRunning = false,
                        pendingRestSuggestion = null,
                        restModalState = null,
                        pendingPostExerciseIdx = -1,
                        pendingPostExerciseId = null,
                        pendingPostExerciseTargetStepKey = null,
                        continuityTransitionTarget = null,
                    )
                }
                val exercise = skipExerciseId?.let { id -> ports.visibleExercises(getState()).firstOrNull { it.id == id } }
                if (exercise != null) ports.skipExercise(exercise.id)
                ports.persistOngoingState()
            }
            hasPendingNext -> {
                updateState { state ->
                    state.copy(
                        isRestTimerRunning = false,
                        pendingRestSuggestion = null,
                        restModalState = null,
                        showPostExerciseSheet = true,
                        postExerciseTargetIdx = currentExIdx,
                        postExerciseFeedbackTarget = state.postExerciseFeedbackTarget
                            ?: ports.visibleExercises(state).getOrNull(currentExIdx)
                                ?.let { ports.buildPostExerciseFeedbackTarget(state, it) },
                        continuityTransitionTarget = null,
                    )
                }
                ports.persistOngoingState()
            }
            pending == -2 -> {
                val state = getState()
                val target = state.postExerciseFeedbackTarget
                    ?: ports.visibleExercises(state).getOrNull(currentExIdx)
                        ?.let { exercise -> ports.buildPostExerciseFeedbackTarget(state, exercise) }
                val shouldShowFeedback = state.showPostExerciseSheet &&
                    target?.let { ports.missingFeedbackExerciseIds(it, state) }?.isNotEmpty() == true
                if (shouldShowFeedback) {
                    updateState {
                        it.copy(
                            isRestTimerRunning = false,
                            pendingRestSuggestion = null,
                            restModalState = null,
                            showPostExerciseSheet = true,
                            postExerciseFeedbackTarget = target,
                            showFinishSheet = false,
                            pendingPostExerciseIdx = -2,
                            pendingPostExerciseId = null,
                            pendingPostExerciseTargetStepKey = null,
                            continuityTransitionTarget = null,
                        )
                    }
                    ports.persistOngoingState()
                } else {
                    finishFinalSessionAfterRest(currentExIdx)
                }
            }
            !skipExercise && ports.nextIncompleteStepAfter(getState(), includeCurrent = true) == null -> {
                finishFinalSessionAfterRest(currentExIdx)
            }
            else -> {
                updateState { state ->
                    state.copy(
                        isRestTimerRunning = false,
                        pendingRestSuggestion = null,
                        restModalState = null,
                        continuityTransitionTarget = null,
                    )
                }
                ports.persistOngoingState()
            }
        }
        restTimer.zeroRemaining()
    }

    private fun handleNaturalFinish(advanceOnFinish: Boolean, announce: Boolean = true) {
        if (!getState().isRestTimerRunning) return
        val now = System.currentTimeMillis()
        updateState { state -> state.copy(restModalState = state.restModalState?.let { restTimer.projectWallDeadline(it, now) }) }
        val stateBeforeFinish = getState()
        val exercise = ports.visibleExercises(stateBeforeFinish).getOrNull(stateBeforeFinish.currentExerciseIdx)
        // Si hay un sheet de feedback post-ejercicio pendiente (última serie ya
        // registrada), NO anunciar "Ejercicio X, Serie Y": la serie se completó
        // y el prompt de calidad/molestias ya está en curso (fix timers fantasma
        // con anuncio duplicado al finalizar el descanso).
        val feedbackPending = stateBeforeFinish.pendingPostExerciseIdx >= 0 ||
            stateBeforeFinish.showPostExerciseSheet ||
            stateBeforeFinish.showFinishSheet
        if (announce && !feedbackPending) {
            stateBeforeFinish.restModalState?.exerciseName?.let { nextExerciseName ->
                if (exercise != null) {
                    voiceController.onRestTimerFinishedWithStep(
                        exerciseName = nextExerciseName,
                        suggestedWeight = suggestedWeightForVoiceAfterRest(),
                        setNumber = stateBeforeFinish.currentSetIdx + 1,
                        totalSets = exercise.sets.size,
                        round = null,
                    )
                } else {
                    voiceController.onRestTimerFinished(
                        exerciseName = nextExerciseName,
                        suggestedWeight = suggestedWeightForVoiceAfterRest(),
                    )
                }
            }
        }
        restTimer.clearReferences()
        restTimer.zeroRemaining()
        if (advanceOnFinish) {
            updateState { it.copy(isRestTimerRunning = false, restModalState = null, pendingRestSuggestion = null) }
            ports.nextSet(stopRest = false)
        } else {
            val shouldSkipCurrentExercise = getState().restModalState?.skipCurrentExerciseOnFinish == true
            if (shouldSkipCurrentExercise) {
                val skipExerciseId = getState().restModalState?.skipExerciseIdOnFinish ?: getState().restModalState?.exerciseId
                updateState {
                    it.copy(
                        isRestTimerRunning = false,
                        restModalState = null,
                        pendingRestSuggestion = null,
                    )
                }
                val stateAfterClear = getState()
                val currentExercise = skipExerciseId?.let { id -> ports.visibleExercises(stateAfterClear).firstOrNull { it.id == id } }
                if (currentExercise != null) {
                    ports.skipExercise(currentExercise.id)
                } else {
                    ports.openFinishSheet()
                }
            } else {
                val currentAfterRest = getState()
                val pending = currentAfterRest.pendingPostExerciseIdx
                val hasPendingNext = currentAfterRest.pendingPostExerciseId != null || pending >= 0
                if (!hasPendingNext && pending == -1 && (
                    currentAfterRest.restModalState?.continuation == WorkoutRestContinuation.FINISH_SESSION ||
                        ports.nextIncompleteStepAfter(currentAfterRest, includeCurrent = true) == null
                    )
                ) {
                    finishFinalSessionAfterRest(currentAfterRest.currentExerciseIdx)
                    return
                }
                if (hasPendingNext) {
                    val currentExIdx = getState().currentExerciseIdx
                    val currentState = getState()
                    val currentExercise = ports.visibleExercises(currentState).getOrNull(currentExIdx)
                    val target = currentState.postExerciseFeedbackTarget
                        ?: currentExercise?.let { ports.buildPostExerciseFeedbackTarget(currentState, it) }
                    updateState {
                        it.copy(
                            isRestTimerRunning = false,
                            restModalState = null,
                            showPostExerciseSheet = true,
                            postExerciseTargetIdx = currentExIdx,
                            postExerciseFeedbackTarget = target,
                            currentExerciseIdx = currentExIdx,
                        )
                    }
                    ports.persistOngoingState()
                } else if (pending == -2) {
                    val currentState = getState()
                    val target = currentState.postExerciseFeedbackTarget
                        ?: ports.visibleExercises(currentState).getOrNull(currentState.currentExerciseIdx)
                            ?.let { exercise -> ports.buildPostExerciseFeedbackTarget(currentState, exercise) }
                    val shouldShowFeedback = currentState.showPostExerciseSheet &&
                        target?.let { ports.missingFeedbackExerciseIds(it, currentState) }?.isNotEmpty() == true
                    if (shouldShowFeedback) {
                        updateState { ui ->
                            ui.copy(
                                isRestTimerRunning = false,
                                restModalState = null,
                                showPostExerciseSheet = true,
                                postExerciseFeedbackTarget = target,
                                showFinishSheet = false,
                                pendingPostExerciseIdx = -2,
                                pendingPostExerciseId = null,
                                pendingPostExerciseTargetStepKey = null,
                            )
                        }
                        ports.persistOngoingState()
                    } else {
                        ports.openFinishSheet()
                    }
                } else {
                    // Lo que sigue es una serie normal: el cierre de siempre y, encima, la capa de «Descanso cumplido» (LV6, F6).
                    // No toca alarmas ni servicio: el aviso ya sonó y el servicio ya paró arriba.
                    val overrun = RestOverrunPolicy.captureOrNull(getState(), System.currentTimeMillis())
                    updateState { it.copy(isRestTimerRunning = false, restModalState = null, restOverrun = overrun) }
                    ports.persistOngoingState()
                }
            }
        }
    }

    /** Final wait/skip resolves the outstanding exercise feedback, then opens the final summary. */
    private fun finishFinalSessionAfterRest(currentExerciseIdx: Int) {
        val state = getState()
        val currentExercise = ports.visibleExercises(state).getOrNull(currentExerciseIdx)
        val target = currentExercise?.let { ports.buildPostExerciseFeedbackTarget(state, it) }
        val missing = target?.let { ports.missingFeedbackExerciseIds(it, state) }.orEmpty()
        val shouldShowFeedback = currentExercise?.isCardio != true && missing.isNotEmpty()
        updateState {
            it.copy(
                isRestTimerRunning = false,
                pendingRestSuggestion = null,
                restModalState = null,
                showPostExerciseSheet = shouldShowFeedback,
                postExerciseTargetIdx = if (shouldShowFeedback) currentExerciseIdx else -1,
                postExerciseFeedbackTarget = target.takeIf { shouldShowFeedback },
                pendingPostExerciseIdx = -2,
                pendingPostExerciseId = null,
                pendingPostExerciseTargetStepKey = null,
                showFinishSheet = !shouldShowFeedback,
                continuityTransitionTarget = null,
            )
        }
        ports.persistOngoingState()
        if (!shouldShowFeedback) ports.openFinishSheet()
    }

    private fun suggestedWeightForVoiceAfterRest(): Double? {
        val state = getState()
        val exercise = ports.visibleExercises(state).getOrNull(state.currentExerciseIdx) ?: return null
        return ports.getWeightSuggestionWithAutoRegulation(
            exercise = exercise,
            setIdx = state.currentSetIdx,
            activeTag = state.exerciseTags[exercise.id],
        )?.suggestedWeight?.takeIf { it > 0.0 }
    }
}
