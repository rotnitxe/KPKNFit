package com.example.kpkn.data.models

import kotlinx.serialization.Serializable

@Serializable
data class WorkoutFeatureFlags(
    val workoutV2UiShell: Boolean = true,
    val workoutV2SetCarousel: Boolean = true,
    val workoutV2LoadModes: Boolean = true,
    val workoutV2Homologation: Boolean = true,
    val workoutV2ContextMenu: Boolean = true,
    val workoutV2HeaderWidgets: Boolean = true,
    val workoutV3UnifiedFlow: Boolean = true,
    /** Offline ML Kit pose trajectory after recording. Default off; no live analysis. */
    val poseTrajectoryEnabled: Boolean = false,
)

@Serializable
data class WorkoutHeaderWidgets(
    val showRmCalculator: Boolean = false,
    val showRealtimeRings: Boolean = false,
)

/**
 * Tipo de carga de una serie (ortogonal a [UnitModeV2] / TrainingMode).
 *
 * Contrato semántico del número en UI / persistencia:
 * - [LOAD]: kg de carga externa (`externalLoad`).
 * - [BODYWEIGHT]: siempre 0 kg externos (sin lastre ni asistencia). El peso
 *   corporal de vitals es solo snapshot auxiliar, nunca la carga reportada.
 * - [LASTRE]: kg *adicionales* al peso corporal (`externalLoad` = lastre).
 * - [ASSISTED]: kg de *asistencia* (bajar = progresar) (`assistedLoad`).
 *
 * Prohibido traducir asistencia ↔ (PC − asistencia) como valor de input en
 * otro modo. Las transiciones de progresión son Asistido → PC → Lastre.
 */
@Serializable
enum class LoadModeV2 {
    LOAD,
    BODYWEIGHT,
    LASTRE,
    ASSISTED,
}

@Serializable
enum class UnitModeV2 {
    REPS,
    TIME,
    DISTANCE,
    CUSTOM,
}

/** Unidad de ejecución que gobierna una serie cuando el ejercicio no declara un override explícito. */
fun TrainingMode.toUnitModeV2(): UnitModeV2 = when (this) {
    TrainingMode.TIME -> UnitModeV2.TIME
    TrainingMode.DISTANCE -> UnitModeV2.DISTANCE
    TrainingMode.CUSTOM -> UnitModeV2.CUSTOM
    TrainingMode.REPS, TrainingMode.RM, TrainingMode.SOLO_RPE, TrainingMode.AMRAP -> UnitModeV2.REPS
}

/**
 * Resolves a set's execution unit. New exercises persist the unit explicitly; only legacy REPS plans may still use a duration
 * without a unit marker, so retain that historical TIME interpretation after all declared modes have had precedence.
 */
fun ExerciseSet.resolveUnitModeV2(trainingMode: TrainingMode): UnitModeV2 = unitModeV2 ?: when (trainingMode) {
    TrainingMode.TIME -> UnitModeV2.TIME
    TrainingMode.DISTANCE -> UnitModeV2.DISTANCE
    TrainingMode.CUSTOM -> UnitModeV2.CUSTOM
    TrainingMode.REPS -> if (targetDuration != null) UnitModeV2.TIME else UnitModeV2.REPS
    TrainingMode.RM, TrainingMode.SOLO_RPE, TrainingMode.AMRAP -> trainingMode.toUnitModeV2()
}

/**
 * Convención de cantidad de una carga prescrita/registrada (§14.2).
 *
 * Ortogonal a [LoadModeV2] y [UnitModeV2]: define QUÉ representa el número de
 * kilos, no el modo de ejecución ni la unidad de esfuerzo. Una referencia de
 * carga solo aplica a la MISMA configuración y la MISMA convención: cambiar
 * barra por mancuernas rompe la referencia (nunca se transfiere 1RM/TM/kilos
 * automáticamente). Datos antiguos decodifican como [UNSPECIFIED] hasta que la
 * convención sea inequívoca; el default no cambia el significado de payloads
 * viejos. Lastre ([ADDITIONAL_BODYWEIGHT]) y asistencia ([ASSISTANCE]) tienen
 * signo/semántica distintos y jamás se intercambian.
 */
@Serializable
enum class LoadQuantityConvention {
    /** Legacy/ambiguo: convención no declarada (§14.2). */
    UNSPECIFIED,
    /** Carga externa total en kg (barra + discos). */
    TOTAL_EXTERNAL,
    /** Carga por implemento en kg (mancuerna/kettlebell según declare el ejercicio). */
    PER_IMPLEMENT,
    /** Lastre: kg adicionales al peso corporal. */
    ADDITIONAL_BODYWEIGHT,
    /** Asistencia: kg ayudados (bajar = progresar). */
    ASSISTANCE,
}

@Serializable
enum class SetTechniqueV2 {
    DROP_SET,
    REST_PAUSE,
    PARTIALS,
    FAILURE,
    AMRAP,
}

@Serializable
enum class HistoryColorV2 {
    NEUTRAL,
    YELLOW,
    RED,
}

@Serializable
enum class DifficultySignalV2 {
    EASIER,
    HARDER,
    MATCHED,
}

@Serializable
enum class ReplacementPersistenceScopeV2 {
    SESSION_ONLY,
    PERMANENT,
    MESOCYCLE_MATCHING,
    BLOCK_MATCHING,
}

@Serializable
enum class WorkoutContextLinkStrategyV3 {
    LINKED_EDITABLE,
    INDEPENDENT,
    STRICT,
}

@Serializable
enum class TimeProgressionStrategyV3 {
    LOAD_THEN_TIME,
    TIME_ONLY,
}

@Serializable
data class WorkoutTag(
    val id: String = "",
    val name: String = "",
    val exerciseKey: String = "",
    val subTags: List<WorkoutSubTag> = emptyList(),
    val createdAtIso: String = "",
    val lastUsedAtIso: String = "",
    val usageCount: Int = 0,
    val normalizedName: String = "",
    val historyResetAtIso: String? = null,
    val ownsUntaggedHistory: Boolean = false,
    val isDefault: Boolean = false,
)

@Serializable
data class WorkoutSubTag(
    val id: String = "",
    val name: String = "",
    val category: SubTagCategory = SubTagCategory.LIBRE,
)

@Serializable
enum class SubTagCategory {
    MARCA,
    SETUP,
    TECNICA,
    LIBRE,
}

@Serializable
data class WorkoutContextProfile(
    val id: String,
    val exerciseKey: String,
    val tagId: String? = null,
    val setupProfileId: String? = null,
    val setupLabel: String? = null,
    val machineBrand: String? = null,
    val loadMode: LoadModeV2? = null,
    val linkStrategy: WorkoutContextLinkStrategyV3 = WorkoutContextLinkStrategyV3.LINKED_EDITABLE,
    val setupDetails: ExerciseSetupDetails? = null,
    /** Legacy; prefer [baseLoadKg] / [setupDetails.baseLoadKg]. */
    val barWeightKg: Double? = null,
    /** Carga base ligada a [tagId] (piso de sugerencias LOAD). */
    val baseLoadKg: Double? = null,
    val notes: String? = null,
    val createdAtIso: String? = null,
    val lastUsedAtIso: String? = null,
    val usageCount: Int = 0,
)

@Serializable
data class RecordedSetPayload(
    val contextProfileId: String? = null,
    val exerciseId: String,
    val exerciseDbId: String? = null,
    val side: String? = null,
    val loadInputMode: LoadModeV2 = LoadModeV2.LOAD,
    val unitMode: UnitModeV2 = UnitModeV2.REPS,
    val externalLoad: Double? = null,
    val assistedLoad: Double? = null,
    val bodyWeightSnapshot: Double? = null,
    val completedReps: Int? = null,
    val partialReps: Int? = null,
    val durationSeconds: Int? = null,
    val actualIntensityMode: IntensityMode? = null,
    val actualIntensityValue: Double? = null,
    val techniques: List<SetTechniqueV2> = emptyList(),
    val failedSet: Boolean = false,
    val reachedFailure: Boolean = false,
    val amrapPerformed: Boolean = false,
    val purpose: SetPurpose? = null,
    val amrapMinimumReps: Int? = null,
    val timerTargetSeconds: Int? = null,
    val timerElapsedSeconds: Int? = null,
    val failureReason: String? = null,
    val executionError: Boolean = false,
    val skipped: Boolean = false,
    val superSetWithExerciseId: String? = null,
    /**
     * False cuando la reserva/esfuerzo quedó con el valor planificado sin que el atleta moviera
     * el selector: el dato se conserva, pero la progresión §12.4 no lo toma como «reserva
     * cumplida». Por defecto true (registros anteriores, voz y demás rutas reportan a propósito).
     */
    val intensityAdjusted: Boolean = true,
    val actualValue: Double? = null,
    val plannedRepRange: RepRange? = null,
    val plannedTargetSnapshot: Double? = null,
    /**
     * ROM de la serie, de 10 a 100 %, solo si el ejercicio lo registra (`Exercise.trackRom`). Pulido v1 (15): solo se anota y se muestra
     * («120 × 4 · ROM 80 %»); no excluye la serie de récords ni de la progresión. Los registros anteriores no lo traen (nulo).
     */
    val romPercent: Int? = null,
    /** Planned RPE-equivalent intensity preserved for post-edit homologation replay (P1-05). */
    val plannedIntensity: Double? = null,
)

@Serializable
data class GlobalPerformanceStateV3(
    val globalKey: String,
    val ewma: Double = 0.0,
    val mean: Double = 0.0,
    val variance: Double = 0.0,
    val bestScore: Double = 0.0,
    val sampleCount: Int = 0,
    val recentScores: List<Double> = emptyList(),
    val lastUpdatedAtIso: String? = null,
)

@Serializable
data class HomologatedPerformanceResult(
    val contextKey: String,
    val globalKey: String,
    val loadMode: LoadModeV2,
    val unitMode: UnitModeV2,
    val plannedTarget: Double? = null,
    val actualValue: Double,
    val actualIntensity: Double? = null,
    val debt: Double = 0.0,
    val failedSet: Boolean = false,
    val reachedFailure: Boolean = false,
    val amrapOverride: Boolean = false,
    val techniques: List<SetTechniqueV2> = emptyList(),
    val metricType: String,
    val metricValue: Double,
    val estimatedRm: Double? = null,
    val trm: Double? = null,
    val localPerformanceIndex: Double,
    val globalPerformanceIndex: Double,
    val contextPercentile: Double,
    val globalPercentile: Double,
    val contextEwma: Double,
    val contextStdDev: Double,
    val globalEwma: Double,
    val globalStdDev: Double,
    val isContextPr: Boolean,
    val isGlobalPr: Boolean,
    val historyColor: HistoryColorV2,
    val difficultySignal: DifficultySignalV2,
    val suggestedNextLoad: Double? = null,
    val suggestedTargetSeconds: Int? = null,
    val suggestionReason: String? = null,
    val augeEquivalentLoad: Double,
    val augeEquivalentReps: Int,
    val ermRangeMin: Double = 0.0,
    val ermRangeMax: Double = 0.0,
    val suggestedLoadMode: LoadModeV2? = null,
    /** Missing in persisted results from the old estimator. */
    val estimatorVersion: Int = 1,
)

@Serializable
data class SetEntryV2(
    val exerciseId: String,
    val exerciseDbId: String? = null,
    val canonicalExerciseId: String? = null,
    val setIndex: Int,
    val loadMode: LoadModeV2,
    val unitMode: UnitModeV2,
    val plannedTarget: Double? = null,
    val actualValue: Double,
    val loggedLoad: Double? = null,
    val bodyWeight: Double? = null,
    val plannedIntensity: Double? = null,
    val actualIntensity: Double? = null,
    val debt: Double = 0.0,
    val failedSet: Boolean = false,
    val reachedFailure: Boolean = false,
    val amrapOverride: Boolean = false,
    val techniques: List<SetTechniqueV2> = emptyList(),
    val tagId: String? = null,
    val setupId: String? = null,
    val machineBrand: String? = null,
    val contextKey: String,
    val timeProgressionStrategy: TimeProgressionStrategyV3 = TimeProgressionStrategyV3.LOAD_THEN_TIME,
    val barWeightKg: Double? = null,
    val rom: Int? = null,
    val assistedReps: Int? = null,
    val isFirstEvaluationInSession: Boolean = false,
    /** Full reps for capacity; actualValue may also credit partial work for fatigue. */
    val completedReps: Int? = null,
)

@Serializable
data class SetOutcomeV2(
    val contextKey: String,
    val loadMode: LoadModeV2,
    val unitMode: UnitModeV2,
    val plannedTarget: Double? = null,
    val actualValue: Double,
    val actualIntensity: Double? = null,
    val debt: Double = 0.0,
    val failedSet: Boolean = false,
    val reachedFailure: Boolean = false,
    val amrapOverride: Boolean = false,
    val techniques: List<SetTechniqueV2> = emptyList(),
    val metricType: String,
    val metricValue: Double,
    val estimatedRm: Double? = null,
    val trm: Double? = null,
    val globalPerformanceIndex: Double,
    val contextPercentile: Double,
    val globalPercentile: Double = 0.0,
    val contextEwma: Double,
    val contextStdDev: Double,
    val globalEwma: Double = 0.0,
    val globalStdDev: Double = 0.0,
    val isContextPr: Boolean,
    val isGlobalPr: Boolean = false,
    val historyColor: HistoryColorV2,
    val difficultySignal: DifficultySignalV2,
    val suggestedNextLoad: Double? = null,
    val suggestedTargetSeconds: Int? = null,
    val suggestionReason: String? = null,
    val augeEquivalentLoad: Double,
    val augeEquivalentReps: Int,
    val suggestedLoadMode: LoadModeV2? = null,
)

@Serializable
data class ContextPerformanceStateV2(
    val contextKey: String,
    val ewma: Double = 0.0,
    val mean: Double = 0.0,
    val variance: Double = 0.0,
    val bestScore: Double = 0.0,
    val sampleCount: Int = 0,
    val recentScores: List<Double> = emptyList(),
    val consecutiveGreenSessions: Int = 0,
    val lastSuggestedLoad: Double? = null,
    val lastUpdatedAtIso: String? = null,
)

@Serializable
data class ExerciseReplacementDecisionV2(
    val id: String,
    val programId: String,
    val sessionId: String,
    val macroIndex: Int,
    val mesoIndex: Int,
    val weekId: String,
    val sessionSlot: Int,
    val exerciseSlot: Int,
    val fromExerciseDbId: String,
    val toExerciseDbId: String,
    /** Exact v2 selections; ids are never re-resolved through aliases. */
    val fromCatalogRevision: String? = null,
    val fromDefinitionId: String? = null,
    val fromConfigurationId: String? = null,
    val toCatalogRevision: String? = null,
    val toDefinitionId: String? = null,
    val toConfigurationId: String? = null,
    val scope: ReplacementPersistenceScopeV2,
    val createdAtIso: String,
) {
    init {
        val fromIdentity = listOf(fromCatalogRevision, fromDefinitionId, fromConfigurationId)
        val toIdentity = listOf(toCatalogRevision, toDefinitionId, toConfigurationId)
        require(fromIdentity.all { it.isNullOrBlank() } || fromIdentity.all { !it.isNullOrBlank() }) {
            "from replacement identity must be complete or absent"
        }
        require(toIdentity.all { it.isNullOrBlank() } || toIdentity.all { !it.isNullOrBlank() }) {
            "to replacement identity must be complete or absent"
        }
    }
}

fun buildWorkoutContextKey(
    exerciseId: String,
    machineBrand: String?,
    tagId: String?,
    loadMode: LoadModeV2,
    unitMode: UnitModeV2,
    techSubTags: String? = null,
): String {
    val brandPart = machineBrand?.trim().orEmpty().ifBlank { "na" }
    val tagPart = tagId?.trim().orEmpty().ifBlank { "na" }
    val techPart = techSubTags?.takeIf { it.isNotBlank() } ?: "na"
    return listOf(
        exerciseId.trim().ifBlank { "unknown" },
        brandPart,
        tagPart,
        techPart,
        loadMode.name,
        unitMode.name,
    ).joinToString("|")
}

fun SetEntryV2.resolvedCanonicalExerciseId(): String =
    canonicalExerciseId?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        ?: (exerciseDbId ?: exerciseId).trim().lowercase().ifBlank { "unknown" }
