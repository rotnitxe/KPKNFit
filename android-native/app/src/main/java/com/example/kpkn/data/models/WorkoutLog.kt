package com.example.kpkn.data.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KeepGeneratedSerializer

@Serializable
data class WorkoutLog(
    val id: String,
    val programId: String,
    val sessionId: String,
    val sessionName: String,
    val date: String, // ISO-8601: "2025-03-23T10:00:00.000Z"
    val durationMinutes: Int,
    val completedExercises: List<CompletedExercise> = emptyList(),
    val fatigueLevel: Int? = null,         // Historical original declaration only; never session RPE or readiness.
    val discomforts: List<String> = emptyList(),
    val notes: String? = null,
    val totalVolume: Double = 0.0,         // kg × reps total
    /** Optional independent historical energy estimate; retired methods are purged at import/export. */
    val energySummary: SessionEnergySummary? = null,
    /** Specialized observations/results of this activity; never extra kcal or extra workouts. */
    val sportDocuments: List<com.example.kpkn.domain.multisport.tracking.SportTrackingDocument> = emptyList(),
    /** Optional original time precision; legacy rounded minutes are never expanded into fake seconds. */
    val actualDurationSeconds: Long? = null,
    val actualDurationSource: String? = null,
    val weekId: String? = null,
    val macroIndex: Int? = null,
    val mesoIndex: Int? = null,
    val clarityRating: Int? = null,        // 1–10: mental clarity / freshness
    val environmentTags: List<String> = emptyList(), // e.g. "gym", "casa", "cansado", "buen sueño"
    val stillPresentDiscomfortIds: List<String> = emptyList(),
    val planDeviations: List<PlanDeviation> = emptyList(), // deviations from planned session
    val exerciseTags: Map<String, String> = emptyMap(),    // exerciseId → tag name used this session
    val exerciseTagIds: Map<String, String> = emptyMap(),  // exerciseId → tag UUID used this session
    val exerciseNotes: Map<String, String> = emptyMap(),   // exerciseId → note
    val exercisePhotos: Map<String, List<String>> = emptyMap(), // exerciseId → local paths (max 2)
    val sessionMilestones: List<SessionMilestone> = emptyList(),
    val sessionNotes: String = "",
    /** Optional original discipline declaration; never inferred from a recovery model. */
    val recordedSportId: String? = null,
    val calibrationDecisions: List<CalibrationDecisionRecord> = emptyList(),
    val sessionSavedNotes: List<SessionSavedNote> = emptyList(),
    val sessionPhotos: List<String> = emptyList(),
    val sessionChecklist: List<SessionChecklistItem> = emptyList(),
    val contextualPerformanceStateV2: Map<String, ContextPerformanceStateV2> = emptyMap(),
    val globalPerformanceStateV3: Map<String, GlobalPerformanceStateV3> = emptyMap(),
    val contextProfilesV3: Map<String, WorkoutContextProfile> = emptyMap(),
    val replacementDecisionsV2: List<ExerciseReplacementDecisionV2> = emptyList(),
    val postExerciseReports: List<ExerciseDiscomfortReport> = emptyList(),
    val omittedExercises: List<OmittedExercise> = emptyList(),
    val scheduledDate: String? = null,
    val actualDate: String? = null,
    val scheduleDeltaDays: Int? = null,
    val programRunId: String? = null,
    val cycleNumber: Int? = null,
    val weekInstanceId: String? = null,
    /**
     * Si no es null, el log pertenece a un break calendarizado y no debe contar
     * para completar semanas/ciclos del run cíclico restaurado.
     */
    val calendarBreakId: String? = null,
    /** Optional explicit global effort report, with its original protocol; never inferred from sets. */
    val sessionEffortRpe: Double? = null,
    val sessionEffortProtocol: String? = null,
    val preparationReports: Map<String, PreparationReport> = emptyMap(),
    val recordedWarmupSets: Map<String, CompletedSet> = emptyMap(),
    val omittedSeries: Set<String> = emptySet(),
    val mediaSetBindings: Map<String, WorkoutSetExecutionRef> = emptyMap(),
    val legacyMediaInvalidatedExerciseIds: Set<String> = emptySet(),
    val variantProgress: Map<WeekVariant, com.example.kpkn.screens.workout.WorkoutVariantProgress> = emptyMap(),
)

@Serializable
data class OmittedExercise(
    val exerciseId: String,
    val exerciseName: String,
    val exerciseDbId: String? = null,
    val variantName: String? = null,
    val selectedAspects: Map<String, String>? = null,
    val effectiveMuscles: List<InvolvedMuscle>? = null,
)

@Serializable
enum class LimitingFactorCategory {
    MUSCLE,
    JOINT,
    MOVEMENT_WORK,
    CARDIO,
}

@Serializable
data class LimitingFactorReport(
    val id: String,
    val label: String,
    val category: LimitingFactorCategory,
    val linkedMuscleIds: List<String> = emptyList(),
    val linkedJointIds: List<String> = emptyList(),
    val autoLinkedCore: Boolean = false,
)

@Serializable
data class ExerciseDiscomfortReport(
    val exerciseId: String,
    val exerciseDbId: String? = null,
    val canonicalExerciseId: String? = null,
    val exerciseName: String,
    val technicalQuality: Int,
    val discomfortIds: List<String> = emptyList(),
    val notes: String? = null,
    val perceivedIntensityRpe: Double? = null,
    val perceivedFailure: Boolean = false,
    /** Serie tras la que se reportó la molestia; null en históricos anteriores a este campo. */
    val reportedAfterSetIndex: Int? = null,
    /** Factores limitantes reportados tras el ejercicio (músculo, articulación, trabajo de agarre/bracing o cardio). */
    val limitingFactors: List<LimitingFactorReport> = emptyList(),
)

@Serializable
data class PlanDeviation(
    val exerciseId: String,
    val exerciseName: String,
    val setIdx: Int,
    val type: PlanDeviationType,
    val detail: String,
)

@Serializable
enum class PlanDeviationType {
    WEIGHT_HIGH, WEIGHT_LOW,
    UNPLANNED_FAILURE, UNPLANNED_DROPSET, UNPLANNED_REST_PAUSE,
    REPS_HIGH, REPS_LOW,
    AMRAP_BELOW_MINIMUM,
}

@Serializable
data class CompletedExercise(
    val exerciseId: String,
    val exerciseName: String,
    val exerciseDbId: String? = null,  // AUGE: link to ExerciseDatabase for metrics
    val canonicalExerciseId: String? = null,
    val relativeToCanonicalExerciseId: String? = null,
    val variantName: String? = null,
    val selectedAspects: Map<String, String>? = null,
    val effectiveMuscles: List<InvolvedMuscle>? = null,
    val sets: List<CompletedSet> = emptyList(),
    val restTime: Int = 90,            // AUGE: rest interval in seconds for drain calc
    val supersetId: String? = null,
    val supersetExerciseCount: Int = 1,
    val supersetRounds: Int? = null,
    val supersetRestBetween: Int? = null,
    val supersetRestAfter: Int? = null,
    /** Immutable v2 selection and profile snapshot for completed history. */
    val catalogRevision: String? = null,
    val catalogDefinitionId: String? = null,
    val catalogConfigurationId: String? = null,
    val performanceProfileId: String? = null,
    val occurrenceId: String? = null,
    val resolvedProfileSnapshotJson: String? = null,
    /** Cardio snapshot required by AUGE/recovery; null preserves old strength logs. */
    val cardioDetails: CardioDetails? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@KeepGeneratedSerializer
@Serializable(with = CompletedSetSerializer::class)
data class CompletedSet(
    val id: String,
    val weight: Double = 0.0,
    val reps: Int = 0,
    val timeSeconds: Int? = null,
    val rpe: Double? = null,
    val rir: Int? = null,
    val isFailure: Boolean = false,
    val isFailedSet: Boolean = false,
    val failureReason: String? = null,
    val isPartial: Boolean = false,
    val partialReps: Int? = null,
    val dropSets: List<DropSetData> = emptyList(),
    val restPauses: List<RestPauseData> = emptyList(),
    val skipped: Boolean = false,
    val superSetWithExerciseId: String? = null,
    val supersetId: String? = null,
    val supersetRoundIndex: Int? = null,
    val restAfterKind: String? = null,
    val isWarmup: Boolean = false,
    val side: String? = null,      // "left" / "right" for unilateral
    val performanceMode: PerformanceMode? = null,
    val actualIntensityMode: IntensityMode? = null,
    val actualIntensityValue: Double? = null,
    val amrapPerformed: Boolean = false,
    /** null only in legacy logs without an explicit purpose; NONE records a live opt-out. */
    val purpose: SetPurpose? = null,
    val amrapMinimumReps: Int? = null,
    val amrapBelowMinimum: Boolean = false,
    val debt: Double = 0.0,
    val contextProfileId: String? = null,
    val tagId: String? = null,
    val tagName: String? = null,
    val subTagIds: List<String> = emptyList(),
    val setupProfileId: String? = null,
    val machineBrand: String? = null,
    val recordedPayloadV3: RecordedSetPayload? = null,
    val homologatedResultV3: HomologatedPerformanceResult? = null,
    val setOutcomeV2: SetOutcomeV2? = null,
    val rom: Int? = null,
    val recordedRomTarget: PlannedRomTarget? = null,
    val assistedReps: Int? = null,
    /** Cardio-only telemetry; null keeps strength logs compact and backward compatible. */
    val distanceKm: Double? = null,
    val avgHeartRate: Int? = null,
    val calories: Double? = null,
    val notes: String? = null,
    /** Seconds per completed GPS kilometre; empty keeps old strength/cardio logs valid. */
    val kmSplitPaces: List<Int> = emptyList(),
    /** Original local GPS evidence for this recorded cardio set. */
    val gpsTrack: com.example.kpkn.domain.cardio.GpsTrackSnapshot? = null,
    /** Original zero-based plan ordinal, independent of UUID and compacted history order. Null in legacy logs. */
    val setIndex: Int? = null,
    /** Original input and normalized kg; weight already stores the normalized load. */
    val loadMode: LoadModeV2? = null,
    val originalLoad: Double? = null,
    val contextKey: String? = null,
    val estimatorVersion: Int = 1,
    /** APRE S4 conservado como XRM de trabajo, separado de las capacidades 1RM/TM. */
    val apreXrm: ApreXrmCapture? = null,
    val sourceRef: WorkoutSetExecutionRef? = null,
    val techniqueStatus: RecordedTechniqueStatus? = null,
    val recordedAtMs: Long? = null,
)

/** null means a legacy log without evidence: only those logs may use positional fallback. */
fun CompletedSet.performedPurpose(): SetPurpose? = purpose ?: recordedPayloadV3?.purpose ?: when {
    amrapPerformed || recordedPayloadV3?.amrapPerformed == true ||
        setOutcomeV2?.amrapOverride == true || homologatedResultV3?.amrapOverride == true -> SetPurpose.AMRAP
    recordedPayloadV3 != null || setOutcomeV2 != null || homologatedResultV3 != null ||
        amrapMinimumReps != null || amrapBelowMinimum || setIndex != null -> SetPurpose.NONE
    else -> null
}

/** Opaque, stable identity for calibration: configuration, equipment/setup, load convention and side. */
fun buildRecordedSetContextKey(
    configurationId: String,
    performanceContextKey: String,
    setupProfileId: String?,
    side: String?,
    loadQuantityConvention: LoadQuantityConvention = LoadQuantityConvention.UNSPECIFIED,
): String = "set-v1|" + listOf(
    configurationId, performanceContextKey, setupProfileId.orEmpty(), side ?: "bilateral", loadQuantityConvention.name,
).joinToString("|") { "${it.length}:$it" }

/** Distance in kilometres, including strength observations saved before the km field was populated. */
val CompletedSet.resolvedDistanceKm: Double?
    get() = distanceKm ?: recordedPayloadV3
        ?.takeIf { it.unitMode == UnitModeV2.DISTANCE }
        ?.actualValue?.takeIf { it.isFinite() && it >= 0.0 }
        ?.div(1_000.0)

fun CompletedSet.effectiveRepEquivalent(): Double =
    reps.toDouble()

/** Per-exercise feedback captured during/after a set block. Lives in data so domain engines can use it. */
@Serializable
data class PostExerciseFeedback(
    val exerciseId: String,
    val exerciseDbId: String? = null,
    val canonicalExerciseId: String? = null,
    val exerciseName: String,
    val technicalQuality: Int,
    val discomfortIds: List<String> = emptyList(),
    val notes: String? = null,
    val perceivedIntensityRpe: Double? = null,
    val perceivedFailure: Boolean = false,
    /** Discomforts the athlete marked as still present (linked/previous). */
    val stillPresentDiscomfortIds: List<String> = emptyList(),
    val limitingFactors: List<LimitingFactorReport> = emptyList(),
)

/** Discomforts that should still affect later series. `"none"` means all resolved. */
fun PostExerciseFeedback.unresolvedDiscomfortIds(): List<String> {
    val reported = discomfortIds.filter { it.isNotBlank() && it != "none" }
    val stillRaw = stillPresentDiscomfortIds
    val still = stillRaw.filter { it.isNotBlank() && it != "none" }
    return when {
        stillRaw.any { it == "none" } -> emptyList()
        still.isNotEmpty() -> still
        stillRaw.isNotEmpty() -> emptyList()
        else -> reported
    }
}

fun unresolvedDiscomfortIdsFrom(
    feedbacks: Collection<PostExerciseFeedback>,
): List<String> = feedbacks.flatMap { it.unresolvedDiscomfortIds() }.distinct()

@Serializable
data class OngoingWorkoutState(
    val programId: String,
    val session: Session,
    val isPaused: Boolean = false,
    val startTime: Long,                   // epoch ms
    val activeExerciseId: String? = null,
    val activeSetId: String? = null,
    val activeSetIndex: Int = 0,
    val activeExerciseIndex: Int = 0,
    val activeStepKey: String? = null,
    val activeMode: WeekVariant = WeekVariant.A,
    val completedSets: Map<String, CompletedSet> = emptyMap(),
    val calibrationDecisions: List<CalibrationDecisionRecord> = emptyList(),
    val dynamicWeights: Map<String, Double> = emptyMap(),
    val loadSuggestionReasons: Map<String, String> = emptyMap(),
    val setDrafts: Map<String, com.example.kpkn.screens.workout.WorkoutSetDraft> = emptyMap(),
    val manualLoadOverrides: Map<String, Double> = emptyMap(),
    val editingSetKey: String? = null,
    val isCarpeDiem: Boolean = false,
    val macroIndex: Int? = null,
    val mesoIndex: Int? = null,
    val weekId: String? = null,
    val exerciseTags: Map<String, String> = emptyMap(), // exerciseId → active tag (legacy)
    val activeTags: Map<String, List<String>> = emptyMap(), // exerciseId → active main tag IDs
    val activeSubTags: Map<String, List<String>> = emptyMap(), // exerciseId → active sub-tag IDs (legacy)
    val activeSubTagsBySetKey: Map<String, List<String>> = emptyMap(), // setKey → active sub-tag IDs (#12)
    val userCreatedTags: Map<String, List<WorkoutTag>> = emptyMap(), // exerciseKey → tags for this exercise
    val contextProfilesV3: Map<String, WorkoutContextProfile> = emptyMap(),
    val activeContextProfileByExerciseId: Map<String, String> = emptyMap(),
    val skippedExerciseIds: Set<String> = emptySet(),
    val omittedSetKeys: Set<String> = emptySet(),
    val warmupCompletedExerciseIds: Set<String> = emptySet(),
    val mobilityCompletedExerciseIds: Set<String> = emptySet(),
    /** Stable keys for legacy total mobility blocks; focused checklists use series keys. */
    val mobilityTotalCompletedStepKeys: Set<String> = emptySet(),
    val mobilityTotalTimerState: MobilityTotalTimerState? = null,
    val cardioTimerState: CardioTimerState? = null,
    val preparationReports: Map<String, com.example.kpkn.screens.workout.PreparationReport> = emptyMap(),
    val readinessNeuralOverride: Int? = null,
    val readinessMuscularOverride: Int? = null,
    val readinessSpinalOverride: Int? = null,
    val readinessMuscleOverrides: Map<String, Int> = emptyMap(),
    /** One-shot preparation sheet for a newly confirmed live execution. */
    val automaticReadinessPending: Boolean = false,
    val restModalState: com.example.kpkn.screens.workout.WorkoutRestModalState? = null,
    val persistedLoadModeBySet: Map<String, LoadModeV2> = emptyMap(),
    val persistedLoadModeByExercise: Map<String, LoadModeV2> = emptyMap(),
    val customTargetDurationMinutes: Int? = null,
    val pacingAlertMode: String = "final", // off | final | soft | strict
    val localBudgetStartedAtMs: Map<String, Long> = emptyMap(),
    val exerciseNotes: Map<String, String> = emptyMap(),
    val exercisePhotos: Map<String, List<String>> = emptyMap(),
    val sessionMilestones: List<SessionMilestone> = emptyList(),
    val sessionNotes: String = "",
    /** Optional original discipline declaration; never inferred from a recovery model. */
    val recordedSportId: String? = null,
    val sessionSavedNotes: List<SessionSavedNote> = emptyList(),
    val plannedSessionBaseline: Session? = null,
    val sessionPhotos: List<String> = emptyList(),
    val sessionChecklist: List<SessionChecklistItem> = emptyList(),
    val voiceTimedSet: VoiceTimedSetState? = null,
    val voiceExerciseQueue: List<String> = emptyList(),
    val voicePendingFeedbackExerciseIds: Set<String> = emptySet(),
    val postExerciseFeedbackByExerciseId: Map<String, PostExerciseFeedback> = emptyMap(),
    val planDeviations: List<PlanDeviation> = emptyList(),
    val showFinishSheet: Boolean = false,
    val finishResumeSnapshot: com.example.kpkn.screens.workout.FinishResumeSnapshot? = null,
    val godModeUndoStack: List<com.example.kpkn.screens.workout.GodModeUndoSnapshot> = emptyList(),
    val pendingVolumeAdvances: List<MuscleAdvance> = emptyList(),
    val showVolumeAdvanceModal: Boolean = false,
    val volumeAdvanceHandled: Boolean = false,
    val archivedCompletedExercises: List<CompletedExercise> = emptyList(),
    val logAlreadyWrittenId: String? = null,
    val mediaSetBindings: Map<String, WorkoutSetExecutionRef> = emptyMap(),
    val legacyMediaInvalidatedExerciseIds: Set<String> = emptySet(),
    val variantProgress: Map<WeekVariant, com.example.kpkn.screens.workout.WorkoutVariantProgress> = emptyMap(),
    val pendingStructuralChanges: List<com.example.kpkn.screens.workout.PendingStructuralChange> = emptyList(),
)

fun OngoingWorkoutState.sameOngoingIdentity(programId: String, sessionId: String): Boolean =
    this.programId == programId && session.id == sessionId

@Serializable
data class MobilityTotalTimerState(
    val stepKey: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val isRunning: Boolean = false,
    val updatedAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
)

@Serializable
enum class CardioExecutionStatus {
    READY,
    RUNNING,
    PAUSED,
    AWAITING_CONFIRMATION,
    RECORDED,
}

/** Persistent live-cardio timer. The state survives recomposition, background and process death. */
@Serializable
data class CardioTimerState(
    val exerciseId: String,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val elapsedSeconds: Int = 0,
    val status: CardioExecutionStatus = CardioExecutionStatus.READY,
    val updatedAtMs: Long = 0L,
    val distanceKm: Double? = null,
    val averageHeartRate: Int? = null,
    val lastInfoAnnouncedAtMs: Long = 0L,
    val endsAtMs: Long = 0L,
    val executionStartedAtMs: Long = 0L,
    val setId: String? = null,
    val gpsBlockIndex: Int? = null,
    val gpsBlockStartMeters: Double? = null,
)

@Serializable
data class VoiceTimedSetState(
    val exerciseId: String,
    val setIndex: Int,
    val targetSeconds: Int,
    val elapsedSeconds: Int = 0,
    val isRunning: Boolean = false,
    val targetAnnounced: Boolean = false,
)

@Serializable
data class SessionMilestone(
    val id: String,
    val exerciseId: String,
    val exerciseName: String,
    val kind: String,
    val label: String,
    val value: Double,
    val detail: String? = null,
    val createdAtIso: String = "",
)

@Serializable
data class SessionSavedNote(
    val id: String,
    val text: String,
    val createdAtIso: String = "",
)

@Serializable
data class SessionChecklistItem(
    val id: String,
    val text: String,
    val done: Boolean = false,
)

/** Summary card data for the Home screen "Sesión de hoy" */
data class TodaySessionItem(
    val session: Session,
    val program: Program,
    val location: SessionLocation,
    val isCompleted: Boolean,
    val dayOfWeek: Int,
    val log: WorkoutLog? = null,
    val isOngoing: Boolean = false,
    val isToday: Boolean = false,
)

data class SessionLocation(
    val macroIndex: Int,
    val mesoIndex: Int,
    val weekId: String,
)

@Serializable
data class ActiveProgramState(
    val programId: String,
    val status: ProgramStatus = ProgramStatus.ACTIVE,
    val currentMacrocycleIndex: Int = 0,
    val currentBlockIndex: Int = 0,
    val currentMesocycleIndex: Int = 0,
    val currentWeekId: String = "",
    val currentMacrocycleId: String? = null,
    val currentBlockId: String? = null,
    val currentMesocycleId: String? = null,
    val currentWeekInstanceId: String? = null,
    val currentCycleNumber: Int? = null,
    val programRunId: String? = null,
)

@Suppress("unused")
enum class ProgramStatus { ACTIVE, PAUSED, COMPLETED }
