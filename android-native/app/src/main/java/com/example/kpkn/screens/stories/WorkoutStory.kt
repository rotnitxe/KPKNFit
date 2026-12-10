package com.example.kpkn.screens.stories

import android.content.Context
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.resolvedDistanceKm
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.domain.training.insights.MuscleVolumeAccounting
import com.example.kpkn.domain.workout.CompletedSetLoadSemantics
import com.example.kpkn.screens.onboarding.design.WizardFonts
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.LineCoverBackground
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.LineCoverSpec
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.LineCoverStyle
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.parseLineCover
import com.example.kpkn.screens.workout.FinishLiftProgress
import com.example.kpkn.screens.workout.finishUnit
import com.example.kpkn.screens.workout.WorkoutStoryData
import com.example.kpkn.screens.workout.WorkoutStoryOptions
import com.example.kpkn.screens.workout.WorkoutStoryTemplate
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// ----------------------------------------------------------------------------------------------------------- modelo

/** Una cifra de la historia: [value] grande, [unit] pequeña a su derecha (o null) y [label] debajo. */
internal data class WorkoutStat(val value: String, val unit: String?, val label: String)

/** Una ganancia de fuerza del entreno: el [name] del ejercicio y su [delta], como «+2,5 kg». */
internal data class WorkoutGain(val name: String, val delta: String)

/** Una fila de «Ejercicios realizados»: nombre, series × kg/carga y progreso opcional. */
internal data class WorkoutExerciseLine(
    val name: String,
    val detail: String,
    val deltaLabel: String? = null,
    val isImproved: Boolean = false,
    val isRecord: Boolean = false,
)

internal data class WorkoutMilestoneStoryItem(
    val badge: String,
    val exerciseName: String,
    val currentLabel: String,
    val previousLabel: String?,
    val deltaLabel: String,
)

/**
 * Historia de un entreno ya en texto. [dateLine] es la fecha de la cabecera («MIÉ 28 OCT · SEMANA 4») y [title] el nombre de la sesión;
 * [meta] es el programa. [stats] y [gains] van en la portada general y [records] cuenta las marcas nuevas. El ejercicio elegido trae su
 * e1RM actual ([exerciseE1rm]), su ganancia en el historial ([exerciseDelta]), sus sesiones y los puntos de la gráfica
 * ([exercisePoints]), y la mejor serie con su esfuerzo ([bestSet], [bestEffort]). [photoPath] es la primera foto de la sesión.
 */
internal data class WorkoutStory(
    val dateLine: String,
    val title: String,
    val meta: String?,
    val stats: List<WorkoutStat>,
    val gains: List<WorkoutGain>,
    val records: Int,
    val recordHighlights: List<WorkoutGain> = emptyList(),
    val exerciseName: String? = null,
    val exerciseE1rm: String? = null,
    val exerciseDelta: String? = null,
    val exerciseSessions: Int = 0,
    val exercisePoints: List<Double> = emptyList(),
    val bestSet: String? = null,
    val bestEffort: String? = null,
    val photoPath: String? = null,
    val exerciseLines: List<WorkoutExerciseLine> = emptyList(),
    val exerciseEyebrow: String = "E1RM",
    val exerciseUnit: String? = "kg",
    val volumeDeltaLabel: String? = null,
    val volumeImproved: Boolean = true,
    val milestoneItems: List<WorkoutMilestoneStoryItem> = emptyList(),
    val musclesSummary: String? = null,
    val themeBackground: LineCoverBackground = LineCoverBackground.CARBON,
    val showMilestones: Boolean = true,
    val previousExerciseRef: Double? = null,
)

private fun formatStoryDurationShort(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val minutes = safe / 60
    val rem = safe % 60
    return when {
        minutes <= 0 -> "$safe s"
        rem == 0 -> "$minutes min"
        else -> "$minutes min $rem s"
    }
}

private fun formatStoryExerciseLineDetail(lift: FinishLiftProgress): String {
    val best = lift.best
    val count = lift.setCount.coerceAtLeast(1)
    if (best == null) return if (count == 1) "1 serie" else "$count series"
    val time = best.timeSeconds?.takeIf { it > 0 }
    val distKm = best.distanceKm?.takeIf { it > 0.0 }
    if (best.reps <= 0 && (time != null || distKm != null)) {
        val distLabel = distKm?.let { km ->
            if (km >= 1.0) "${workoutKgText(km)} km" else "${workoutThousands(km * 1000.0)} m"
        }
        val durLabel = time?.let(::formatStoryDurationShort)
        val metric = listOfNotNull(distLabel, durLabel).joinToString(" · ")
        return if (count > 1) "${count}× $metric" else metric
    }
    return when (CompletedSetLoadSemantics.mode(best)) {
        LoadModeV2.BODYWEIGHT -> "${count}× ${best.reps} reps"
        LoadModeV2.LASTRE -> CompletedSetLoadSemantics.externalLoadKg(best)
            ?.let { "${count}× +${workoutKgText(it)} kg" }
            ?: "${count}× ${best.reps} reps"
        LoadModeV2.ASSISTED -> CompletedSetLoadSemantics.assistanceKg(best)
            ?.let { "${count}× −${workoutKgText(it)} kg" }
            ?: "${count}× ${best.reps} reps"
        LoadModeV2.LOAD, null -> CompletedSetLoadSemantics.externalLoadKg(best)
            ?.let { "${count}× ${workoutKgText(it)} kg" }
            ?: if (count == 1) "1 serie" else "$count series"
    }
}

private fun buildStoryExerciseLine(
    lift: FinishLiftProgress,
    recordIds: Set<String>,
    includeProgress: Boolean,
    includeMilestones: Boolean,
): WorkoutExerciseLine {
    val delta = if (includeProgress && lift.isImproved) {
        lift.deltaKg?.let { "+${workoutKgText(it)}" }
    } else null
    return WorkoutExerciseLine(
        name = lift.name,
        detail = formatStoryExerciseLineDetail(lift),
        deltaLabel = delta,
        isImproved = includeProgress && lift.isImproved,
        isRecord = includeMilestones && lift.exerciseId in recordIds,
    )
}

internal fun resolveStoryBackground(data: WorkoutStoryData, options: WorkoutStoryOptions): LineCoverBackground {
    options.backgroundId?.let { id ->
        LineCoverBackground.entries.firstOrNull { it.name == id }?.let { return it }
    }
    return parseLineCover(data.presentation.program?.coverImage)?.second ?: LineCoverBackground.CARBON
}

private fun formatStoryBestEffort(set: CompletedSet): String? = when {
    set.isFailure -> "Al fallo"
    set.actualIntensityMode == IntensityMode.RIR -> (set.actualIntensityValue?.toInt() ?: set.rir)?.let { "RIR $it" }
    set.actualIntensityMode == IntensityMode.RPE -> (set.actualIntensityValue ?: set.rpe)?.let { "RPE ${workoutKgText(it)}" }
    set.rir != null -> "RIR ${set.rir}"
    set.rpe != null -> "RPE ${workoutKgText(set.rpe)}"
    else -> null
}

private fun formatStoryBestSet(set: CompletedSet): String {
    val time = set.timeSeconds?.takeIf { it > 0 }
    val distanceMeters = set.distanceKm?.takeIf { it > 0.0 }?.times(1000.0)
    if (distanceMeters != null && time != null) return "${workoutThousands(distanceMeters)} m · ${time} s"
    if (distanceMeters != null) return "${workoutThousands(distanceMeters)} m"
    if (time != null && set.reps <= 0) return "${time} s"
    return when (CompletedSetLoadSemantics.mode(set)) {
        LoadModeV2.BODYWEIGHT -> "Peso corporal × ${set.reps}"
        LoadModeV2.LASTRE -> CompletedSetLoadSemantics.externalLoadKg(set)
            ?.let { "+${workoutKgText(it)} kg lastre × ${set.reps}" }
            ?: "${CompletedSetLoadSemantics.displayLoad(set)} × ${set.reps}"
        LoadModeV2.ASSISTED -> CompletedSetLoadSemantics.assistanceKg(set)
            ?.let { "${workoutKgText(it)} kg asist. × ${set.reps}" }
            ?: "${CompletedSetLoadSemantics.displayLoad(set)} × ${set.reps}"
        LoadModeV2.LOAD, null -> CompletedSetLoadSemantics.externalLoadKg(set)
            ?.let { "${workoutKgText(it)} kg × ${set.reps}" }
            ?: "${CompletedSetLoadSemantics.displayLoad(set)} × ${set.reps}"
    }
}

/**
 * Historia del entreno [data] con las [options]: solo entran las cifras, ganancias y ejercicio que la plantilla pide. Sin datos
 * inventados: lo que falte en [data] sale null o vacío.
 */
internal fun workoutStoryFrom(data: WorkoutStoryData, options: WorkoutStoryOptions): WorkoutStory {
    val presentation = data.presentation
    val stats = buildList<WorkoutStat> {
        if (options.duration) add(WorkoutStat(data.durationMinutes.toString(), "min", "Duración"))
        if (data.volume > 0.0) add(WorkoutStat(workoutThousands(data.volume), "kg", "Volumen"))
        if (data.sets > 0) add(WorkoutStat(data.sets.toString(), null, "Series"))
        val sRpe = data.sessionRpe?.takeIf { it.isFinite() && it in 0.0..10.0 }
        if (options.intensity && sRpe != null) add(WorkoutStat(workoutKgText(sRpe), null, "sRPE"))
    }
    val gains = if (options.improvements) {
        data.lifts
            .filter { lift ->
                lift.isImproved && lift.best?.let {
                    val mode = CompletedSetLoadSemantics.mode(it)
                    CompletedSetLoadSemantics.supportsEstimatedOneRm(it) || mode == LoadModeV2.LASTRE
                } == true
            }
            .sortedByDescending { it.deltaKg ?: 0.0 }
            .take(2)
            .map { WorkoutGain(it.name, "+${workoutKgText(it.deltaKg ?: 0.0)} kg") }
    } else {
        emptyList<WorkoutGain>()
    }
    val recordHighlights = if (options.improvements && options.milestones) {
        data.finishRecords.orEmpty().take(2).map { record ->
            WorkoutGain(
                name = "${if (record.isInitialReference) "Referencia" else "Récord"} · ${record.exerciseName}",
                delta = record.summaryLine,
            )
        }
    } else emptyList()
    val recordIds = data.finishRecords.orEmpty().filter { !it.isInitialReference }.map { it.exerciseId }.toSet()
    val themeBackground = resolveStoryBackground(data, options)
    val prevVol = if (options.improvements && data.volume > 0.0) {
        presentation.history.filter { log ->
            log.programId == presentation.programId && log.sessionId == presentation.sessionId &&
                !presentation.programId.isNullOrBlank() && !presentation.sessionId.isNullOrBlank() &&
                (presentation.sessionStartMs == null || com.example.kpkn.domain.time.TrainingDates.logDateMs(log) < presentation.sessionStartMs)
        }
            .sortedBy { it.date }
            .lastOrNull()
            ?.let { CompletedSetLoadSemantics.historicalLogTonnageKg(it) }
            ?.takeIf { it > 0.0 }
    } else null
    val volumeDiff = prevVol?.let { data.volume - it }
    val volumePct = if (prevVol != null && volumeDiff != null) (volumeDiff / prevVol) * 100.0 else null
    val volumeImproved = (volumeDiff ?: 0.0) >= 0.0
    val volumeDeltaLabel = volumePct?.let { pct ->
        val sign = if (pct >= 0.0) "+" else "−"
        "$sign${workoutDecimalComma(abs(pct))}% vol"
    }
    val milestoneItems = buildList<WorkoutMilestoneStoryItem> {
        data.finishRecords.orEmpty().take(2).forEach { r ->
            add(
                WorkoutMilestoneStoryItem(
                    badge = if (r.isInitialReference) "REFERENCIA" else "RÉCORD ${r.metric.uppercase(Locale.forLanguageTag("es"))}",
                    exerciseName = r.exerciseName,
                    currentLabel = r.currentLabel,
                    previousLabel = r.previousLabel,
                    deltaLabel = r.improvement?.let { "+${workoutKgText(it)} ${r.unit}" } ?: "Nueva marca",
                ),
            )
        }
        if (isEmpty()) {
            presentation.milestones.take(2).forEach { m ->
                add(
                    WorkoutMilestoneStoryItem(
                        badge = if (m.kind == "star_goal_reached") "META ESTRELLA ★" else "HITO DE SESIÓN",
                        exerciseName = m.exerciseName,
                        currentLabel = m.label.ifBlank { "${workoutKgText(m.value)} kg" },
                        previousLabel = m.detail,
                        deltaLabel = if (m.kind == "star_goal_reached") "Objetivo" else "Logro",
                    ),
                )
            }
        }
    }
    val musclesSummary = if (options.muscles) {
        val lastLogStrength = presentation.currentExercises.filter { it.cardioDetails == null }
        // If lifts exist, infer primary summary from finishRecords / lifts; MuscleVolumeAccounting is fed from history or lifts if needed.
        data.lifts.takeIf { it.isNotEmpty() }?.let { lifts ->
            val topSets = MuscleVolumeAccounting.sessionSets(lastLogStrength).takeIf { it.isNotEmpty() }
            topSets?.entries?.sortedByDescending { it.value }?.take(3)
                ?.joinToString(" · ") { "${it.key} ${workoutKgText(it.value)}s" }
        }
    } else null
    // El ejercicio pedido si existe en el entreno; si no, el de la mayor ganancia (o el primero).
    val exerciseId = options.exerciseId?.takeIf { id -> data.lifts.any { it.exerciseId == id } } ?: data.defaultExerciseId
    val lift = exerciseId?.let { id -> data.lifts.firstOrNull { it.exerciseId == id } }
    val history = lift?.history.orEmpty()
    val best = lift?.best
    val exerciseLines = if (options.exerciseList) {
        data.lifts.map { buildStoryExerciseLine(it, recordIds, options.improvements, options.milestones) }
    } else {
        emptyList()
    }
    val bestMode = best?.let { CompletedSetLoadSemantics.mode(it) }
    val supportsE1rm = best?.let { CompletedSetLoadSemantics.supportsEstimatedOneRm(it) }
        ?: history.any { it.estimated1Rm > 0.0 }
    val isCardio = lift?.isCardio == true

    val exerciseEyebrow: String
    val exerciseUnit: String?
    val exerciseValue: String?
    val exercisePoints: List<Double>
    val exerciseDelta: String?

    when {
        isCardio && best != null -> {
            val meters = best.resolvedDistanceKm?.takeIf { it > 0.0 }?.times(1000.0)
            val secs = best.timeSeconds?.takeIf { it > 0 }
            val distanceMode = finishUnit(best) == UnitModeV2.DISTANCE
            val value = if (distanceMode) meters else secs?.toDouble()
            if (distanceMode) {
                exerciseEyebrow = "DISTANCIA"
                exerciseUnit = "m"
                exerciseValue = meters?.let(::workoutThousands)
            } else {
                exerciseEyebrow = "TIEMPO"
                exerciseUnit = "s"
                exerciseValue = secs?.toString()
            }
            exercisePoints = (history.map { it.comparableScore }.filter { it > 0.0 } + listOfNotNull(value)).takeLast(8)
            val diff = value?.let { now -> history.lastOrNull()?.comparableScore?.let { now - it } }
            exerciseDelta = diff?.takeIf { abs(it) > 0.001 }?.let { "${if (it > 0) "+" else "−"}${workoutKgText(abs(it))} ${if (distanceMode) "m" else "s"}" }
        }
        bestMode == LoadModeV2.LASTRE && best != null -> {
            val ext = CompletedSetLoadSemantics.externalLoadKg(best)
            val lastreHistory = history.filter { it.loadKnown && it.weight >= 0.0 }
            val diff = if (lastreHistory.size >= 2) lastreHistory.last().weight - lastreHistory.first().weight else 0.0
            exerciseEyebrow = "LASTRE"
            exerciseUnit = if (ext != null) "kg" else null
            exerciseValue = ext?.let(::workoutKgText)
            exercisePoints = lastreHistory.takeLast(8).map { it.weight }.ifEmpty { listOfNotNull(ext) }
            exerciseDelta = if (diff > 0 && workoutTenths(diff) > 0) "+${workoutKgText(diff)} kg" else null
        }
        bestMode == LoadModeV2.ASSISTED && best != null -> {
            val assist = CompletedSetLoadSemantics.assistanceKg(best)
            val assistHistory = history.filter { it.loadKnown && it.weight >= 0.0 }
            val diff = if (assistHistory.size >= 2) assistHistory.last().weight - assistHistory.first().weight else 0.0
            exerciseEyebrow = "ASISTENCIA"
            exerciseUnit = if (assist != null) "kg" else null
            exerciseValue = assist?.let(::workoutKgText)
            exercisePoints = assistHistory.takeLast(8).map { it.weight }.ifEmpty { listOfNotNull(assist) }
            exerciseDelta = if (diff < 0 && workoutTenths(-diff) > 0) "−${workoutKgText(-diff)} kg" else null
        }
        bestMode == LoadModeV2.BODYWEIGHT && best != null -> {
            exerciseEyebrow = "PESO CORPORAL"
            exerciseUnit = if (best.reps > 0) "reps" else "s"
            exerciseValue = if (best.reps > 0) best.reps.toString() else best.timeSeconds?.toString()
            exercisePoints = if (best.reps > 0) {
                history.map { it.reps.toDouble() }.takeLast(8).ifEmpty { listOf(best.reps.toDouble()) }
            } else emptyList()
            val diff = if (history.size >= 2) history.last().reps - history.first().reps else 0
            exerciseDelta = if (diff > 0) "+$diff reps" else null
        }
        supportsE1rm -> {
            val e1rmHistory = history.filter { it.estimated1Rm > 0.0 }
            val todayE1rm = best?.let { set ->
                com.example.kpkn.domain.performance.StrengthModel.estimate1RM(set)
                    .takeIf { value -> value.isFinite() && value > 0.0 }
            }
            val last = e1rmHistory.lastOrNull()
            val diff = if (e1rmHistory.size >= 2) e1rmHistory.last().estimated1Rm - e1rmHistory.first().estimated1Rm else 0.0
            exerciseEyebrow = "E1RM"
            exerciseUnit = "kg"
            exerciseValue = (last?.estimated1Rm ?: todayE1rm)?.let(::workoutKgText)
            exercisePoints = e1rmHistory.takeLast(8).map { it.estimated1Rm }.ifEmpty { listOfNotNull(todayE1rm) }
            exerciseDelta = if (diff > 0 && workoutTenths(diff) > 0) "+${workoutKgText(diff)} kg" else null
        }
        else -> {
            exerciseEyebrow = "SERIE"
            exerciseUnit = null
            exerciseValue = null
            exercisePoints = emptyList()
            exerciseDelta = null
        }
    }

    return WorkoutStory(
        dateLine = workoutDateLine(presentation.today, presentation.weekNumber),
        title = data.sessionName,
        meta = presentation.program?.name,
        stats = stats,
        gains = gains,
        records = if (options.milestones) {
            maxOf(
                data.finishRecords?.count { !it.isInitialReference } ?: presentation.records,
                presentation.milestones.size,
            )
        } else 0,
        recordHighlights = recordHighlights,
        exerciseName = lift?.name,
        exerciseE1rm = exerciseValue,
        exerciseDelta = exerciseDelta.takeIf { options.improvements },
        exerciseSessions = history.size,
        exercisePoints = exercisePoints,
        bestSet = best?.let(::formatStoryBestSet),
        bestEffort = best?.let(::formatStoryBestEffort),
        photoPath = presentation.photos.firstOrNull()?.path,
        exerciseLines = exerciseLines,
        exerciseEyebrow = exerciseEyebrow,
        exerciseUnit = exerciseUnit,
        volumeDeltaLabel = volumeDeltaLabel,
        volumeImproved = volumeImproved,
        milestoneItems = milestoneItems,
        musclesSummary = musclesSummary,
        themeBackground = themeBackground,
        showMilestones = options.milestones,
        previousExerciseRef = if (options.improvements && exercisePoints.size >= 2) exercisePoints[exercisePoints.lastIndex - 1] else null,
    )
}

/**
 * Siempre devuelve una sola historia 9:16 por entrenamiento: si hay muchos ejercicios,
 * la vista General adapta tipografía y columnas para que todos quepan en una sola imagen.
 */
internal fun workoutStoryPagesFrom(data: WorkoutStoryData, options: WorkoutStoryOptions): List<WorkoutStory> =
    listOf(workoutStoryFrom(data, options))

/** Días de la semana y meses en español en mayúsculas, con tablas propias para no depender de la configuración regional. */
private val workoutDaysEs = listOf("LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB", "DOM")
private val workoutMonthsEs = listOf("ENE", "FEB", "MAR", "ABR", "MAY", "JUN", "JUL", "AGO", "SEP", "OCT", "NOV", "DIC")

/** Fecha de la cabecera: «MIÉ 28 OCT», y «· SEMANA N» al final si hay semana. */
private fun workoutDateLine(today: LocalDate, week: Int?): String {
    val date = "${workoutDaysEs[today.dayOfWeek.value - 1]} ${today.dayOfMonth} ${workoutMonthsEs[today.monthValue - 1]}"
    return if (week != null) "$date · SEMANA $week" else date
}

/** Décimas de kilo de [kg], redondeadas: 142.35 → 1424. */
private fun workoutTenths(kg: Double): Long = (kg * 10).roundToLong()

/** Kilos con coma decimal a la décima y sin «,0»: 142.5 → «142,5», 120 → «120», 142.3 → «142,3». */
private fun workoutKgText(kg: Double): String {
    val tenths = workoutTenths(kg)
    val sign = if (tenths < 0) "-" else ""
    val whole = abs(tenths) / 10
    val tenth = abs(tenths) % 10
    return if (tenth == 0L) "$sign$whole" else "$sign$whole,$tenth"
}

/** Un número con una cifra decimal y coma, siempre: 1.6 → «1,6», 2 → «2,0». */
private fun workoutDecimalComma(value: Double): String {
    val tenths = workoutTenths(value)
    val sign = if (tenths < 0) "-" else ""
    return "$sign${abs(tenths) / 10},${abs(tenths) % 10}"
}

/** Entero con puntos de miles: 6240.4 → «6.240», 980 → «980». */
private fun workoutThousands(value: Double): String {
    val whole = value.roundToLong()
    val digits = abs(whole).toString().reversed().chunked(3).joinToString(".").reversed()
    return if (whole < 0) "-$digits" else digits
}

/** Texto de las marcas nuevas: «1 marca nueva», «2 marcas nuevas». */
private fun workoutRecordsText(records: Int): String = if (records == 1) "1 marca nueva" else "$records marcas nuevas"

/** Pie de la historia de ejercicio: la fecha sin la semana, como «MIÉ 28 OCT». */
private fun workoutCaption(dateLine: String): String = dateLine.substringBefore(" · ")

// ------------------------------------------------------------------------------------------------------------- dibujo

/**
 * Pinta la historia [story] con la plantilla [template] en su lienzo de 1080 × 1920. [photo] solo se usa en Fotos (sin ella, Fotos
 * pinta la portada de relieve); [progress] es el avance de la portada (1 = completa).
 */
internal fun DrawScope.drawWorkoutStory(
    story: WorkoutStory,
    template: WorkoutStoryTemplate,
    measurer: TextMeasurer,
    photo: ImageBitmap? = null,
    progress: Float = 1f,
) {
    when (template) {
        WorkoutStoryTemplate.GENERAL -> drawWorkoutGeneral(story, measurer, progress)
        WorkoutStoryTemplate.MILESTONES -> drawWorkoutMilestones(story, measurer, progress)
        WorkoutStoryTemplate.EXERCISE -> drawWorkoutExercise(story, measurer, progress)
        WorkoutStoryTemplate.PHOTOS -> drawWorkoutPhotos(story, measurer, photo, progress)
    }
}

private data class StoryThemePalette(
    val background: LineCoverBackground,
    val bg2: Color,
    val ink: Color,
    val muted: Color,
    val faint: Color,
    val accent: Color,
    val progressColor: Color,
    val ruleAlpha: Float,
    val isLight: Boolean,
)

private fun storyThemePalette(background: LineCoverBackground): StoryThemePalette = when (background) {
    LineCoverBackground.CREMA -> StoryThemePalette(
        background = background,
        bg2 = Color(background.bg2),
        ink = Color(0xFF191715),
        muted = Color(0xFF4E4942),
        faint = Color(0xFF766F66),
        accent = Color(0xFFB85D3B),
        progressColor = Color(0xFF2E7D55),
        ruleAlpha = 0.12f,
        isLight = true,
    )
    LineCoverBackground.NOCHE -> StoryThemePalette(
        background = background,
        bg2 = Color(background.bg2),
        ink = StoryCanvas.Ink,
        muted = Color(0xFFC4CFE6),
        faint = Color(0xFF8593B2),
        // Evita amarillo chillón en historias nocturnas: usa azul hielo sobrio.
        accent = Color(0xFFB9C9EB),
        progressColor = Color(0xFF7FE3B0),
        ruleAlpha = 0.09f,
        isLight = false,
    )
    LineCoverBackground.MUSGO -> StoryThemePalette(
        background = background,
        bg2 = Color(background.bg2),
        ink = StoryCanvas.Ink,
        muted = Color(0xFFBAC8BE),
        faint = Color(0xFF839689),
        accent = Color(0xFFB5CCB9),
        progressColor = Color(0xFF7FE3B0),
        ruleAlpha = 0.09f,
        isLight = false,
    )
    LineCoverBackground.GRAFITO -> StoryThemePalette(
        background = background,
        bg2 = Color(background.bg2),
        ink = StoryCanvas.Ink,
        muted = Color(0xFFC2C8CE),
        faint = Color(0xFF878D94),
        accent = StoryCanvas.Ink,
        progressColor = Color(0xFF7FE3B0),
        ruleAlpha = 0.09f,
        isLight = false,
    )
    else -> StoryThemePalette(
        background = background,
        bg2 = Color(background.bg2),
        ink = StoryCanvas.Ink,
        muted = StoryCanvas.Muted,
        faint = StoryCanvas.Faint,
        accent = Color(background.accent),
        progressColor = Color(0xFF7FE3B0),
        ruleAlpha = 0.09f,
        isLight = !background.dark,
    )
}

private fun DrawScope.drawTrendSymbol(topLeft: Offset, sizePx: Float, color: Color, up: Boolean) {
    val path = Path().apply {
        if (up) {
            moveTo(topLeft.x, topLeft.y + sizePx)
            lineTo(topLeft.x + sizePx * 0.38f, topLeft.y + sizePx * 0.55f)
            lineTo(topLeft.x + sizePx * 0.62f, topLeft.y + sizePx * 0.72f)
            lineTo(topLeft.x + sizePx, topLeft.y + sizePx * 0.12f)
            moveTo(topLeft.x + sizePx * 0.68f, topLeft.y + sizePx * 0.12f)
            lineTo(topLeft.x + sizePx, topLeft.y + sizePx * 0.12f)
            lineTo(topLeft.x + sizePx, topLeft.y + sizePx * 0.44f)
        } else {
            moveTo(topLeft.x, topLeft.y + sizePx * 0.25f)
            lineTo(topLeft.x + sizePx * 0.45f, topLeft.y + sizePx * 0.7f)
            lineTo(topLeft.x + sizePx, topLeft.y + sizePx * 0.7f)
        }
    }
    drawPath(path, color = color, style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Pinta la historia con la plantilla [template] en un bitmap de 1080 × 1920, para el PNG. */
internal fun renderWorkoutStoryBitmap(
    context: Context,
    story: WorkoutStory,
    template: WorkoutStoryTemplate,
    photo: ImageBitmap? = null,
    width: Int = StoryCanvas.WIDTH,
    height: Int = StoryCanvas.HEIGHT,
): android.graphics.Bitmap = renderStory(context, width, height) { drawWorkoutStory(story, template, it, photo) }

// ------------------------------------------------------------------------------------------------------- medidas (px)

/** Pie de las historias general y de fotos. */
private const val WORKOUT_FOOT = "Entreno de hoy"

/** Separación entre el bloque de contenido y el pie. */
private const val WORKOUT_FOOT_GAP = 75.6f

/** Pie de la historia de fotos: su borde inferior queda a 1585 px, como en la referencia, no al fondo del lienzo. */
private const val WORKOUT_PHOTO_FOOT_BOTTOM = 1585f

/** Separación entre la línea de cifras de fotos y el pie, y entre el título y esa línea. */
private const val WORKOUT_PHOTO_STATS_GAP = 54f
private const val WORKOUT_PHOTO_TITLE_GAP = 80f

/** Separación entre el bloque de contenido y la meta, de la meta al nombre y del nombre a la fecha. */
private const val WORKOUT_META_GAP = 54f
private const val WORKOUT_NAME_META_GAP = 21.6f
private const val WORKOUT_EYEBROW_NAME_GAP = 27f

/** Tamaño del nombre de la sesión (y de su línea de interlineado). */
private const val WORKOUT_NAME_SIZE = 113.4f

/** Altura de la línea de cada cifra, separación con su etiqueta y con su unidad, y línea base dentro de la celda. */
private const val WORKOUT_STAT_LINE = 101.5f
private const val WORKOUT_STAT_LABEL_GAP = 15f
private const val WORKOUT_STAT_UNIT_GAP = 13f
private const val WORKOUT_STAT_BASELINE = 84.5f

/** Separación entre filas de la rejilla, separación mínima entre sus columnas y entre la rejilla y las ganancias. */
private const val WORKOUT_GRID_GAP = 43.2f
private const val WORKOUT_GRID_MIN_GAP = 54f

/** Separación entre el bloque de contenido y la cápsula de marca. */
private const val WORKOUT_BADGE_GAP = 51.2f

/** Relleno de la cápsula de marca y tamaño y separación de su icono. */
private const val WORKOUT_BADGE_PAD_Y = 15f
private const val WORKOUT_BADGE_PAD_X = 34.6f
private const val WORKOUT_BADGE_ICON = 38.9f
private const val WORKOUT_BADGE_ICON_GAP = 17f

/** Separación entre filas de texto, relleno superior de cada fila, hueco mínimo entre el nombre y el valor, y grosor de la regla. */
private const val WORKOUT_ROW_GAP = 25.9f
private const val WORKOUT_ROW_PAD = 23.8f
private const val WORKOUT_ROW_NAME_GAP = 40f
private const val WORKOUT_RULE = 1f

/** Puntos naranja que separan las cifras de la historia de fotos: radio, hueco a cada lado y altura sobre la línea base. */
private const val WORKOUT_DOT_RADIUS = 7f
private const val WORKOUT_DOT_GAP = 27f
private const val WORKOUT_DOT_LIFT = 24f

/** Hasta dónde llega la portada de cada plantilla (Fotos, solo cuando no hay foto). */
private const val WORKOUT_GENERAL_ART_BOTTOM = 700f
private const val WORKOUT_EXERCISE_ART_BOTTOM = 1036.8f
private const val WORKOUT_PHOTOS_ART_BOTTOM = 1200f

/** Donde empieza el degradado a negro de la foto: el 55 % de la altura (1056 px). */
private const val WORKOUT_FADE_TOP = 1056f

/** Ejercicio: separación entre la cifra y las filas, entre la cifra y su unidad, y la gráfica sobre la cifra. */
private const val WORKOUT_EXERCISE_BLOCK_GAP = 200f
private const val WORKOUT_BIG_UNIT_GAP = 21.6f
private const val WORKOUT_CHART_TOP = 300f
private const val WORKOUT_CHART_GAP = 150f
private const val WORKOUT_CHART_MIN = 160f

/** Gráfica del e1RM: margen vertical de los puntos y márgenes izquierdo y derecho de la caja. */
private const val WORKOUT_CHART_PAD = 60f
private const val WORKOUT_CHART_INSET_LEFT = 20f
private const val WORKOUT_CHART_INSET_RIGHT = 48f

// ------------------------------------------------------------------------------------------------------------- estilos

/**
 * Estilos de la historia de entreno. Están dentro de un objeto para que cargar el modelo no toque [WizardFonts]: así la prueba del
 * modelo puede ser pura. Se cargan la primera vez que se dibuja.
 */
private object WorkoutType {
    /** Eyebrow: Inter SemiBold 38.9 px con 0.25 em de interletraje (en mayúsculas). */
    val eyebrow = TextStyle(
        fontFamily = WizardFonts.body,
        fontWeight = FontWeight.SemiBold,
        fontSize = 38.9f.sp,
        letterSpacing = 0.25f.em,
    )

    /** Nombre de la sesión: Syne ExtraBold de [size] px con interlineado igual al tamaño. */
    fun name(size: Float): TextStyle = TextStyle(
        fontFamily = WizardFonts.display,
        fontWeight = FontWeight.ExtraBold,
        fontSize = size.sp,
        lineHeight = size.sp,
        letterSpacing = (-0.04f).em,
        lineBreak = LineBreak.Heading,
    )

    /** Meta del programa y ganancia del ejercicio: Inter Medium 41 px. */
    val meta = TextStyle(fontFamily = WizardFonts.body, fontWeight = FontWeight.Medium, fontSize = 41f.sp)

    /** Nombre de fila (ganancia, serie, esfuerzo): Inter Medium 38.9 px. */
    val rowName = TextStyle(fontFamily = WizardFonts.body, fontWeight = FontWeight.Medium, fontSize = 38.9f.sp)

    /** Valor de fila (ganancia, mejor serie, esfuerzo): Syne ExtraBold 56 px con −0.03 em. */
    val rowValue = TextStyle(
        fontFamily = WizardFonts.display,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 56f.sp,
        letterSpacing = (-0.03f).em,
    )

    /** Cifra de la rejilla: Syne ExtraBold 101.5 px con interlineado de 101.5 px, −0.04 em y cifras tabulares. */
    val statValue = TextStyle(
        fontFamily = WizardFonts.display,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 101.5f.sp,
        lineHeight = 101.5f.sp,
        letterSpacing = (-0.04f).em,
        fontFeatureSettings = "tnum",
    )

    /** Unidad de la cifra de la rejilla: Inter SemiBold 38.9 px. */
    val statUnit = TextStyle(fontFamily = WizardFonts.body, fontWeight = FontWeight.SemiBold, fontSize = 38.9f.sp)

    /** Etiqueta de la cifra de la rejilla: Inter SemiBold 30.2 px con 0.16 em de interletraje (en mayúsculas). */
    val statLabel = TextStyle(
        fontFamily = WizardFonts.body,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.2f.sp,
        letterSpacing = 0.16f.em,
    )

    /** Texto de la cápsula de marca: Inter SemiBold 34.6 px. */
    val badge = TextStyle(fontFamily = WizardFonts.body, fontWeight = FontWeight.SemiBold, fontSize = 34.6f.sp)

    /** Cifra grande de la gráfica de ejercicio: Syne ExtraBold 205 px con interlineado de 184.5 px y −0.05 em. */
    val bigValue = TextStyle(
        fontFamily = WizardFonts.display,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 205f.sp,
        lineHeight = 184.5f.sp,
        letterSpacing = (-0.05f).em,
        fontFeatureSettings = "tnum",
    )

    /** Unidad de la cifra grande («kg»): Inter SemiBold 56 px. */
    val bigUnit = TextStyle(fontFamily = WizardFonts.body, fontWeight = FontWeight.SemiBold, fontSize = 56f.sp)

    /** Cifra de la línea de fotos: Syne ExtraBold 64.8 px, o [scale] veces eso si la línea no cabe. */
    fun photoValue(scale: Float): TextStyle = TextStyle(
        fontFamily = WizardFonts.display,
        fontWeight = FontWeight.ExtraBold,
        fontSize = (64.8f * scale).sp,
        fontFeatureSettings = "tnum",
    )

    /** Unidad de la línea de fotos: Inter SemiBold 36.7 px, o [scale] veces eso si la línea no cabe. */
    fun photoUnit(scale: Float): TextStyle = TextStyle(
        fontFamily = WizardFonts.body,
        fontWeight = FontWeight.SemiBold,
        fontSize = (36.7f * scale).sp,
    )
}

// ---------------------------------------------------------------------------------------------------------- piezas

/** La cabecera medida: [eyebrow] (fecha o ejercicio), [name] de la sesión con su [nameLift] y la [meta] si hay. */
private class WorkoutHeader(
    val eyebrow: TextLayoutResult,
    val name: TextLayoutResult,
    val nameLift: Float,
    val meta: TextLayoutResult?,
)

/** Mide la cabecera. El nombre usa el interlineado de [WORKOUT_NAME_SIZE] y sube la mitad del espacio sobrante, como drawStoryHeader. */
private fun TextMeasurer.workoutHeader(eyebrow: String, name: String, meta: String?): WorkoutHeader {
    val column = StoryCanvas.COLUMN_WIDTH.toInt()
    val style = WorkoutType.name(WORKOUT_NAME_SIZE)
    val nameLayout = storyText(name, style, width = column, maxLines = 3, ellipsis = true)
    val natural = storyText(name, style.copy(lineHeight = TextUnit.Unspecified), width = column, maxLines = 3, ellipsis = true)
    val naturalLine = natural.size.height.toFloat() / natural.lineCount.coerceAtLeast(1)
    return WorkoutHeader(
        eyebrow = storyText(
            eyebrow.uppercase(Locale.forLanguageTag("es")),
            WorkoutType.eyebrow,
            width = column,
            maxLines = 1,
            ellipsis = true,
        ),
        name = nameLayout,
        nameLift = (WORKOUT_NAME_SIZE - naturalLine) / 2f,
        meta = meta?.let { storyText(it, WorkoutType.meta, width = column, maxLines = 1, ellipsis = true) },
    )
}

/**
 * Pinta la cabecera encima de un bloque de contenido que empieza en [contentTop]: la meta (o el nombre, si no hay) acaba [gap] px por
 * encima.
 */
private fun DrawScope.drawWorkoutHeader(
    header: WorkoutHeader,
    contentTop: Float,
    gap: Float = WORKOUT_META_GAP,
    theme: StoryThemePalette = storyThemePalette(LineCoverBackground.CARBON),
    volumeDelta: TextLayoutResult? = null,
    volumeImproved: Boolean = true,
) {
    var bottom = contentTop - gap
    if (header.meta != null || volumeDelta != null) {
        val metaTop = bottom - max(header.meta?.size?.height ?: 0, volumeDelta?.size?.height ?: 0)
        var nextX = StoryCanvas.LEFT
        header.meta?.let { meta ->
            val maxMetaW = if (volumeDelta != null) (StoryCanvas.COLUMN_WIDTH - volumeDelta.size.width - 72f).coerceAtLeast(240f) else StoryCanvas.COLUMN_WIDTH
            drawText(meta, color = theme.muted, topLeft = Offset(StoryCanvas.LEFT, metaTop))
            nextX += min(meta.size.width.toFloat(), maxMetaW) + 24f
        }
        volumeDelta?.let { delta ->
            val cueColor = if (volumeImproved) theme.progressColor else theme.muted
            val cueY = metaTop + (delta.size.height - 20f) / 2f
            drawTrendSymbol(Offset(nextX, cueY), 20f, cueColor, volumeImproved)
            drawText(delta, color = cueColor, topLeft = Offset(nextX + 30f, metaTop))
        }
        bottom = metaTop - WORKOUT_NAME_META_GAP
    }
    val nameTop = bottom - header.name.lineCount * WORKOUT_NAME_SIZE
    val eyebrowTop = nameTop - WORKOUT_EYEBROW_NAME_GAP - header.eyebrow.size.height
    drawText(header.eyebrow, color = theme.faint, topLeft = Offset(StoryCanvas.LEFT, eyebrowTop))
    drawText(header.name, color = theme.ink, topLeft = Offset(StoryCanvas.LEFT, nameTop + header.nameLift))
}

/** Pone [layout] con su línea base en [baseline] y su borde izquierdo en [x]. */
private fun DrawScope.drawWorkoutOnBaseline(layout: TextLayoutResult, color: Color, x: Float, baseline: Float) {
    drawText(layout, color = color, topLeft = Offset(x, baseline - layout.firstBaseline))
}

/** Regla de 1 px a todo el ancho de la columna, con su parte superior en [top] y la opacidad [alpha]. */
private fun DrawScope.drawWorkoutRule(top: Float, alpha: Float, light: Boolean = false) {
    drawRect(if (light) Color.Black else Color.White, topLeft = Offset(StoryCanvas.LEFT, top), size = Size(StoryCanvas.COLUMN_WIDTH, WORKOUT_RULE), alpha = alpha)
}

/** Alto de una pila de filas de texto [heights]: cada fila con su regla y su relleno, y [rowGap] entre filas. */
private fun workoutStackHeight(
    heights: List<Float>,
    rowPad: Float = WORKOUT_ROW_PAD,
    rowGap: Float = WORKOUT_ROW_GAP,
): Float =
    heights.fold(0f) { acc, height -> acc + WORKOUT_RULE + rowPad + height } +
        rowGap * (heights.size - 1).coerceAtLeast(0)

/** Una cifra de la rejilla ya medida: [value] con su [unit] (si hay) y la [label] en mayúsculas debajo. */
private class WorkoutStatCell(val value: TextLayoutResult, val unit: TextLayoutResult?, val label: TextLayoutResult) {
    /** Ancho de la celda: la cifra con su unidad, o la etiqueta si es más ancha. */
    val width: Float = max(
        value.size.width + (unit?.let { WORKOUT_STAT_UNIT_GAP + it.size.width } ?: 0f),
        label.size.width.toFloat(),
    )

    /** Alto de la celda: la línea de la cifra, la separación y la etiqueta. */
    val height: Float = WORKOUT_STAT_LINE + WORKOUT_STAT_LABEL_GAP + label.size.height
}

/** Mide una cifra de la rejilla. */
private fun TextMeasurer.workoutStatCell(stat: WorkoutStat): WorkoutStatCell = WorkoutStatCell(
    value = storyText(stat.value, WorkoutType.statValue),
    unit = stat.unit?.let { storyText(it, WorkoutType.statUnit) },
    label = storyText(stat.label.uppercase(Locale.forLanguageTag("es")), WorkoutType.statLabel),
)

/** Alto de la rejilla de dos columnas: filas de la altura de la celda más alta, separadas por [WORKOUT_GRID_GAP]. */
private fun workoutGridHeight(cells: List<WorkoutStatCell>): Float {
    if (cells.isEmpty()) return 0f
    val rows = (cells.size + 1) / 2
    return rows * cells.maxOf { it.height } + (rows - 1) * WORKOUT_GRID_GAP
}

/**
 * X de la segunda columna: pegada al margen derecho, como en la referencia («6.240 kg» acaba en la columna), y nunca más cerca de la
 * primera que [WORKOUT_GRID_MIN_GAP].
 */
private fun workoutGridSecondX(cells: List<WorkoutStatCell>): Float {
    val first = cells.filterIndexed { index, _ -> index % 2 == 0 }.maxOfOrNull { it.width } ?: 0f
    val second = cells.filterIndexed { index, _ -> index % 2 == 1 }.maxOfOrNull { it.width } ?: 0f
    return max(StoryCanvas.RIGHT - second, StoryCanvas.LEFT + first + WORKOUT_GRID_MIN_GAP)
}

/** Rejilla de cifras: cada cifra con su unidad y su etiqueta; la primera columna en el margen y la segunda a la derecha. */
private fun DrawScope.drawWorkoutGrid(
    cells: List<WorkoutStatCell>,
    top: Float,
    theme: StoryThemePalette = storyThemePalette(LineCoverBackground.CARBON),
) {
    val rowHeight = cells.maxOfOrNull { it.height } ?: return
    val second = workoutGridSecondX(cells)
    cells.forEachIndexed { index, cell ->
        val x = if (index % 2 == 0) StoryCanvas.LEFT else second
        val y = top + (index / 2) * (rowHeight + WORKOUT_GRID_GAP)
        drawWorkoutOnBaseline(cell.value, theme.ink, x, y + WORKOUT_STAT_BASELINE)
        cell.unit?.let { unit ->
            drawWorkoutOnBaseline(unit, theme.muted, x + cell.value.size.width + WORKOUT_STAT_UNIT_GAP, y + WORKOUT_STAT_BASELINE)
        }
        drawText(cell.label, color = theme.faint, topLeft = Offset(x, y + WORKOUT_STAT_LINE + WORKOUT_STAT_LABEL_GAP))
    }
}

/** Una fila de texto medida: [name] a la izquierda, [delta] opcional y [value] a la derecha. */
private class WorkoutRow(
    val name: TextLayoutResult,
    val value: TextLayoutResult,
    val delta: TextLayoutResult? = null,
    val isImproved: Boolean = false,
    val isRecord: Boolean = false,
) {
    /** Alto de la fila: lo mayor de sus textos. */
    val height: Float = max(name.size.height.toFloat(), value.size.height.toFloat())
}

/** Mide una fila escalada para soportar listas extensas en una sola imagen. */
private fun TextMeasurer.workoutRowScaled(
    label: String,
    value: String,
    deltaLabel: String? = null,
    isImproved: Boolean = false,
    isRecord: Boolean = false,
    columnWidth: Float = StoryCanvas.COLUMN_WIDTH,
    nameSizeSp: Float = 38.9f,
    valueSizeSp: Float = 56f,
    deltaSizeSp: Float = 27f,
): WorkoutRow {
    val valueLayout = storyText(value, WorkoutType.rowValue.copy(fontSize = valueSizeSp.sp))
    val deltaLayout = deltaLabel?.let { storyText(it, WorkoutType.statLabel.copy(fontSize = deltaSizeSp.sp, letterSpacing = 0.sp)) }
    val scale = (nameSizeSp / 38.9f).coerceIn(0.45f, 1f)
    val iconSpace = if (isRecord || isImproved) 34f * scale else 0f
    val deltaSpace = deltaLayout?.let { it.size.width + 16f * scale } ?: 0f
    val nameGap = 24f * scale
    val nameWidth = (columnWidth - valueLayout.size.width - nameGap - iconSpace - deltaSpace).toInt().coerceAtLeast(80)
    return WorkoutRow(
        name = storyText(label, WorkoutType.rowName.copy(fontSize = nameSizeSp.sp), width = nameWidth, maxLines = 1, ellipsis = true),
        value = valueLayout,
        delta = deltaLayout,
        isImproved = isImproved,
        isRecord = isRecord,
    )
}

/** Filas en cuadrícula de 2 columnas para 11+ ejercicios dentro de una sola imagen 9:16. */
private fun DrawScope.drawWorkoutRowsGrid(
    rows: List<WorkoutRow>,
    top: Float,
    rowPad: Float,
    rowGap: Float,
    colWidth: Float,
    colGap: Float,
    iconScale: Float,
    theme: StoryThemePalette = storyThemePalette(LineCoverBackground.CARBON),
) {
    val rowCount = (rows.size + 1) / 2
    for (r in 0 until rowCount) {
        val leftRow = rows.getOrNull(r)
        val rightRow = rows.getOrNull(r + rowCount)
        val rowHeight = maxOf(leftRow?.height ?: 0f, rightRow?.height ?: 0f)
        val rowTop = top + r * (WORKOUT_RULE + rowPad + rowHeight + rowGap)
        listOf(
            0f to leftRow,
            (colWidth + colGap) to rightRow,
        ).forEach { (dx, row) ->
            if (row == null) return@forEach
            val colLeft = StoryCanvas.LEFT + dx
            val colRight = colLeft + colWidth
            drawRect(
                if (theme.isLight) Color.Black else Color.White,
                topLeft = Offset(colLeft, rowTop),
                size = Size(colWidth, WORKOUT_RULE),
                alpha = theme.ruleAlpha,
            )
            val middle = rowTop + WORKOUT_RULE + rowPad + rowHeight / 2f
            var nameX = colLeft
            val symSize = 18f * iconScale
            when {
                row.isRecord -> {
                    drawPath(
                        workoutSparkle(Offset(colLeft + 9f * iconScale, middle), 8.5f * iconScale),
                        color = theme.accent,
                        style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    nameX += 28f * iconScale
                }
                row.isImproved -> {
                    drawTrendSymbol(Offset(colLeft, middle - symSize / 2f), symSize, theme.progressColor, up = true)
                    nameX += 24f * iconScale
                }
            }
            drawText(row.name, color = theme.muted, topLeft = Offset(nameX, middle - row.name.size.height / 2f))
            row.delta?.let { delta ->
                drawText(
                    delta,
                    color = theme.progressColor,
                    topLeft = Offset(colRight - row.value.size.width - 12f * iconScale - delta.size.width, middle - delta.size.height / 2f),
                )
            }
            drawText(
                row.value,
                color = theme.ink,
                topLeft = Offset(colRight - row.value.size.width, middle - row.value.size.height / 2f),
            )
        }
    }
}

/** Mide una fila; el nombre tiene el ancho que deja libre el valor (y delta/icono) y se corta con puntos suspensivos. */
private fun TextMeasurer.workoutRow(
    label: String,
    value: String,
    deltaLabel: String? = null,
    isImproved: Boolean = false,
    isRecord: Boolean = false,
): WorkoutRow = workoutRowScaled(label, value, deltaLabel, isImproved, isRecord)

/** Filas de texto: regla sutil, icono/símbolo de progreso opcional, nombre a la izquierda y valor a la derecha. */
private fun DrawScope.drawWorkoutRows(
    rows: List<WorkoutRow>,
    top: Float,
    rowPad: Float = WORKOUT_ROW_PAD,
    rowGap: Float = WORKOUT_ROW_GAP,
    theme: StoryThemePalette = storyThemePalette(LineCoverBackground.CARBON),
) {
    var y = top
    for (row in rows) {
        drawWorkoutRule(y, alpha = theme.ruleAlpha, light = theme.isLight)
        val middle = y + WORKOUT_RULE + rowPad + row.height / 2f
        var nameX = StoryCanvas.LEFT
        when {
            row.isRecord -> {
                drawPath(workoutSparkle(Offset(StoryCanvas.LEFT + 11f, middle), 10f), color = theme.accent, style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                nameX += 34f
            }
            row.isImproved -> {
                drawTrendSymbol(Offset(StoryCanvas.LEFT, middle - 9f), 18f, theme.progressColor, up = true)
                nameX += 30f
            }
        }
        drawText(row.name, color = theme.muted, topLeft = Offset(nameX, middle - row.name.size.height / 2f))
        row.delta?.let { delta ->
            drawText(
                delta,
                color = theme.progressColor,
                topLeft = Offset(StoryCanvas.RIGHT - row.value.size.width - 20f - delta.size.width, middle - delta.size.height / 2f),
            )
        }
        drawText(
            row.value,
            color = theme.ink,
            topLeft = Offset(StoryCanvas.RIGHT - row.value.size.width, middle - row.value.size.height / 2f),
        )
        y += WORKOUT_RULE + rowPad + row.height + rowGap
    }
}

/** Cápsula de marca medida: su texto. */
private class WorkoutBadge(val text: TextLayoutResult) {
    /** Alto: lo mayor entre el icono y el texto, más el relleno de arriba y abajo. */
    val height: Float = max(WORKOUT_BADGE_ICON, text.size.height.toFloat()) + 2 * WORKOUT_BADGE_PAD_Y

    /** Ancho: relleno, icono, separación, texto y relleno final. */
    val width: Float = 2 * WORKOUT_BADGE_PAD_X + WORKOUT_BADGE_ICON + WORKOUT_BADGE_ICON_GAP + text.size.width
}

/** Cápsula de marca: borde de 1 px en acento al 44 %, destello de cuatro puntas y el texto en acento. */
private fun DrawScope.drawWorkoutBadge(badge: WorkoutBadge, top: Float, accentColor: Color = StoryCanvas.Accent) {
    val left = StoryCanvas.LEFT
    drawRoundRect(
        color = accentColor,
        topLeft = Offset(left + 0.5f, top + 0.5f),
        size = Size(badge.width - 1f, badge.height - 1f),
        cornerRadius = CornerRadius(badge.height / 2f),
        style = Stroke(width = 1f),
        alpha = 0.44f,
    )
    // El icono es de 38.9 px; el destello ocupa 26 px (16 de sus 24 unidades), como en la historia del mes.
    val iconCenter = Offset(left + WORKOUT_BADGE_PAD_X + WORKOUT_BADGE_ICON / 2f, top + badge.height / 2f)
    drawPath(
        path = workoutSparkle(iconCenter, 13f),
        color = accentColor,
        style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawText(
        badge.text,
        color = accentColor,
        topLeft = Offset(
            left + WORKOUT_BADGE_PAD_X + WORKOUT_BADGE_ICON + WORKOUT_BADGE_ICON_GAP,
            top + (badge.height - badge.text.size.height) / 2f,
        ),
    )
}

/** Destello de cuatro puntas con los lados cóncavos, de radio [r] alrededor de [center]. */
private fun workoutSparkle(center: Offset, r: Float): Path {
    val cx = center.x
    val cy = center.y
    val q = r * 0.2f
    return Path().apply {
        moveTo(cx, cy - r)
        quadraticTo(cx + q, cy - q, cx + r, cy)
        quadraticTo(cx + q, cy + q, cx, cy + r)
        quadraticTo(cx - q, cy + q, cx - r, cy)
        quadraticTo(cx - q, cy - q, cx, cy - r)
        close()
    }
}

/** La línea de ganancia del ejercicio: «+7,5 kg» en acento ([delta], si hay) y «en 6 sesiones» en gris ([rest]). */
private class WorkoutDeltaLine(val delta: TextLayoutResult?, val rest: TextLayoutResult?) {
    /** Alto de la línea: el mayor de sus dos trozos. */
    val height: Float = maxOf(delta?.size?.height ?: 0, rest?.size?.height ?: 0).toFloat()
}

/** Mide la línea de ganancia: la del historial y, si hay sesiones, «en N sesiones» (en singular con una). */
private fun TextMeasurer.workoutDeltaLine(delta: String?, sessions: Int): WorkoutDeltaLine? {
    val sessionsText = when {
        sessions == 1 -> "en 1 sesión"
        sessions > 1 -> "en $sessions sesiones"
        else -> null
    }
    val deltaLayout = delta?.let { storyText(it, WorkoutType.meta) }
    val restText = if (deltaLayout != null) sessionsText?.let { " $it" } else sessionsText
    if (deltaLayout == null && restText == null) return null
    return WorkoutDeltaLine(deltaLayout, restText?.let { storyText(it, WorkoutType.meta) })
}

/** Alto del bloque de la cifra de ejercicio: la etiqueta y, si hay, la cifra y la línea de ganancia con sus separaciones. */
private fun workoutNumberBlockHeight(eyebrow: TextLayoutResult, value: TextLayoutResult?, line: WorkoutDeltaLine?): Float {
    var height = eyebrow.size.height.toFloat()
    if (value != null) height += WORKOUT_EYEBROW_NAME_GAP + value.size.height
    if (line != null) height += WORKOUT_NAME_META_GAP + line.height
    return height
}

/** Pinta el bloque de la cifra de ejercicio desde [top]: la etiqueta, la cifra con su unidad y la línea de ganancia. */
private fun DrawScope.drawWorkoutNumberBlock(
    eyebrow: TextLayoutResult,
    value: TextLayoutResult?,
    unit: TextLayoutResult?,
    line: WorkoutDeltaLine?,
    top: Float,
) {
    var y = top
    drawText(eyebrow, color = StoryCanvas.Faint, topLeft = Offset(StoryCanvas.LEFT, y))
    y += eyebrow.size.height
    if (value != null) {
        y += WORKOUT_EYEBROW_NAME_GAP
        drawText(value, color = StoryCanvas.Ink, topLeft = Offset(StoryCanvas.LEFT, y))
        if (unit != null) {
            drawWorkoutOnBaseline(
                unit,
                StoryCanvas.Muted,
                StoryCanvas.LEFT + value.size.width + WORKOUT_BIG_UNIT_GAP,
                y + value.firstBaseline,
            )
        }
        y += value.size.height
    }
    if (line != null) {
        y += WORKOUT_NAME_META_GAP
        var x = StoryCanvas.LEFT
        line.delta?.let { delta ->
            drawText(delta, color = StoryCanvas.Accent, topLeft = Offset(x, y))
            x += delta.size.width
        }
        line.rest?.let { rest -> drawText(rest, color = StoryCanvas.Muted, topLeft = Offset(x, y)) }
    }
}

/**
 * Evolución del e1RM: una línea blanca con un punto hueco por sesión y el último en acento con su halo, un velo bajo la línea y cuatro
 * guías como en la referencia. Los puntos ocupan la caja entre [top] y [bottom] con margen arriba y abajo.
 */
private fun DrawScope.drawWorkoutChart(
    points: List<Double>,
    top: Float,
    bottom: Float,
    prevRef: Double? = null,
    theme: StoryThemePalette = storyThemePalette(LineCoverBackground.CARBON),
) {
    val low = min(points.minOrNull() ?: return, prevRef ?: Double.POSITIVE_INFINITY)
    val high = max(points.maxOrNull() ?: return, prevRef ?: Double.NEGATIVE_INFINITY)
    val left = StoryCanvas.LEFT + WORKOUT_CHART_INSET_LEFT
    val right = StoryCanvas.RIGHT - WORKOUT_CHART_INSET_RIGHT
    for (step in 0..3) drawWorkoutRule(top + (bottom - top) * step / 3f, alpha = theme.ruleAlpha, light = theme.isLight)

    val xs = points.indices.map { index -> left + index * (right - left) / (points.size - 1) }
    val span = high - low
    fun yFor(value: Double) = if (span <= 0.0) {
        (top + bottom) / 2f
    } else {
        bottom - WORKOUT_CHART_PAD - ((value - low) / span).toFloat() * (bottom - top - 2 * WORKOUT_CHART_PAD)
    }
    val ys = points.map(::yFor)

    if (prevRef != null) {
        val ry = yFor(prevRef)
        drawLine(
            color = theme.muted.copy(alpha = 0.45f),
            start = Offset(StoryCanvas.LEFT, ry),
            end = Offset(StoryCanvas.RIGHT, ry),
            strokeWidth = 2.5f,
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f),
        )
    }

    val line = Path()
    val area = Path()
    xs.forEachIndexed { index, x ->
        if (index == 0) {
            line.moveTo(x, ys[index])
            area.moveTo(x, ys[index])
        } else {
            line.lineTo(x, ys[index])
            area.lineTo(x, ys[index])
        }
    }
    area.lineTo(xs.last(), bottom)
    area.lineTo(xs.first(), bottom)
    area.close()
    val areaTint = if (theme.isLight) Color.Black else Color.White
    drawPath(
        area,
        brush = Brush.verticalGradient(
            colors = listOf(areaTint.copy(alpha = 0.10f), areaTint.copy(alpha = 0f)),
            startY = top,
            endY = bottom,
        ),
    )
    drawPath(line, color = theme.ink, style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))

    xs.forEachIndexed { index, x ->
        val center = Offset(x, ys[index])
        if (index == xs.lastIndex) {
            drawCircle(
                brush = Brush.radialGradient(
                    0f to theme.accent.copy(alpha = 0.5f),
                    1f to theme.accent.copy(alpha = 0f),
                    center = center,
                    radius = 44f,
                ),
                radius = 44f,
                center = center,
            )
            drawCircle(theme.accent, radius = 16f, center = center)
        } else {
            drawCircle(theme.bg2, radius = 12f, center = center)
            drawCircle(theme.ink, radius = 12f, center = center, style = Stroke(width = 5f))
        }
    }
}

// ------------------------------------------------------------------------------------------------------- plantillas

private const val WORKOUT_SAFE_TOP = 108f

/** General: portada de ondas, fecha, título con el programa + progreso, rejilla de cifras, ejercicios realizados, marcas nuevas y pie. */
private fun DrawScope.drawWorkoutGeneral(story: WorkoutStory, measurer: TextMeasurer, progress: Float) {
    val theme = storyThemePalette(story.themeBackground)
    val lineCount = story.exerciseLines.size
    val useTwoColumns = lineCount >= 11
    val artBottom = when {
        useTwoColumns -> 420f
        lineCount >= 6 -> 490f
        lineCount > 0 -> 585f
        else -> WORKOUT_GENERAL_ART_BOTTOM
    }
    drawStoryBackdrop(
        cover = LineCoverSpec(LineCoverStyle.ONDAS, theme.background, seed = 4),
        measurer = measurer,
        progress = progress,
        artBottom = artBottom,
        backgroundColor = theme.bg2,
    )
    val cells = story.stats.map { measurer.workoutStatCell(it) }
    val badge = if (story.showMilestones) {
        story.records.takeIf { it > 0 }?.let { WorkoutBadge(measurer.storyText(workoutRecordsText(it), WorkoutType.badge)) }
    } else null
    val musclesLayout = story.musclesSummary?.let { measurer.storyText("Músculos: $it", WorkoutType.meta.copy(fontSize = 26f.sp), width = StoryCanvas.COLUMN_WIDTH.toInt(), maxLines = 1, ellipsis = true) }
    val gridHeight = workoutGridHeight(cells)
    val header = measurer.workoutHeader(story.dateLine, story.title, story.meta)
    val volumeDeltaLayout = story.volumeDeltaLabel?.let { measurer.storyText(it, WorkoutType.meta.copy(fontSize = 34f.sp, fontWeight = FontWeight.SemiBold)) }
    val footTop = drawStoryFoot(measurer, WORKOUT_FOOT, inkColor = theme.ink, faintColor = theme.faint)
    val headerHeight = header.eyebrow.size.height + WORKOUT_EYEBROW_NAME_GAP +
        header.name.lineCount * WORKOUT_NAME_SIZE +
        (header.meta?.let { WORKOUT_NAME_META_GAP + it.size.height } ?: 0f) +
        WORKOUT_META_GAP
    val musclesHeight = musclesLayout?.let { 20f + it.size.height } ?: 0f
    val badgeHeight = badge?.let { WORKOUT_BADGE_GAP + it.height } ?: 0f
    val maxBodyHeight = (footTop - WORKOUT_FOOT_GAP - WORKOUT_SAFE_TOP - headerHeight).coerceAtLeast(200f)

    if (story.exerciseLines.isNotEmpty()) {
        val rowsTopGap = if (cells.isNotEmpty()) WORKOUT_GRID_GAP else 0f
        val availableRowsHeight = (maxBodyHeight - gridHeight - musclesHeight - badgeHeight - rowsTopGap).coerceAtLeast(160f)
        if (useTwoColumns) {
            val colGap = 28f
            val colWidth = (StoryCanvas.COLUMN_WIDTH - colGap) / 2f
            val perCol = (lineCount + 1) / 2
            var fontScale = (1f - (perCol - 6).coerceAtLeast(0) * 0.055f).coerceIn(0.42f, 0.64f)
            var rowPad = 8f
            var rowGap = 7f
            var measuredRows: List<WorkoutRow>
            var rowsHeight: Float
            while (true) {
                val nameSp = 38.9f * fontScale
                val valSp = 48f * fontScale
                val deltaSp = 24f * fontScale
                measuredRows = story.exerciseLines.map {
                    measurer.workoutRowScaled(
                        label = it.name,
                        value = it.detail,
                        deltaLabel = it.deltaLabel,
                        isImproved = it.isImproved,
                        isRecord = it.isRecord,
                        columnWidth = colWidth,
                        nameSizeSp = nameSp,
                        valueSizeSp = valSp,
                        deltaSizeSp = deltaSp,
                    )
                }
                val pairHeights = (0 until perCol).map { r ->
                    maxOf(measuredRows.getOrNull(r)?.height ?: 0f, measuredRows.getOrNull(r + perCol)?.height ?: 0f)
                }
                rowsHeight = workoutStackHeight(pairHeights, rowPad, rowGap)
                if (rowsHeight <= availableRowsHeight || fontScale <= 0.36f) break
                fontScale = (fontScale * 0.90f).coerceAtLeast(0.36f)
                rowPad = (rowPad * 0.85f).coerceAtLeast(4f)
                rowGap = (rowGap * 0.85f).coerceAtLeast(4f)
            }
            val totalRowsBlock = rowsTopGap + rowsHeight
            val contentTop = footTop - WORKOUT_FOOT_GAP - (gridHeight + totalRowsBlock + musclesHeight + badgeHeight)
            drawWorkoutHeader(header, contentTop, theme = theme, volumeDelta = volumeDeltaLayout, volumeImproved = story.volumeImproved)
            if (cells.isNotEmpty()) drawWorkoutGrid(cells, contentTop, theme = theme)
            drawWorkoutRowsGrid(
                rows = measuredRows,
                top = contentTop + gridHeight + rowsTopGap,
                rowPad = rowPad,
                rowGap = rowGap,
                colWidth = colWidth,
                colGap = colGap,
                iconScale = (fontScale / 0.64f).coerceIn(0.6f, 0.95f),
                theme = theme,
            )
            musclesLayout?.let {
                drawText(it, color = theme.faint, topLeft = Offset(StoryCanvas.LEFT, contentTop + gridHeight + totalRowsBlock + 16f))
            }
            badge?.let { drawWorkoutBadge(it, contentTop + gridHeight + totalRowsBlock + musclesHeight + WORKOUT_BADGE_GAP, accentColor = theme.accent) }
            return
        }

        // 1..10 ejercicios: columna única con escala adaptativa cuando supera el aire estándar.
        var fontScale = if (lineCount <= 5) 1f else (1f - (lineCount - 5) * 0.06f).coerceIn(0.68f, 0.92f)
        var rowPad = if (lineCount <= 5) WORKOUT_ROW_PAD else 10f
        var rowGap = if (lineCount <= 5) WORKOUT_ROW_GAP else 9f
        var rows: List<WorkoutRow>
        var rowsHeight: Float
        while (true) {
            rows = story.exerciseLines.map {
                measurer.workoutRowScaled(
                    label = it.name,
                    value = it.detail,
                    deltaLabel = it.deltaLabel,
                    isImproved = it.isImproved,
                    isRecord = it.isRecord,
                    nameSizeSp = 38.9f * fontScale,
                    valueSizeSp = 56f * fontScale,
                    deltaSizeSp = 27f * fontScale,
                )
            }
            rowsHeight = workoutStackHeight(rows.map { it.height }, rowPad, rowGap)
            if (rowsHeight <= availableRowsHeight || fontScale <= 0.52f) break
            fontScale = (fontScale * 0.90f).coerceAtLeast(0.52f)
            rowPad = (rowPad * 0.85f).coerceAtLeast(6f)
            rowGap = (rowGap * 0.85f).coerceAtLeast(6f)
        }
        val totalRowsBlock = rowsTopGap + rowsHeight
        val contentTop = footTop - WORKOUT_FOOT_GAP - (gridHeight + totalRowsBlock + musclesHeight + badgeHeight)
        drawWorkoutHeader(header, contentTop, theme = theme, volumeDelta = volumeDeltaLayout, volumeImproved = story.volumeImproved)
        if (cells.isNotEmpty()) drawWorkoutGrid(cells, contentTop, theme = theme)
        drawWorkoutRows(rows, contentTop + gridHeight + rowsTopGap, rowPad = rowPad, rowGap = rowGap, theme = theme)
        musclesLayout?.let {
            drawText(it, color = theme.faint, topLeft = Offset(StoryCanvas.LEFT, contentTop + gridHeight + totalRowsBlock + 16f))
        }
        badge?.let { drawWorkoutBadge(it, contentTop + gridHeight + totalRowsBlock + musclesHeight + WORKOUT_BADGE_GAP, accentColor = theme.accent) }
        return
    }

    val rows = (story.gains + story.recordHighlights).map { measurer.workoutRow(it.name, it.delta) }
    val rowsTopGap = if (cells.isNotEmpty() && rows.isNotEmpty()) WORKOUT_GRID_GAP else 0f
    var rowPad = WORKOUT_ROW_PAD
    var rowGap = WORKOUT_ROW_GAP
    val rowHeights = rows.map { it.height }
    var rowsHeight = if (rows.isEmpty()) 0f else rowsTopGap + workoutStackHeight(rowHeights, rowPad, rowGap)
    if (gridHeight + rowsHeight + musclesHeight + badgeHeight > maxBodyHeight && rows.isNotEmpty()) {
        rowPad = 11f
        rowGap = 11f
        rowsHeight = rowsTopGap + workoutStackHeight(rowHeights, rowPad, rowGap)
    }
    val contentTop = footTop - WORKOUT_FOOT_GAP - (gridHeight + rowsHeight + musclesHeight + badgeHeight)
    drawWorkoutHeader(header, contentTop, theme = theme, volumeDelta = volumeDeltaLayout, volumeImproved = story.volumeImproved)
    if (cells.isNotEmpty()) drawWorkoutGrid(cells, contentTop, theme = theme)
    if (rows.isNotEmpty()) drawWorkoutRows(rows, contentTop + gridHeight + rowsTopGap, rowPad = rowPad, rowGap = rowGap, theme = theme)
    musclesLayout?.let {
        drawText(it, color = theme.faint, topLeft = Offset(StoryCanvas.LEFT, contentTop + gridHeight + rowsHeight + 16f))
    }
    badge?.let { drawWorkoutBadge(it, contentTop + gridHeight + rowsHeight + musclesHeight + WORKOUT_BADGE_GAP, accentColor = theme.accent) }
}

/**
 * Hitos: portada de relieve orgánico y tipografía gigante para destacar récords y metas estrella logradas.
 */
private fun DrawScope.drawWorkoutMilestones(story: WorkoutStory, measurer: TextMeasurer, progress: Float) {
    val theme = storyThemePalette(story.themeBackground)
    drawStoryBackdrop(
        cover = LineCoverSpec(LineCoverStyle.RELIEVE, theme.background, seed = 6),
        measurer = measurer,
        progress = progress,
        artBottom = 670f,
        backgroundColor = theme.bg2,
    )
    val footTop = drawStoryFoot(measurer, WORKOUT_FOOT, inkColor = theme.ink, faintColor = theme.faint)
    var y = 682f
    val eyebrow = measurer.storyText("${story.dateLine} · HITOS", WorkoutType.eyebrow.copy(fontSize = 34f.sp), width = StoryCanvas.COLUMN_WIDTH.toInt(), maxLines = 1, ellipsis = true)
    drawText(eyebrow, color = theme.accent, topLeft = Offset(StoryCanvas.LEFT, y))
    y += eyebrow.size.height + 16f

    val titleLayout = measurer.storyText(story.title, WorkoutType.name(94f), width = StoryCanvas.COLUMN_WIDTH.toInt(), maxLines = 2, ellipsis = true)
    drawText(titleLayout, color = theme.ink, topLeft = Offset(StoryCanvas.LEFT, y))
    y += titleLayout.size.height + 28f

    val items = story.milestoneItems.take(2)
    if (items.isEmpty()) {
        drawWorkoutRule(y, alpha = theme.ruleAlpha, light = theme.isLight)
        y += 32f
        val emptyTitle = measurer.storyText("Sesión completada con control", WorkoutType.rowValue.copy(fontSize = 52f.sp), width = StoryCanvas.COLUMN_WIDTH.toInt(), maxLines = 2)
        drawText(emptyTitle, color = theme.ink, topLeft = Offset(StoryCanvas.LEFT, y))
        y += emptyTitle.size.height + 18f
        val emptySub = measurer.storyText("Sin marcas nuevas hoy · el progreso acumulado sigue sumando.", WorkoutType.rowName, width = StoryCanvas.COLUMN_WIDTH.toInt(), maxLines = 2)
        drawText(emptySub, color = theme.muted, topLeft = Offset(StoryCanvas.LEFT, y))
    } else {
        items.forEach { item ->
            drawWorkoutRule(y, alpha = theme.ruleAlpha, light = theme.isLight)
            y += 28f
            val badgeTxt = measurer.storyText(item.badge, WorkoutType.statLabel.copy(fontSize = 27f.sp), width = 560, maxLines = 1, ellipsis = true)
            val deltaTxt = measurer.storyText(item.deltaLabel, WorkoutType.rowValue.copy(fontSize = 38f.sp))
            drawText(badgeTxt, color = theme.accent, topLeft = Offset(StoryCanvas.LEFT, y))
            drawText(deltaTxt, color = theme.progressColor, topLeft = Offset(StoryCanvas.RIGHT - deltaTxt.size.width, y - 4f))
            y += max(badgeTxt.size.height, deltaTxt.size.height) + 10f

            val exTxt = measurer.storyText(item.exerciseName, WorkoutType.rowName, width = StoryCanvas.COLUMN_WIDTH.toInt(), maxLines = 1, ellipsis = true)
            drawText(exTxt, color = theme.muted, topLeft = Offset(StoryCanvas.LEFT, y))
            y += exTxt.size.height + 10f

            val valTxt = measurer.storyText(item.currentLabel, WorkoutType.statValue.copy(fontSize = 92f.sp, lineHeight = 96f.sp), width = StoryCanvas.COLUMN_WIDTH.toInt(), maxLines = 1, ellipsis = true)
            drawText(valTxt, color = theme.ink, topLeft = Offset(StoryCanvas.LEFT, y))
            y += valTxt.size.height + 10f

            item.previousLabel?.let { prev ->
                val prevTxt = measurer.storyText("Antes $prev", WorkoutType.meta.copy(fontSize = 31f.sp), width = StoryCanvas.COLUMN_WIDTH.toInt(), maxLines = 1, ellipsis = true)
                drawText(prevTxt, color = theme.faint, topLeft = Offset(StoryCanvas.LEFT, y))
                y += prevTxt.size.height
            }
            y += 28f
        }
    }

    val summaryParts = story.stats.filter { it.label == "Volumen" || it.label == "Duración" }
    if (summaryParts.isNotEmpty() && y + 110f < footTop - WORKOUT_FOOT_GAP) {
        val leftLabel = summaryParts.joinToString(" y ") { it.label }
        val rightLabel = summaryParts.joinToString(" · ") { "${it.value}${it.unit?.let { u -> " $u" } ?: ""}" }
        drawWorkoutRows(listOf(measurer.workoutRow(leftLabel, rightLabel)), y, rowPad = 18f, rowGap = 14f, theme = theme)
        y += 88f
    }

    if (story.records > 0 && y + 96f < footTop - WORKOUT_FOOT_GAP) {
        val badge = WorkoutBadge(measurer.storyText(workoutRecordsText(story.records), WorkoutType.badge))
        drawWorkoutBadge(badge, min(footTop - WORKOUT_FOOT_GAP - badge.height, y + 12f), accentColor = theme.accent)
    }
}

/**
 * Ejercicio: portada de relieve, gráfica del e1RM, cifra grande con su ganancia y las filas de la mejor serie y el esfuerzo. Sin
 * ejercicio con datos, solo la fecha, el título y el pie.
 */
private fun DrawScope.drawWorkoutExercise(story: WorkoutStory, measurer: TextMeasurer, progress: Float) {
    val theme = storyThemePalette(story.themeBackground)
    drawStoryBackdrop(
        cover = LineCoverSpec(LineCoverStyle.RELIEVE, theme.background, seed = 5),
        measurer = measurer,
        progress = progress,
        artBottom = WORKOUT_EXERCISE_ART_BOTTOM,
        backgroundColor = theme.bg2,
    )
    // El relieve queda de fondo, apagado como en el prototipo: la gráfica y la cifra mandan.
    drawRect(theme.bg2, size = Size(StoryCanvas.WIDTH.toFloat(), WORKOUT_EXERCISE_ART_BOTTOM), alpha = 0.55f)
    val footTop = drawStoryFoot(measurer, workoutCaption(story.dateLine), inkColor = theme.ink, faintColor = theme.faint)
    val name = story.exerciseName
    if (name == null) {
        drawWorkoutHeader(measurer.workoutHeader(story.dateLine, story.title, meta = null), contentTop = footTop - WORKOUT_FOOT_GAP, theme = theme)
        return
    }
    val rows = listOfNotNull(
        story.bestSet?.let { measurer.workoutRow("Mejor serie de hoy", it) },
        story.bestEffort?.let { measurer.workoutRow("Esfuerzo", it) },
    )
    val rowsTop = footTop - WORKOUT_FOOT_GAP - workoutStackHeight(rows.map { it.height })

    val eyebrow = measurer.storyText(
        "$name · ${story.exerciseEyebrow}".uppercase(Locale.forLanguageTag("es")),
        WorkoutType.eyebrow,
        width = StoryCanvas.COLUMN_WIDTH.toInt(),
        maxLines = 1,
        ellipsis = true,
    )
    val value = story.exerciseE1rm?.let { measurer.storyText(it, WorkoutType.bigValue) }
    val unit = if (value != null) story.exerciseUnit?.let { measurer.storyText(it, WorkoutType.bigUnit) } else null
    val line = measurer.workoutDeltaLine(story.exerciseDelta, story.exerciseSessions)
    val blockTop = rowsTop - WORKOUT_EXERCISE_BLOCK_GAP - workoutNumberBlockHeight(eyebrow, value, line)

    var y = blockTop
    drawText(eyebrow, color = theme.faint, topLeft = Offset(StoryCanvas.LEFT, y))
    y += eyebrow.size.height
    if (value != null) {
        y += WORKOUT_EYEBROW_NAME_GAP
        drawText(value, color = theme.ink, topLeft = Offset(StoryCanvas.LEFT, y))
        if (unit != null) {
            drawWorkoutOnBaseline(unit, theme.muted, StoryCanvas.LEFT + value.size.width + WORKOUT_BIG_UNIT_GAP, y + value.firstBaseline)
        }
        y += value.size.height
    }
    if (line != null) {
        y += WORKOUT_NAME_META_GAP
        var x = StoryCanvas.LEFT
        line.delta?.let { delta ->
            drawText(delta, color = theme.accent, topLeft = Offset(x, y))
            x += delta.size.width
        }
        line.rest?.let { rest -> drawText(rest, color = theme.muted, topLeft = Offset(x, y)) }
    }

    drawWorkoutRows(rows, rowsTop, theme = theme)
    val chartBottom = blockTop - WORKOUT_CHART_GAP
    if (story.exercisePoints.size >= 2 && chartBottom - WORKOUT_CHART_TOP >= WORKOUT_CHART_MIN) {
        drawWorkoutChart(story.exercisePoints, top = WORKOUT_CHART_TOP, bottom = chartBottom, prevRef = story.previousExerciseRef, theme = theme)
    }
}

/**
 * Fotos: la foto a pantalla completa con degradado a negro en el 45 % inferior (sin foto, la portada de relieve con ese mismo
 * degradado), y abajo la fecha, el título y la línea de cifras separadas por puntos en acento.
 */
private fun DrawScope.drawWorkoutPhotos(story: WorkoutStory, measurer: TextMeasurer, photo: ImageBitmap?, progress: Float) {
    val theme = storyThemePalette(story.themeBackground)
    if (photo != null) {
        drawWorkoutPhoto(photo)
    } else {
        // Sin foto, el relieve ocupa la parte de arriba y se funde a negro antes del texto, como en el prototipo.
        drawStoryBackdrop(
            cover = LineCoverSpec(LineCoverStyle.RELIEVE, theme.background, seed = 5),
            measurer = measurer,
            progress = progress,
            artBottom = WORKOUT_PHOTOS_ART_BOTTOM,
            backgroundColor = StoryCanvas.Background,
        )
    }
    // Degradado a negro en el 45 % inferior, con foto o sin ella: el texto nunca pisa líneas ni una foto clara.
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(StoryCanvas.Background.copy(alpha = 0f), StoryCanvas.Background),
            startY = WORKOUT_FADE_TOP,
            endY = StoryCanvas.HEIGHT.toFloat(),
        ),
        topLeft = Offset(0f, WORKOUT_FADE_TOP),
        size = Size(StoryCanvas.WIDTH.toFloat(), StoryCanvas.HEIGHT - WORKOUT_FADE_TOP),
    )
    val footTop = drawStoryFoot(measurer, WORKOUT_FOOT, bottom = WORKOUT_PHOTO_FOOT_BOTTOM)
    // La línea de Fotos lleva tres cifras como el prototipo (duración, volumen y series): el sRPE queda para Sesión.
    val photoStats = story.stats.filterNot { it.label == "RIR medio" || it.label == "sRPE" }
    val natural = measurer.workoutPhotoLine(photoStats, 1f)
    val line = if (natural.width > StoryCanvas.COLUMN_WIDTH) {
        measurer.workoutPhotoLine(photoStats, StoryCanvas.COLUMN_WIDTH / natural.width)
    } else {
        natural
    }
    val statsTop = footTop - WORKOUT_PHOTO_STATS_GAP - line.height
    drawWorkoutPhotoLine(line, top = statsTop, dotColor = if (theme.isLight) StoryCanvas.Accent else theme.accent)
    val photoTheme = if (theme.isLight) storyThemePalette(LineCoverBackground.CARBON) else theme
    val volumeDeltaLayout = story.volumeDeltaLabel?.let { measurer.storyText(it, WorkoutType.meta.copy(fontSize = 32f.sp, fontWeight = FontWeight.SemiBold)) }
    drawWorkoutHeader(
        measurer.workoutHeader(story.dateLine, story.title, meta = null),
        contentTop = statsTop,
        gap = WORKOUT_PHOTO_TITLE_GAP,
        theme = photoTheme,
        volumeDelta = volumeDeltaLayout,
        volumeImproved = story.volumeImproved,
    )
}

/** Foto a pantalla completa con recorte centrado (ContentScale.Crop): escala para cubrir el lienzo y recorta lo que sobra. */
private fun DrawScope.drawWorkoutPhoto(photo: ImageBitmap) {
    val scale = max(StoryCanvas.WIDTH.toFloat() / photo.width, StoryCanvas.HEIGHT.toFloat() / photo.height)
    val srcWidth = min(photo.width, (StoryCanvas.WIDTH / scale).roundToInt()).coerceAtLeast(1)
    val srcHeight = min(photo.height, (StoryCanvas.HEIGHT / scale).roundToInt()).coerceAtLeast(1)
    drawImage(
        image = photo,
        srcOffset = IntOffset((photo.width - srcWidth) / 2, (photo.height - srcHeight) / 2),
        srcSize = IntSize(srcWidth, srcHeight),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(StoryCanvas.WIDTH, StoryCanvas.HEIGHT),
    )
}

/** Una cifra de la línea de fotos medida: el valor (Syne) y su unidad (Inter) sobre la misma línea base. */
private class WorkoutPhotoStat(val value: TextLayoutResult, val unit: TextLayoutResult) {
    /** Ancho de la cifra con su unidad. */
    val width: Float = value.size.width + WORKOUT_STAT_UNIT_GAP + unit.size.width
}

/** La línea «48 min • 6.240 kg • 17 series» medida: sus cifras y sus alturas por encima y por debajo de la línea base. */
private class WorkoutPhotoLine(val stats: List<WorkoutPhotoStat>) {
    /** Ancho total: las cifras y, entre cada par, un punto con su hueco a cada lado. */
    val width: Float = stats.fold(0f) { acc, stat -> acc + stat.width } +
        max(0, stats.size - 1) * (2 * WORKOUT_DOT_GAP + 2 * WORKOUT_DOT_RADIUS)

    /** Lo que sube la línea sobre su base: lo más alto de sus textos. */
    val ascent: Float = stats.fold(0f) { acc, stat -> max(acc, max(stat.value.firstBaseline, stat.unit.firstBaseline)) }

    /** Lo que baja la línea bajo su base: lo más bajo de sus textos. */
    val descent: Float = stats.fold(0f) { acc, stat ->
        max(acc, max(stat.value.size.height - stat.value.firstBaseline, stat.unit.size.height - stat.unit.firstBaseline))
    }

    /** Alto de la línea. */
    val height: Float = ascent + descent
}

/** Mide la línea de fotos con [scale] sobre el tamaño de sus cifras (1 para la medida natural). */
private fun TextMeasurer.workoutPhotoLine(stats: List<WorkoutStat>, scale: Float): WorkoutPhotoLine = WorkoutPhotoLine(
    stats.map { stat ->
        WorkoutPhotoStat(
            value = storyText(stat.value, WorkoutType.photoValue(scale)),
            unit = storyText(stat.unit ?: stat.label.lowercase(Locale.forLanguageTag("es")), WorkoutType.photoUnit(scale)),
        )
    },
)

/** Pinta la línea de fotos con su borde superior en [top]: las cifras sobre una misma base y un punto en acento entre cada par. */
private fun DrawScope.drawWorkoutPhotoLine(line: WorkoutPhotoLine, top: Float, dotColor: Color = StoryCanvas.Accent) {
    val baseline = top + line.ascent
    var x = StoryCanvas.LEFT
    line.stats.forEachIndexed { index, stat ->
        if (index > 0) {
            x += WORKOUT_DOT_GAP
            drawCircle(
                dotColor,
                radius = WORKOUT_DOT_RADIUS,
                center = Offset(x + WORKOUT_DOT_RADIUS, baseline - WORKOUT_DOT_LIFT),
            )
            x += 2 * WORKOUT_DOT_RADIUS + WORKOUT_DOT_GAP
        }
        drawWorkoutOnBaseline(stat.value, StoryCanvas.Ink, x, baseline)
        x += stat.value.size.width + WORKOUT_STAT_UNIT_GAP
        drawWorkoutOnBaseline(stat.unit, StoryCanvas.Muted, x, baseline)
        x += stat.unit.size.width
    }
}
