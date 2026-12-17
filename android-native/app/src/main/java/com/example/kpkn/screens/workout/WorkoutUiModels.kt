package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.*
import com.example.kpkn.domain.exercises.resolvedCanonicalExerciseId
import com.example.kpkn.services.workout.VoiceSessionState
import com.example.kpkn.screens.sessioneditor.CatalogSupersetConfig
import com.example.kpkn.domain.relator.RelatorProgressionContext
import kotlinx.serialization.Serializable
import java.util.UUID

/** Molestia repetida ≥N sesiones en el mismo ejercicio/patrón. */
data class PersistentDiscomfortHit(
    val id: String,
    val label: String,
)

data class PendingReplacementPersistencePrompt(
    val exerciseId: String,
    val replacement: ExerciseMuscleInfo,
    val sourceExerciseDbId: String,
    val sourceExerciseSlot: Int?,
    val fromCatalogRevision: String? = null,
    val fromCatalogDefinitionId: String? = null,
    val fromCatalogConfigurationId: String? = null,
    val sourceTarget: LiveExerciseSlotIdentity? = null,
    val sourceLogicalLineageId: String? = null,
    val activeMode: WeekVariant = WeekVariant.A,
    val selectedAspects: Map<String, String>? = null,
    val variantName: String? = null,
    val variantGroupId: String? = null,
    val variantGroupName: String? = null,
    val operationId: String = UUID.randomUUID().toString(),
)

/** Identity of one exercise occurrence; recipe day/slot disambiguates repeated canonical exercises. */
@Serializable
data class LiveExerciseSlotIdentity(
    val exerciseId: String,
    val occurrenceId: String? = null,
    val recipeDayId: String? = null,
    val recipeSlotId: String? = null,
    val catalogConfigurationId: String? = null,
    val canonicalExerciseKey: String? = null,
    val exerciseSlotIndex: Int? = null,
    val occurrenceOrdinalOfCanonical: Int? = null,
) {
    val hasStableRecipeSlot: Boolean
        get() = !recipeDayId.isNullOrBlank() && !recipeSlotId.isNullOrBlank()

    fun matches(candidate: Exercise): Boolean = when {
        hasStableRecipeSlot -> candidate.recipeDayId == recipeDayId && candidate.recipeSlotId == recipeSlotId
        !occurrenceId.isNullOrBlank() -> candidate.occurrenceId == occurrenceId
        else -> candidate.id == exerciseId
    }

    companion object {
        fun from(exercise: Exercise) = LiveExerciseSlotIdentity(
            exerciseId = exercise.id,
            occurrenceId = exercise.occurrenceId,
            recipeDayId = exercise.recipeDayId,
            recipeSlotId = exercise.recipeSlotId,
            catalogConfigurationId = exercise.catalogConfigurationId?.takeIf { it.isNotBlank() },
            canonicalExerciseKey = exercise.resolvedCanonicalExerciseId().takeIf { it.isNotBlank() },
        )

        fun from(exercise: Exercise, modeSession: Session?): LiveExerciseSlotIdentity {
            val all = modeSession?.allExercises().orEmpty()
            val slotIdx = all.indexOfFirst { it.id == exercise.id }.takeIf { it >= 0 }
            val configId = exercise.catalogConfigurationId?.takeIf { it.isNotBlank() }
            val canonicalKey = exercise.resolvedCanonicalExerciseId().takeIf { it.isNotBlank() }
            val ordinal = if (slotIdx != null) {
                val matchingBeforeAndAt = all.take(slotIdx + 1).count { candidate ->
                    when {
                        configId != null && !candidate.catalogConfigurationId.isNullOrBlank() ->
                            candidate.catalogConfigurationId == configId
                        canonicalKey != null ->
                            candidate.resolvedCanonicalExerciseId().equals(canonicalKey, ignoreCase = true)
                        else -> candidate.id == exercise.id
                    }
                }
                (matchingBeforeAndAt - 1).takeIf { it >= 0 }
            } else null
            return LiveExerciseSlotIdentity(
                exerciseId = exercise.id,
                occurrenceId = exercise.occurrenceId,
                recipeDayId = exercise.recipeDayId,
                recipeSlotId = exercise.recipeSlotId,
                catalogConfigurationId = configId,
                canonicalExerciseKey = canonicalKey,
                exerciseSlotIndex = slotIdx,
                occurrenceOrdinalOfCanonical = ordinal,
            )
        }
    }
}

/** Explicit projection of fields that define a planned set, excluding execution state and recorded feedback. */
@Serializable
data class SetPrescriptionSnapshot(
    val targetReps: Int?,
    val targetRepsRange: RepRange?,
    val targetDuration: Int?,
    val targetRPE: Double?,
    val targetRIR: Int?,
    val intensityMode: IntensityMode?,
    val targetPercentageRM: Double?,
    val weight: Double?,
    val advancedTechnique: String?,
    val purpose: SetPurpose,
    val amrapMinimumReps: Int?,
    val calibrationScope: CalibrationScope?,
    val isDropSet: Boolean,
    val isRestPause: Boolean,
    val dropSets: List<DropSetData>,
    val restPauses: List<RestPauseData>,
    val performanceMode: PerformanceMode?,
    val loadModeV2: LoadModeV2?,
    val unitModeV2: UnitModeV2?,
    val plannedTargetV2: Double?,
    val timeProgressionStrategyV3: TimeProgressionStrategyV3,
    val isTopSet: Boolean,
    val isFailure: Boolean = false,
    val loadBasis: com.example.kpkn.data.protocols.LoadBasis?,
    val loadQuantityConvention: LoadQuantityConvention,
    val leftTarget: UnilateralTarget?,
    val rightTarget: UnilateralTarget?,
    val manualLoadRequiredSides: Set<String>,
    val restAfterSeconds: Int?,
    val plannedIntensityTechniques: List<PlannedTechnique>,
    val subTagIds: List<String> = emptyList(),
    val plannedRom: PlannedRomTarget? = null,
    val isIneffective: Boolean = false,
) {
    companion object {
        fun from(set: ExerciseSet) = SetPrescriptionSnapshot(
            targetReps = set.targetReps,
            targetRepsRange = set.targetRepsRange,
            targetDuration = set.targetDuration,
            targetRPE = set.targetRPE,
            targetRIR = set.targetRIR,
            intensityMode = set.intensityMode,
            targetPercentageRM = set.targetPercentageRM,
            weight = set.weight,
            advancedTechnique = set.advancedTechnique,
            purpose = set.purpose,
            amrapMinimumReps = set.amrapMinimumReps,
            calibrationScope = set.calibrationScope,
            isDropSet = set.isDropSet,
            isRestPause = set.isRestPause,
            dropSets = set.dropSets,
            restPauses = set.restPauses,
            performanceMode = set.performanceMode,
            loadModeV2 = set.loadModeV2,
            unitModeV2 = set.unitModeV2,
            plannedTargetV2 = set.plannedTargetV2,
            timeProgressionStrategyV3 = set.timeProgressionStrategyV3,
            isTopSet = set.isTopSet,
            isFailure = set.isFailure,
            loadBasis = set.loadBasis,
            loadQuantityConvention = set.loadQuantityConvention,
            leftTarget = set.leftTarget,
            rightTarget = set.rightTarget,
            manualLoadRequiredSides = set.manualLoadRequiredSides,
            restAfterSeconds = set.restAfterSeconds,
            plannedIntensityTechniques = set.plannedIntensityTechniques,
            subTagIds = set.subTagIds,
            plannedRom = set.plannedRom,
            isIneffective = set.isIneffective,
        )
    }
}

@Serializable
data class ExerciseLevelPrescriptionSnapshot(
    val restTime: Int? = null,
    val trainingMode: TrainingMode = TrainingMode.REPS,
    val isUnilateral: Boolean = false,
    val unilateralMode: UnilateralMode = UnilateralMode.BILATERAL,
    val unilateralSideOrder: UnilateralSideOrder = UnilateralSideOrder.LEFT_RIGHT,
    val unilateralIntensityMode: UnilateralIntensityMode = UnilateralIntensityMode.SHARED,
    val restBetweenSidesSeconds: Int? = null,
    val targetDurationMinutes: Int? = null,
    val trackRom: Boolean = false,
    val plannedRom: PlannedRomTarget? = null,
    val targetSessionGoal: String? = null,
    val isStarTarget: Boolean = false,
    val workoutTagId: String? = null,
    val smartLoadBasis: SmartLoadBasis? = null,
    val reference1RM: Double? = null,
    val referenceTrainingMax: Double? = null,
    val prFor1RM: PrReference? = null,
    val customUnit: String? = null,
    val goal1RM: Double? = null,
    val goalPr: PrReference? = null,
    val loadQuantityConvention: LoadQuantityConvention = LoadQuantityConvention.UNSPECIFIED,
    val loadReference: com.example.kpkn.data.protocols.PlanLoadReference? = null,
    val apreBlock: ApreBlockReference? = null,
    val warmupSets: List<WarmupSetDefinition> = emptyList(),
    val mobilitySeries: List<MobilitySeries> = emptyList(),
    val mobilityConfig: MobilityConfig? = null,
    val name: String? = null,
    val catalogDefinitionId: String? = null,
    val cardioDetails: CardioDetails? = null,
) {
    companion object {
        fun from(exercise: Exercise) = ExerciseLevelPrescriptionSnapshot(
            restTime = exercise.restTime,
            trainingMode = exercise.trainingMode,
            isUnilateral = exercise.isUnilateral,
            unilateralMode = exercise.unilateralMode,
            unilateralSideOrder = exercise.unilateralSideOrder,
            unilateralIntensityMode = exercise.unilateralIntensityMode,
            restBetweenSidesSeconds = exercise.restBetweenSidesSeconds,
            targetDurationMinutes = exercise.targetDurationMinutes,
            trackRom = exercise.trackRom,
            plannedRom = exercise.plannedRom,
            targetSessionGoal = exercise.targetSessionGoal,
            isStarTarget = exercise.isStarTarget,
            workoutTagId = exercise.workoutTagId,
            smartLoadBasis = exercise.smartLoadBasis,
            reference1RM = exercise.reference1RM,
            referenceTrainingMax = exercise.referenceTrainingMax,
            prFor1RM = exercise.prFor1RM,
            customUnit = exercise.customUnit,
            goal1RM = exercise.goal1RM,
            goalPr = exercise.goalPr,
            loadQuantityConvention = exercise.loadQuantityConvention,
            loadReference = exercise.loadReference,
            apreBlock = exercise.apreBlock,
            warmupSets = exercise.warmupSets,
            mobilitySeries = exercise.mobilitySeries,
            mobilityConfig = exercise.mobilityConfig,
            name = exercise.name,
            catalogDefinitionId = exercise.catalogDefinitionId,
            cardioDetails = exercise.cardioDetails,
        )
    }
}

@Serializable
data class PrescriptionSetDelta(
    val setOrdinal: Int,
    val targetSetId: String,
    val before: SetPrescriptionSnapshot,
    val after: SetPrescriptionSnapshot,
    val targetPlannedSlotId: String? = null,
)

@Serializable
data class PrescriptionSetAddition(
    val setOrdinal: Int,
    val sourceSetId: String,
    val plannedSlotId: String?,
    val prescription: SetPrescriptionSnapshot,
    /** Stable predecessor in the edited live order; future occurrences may have a different set order. */
    val afterPlannedSlotId: String? = null,
    val insertAtStart: Boolean = false,
)

@Serializable
data class PrescriptionSetRemoval(
    val sourceSetId: String,
    val plannedSlotId: String?,
    val sourceSetOrdinal: Int? = null,
)

@Serializable
sealed class PendingStructuralChange {
    abstract val operationId: String

    @Serializable
    data class AddSet(
        val exerciseId: String,
        val exerciseName: String,
        val exerciseSlot: Int? = null,
        val exerciseCanonicalKey: String? = null,
        val targetExercise: LiveExerciseSlotIdentity? = null,
        val newSetId: String = UUID.randomUUID().toString(),
        /** Stable planned slot shared by the source and future occurrences. */
        val plannedSlotId: String? = null,
        /** Position and stable predecessor in the edited source order; futures can order slots differently. */
        val sourceSetOrdinal: Int? = null,
        val afterPlannedSlotId: String? = null,
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
    @Serializable
    data class AddExercise(
        val afterExerciseId: String,
        val newExerciseId: String,
        val newExerciseName: String,
        val afterExerciseSlot: Int? = null,
        val afterExerciseCanonicalKey: String? = null,
        val afterExerciseTarget: LiveExerciseSlotIdentity? = null,
        val newExerciseTemplate: Exercise? = null,
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
    @Serializable
    data class AddExercises(
        val afterExerciseId: String?,
        val newExerciseIds: List<String>,
        val newExerciseNames: List<String>,
        val newExerciseTemplates: List<Exercise> = emptyList(),
        val afterExerciseTarget: LiveExerciseSlotIdentity? = null,
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
    /** One logical persistence payload for a catalog-created live superserie. */
    @Serializable
    data class AddSuperset(
        val groupId: String,
        val afterExerciseId: String?,
        val newExerciseIds: List<String>,
        val newExerciseNames: List<String>,
        val supersetConfig: CatalogSupersetConfig,
        val group: SupersetGroup,
        /** Variant in which the live mutation was created (A/B/C). */
        val activeMode: WeekVariant = WeekVariant.A,
        val exerciseTargets: Map<String, LiveExerciseSlotIdentity> = emptyMap(),
        val afterExerciseTarget: LiveExerciseSlotIdentity? = null,
        val addedExercises: List<Exercise> = emptyList(),
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
    @Serializable
    data class ReorderExercises(
        val orderedExerciseIds: List<String>,
        val originalPartMap: Map<String, String>,
        val isGlobal: Boolean,
        val orderedExerciseCanonicalKeys: List<String> = emptyList(),
        val orderedExercisePartKeys: List<String?> = emptyList(),
        val orderedExerciseTargets: List<LiveExerciseSlotIdentity> = emptyList(),
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
    @Serializable
    data class RemoveSet(
        val exerciseId: String,
        val exerciseName: String,
        val setIndex: Int,
        val targetSetId: String? = null,
        /** Future occurrences are mapped by this stable slot, never by [setIndex]. */
        val plannedSlotId: String? = null,
        val exerciseSlot: Int? = null,
        val exerciseCanonicalKey: String? = null,
        val targetExercise: LiveExerciseSlotIdentity? = null,
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
    @Serializable
    data class RemoveExercise(
        val exerciseId: String,
        val exerciseName: String,
        val exerciseSlot: Int? = null,
        val exerciseCanonicalKey: String? = null,
        val targetExercise: LiveExerciseSlotIdentity? = null,
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
    @Serializable
    data class RemoveExercises(
        val exerciseIds: List<String>,
        val exerciseNames: List<String>,
        val targetExercises: List<LiveExerciseSlotIdentity> = emptyList(),
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
    @Serializable
    data class DissolveSuperset(
        val groupId: String,
        val exerciseNames: List<String>,
        val targetExercises: List<LiveExerciseSlotIdentity> = emptyList(),
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
    @Serializable
    data class SetExerciseRom(
        val exerciseId: String,
        val trackRom: Boolean,
        val plannedRom: com.example.kpkn.data.models.PlannedRomTarget? = null,
        val targetExercise: LiveExerciseSlotIdentity? = null,
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
    @Serializable
    data class SetSessionTargetDuration(
        val targetDurationMinutes: Int?,
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
    @Serializable
    data class UpdateExercisePrescription(
        val exerciseId: String,
        val exerciseName: String,
        val targetExercise: LiveExerciseSlotIdentity,
        val setDeltas: List<PrescriptionSetDelta>,
        val activeMode: WeekVariant,
        val sourceLogicalLineageId: String?,
        val setAdditions: List<PrescriptionSetAddition> = emptyList(),
        val setRemovals: List<PrescriptionSetRemoval> = emptyList(),
        val exerciseBefore: ExerciseLevelPrescriptionSnapshot? = null,
        val exerciseAfter: ExerciseLevelPrescriptionSnapshot? = null,
        val setOrderIds: List<String> = emptyList(),
        val setOrderSlotIds: List<String> = emptyList(),
        override val operationId: String = UUID.randomUUID().toString(),
    ) : PendingStructuralChange()
}

@Serializable
data class FinishResumeSnapshot(
    val exerciseId: String? = null,
    val setId: String? = null,
    val side: String? = null,
    val activeStepKey: String? = null,
    val editingState: WorkoutEditingState? = null,
    val skippedExerciseIds: Set<String> = emptySet(),
    /** Session-only hidden working sets: key = "${exerciseId}_${setIdx}". */
    val omittedSetKeys: Set<String> = emptySet(),
    val lastRenderableStepKey: String? = null,
    /** Kept only as a fallback for snapshots created by older process state. */
    val currentExerciseIdx: Int = 0,
    val currentSetIdx: Int = 0,
    val finishOperationId: String? = null,
    val completionInstantIso: String? = null,
    val completedSetInputHash: String? = null,
)



data class PendingRestSuggestion(
    val plannedSeconds: Int,
    val adaptiveSeconds: Int,
    val exerciseName: String,
    val exerciseId: String,
    val lastSet: CompletedSet,
    val advancedFeedback: SetAdvancedFeedback?,
    val reason: String? = null,
)

enum class PacingAlertMode {
    OFF,
    FINAL,
    SOFT,
    STRICT,
    ;

    companion object {
        fun fromStored(raw: String?): PacingAlertMode = when (raw?.lowercase()) {
            "off" -> OFF
            "soft" -> SOFT
            "strict" -> STRICT
            else -> FINAL
        }
    }

    fun toStored(): String = name.lowercase()
}

@Serializable
data class WorkoutEditingState(
    val setKey: String,
    val exerciseId: String,
    val setIdx: Int,
    val side: String? = null,
)

data class CalibrationActionFailure(val decisionId: String, val message: String)

data class WorkoutUiState(
    val persistenceRevision: Long = 0L,
    /** In-process writer generation; never serialized into observations or Room. */
    val persistenceWriterGeneration: Long = 0L,
    val isStartingWorkout: Boolean = false,
    val isCancellingWorkout: Boolean = false,
    val wasCancelled: Boolean = false,
    val cancellationError: String? = null,
    val startPersistenceError: String? = null,
    /** La sesión no se pudo abrir (no está en el programa o falló la lectura): la pantalla enseña un error con salida, no una carga. */
    val sessionLoadFailed: Boolean = false,
    val session: Session? = null,
    val activeMode: WeekVariant = WeekVariant.A,
    val variantProgress: Map<WeekVariant, WorkoutVariantProgress> = emptyMap(),
    val programId: String = "",
    val weekId: String = "",
    val macroIndex: Int = 0,
    val mesoIndex: Int = 0,
    val currentExerciseIdx: Int = 0,
    val currentSetIdx: Int = 0,
    val activeStepKey: String? = null,
    // key = "${exerciseId}_${setIdx}" for bilateral, "${exerciseId}_${setIdx}_L/R" for unilateral
    val completedSets: Map<String, CompletedSet> = emptyMap(),
    val restTimerTotal: Int = 0,
    val isRestTimerRunning: Boolean = false,
    val showFinishSheet: Boolean = false,
    /** El resumen final se cerró sin guardar (LV4, 15): el cierre queda pendiente y la sesión enseña cómo volver a él. */
    val finishClosedPending: Boolean = false,
    val isFinishingWorkout: Boolean = false,
    val showPostExerciseSheet: Boolean = false,
    val postExerciseTargetIdx: Int = -1,      // exercise index for feedback
    val postExerciseFeedbackTarget: PostExerciseFeedbackTarget? = null,
    val pendingPostExerciseIdx: Int = -1,
    val pendingPostExerciseId: String? = null,
    val pendingPostExerciseTargetStepKey: String? = null,
    val setAdvancedFeedback: Map<String, SetAdvancedFeedback> = emptyMap(),
    val postExerciseFeedbackByExerciseId: Map<String, PostExerciseFeedback> = emptyMap(),
    val readinessMuscularOverride: Int? = null,
    val readinessNeuralOverride: Int? = null,
    val readinessSpinalOverride: Int? = null,
    val readinessMuscleOverrides: Map<String, Int> = emptyMap(),
    val automaticReadinessPending: Boolean = false,
    val skippedExerciseIds: Set<String> = emptySet(),
    /** Session-only hidden working sets: key = "${exerciseId}_${setIdx}". */
    val omittedSetKeys: Set<String> = emptySet(),
    val warmupCompletedExerciseIds: Set<String> = emptySet(),
    val mobilityCompletedExerciseIds: Set<String> = emptySet(),
    val mobilityTotalCompletedStepKeys: Set<String> = emptySet(),
    val mobilityTotalTimerState: MobilityTotalTimerState? = null,
    val cardioTimerState: CardioTimerState? = null,
    val preparationReports: Map<String, PreparationReport> = emptyMap(),
    val startTimeMs: Long = System.currentTimeMillis(),
    val isComplete: Boolean = false,
    val pendingVoiceDiagnosticExportName: String? = null,
    // Tanda 1: tags, history
    val exerciseTags: Map<String, String> = emptyMap(),   // exerciseId → active tag (legacy compat)
    val activeTagsByExercise: Map<String, List<String>> = emptyMap(), // exerciseId → active main tag IDs
    val activeSubTagsByExercise: Map<String, List<String>> = emptyMap(), // exerciseId → active sub-tag IDs (legacy)
    val activeSubTagsBySetKey: Map<String, List<String>> = emptyMap(), // setKey → active sub-tag IDs (#12)
    val userCreatedTags: Map<String, List<WorkoutTag>> = emptyMap(), // exerciseKey → all user-created tags
    val exerciseNotes: Map<String, String> = emptyMap(),
    val exercisePhotos: Map<String, List<String>> = emptyMap(),
    val sessionMilestones: List<SessionMilestone> = emptyList(),
    val sessionNotes: String = "",
    val recordedSportId: String? = null,
    val sessionSavedNotes: List<SessionSavedNote> = emptyList(),
    val sessionPhotos: List<String> = emptyList(),
    val sessionChecklist: List<SessionChecklistItem> = emptyList(),
    val showHistorySheet: Boolean = false,
    val historySheetExerciseDbId: String? = null,
    // Tanda 2: deviations
    val planDeviations: List<PlanDeviation> = emptyList(),
    val setJustLoggedKey: String? = null,
    val featureFlags: WorkoutFeatureFlags = WorkoutFeatureFlags(),
    val contextualPerformanceCache: Map<String, ContextPerformanceStateV2> = emptyMap(),
    val globalPerformanceCache: Map<String, GlobalPerformanceStateV3> = emptyMap(),
    val contextProfilesV3: Map<String, WorkoutContextProfile> = emptyMap(),
    val activeContextProfileByExerciseId: Map<String, String> = emptyMap(),
    val pendingReplacementPersistencePrompt: PendingReplacementPersistencePrompt? = null,
    val pendingStructuralPersistence: PendingStructuralChange? = null,
    val pendingRestSuggestion: PendingRestSuggestion? = null,
    val restModalState: WorkoutRestModalState? = null,
    val headerWidgets: WorkoutHeaderWidgets = WorkoutHeaderWidgets(),
    // V2 outcome del último set registrado — visible mientras el timer de descanso corre
    val lastSetOutcomeV2: SetOutcomeV2? = null,
    val lastHomologatedResultV3: HomologatedPerformanceResult? = null,
    // Auto-regulación: ajuste dinámico del peso objetivo del siguiente set.
    val currentAutoRegulation: SetAutoRegulation? = null,
    // Mensaje contextual basado en fatiga y recuperación.
    val imbalanceNotice: String? = null,
    val unilateralImbalance: com.example.kpkn.domain.workout.UnilateralImbalanceReport? = null,
    val setDrafts: Map<String, WorkoutSetDraft> = emptyMap(),
    val manualLoadOverrides: Map<String, Double> = emptyMap(),
    val calibrationDecisions: List<com.example.kpkn.data.models.CalibrationDecisionRecord> = emptyList(),
    val acceptedCalibrationReferences: List<com.example.kpkn.domain.calibration.AcceptedCalibrationReference> = emptyList(),
    val calibrationActionId: String? = null,
    val calibrationError: CalibrationActionFailure? = null,
    val loadSuggestions: Map<String, WorkoutLoadSuggestionUi> = emptyMap(),
    val loadSuggestionPulseTokens: Map<String, Long> = emptyMap(),
    val editingState: WorkoutEditingState? = null,
    val voiceUiState: WorkoutVoiceUiState = WorkoutVoiceUiState.Idle,
    val voiceSessionEnabled: Boolean = false,
    val voiceSessionState: VoiceSessionState = VoiceSessionState(),
    val showVoiceCaptureModeDialog: Boolean = false,
    val voiceFinalNotes: String? = null,
    val voiceFinalDiscomforts: List<String> = emptyList(),
    val voiceFinalAdditionalDiscomfortNote: String? = null,
    val voiceFinalConfirmTriggered: Boolean = false,
    // Aviso one-shot del guard P0 de sesión vacía (finish abortado sin series); la UI lo consume y limpia
    val emptyFinishGuardNotice: String? = null,
    // Aviso reintentable cuando el cierre no pudo esperar una grabación en curso.
    val finishWarning: String? = null,
    val workoutToastNotice: String? = null,
    val continuityTransitionTarget: WorkoutContinuityTransitionTarget? = null,
    val continuityFeedbackExerciseId: String? = null,
    // EMA de estrés acumulado en el mesociclo actual
    // sleepQuality (1-5) del último DailyWellbeingLog — para el sleep modifier de carga
    val sleepQuality: Int? = null,
    // Readiness por ejercicio calculado desde AUGE real
    // Readiness agregado por patrón de movimiento
    // Ajustes de carga aplicados por el usuario (solo sesión actual, en memoria)
    val liveEnergySummary: SessionEnergySummary? = null,
    val persistedLoadModeBySet: Map<String, LoadModeV2> = emptyMap(),
    val persistedLoadModeByExercise: Map<String, LoadModeV2> = emptyMap(),
    val previousSessionDiscomforts: List<String> = emptyList(),
    val showExecutionErrorDiscomfortSheet: Boolean = false,
    val targetDurationMinutes: Int? = null,
    val customTargetDurationMinutes: Int? = null,
    val pacingAlertMessage: String? = null,
    val recordingSetKey: String? = null,
    val coachPaceAlert: String? = null,
    val pacingAlertMode: PacingAlertMode = PacingAlertMode.FINAL,
    val localBudgetStartedAtMs: Map<String, Long> = emptyMap(),
    val pendingVolumeAdvances: List<MuscleAdvance> = emptyList(),
    val showVolumeAdvanceModal: Boolean = false,
    val volumeAdvanceHandled: Boolean = false,
    val isRestMinimized: Boolean = false,
    /** «Descanso cumplido» (LV6, F6): capa de interfaz que queda tras acabar el descanso. No se persiste. */
    val restOverrun: RestOverrun? = null,
    val pendingEditSheetExerciseId: String? = null,
    val voiceTimedSet: VoiceTimedSetState? = null,
    val voiceExerciseQueue: List<String> = emptyList(),
    val voicePendingFeedbackExerciseIds: Set<String> = emptySet(),
    val finishResumeSnapshot: FinishResumeSnapshot? = null,
    val finishSessionSaved: Boolean = false,
    // ── Modo Ultrarrápido + edición por serie ──────────────────────────────
    val ultraFastPreview: com.example.kpkn.domain.sessionassistant.UltraFastPreview? = null,
    val ultraFastApplied: Boolean = false,
    val ultraFastSnapshot: Session? = null,
    val ultraFastCompletedSetsSnapshot: Map<String, CompletedSet> = emptyMap(),
    val ultraFastSavedSeconds: Int = 0,
    val showUltraFastSheet: Boolean = false,
    val showShortenSessionSheet: Boolean = false,
    val ultraFastManualOverrides: Map<String, Boolean> = emptyMap(),
    val seriesTypeTarget: SeriesTypeTarget? = null,
    val godModeUndoStack: List<GodModeUndoSnapshot> = emptyList(),
    val plannedSessionBaseline: Session? = null,
    val pendingOngoingConflict: OngoingWorkoutState? = null,
    val pendingOngoingCorrupt: Boolean = false,
    val sessionMissingFromProgram: Boolean = false,
    val logAlreadyWrittenId: String? = null,
    val archivedCompletedExercises: List<CompletedExercise> = emptyList(),
    val mediaSetBindings: Map<String, WorkoutSetExecutionRef> = emptyMap(),
    val legacyMediaInvalidatedExerciseIds: Set<String> = emptySet(),
    /** Protocol / block / recipe context for Relator 2.0. Null = sesión suelta. */
    val livePlanContext: LivePlanContext? = null,
    /** Veredicto diario AUGE (`calculateDailyReadiness` vía snapshot). */
    /** Wellbeing de hoy (`getTodayWellbeing`), no solo sleepQuality del sheet. */
    val todayWellbeing: DailyWellbeingLog? = null,
    /** Último modo usado en el dock numérico en vivo (Deslizar ↔ Teclado). */
    val preferredInputDockMode: com.example.kpkn.domain.workout.LiveInputDockMode =
        com.example.kpkn.domain.workout.LiveInputDockMode.LENS,
    val exerciseEffortMetricOverrides: Map<String, IntensityMode> = emptyMap(),
    val pendingStructuralChanges: List<PendingStructuralChange> = emptyList(),
)

data class SeriesTypeTarget(
    val exerciseId: String,
    val fromSetIdx: Int,
    val toSetIdx: Int,
    val selectedSetIndices: Set<Int> = emptySet(),
)

@Serializable
data class GodModeUndoSnapshot(
    val label: String,
    val session: Session? = null,
    val skippedExerciseIds: Set<String> = emptySet(),
    val omittedSetKeys: Set<String> = emptySet(),
    val currentExerciseIdx: Int = 0,
    val currentSetIdx: Int = 0,
    val activeStepKey: String? = null,
    val completedSets: Map<String, CompletedSet> = emptyMap(),
    val setDrafts: Map<String, WorkoutSetDraft> = emptyMap(),
    val manualLoadOverrides: Map<String, Double> = emptyMap(),
    val activeMode: WeekVariant? = null,
    val pendingStructuralChangesCount: Int? = null,
)

fun godModeUndoStackAfterRevert(
    stack: List<GodModeUndoSnapshot>,
    index: Int,
): List<GodModeUndoSnapshot> {
    if (index !in stack.indices) return stack
    return stack.take(index)
}

/**
 * Plan/protocol slice copied into the live god-state so Relator 2.0 can speak
 * T1/AMRAP/semana de bloque without scanning [Program] from Compose.
 */
data class LivePlanContext(
    val sourceProtocolId: String? = null,
    val sourceProtocolName: String? = null,
    val mode: ProgramMode? = null,
    val trainingPhase: TrainingPhase? = null,
    val goals: ProgramGoals? = null,
    val autoregulationMode: AutoregulationMode = AutoregulationMode.OFF,
    val blockGoal: BlockGoal? = null,
    val blockProgressionScheme: BlockProgressionScheme? = null,
    val blockName: String? = null,
    val weekIndexInBlock: Int? = null,
    val weeksInBlock: Int? = null,
    val progression: com.example.kpkn.data.protocols.ProgressionRule? = null,
    val autoregulationHooks: List<com.example.kpkn.data.protocols.AutoregulationHook> = emptyList(),
    val progressionContext: RelatorProgressionContext? = null,
)

data class WorkoutSessionSummary(
    val durationMinutes: Int,
    val recordedSets: Int,
    val discomforts: List<String>,
    val isPlaceholder: Boolean = false,
)

data class WorkoutShareSnapshot(
    val totalVolume: Double,
    val totalSets: Int,
    val durationMinutes: Int,
    val bestEstimated1RM: Double?,
)
