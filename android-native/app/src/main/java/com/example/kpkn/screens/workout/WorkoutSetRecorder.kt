package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.SetPurpose
import com.example.kpkn.domain.workout.expectedSidesForSetIndex
import com.example.kpkn.domain.workout.isMyoReps
import com.example.kpkn.data.diagnostics.KpknDiagnosticLogger
import com.example.kpkn.data.exercises.resolveCatalogExerciseInfo
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.DifficultySignalV2
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.HistoryColorV2
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.RecordedSetPayload
import com.example.kpkn.data.models.RepRange
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.SetEntryV2
import com.example.kpkn.data.models.SetOutcomeV2
import com.example.kpkn.data.models.SetTechniqueV2
import com.example.kpkn.data.models.SubTagCategory
import com.example.kpkn.data.models.TimeProgressionStrategyV3
import com.example.kpkn.data.models.TrainingMode
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.WeekVariant
import com.example.kpkn.data.models.WorkoutContextProfile
import com.example.kpkn.data.models.buildWorkoutContextKey
import com.example.kpkn.data.models.isCardio
import com.example.kpkn.data.models.isEffectivelyUnilateral
import com.example.kpkn.data.models.supersetGroupRefOrLegacyId
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.domain.workout.LiveRom
import com.example.kpkn.domain.workout.WorkoutPerformanceHomologationEngine
import com.example.kpkn.domain.workout.WorkoutTagResolver
import com.example.kpkn.domain.workout.isStackedIntensityTechnique
import com.example.kpkn.domain.workout.isVolumeReplacedTechnique
import com.example.kpkn.domain.workout.scheduledTechniquePlan
import com.example.kpkn.domain.workout.resolveScheduledTechniqueExecution
import com.example.kpkn.domain.workout.ScheduledTechniqueDefaults
import com.example.kpkn.domain.workout.ScheduledTechniqueKind
import com.example.kpkn.domain.workout.isInlineEditorScheduledTechnique
import com.example.kpkn.domain.workout.nextDropInputLoad
import com.example.kpkn.domain.workout.techniqueScope
import com.example.kpkn.data.models.SessionEnergySummary
import com.example.kpkn.data.models.Settings
import com.example.kpkn.data.models.effectiveSupersetGroupFor
import com.example.kpkn.data.models.effectiveRepRange
import com.example.kpkn.data.models.resolveMuscleVolumeContribution
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Owns set-recording flow (V2/V3 homologation, state merge, rest/adaptive side-effects).
 * VM-specific navigation and persistence are injected via [Ports].
 */
class WorkoutSetRecorder(
    private val tryStartRecording: (String) -> Boolean,
    private val finishRecording: (String) -> Unit,
    private val evaluatedContextKeys: MutableSet<String>,
    private val repository: ProgramRepository,
    private val scope: CoroutineScope,
    private val getState: () -> WorkoutUiState,
    private val updateState: ((WorkoutUiState) -> WorkoutUiState) -> Unit,
    private val ports: Ports,
    private val prepareRecordedState: (WorkoutUiState) -> WorkoutUiState = { it },
) {
    interface Ports {
        fun visibleExercises(state: WorkoutUiState): List<Exercise>
        fun activeContextProfile(exerciseId: String): WorkoutContextProfile?
        fun inferUnitMode(exercise: Exercise, set: com.example.kpkn.data.models.ExerciseSet): UnitModeV2
        fun effectiveLoadModeForExercise(exercise: Exercise, setIdx: Int): LoadModeV2
        fun currentBodyWeight(): Double?
        fun canonicalExerciseKey(exercise: Exercise): String
        fun inferPlannedTarget(set: com.example.kpkn.data.models.ExerciseSet, unitMode: UnitModeV2): Double?
        fun inferPlannedIntensity(set: com.example.kpkn.data.models.ExerciseSet): Double?
        suspend fun evaluateSetEntryV3(entry: SetEntryV2): WorkoutPerformanceHomologationEngine.EvaluationResult
        suspend fun evaluateSetEntryV3(entry: SetEntryV2, actualIntensityMode: IntensityMode? = null): WorkoutPerformanceHomologationEngine.EvaluationResult =
            evaluateSetEntryV3(entry)
        fun workoutStepPositions(state: WorkoutUiState): List<WorkoutStep>
        fun computeImbalanceNotice(
            exercise: Exercise,
            setIdx: Int,
            completedSets: Map<String, CompletedSet>,
        ): String?
        fun clearDraftForSet(exerciseId: String, setIdx: Int, side: String?)
        fun persistLoadModeToProfile(exerciseId: String, loadMode: LoadModeV2)
        fun registerManualLoadOverride(exerciseId: String, setIdx: Int, side: String?, load: Double)
        /** Applies a scheduled technique's next-load prescription to the live card. */
        fun applyScheduledLoadOverride(exerciseId: String, setIdx: Int, side: String?, load: Double)
        fun refreshLoadSuggestions(state: WorkoutUiState, onlyExerciseId: String? = null)
        suspend fun persistOngoingStateAndAwait(snapshot: WorkoutUiState, onCommitted: () -> Unit): WorkoutPersistResult
        fun nextSet(stopRest: Boolean = true, expectedOriginExerciseId: String? = null)
        fun selectWorkoutStep(stepKey: String, preserveRest: Boolean = false)
        fun nextIncompleteStepAfter(state: WorkoutUiState): WorkoutStep?
        fun sessionForActiveMode(base: Session, mode: WeekVariant): Session
        fun adjustRestTimeForPace(baseSeconds: Int): Int
        fun startRestTimer(
            seconds: Int,
            advanceOnFinish: Boolean = false,
            lastSet: CompletedSet? = null,
            advancedFeedback: SetAdvancedFeedback? = null,
            kind: RestTimerKind = RestTimerKind.STANDARD,
        )
        fun checkPaceCoachAlert()
        fun onSetRecordedMilestone(exercise: Exercise, weight: Double, reps: Int)
        fun onRecordingRejected(message: String)
    }

    suspend fun record(
        weight: Double,
        value: Double,
        intensity: Double?,
        advanced: SetAdvancedFeedback = SetAdvancedFeedback(),
        loadMode: LoadModeV2? = null,
        unitMode: UnitModeV2? = null,
        bodyWeight: Double? = null,
        side: String? = null,
        tagId: String? = null,
        setupId: String? = null,
        machineBrand: String? = null,
        amrapOverride: Boolean = false,
        setIdxOverride: Int? = null,
        expectedExerciseId: String? = null,
        expectedSetIdx: Int? = null,
        expectedSide: String? = null,
        expectedSourceRef: com.example.kpkn.data.models.WorkoutSetExecutionRef? = null,
        expectedActiveTagIds: List<String>? = null,
    ): RecordSetResult {
        val state = getState()
        recordedObservationError(weight, value, bodyWeight, advanced, intensity)?.let { message ->
            ports.onRecordingRejected(message)
            return RecordSetResult.Rejected(message)
        }
        val allExercises = ports.visibleExercises(state)
        val exercise = allExercises.getOrNull(state.currentExerciseIdx)
        if (exercise == null) {
            ports.onRecordingRejected("No hay ejercicio activo para registrar.")
            return RecordSetResult.Rejected("No hay ejercicio activo para registrar.")
        }
        if (expectedActiveTagIds != null && state.activeTagsByExercise[exercise.id].orEmpty() != expectedActiveTagIds) {
            return RecordSetResult.Rejected("La etiqueta cambió. Reabre la serie para registrar en el contexto correcto.")
                .also { ports.onRecordingRejected(it.reason) }
        }
        val targetSetIdx = setIdxOverride ?: state.currentSetIdx
        if (targetSetIdx !in exercise.sets.indices || exercise.sets[targetSetIdx].isEmptySlot ||
            WorkoutStepRules.isSetOmitted(exercise.id, targetSetIdx, state.omittedSetKeys) ||
            expectedSourceRef?.let { it != executionRef(state, exercise, targetSetIdx, side) } == true) {
            return RecordSetResult.Rejected("La identidad de la serie cambió. Reabre su tarjeta.").also { ports.onRecordingRejected(it.reason) }
        }
        if (expectedExerciseId != null && expectedExerciseId != exercise.id) {
            ports.onRecordingRejected("El ejercicio cambió. Vuelve a la serie activa.")
            return RecordSetResult.Rejected("El ejercicio cambió. Vuelve a la serie activa.")
        }
        if (expectedSetIdx != null && expectedSetIdx != targetSetIdx) {
            ports.onRecordingRejected("La serie cambió. Vuelve a la serie activa.")
            return RecordSetResult.Rejected("La serie cambió. Vuelve a la serie activa.")
        }
        val initialSide = if (exercise.isEffectivelyUnilateral()) side ?: expectedSide ?: "left" else null
        if (exercise.isEffectivelyUnilateral() && expectedSide != null && expectedSide != initialSide) {
            ports.onRecordingRejected("Cambia al lado activo antes de registrar.")
            return RecordSetResult.Rejected("Cambia al lado activo antes de registrar.")
        }
        val recordingKey = buildCompletedSetKey(exercise.id, targetSetIdx, initialSide)
        val calibratorRecording = exercise.sets.getOrNull(targetSetIdx)?.purpose == SetPurpose.CALIBRATOR &&
            advanced.amrapOverride != false
        val requiresEffort = !exercise.isCardio && !advanced.isWarmup && !advanced.skipped && !calibratorRecording
        var report = if (requiresEffort) preserveExistingRecordingEffort(intensity, advanced, state.completedSets[recordingKey]) else advanced
        if (report.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN && report.techniqueProgress?.mainCapture == null) {
            val message = "No se pudo recuperar la principal de la técnica. Reabre su tarjeta."
            ports.onRecordingRejected(message)
            return RecordSetResult.Rejected(message)
        }
        if (state.completedSets[recordingKey]?.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN && report.techniqueStatus == null) {
            val message = "Termina o cierra la técnica antes de volver a registrar su principal."
            ports.onRecordingRejected(message)
            return RecordSetResult.Rejected(message)
        }
        // Pulido v1 (15): el ROM solo se anota si el ejercicio lo registra (`Exercise.trackRom`, la única verdad). Un ROM que la serie ya
        // traía registrado se conserva aunque el ejercicio haya dejado de medirlo: editar nunca borra un dato guardado.
        val recordedRom = LiveRom.recordable(exercise.trackRom, report.rom, state.completedSets[recordingKey]?.rom)
        val recordedRomTarget = if (exercise.trackRom) {
            report.recordedRomTarget ?: state.completedSets[recordingKey]?.recordedRomTarget
        } else {
            state.completedSets[recordingKey]?.recordedRomTarget
        }
        if (recordedRom != report.rom || recordedRomTarget != report.recordedRomTarget) {
            report = report.copy(rom = recordedRom, recordedRomTarget = recordedRomTarget)
        }
        if (requiresEffort) {
            recordingEffortError(intensity, report)?.let { message ->
                ports.onRecordingRejected(message)
                return RecordSetResult.Rejected(message)
            }
            report = normalizeRecordingEffort(intensity, report)
        }
        val techniqueDraftKey = workoutSetKey(exercise.id, targetSetIdx, initialSide)
        val fallbackTechniqueDraftKey = workoutSetKey(exercise.id, targetSetIdx)
        val hasPendingTechniqueProgress =
            state.setDrafts[techniqueDraftKey]?.techniqueProgress != null ||
                state.setDrafts[fallbackTechniqueDraftKey]?.techniqueProgress != null
        if (!tryStartRecording(recordingKey)) {
            ports.onRecordingRejected("Espera a que termine el registro anterior.")
            return RecordSetResult.Rejected("Espera a que termine el registro anterior.")
        }
        updateState { it.copy(recordingSetKey = recordingKey) }
        var durableResult: RecordSetResult? = null
        try {
            val locked = getState()
            val lockedExercise = ports.visibleExercises(locked).getOrNull(locked.currentExerciseIdx)
            if (locked.startTimeMs != state.startTimeMs || locked.activeMode != state.activeMode ||
                lockedExercise == null ||
                WorkoutStepRules.isSetOmitted(exercise.id, targetSetIdx, locked.omittedSetKeys) ||
                (expectedActiveTagIds != null && locked.activeTagsByExercise[exercise.id].orEmpty() != expectedActiveTagIds) ||
                executionRef(locked, lockedExercise, targetSetIdx, initialSide) != executionRef(state, exercise, targetSetIdx, initialSide)) {
                return RecordSetResult.Rejected("La serie cambió antes de guardar. Reabre su tarjeta.").also { ports.onRecordingRejected(it.reason) }
            }
        if (hasPendingTechniqueProgress && report.techniqueStatus != com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN) {
            val preflush = try {
                ports.persistOngoingStateAndAwait(state) {}
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ports.onRecordingRejected("No se pudo guardar el progreso de la técnica. Tus datos se conservan; reintenta.")
                return RecordSetResult.PersistenceFailed(error)
            }
            if (!preflush.succeeded) {
                val cause = (preflush as? WorkoutPersistResult.Failed)?.cause
                    ?: StaleWorkoutExecutionException()
                ports.onRecordingRejected("No se pudo guardar el progreso de la técnica. Tus datos se conservan; reintenta.")
                return RecordSetResult.PersistenceFailed(cause)
            }
        }
            val plannedSet = exercise.sets.getOrNull(targetSetIdx)
            val scheduledPlan = plannedSet?.scheduledTechniquePlan()
            val needsTechniqueRows = plannedSet?.isInlineEditorScheduledTechnique() == true || plannedSet?.isStackedIntensityTechnique() == true
            if (needsTechniqueRows && report.dropSets.isEmpty() && report.restPauses.isEmpty() &&
                report.techniqueStatus != com.example.kpkn.data.models.RecordedTechniqueStatus.SKIPPED &&
                report.techniqueStatus != com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN &&
                !report.isFailedSet && !report.executionError) {
                val message = "Registra las miniseries realizadas o termina explícitamente la técnica en su tarjeta."
                ports.onRecordingRejected(message)
                return RecordSetResult.Rejected(message)
            }
            val amrapActive = resolveAmrapActive(
                plannedSet = plannedSet,
                requestedOverride = amrapOverride,
                explicitOverride = report.amrapOverride,
                recordedSet = state.completedSets[recordingKey],
            )
            val performedPurpose = if (!amrapActive) SetPurpose.NONE else {
                state.completedSets[recordingKey]?.purpose?.takeIf { it.isAmrap }
                    ?: plannedSet?.purpose?.takeIf { it.isAmrap } ?: SetPurpose.AMRAP
            }
            val amrapMinimumReps = if (!amrapActive) null else {
                if (report.amrapMinimumOverridden || report.amrapMinimumReps != null) report.amrapMinimumReps
                else resolveAmrapMinimumReps(plannedSet, recordedSet = state.completedSets[recordingKey])
            }?.takeIf { it > 0 }
            val activeProfile = ports.activeContextProfile(exercise.id)

            val resolvedUnitMode = unitMode ?: plannedSet?.let { ports.inferUnitMode(exercise, it) } ?: UnitModeV2.REPS
            if (resolvedUnitMode in listOf(UnitModeV2.REPS, UnitModeV2.TIME) && (value > Int.MAX_VALUE || value % 1.0 != 0.0)) {
                return RecordSetResult.Rejected("Introduce repeticiones o segundos enteros.").also { ports.onRecordingRejected(it.reason) }
            }
            var resolvedLoadMode = loadMode ?: ports.effectiveLoadModeForExercise(exercise, targetSetIdx)
            if (resolvedLoadMode == LoadModeV2.LASTRE && weight <= 0.0) {
                resolvedLoadMode = LoadModeV2.BODYWEIGHT
            }
            val originalPayload = state.completedSets[recordingKey]?.recordedPayloadV3
            if (originalPayload != null && originalPayload.unitMode != resolvedUnitMode) {
                return RecordSetResult.Rejected("La ejecución registrada usa otra unidad. Conserva su unidad al corregirla.").also { ports.onRecordingRejected(it.reason) }
            }
            val resolvedBodyWeight = originalPayload?.bodyWeightSnapshot ?: bodyWeight ?: ports.currentBodyWeight()
            val activeTagIds = state.activeTagsByExercise[exercise.id].orEmpty()
            val activeTagObj = state.userCreatedTags.values.flatten().firstOrNull { it.id in activeTagIds }
                ?: state.userCreatedTags.values.flatten().firstOrNull {
                    WorkoutTagResolver.namesMatch(it.name, state.exerciseTags[exercise.id])
                }
            val resolvedTagId = when {
                !tagId.isNullOrBlank() && WorkoutTagResolver.isInternalId(tagId) -> tagId
                activeTagObj != null -> activeTagObj.id
                !activeProfile?.tagId.isNullOrBlank() && WorkoutTagResolver.isInternalId(activeProfile?.tagId) ->
                    activeProfile?.tagId
                else -> tagId ?: activeProfile?.tagId ?: state.exerciseTags[exercise.id]
            }
            val resolvedTagName = activeTagObj?.name
                ?: state.exerciseTags[exercise.id]
                ?: tagId?.takeUnless { WorkoutTagResolver.isInternalId(it) }
            val resolvedSubTagIds = state.activeSubTagsBySetKey[recordingKey]
                ?: plannedSet?.subTagIds.orEmpty()
            val resolvedSetupId = setupId ?: activeProfile?.setupProfileId ?: plannedSet?.defaultSetupProfileIdV3 ?: plannedSet?.setupId
            val resolvedMachineBrand = machineBrand ?: activeProfile?.machineBrand ?: plannedSet?.machineBrand
            val isUnilateralExercise = exercise.isEffectivelyUnilateral()
            val resolvedSide = if (isUnilateralExercise) initialSide else null
            val isFailedEntry = report.isFailedSet || report.executionError
            if (resolvedLoadMode != LoadModeV2.BODYWEIGHT && weight <= 0.0 && !isFailedEntry) {
                ports.onRecordingRejected("Carga inválida. Revisa el peso antes de registrar.")
                return RecordSetResult.Rejected("Carga inválida. Revisa el peso antes de registrar.")
            }
            val hasOnlyPartialReps = resolvedUnitMode == UnitModeV2.REPS && value == 0.0 &&
                (report.partialReps ?: 0) > 0
            val zeroRepCalibrator = calibratorRecording && resolvedUnitMode == UnitModeV2.REPS && value == 0.0 &&
                (report.reachedFailure || report.rir != null || intensity != null)
            if (resolvedUnitMode != UnitModeV2.TIME && value <= 0.0 && !isFailedEntry && !hasOnlyPartialReps && !zeroRepCalibrator) {
                ports.onRecordingRejected("Reps/tiempo inválidos. Revisa el valor antes de registrar.")
                return RecordSetResult.Rejected("Reps/tiempo inválidos. Revisa el valor antes de registrar.")
            }
            val actualValue = when (resolvedUnitMode) {
                UnitModeV2.TIME -> value.coerceAtLeast(0.0)
                UnitModeV2.REPS, UnitModeV2.DISTANCE, UnitModeV2.CUSTOM -> value.coerceAtLeast(0.0)
            }
            val logicalActualValue = actualValue
            val plannedTarget = if (amrapActive && resolvedUnitMode == UnitModeV2.REPS) amrapMinimumReps?.toDouble()
                else plannedSet?.let { ports.inferPlannedTarget(it, resolvedUnitMode) }
            val sideRepRange = when (resolvedSide) {
                "left" -> plannedSet?.leftTarget?.targetRepsRange
                    ?: plannedSet?.leftTarget?.targetReps?.takeIf { it > 0 }?.let { RepRange(it, it) }
                "right" -> plannedSet?.rightTarget?.targetRepsRange
                    ?: plannedSet?.rightTarget?.targetReps?.takeIf { it > 0 }?.let { RepRange(it, it) }
                else -> null
            }
            val plannedRepRange = sideRepRange ?: plannedSet?.effectiveRepRange()
                ?: plannedTarget?.toInt()?.takeIf { resolvedUnitMode == UnitModeV2.REPS && it > 0 }?.let { RepRange(it, it) }
            val debt = if (resolvedUnitMode == UnitModeV2.REPS && logicalActualValue >= 0) {
                evaluateRepRange(
                    actual = if (amrapActive) actualValue else logicalActualValue,
                    range = plannedRepRange,
                    amrapActive = amrapActive,
                    amrapMinimum = amrapMinimumReps,
                )?.debt ?: 0.0
            } else if (plannedTarget != null && logicalActualValue >= 0) {
                (plannedTarget - logicalActualValue).coerceAtLeast(0.0)
            } else {
                0.0
            }

            val techSubTags = state.userCreatedTags.values.flatten()
                .flatMap { tag -> tag.subTags.filter { it.id in resolvedSubTagIds && it.category in setOf(SubTagCategory.TECNICA, SubTagCategory.MARCA) } }
                .map { it.name.lowercase().replace(" ", "_") }
                .sorted()
                .joinToString("+")
                .ifBlank { null }
            val contextKey = buildWorkoutContextKey(
                exerciseId = ports.canonicalExerciseKey(exercise),
                machineBrand = resolvedMachineBrand,
                tagId = resolvedTagId,
                loadMode = resolvedLoadMode,
                unitMode = resolvedUnitMode,
                techSubTags = techSubTags,
            )

            val isFirstEvaluationInSession = contextKey !in evaluatedContextKeys

            val actualIntensityMode = report.actualIntensityMode ?: when {
                report.reachedFailure -> IntensityMode.FAILURE
                report.rir != null -> IntensityMode.RIR
                amrapActive -> IntensityMode.AMRAP
                intensity != null -> IntensityMode.RPE
                plannedSet?.isFailure == true || plannedSet?.intensityMode == IntensityMode.FAILURE -> IntensityMode.FAILURE
                // LOAD is the legacy marker used by %RM prescriptions, not
                // an effort report.  Keep RM unlabelled until the athlete
                // explicitly selects RPE/RIR/FALLO.
                else -> plannedSet?.intensityMode?.takeUnless {
                    it == IntensityMode.LOAD ||
                        (exercise.trainingMode == TrainingMode.RM && plannedSet.targetPercentageRM != null)
                }
            }
            val actualIntensityValue = report.actualIntensityValue ?: when (actualIntensityMode) {
                IntensityMode.RIR -> report.rir?.toDouble()
                IntensityMode.FAILURE -> null
                IntensityMode.AMRAP -> intensity
                else -> intensity
            }
            val actualReps = if (resolvedUnitMode == UnitModeV2.REPS) actualValue.toInt().coerceAtLeast(0) else 0
            val durationSeconds = if (resolvedUnitMode == UnitModeV2.TIME) {
                (report.timerElapsedSeconds ?: actualValue.toInt()).coerceAtLeast(0)
            } else {
                null
            }
            val techniques = buildList {
                if (report.dropSets.isNotEmpty()) add(SetTechniqueV2.DROP_SET)
                if (report.restPauses.isNotEmpty()) add(SetTechniqueV2.REST_PAUSE)
                if (report.isPartial) add(SetTechniqueV2.PARTIALS)
                if (report.reachedFailure) add(SetTechniqueV2.FAILURE)
                if (amrapActive) add(SetTechniqueV2.AMRAP)
            }
            val recordedPayload = RecordedSetPayload(
                actualValue = value,
                plannedRepRange = plannedRepRange,
                plannedTargetSnapshot = plannedTarget,
                contextProfileId = activeProfile?.id,
                exerciseId = exercise.id,
                exerciseDbId = ports.canonicalExerciseKey(exercise),
                side = resolvedSide,
                loadInputMode = resolvedLoadMode,
                unitMode = resolvedUnitMode,
                externalLoad = when (resolvedLoadMode) {
                    LoadModeV2.LOAD,
                    LoadModeV2.LASTRE,
                    -> weight.takeIf { it > 0.0 }

                    LoadModeV2.BODYWEIGHT,
                    LoadModeV2.ASSISTED -> null
                },
                assistedLoad = if (resolvedLoadMode == LoadModeV2.ASSISTED) weight.takeIf { it > 0.0 } else null,
                bodyWeightSnapshot = resolvedBodyWeight,
                completedReps = actualReps.takeIf { it > 0 || hasOnlyPartialReps || zeroRepCalibrator },
                partialReps = report.partialReps,
                durationSeconds = durationSeconds,
                actualIntensityMode = actualIntensityMode,
                actualIntensityValue = actualIntensityValue,
                techniques = techniques,
                failedSet = report.isFailedSet || report.executionError,
                reachedFailure = report.reachedFailure,
                amrapPerformed = amrapActive,
                purpose = performedPurpose,
                amrapMinimumReps = amrapMinimumReps,
                timerTargetSeconds = if (resolvedUnitMode == UnitModeV2.TIME) report.timerTargetSeconds ?: plannedSet?.targetDuration else null,
                timerElapsedSeconds = report.timerElapsedSeconds,
                failureReason = report.failureReason,
                executionError = report.executionError,
                skipped = report.skipped,
                superSetWithExerciseId = report.superSetWithExerciseId,
                intensityAdjusted = report.intensityAdjusted,
                romPercent = report.rom,
                plannedIntensity = plannedSet?.let { ports.inferPlannedIntensity(it) },
            )

            val resolvedBarWeightKg = if (!resolvedTagId.isNullOrBlank()) {
                com.example.kpkn.domain.workout.BaseLoadPolicy.resolvedFromProfile(activeProfile)
            } else {
                null
            }

            val entry = SetEntryV2(
                completedReps = actualReps.takeIf { resolvedUnitMode == UnitModeV2.REPS },
                exerciseId = exercise.id,
                exerciseDbId = ports.canonicalExerciseKey(exercise),
                canonicalExerciseId = ports.canonicalExerciseKey(exercise),
                setIndex = targetSetIdx,
                loadMode = resolvedLoadMode,
                unitMode = resolvedUnitMode,
                plannedTarget = plannedTarget,
                actualValue = logicalActualValue,
                loggedLoad = weight.takeIf { it > 0.0 },
                bodyWeight = resolvedBodyWeight,
                plannedIntensity = plannedSet?.let { ports.inferPlannedIntensity(it) },
                actualIntensity = actualIntensityValue,
                debt = debt,
                failedSet = report.isFailedSet || report.executionError,
                reachedFailure = report.reachedFailure,
                amrapOverride = amrapActive,
                techniques = techniques,
                tagId = resolvedTagId,
                setupId = resolvedSetupId,
                machineBrand = resolvedMachineBrand,
                contextKey = contextKey,
                timeProgressionStrategy = plannedSet?.timeProgressionStrategyV3 ?: TimeProgressionStrategyV3.LOAD_THEN_TIME,
                barWeightKg = resolvedBarWeightKg,
                rom = report.rom,
                assistedReps = report.assistedReps,
                isFirstEvaluationInSession = isFirstEvaluationInSession,
            )

            val evaluation = if (
                state.featureFlags.workoutV2Homologation ||
                state.featureFlags.workoutV2LoadModes ||
                state.featureFlags.workoutV3UnifiedFlow
            ) {
                scope.async(Dispatchers.Default) { ports.evaluateSetEntryV3(entry, actualIntensityMode) }.await()
            } else {
                null
            }
            val outcome = evaluation?.outcome ?: SetOutcomeV2(
                contextKey = contextKey,
                loadMode = resolvedLoadMode,
                unitMode = resolvedUnitMode,
                plannedTarget = plannedTarget,
                actualValue = logicalActualValue,
                actualIntensity = actualIntensityValue,
                debt = debt,
                failedSet = report.isFailedSet || report.executionError,
                reachedFailure = report.reachedFailure,
                amrapOverride = amrapActive,
                techniques = techniques,
                metricType = if (resolvedUnitMode == UnitModeV2.TIME) "TRM" else "ERM",
                metricValue = 0.0,
                estimatedRm = null,
                trm = null,
                globalPerformanceIndex = 50.0,
                contextPercentile = 50.0,
                contextEwma = 0.0,
                contextStdDev = 0.0,
                isContextPr = false,
                historyColor = HistoryColorV2.NEUTRAL,
                difficultySignal = DifficultySignalV2.MATCHED,
                suggestedNextLoad = null,
                suggestedTargetSeconds = null,
                suggestionReason = null,
                augeEquivalentLoad = WorkoutPerformanceHomologationEngine.computeNormalizedLoad(entry),
                augeEquivalentReps = logicalActualValue.roundToInt().coerceAtLeast(0),
            )

            val currentWorkoutStep = ports.workoutStepPositions(state).firstOrNull { step ->
                step.type == WorkoutStepType.WORKING_SET &&
                    step.exerciseId == exercise.id &&
                    step.setIndex == targetSetIdx &&
                    (resolvedSide == null || step.side == resolvedSide)
            }
            val amrapBelowMinimum = amrapActive &&
                amrapMinimumReps != null &&
                actualReps < amrapMinimumReps
            val recordedAfterAdvanced = applyAdvancedFeedback(
                base = (state.completedSets[recordingKey] ?: CompletedSet(id = UUID.randomUUID().toString())).copy(
                    recordedAtMs = if (recordingKey in state.completedSets) state.completedSets[recordingKey]?.recordedAtMs else System.currentTimeMillis(),
                    setIndex = targetSetIdx,
                    weight = when (resolvedLoadMode) {
                        LoadModeV2.BODYWEIGHT, LoadModeV2.ASSISTED -> 0.0
                        else -> weight
                    },
                    reps = actualReps,
                    timeSeconds = durationSeconds,
                    distanceKm = actualValue.takeIf { resolvedUnitMode == UnitModeV2.DISTANCE }?.div(1_000.0),
                    side = resolvedSide,
                    // RIR is stored in `rir`; never mirror it into the RPE
                    // field.  RM without explicit effort remains null.
                    rpe = if (actualIntensityMode == IntensityMode.RPE) {
                        actualIntensityValue ?: intensity
                    } else {
                        null
                    },
                    actualIntensityMode = actualIntensityMode,
                    actualIntensityValue = actualIntensityValue,
                    debt = outcome.debt,
                    contextProfileId = activeProfile?.id,
                    tagId = resolvedTagId,
                    tagName = resolvedTagName,
                    subTagIds = resolvedSubTagIds,
                    setupProfileId = resolvedSetupId,
                    machineBrand = resolvedMachineBrand,
                    supersetId = exercise.supersetGroupRefOrLegacyId(),
                    supersetRoundIndex = currentWorkoutStep?.supersetRoundIndex,
                    restAfterKind = currentWorkoutStep?.restAfterKind?.name,
                    recordedPayloadV3 = recordedPayload,
                    homologatedResultV3 = evaluation?.homologated,
                    setOutcomeV2 = outcome,
                    amrapPerformed = amrapActive,
                    purpose = performedPurpose,
                    amrapMinimumReps = amrapMinimumReps,
                    amrapBelowMinimum = amrapBelowMinimum,
                    loadMode = resolvedLoadMode,
                    originalLoad = when (resolvedLoadMode) {
                        LoadModeV2.BODYWEIGHT -> null
                        LoadModeV2.ASSISTED,
                        LoadModeV2.LOAD,
                        LoadModeV2.LASTRE,
                        -> weight.takeIf { it > 0.0 }
                    },
                    contextKey = com.example.kpkn.data.models.buildRecordedSetContextKey(
                        configurationId = exercise.catalogConfigurationId ?: ports.canonicalExerciseKey(exercise),
                        performanceContextKey = contextKey,
                        setupProfileId = resolvedSetupId,
                        side = resolvedSide,
                        loadQuantityConvention = plannedSet?.loadQuantityConvention
                            ?.takeUnless { it == com.example.kpkn.data.models.LoadQuantityConvention.UNSPECIFIED }
                            ?: exercise.loadQuantityConvention,
                    ),
                    estimatorVersion = com.example.kpkn.domain.calculations.CAPACITY_ESTIMATOR_VERSION,
                ),
                advanced = report,
            )
            val completedBeforeApre = recordedAfterAdvanced

            val resolvedTechniqueStatus = when {
                report.techniqueStatus != null -> report.techniqueStatus
                state.completedSets[recordingKey]?.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN ->
                    com.example.kpkn.data.models.RecordedTechniqueStatus.COMPLETED
                completedBeforeApre.dropSets.isNotEmpty() || completedBeforeApre.restPauses.isNotEmpty() ->
                    com.example.kpkn.data.models.RecordedTechniqueStatus.COMPLETED
                else -> null
            }
            val completedSet = preserveRecordingOrigin(state.completedSets[recordingKey], completedBeforeApre.copy(
                sourceRef = state.completedSets[recordingKey]?.sourceRef ?: executionRef(state, exercise, targetSetIdx, resolvedSide),
                techniqueStatus = resolvedTechniqueStatus,
                apreXrm = buildRecordedApreXrm(
                    state, exercise, targetSetIdx, completedBeforeApre, System.currentTimeMillis(),
                    repository.settings.value.resolvedEquipmentInventory(),
                    repository.settings.value,
                ),
            ))
            // La variante proviene de las mini-series ejecutadas, no se impone desde un plan que el reverso pudo cambiar.

            val key = buildCompletedSetKey(exercise.id, targetSetIdx, resolvedSide)
            val wasExistingSet = state.completedSets.containsKey(key)
            val existingSet = state.completedSets[key]
            val isOpenTechnique = completedSet.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN
            val advancesExecution = !wasExistingSet || existingSet?.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN
            if (existingSet != null && completedSetContentMatches(
                    existing = existingSet,
                    next = completedSet,
                    requestedNotes = report.notes,
                )
            ) {
                if (isOpenTechnique) {
                    if (state.setDrafts[key]?.techniqueProgress == report.techniqueProgress) return RecordSetResult.Updated(key)
                } else {
                    ports.onRecordingRejected("No hay cambios para actualizar.")
                    return RecordSetResult.Rejected("No hay cambios para actualizar.")
                }
            }
            val newDeviations = if (isOpenTechnique) emptyList() else plannedSet?.let {
                WorkoutPlanDeviationSupport.detect(
                    exerciseId = exercise.id,
                    exerciseName = displayWorkoutExerciseName(exercise),
                    setIdx = targetSetIdx,
                    plannedSet = it,
                    actualWeight = weight.coerceAtLeast(0.0),
                    actualReps = if (amrapActive && resolvedUnitMode == UnitModeV2.REPS) {
                        actualReps
                    } else if (resolvedUnitMode == UnitModeV2.TIME) {
                        logicalActualValue.toInt().coerceAtLeast(0)
                    } else {
                        logicalActualValue.roundToInt().coerceAtLeast(0)
                    },
                    advanced = report.copy(amrapOverride = amrapActive),
                    amrapMinimumReps = amrapMinimumReps,
                    suggestedWeight = outcome.suggestedNextLoad,
                )
            } ?: emptyList()

            val isExecutionError = report.isFailedSet || report.executionError
            fun findPendingOtherSideName(completedMap: Map<String, CompletedSet>): String? {
                if (!isUnilateralExercise || resolvedSide == null || amrapActive || isExecutionError || !advancesExecution || isOpenTechnique) {
                    return null
                }
                val currentCode = when (resolvedSide.lowercase()) {
                    "left", "l" -> "L"
                    "right", "r" -> "R"
                    else -> return null
                }
                val pendingCode = exercise.expectedSidesForSetIndex(targetSetIdx)
                    .firstOrNull { code ->
                        code != "B" && code != currentCode && run {
                            val counterpartKey = "${exercise.id}_${targetSetIdx}_$code"
                            val existing = completedMap[counterpartKey]
                            existing == null || existing.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN
                        }
                    } ?: return null
                return when (pendingCode) {
                    "L" -> "left"
                    "R" -> "right"
                    else -> null
                }
            }

            val applyRecorded: (WorkoutUiState) -> WorkoutUiState = { current ->
                val mergedCompleted = current.completedSets + (key to completedSet)
                val recordedExerciseIdx = allExercises.indexOfFirst { it.id == exercise.id }
                val pendingOtherSide = findPendingOtherSideName(mergedCompleted)
                current.copy(
                    completedSets = mergedCompleted,
                    showUltraFastSheet = false,
                    // Make the recorded step the canonical cursor before
                    // resolving the next incomplete step. This matters when
                    // a pager/action closure carries an explicit set index:
                    // nextSet() must never advance from a stale cursor.
                    currentExerciseIdx = recordedExerciseIdx.takeIf { it >= 0 } ?: current.currentExerciseIdx,
                    currentSetIdx = targetSetIdx,
                    activeStepKey = pendingOtherSide?.let { otherSide ->
                        WorkoutStepRules.workingStepKey(exercise.id, targetSetIdx, otherSide)
                    } ?: if (amrapActive) {
                        WorkoutStepRules.workingStepKey(exercise.id, targetSetIdx, resolvedSide)
                    } else {
                        currentWorkoutStep?.stepKey ?: WorkoutStepRules.workingStepKey(exercise.id, targetSetIdx, resolvedSide)
                    },
                    setAdvancedFeedback = current.setAdvancedFeedback + (key to report),
                    planDeviations = current.planDeviations + newDeviations,
                    setJustLoggedKey = key,
                    lastSetOutcomeV2 = outcome,
                    lastHomologatedResultV3 = evaluation?.homologated,
                    imbalanceNotice = if (isUnilateralExercise) {
                        ports.computeImbalanceNotice(exercise, targetSetIdx, mergedCompleted)
                    } else {
                        null
                    },
                    continuityFeedbackExerciseId = pendingWorkoutFeedbackHandoffExercise(
                        visibleExercises = allExercises,
                        completedSets = mergedCompleted,
                        postExerciseFeedbackByExerciseId = current.postExerciseFeedbackByExerciseId,
                        loggedSetKey = key,
                        currentExerciseId = allExercises.getOrNull(current.currentExerciseIdx)?.id,
                    )?.id,
                )
            }
            val submitted = getState()
            val draftKey = workoutSetKey(exercise.id, targetSetIdx, resolvedSide)
            val fallbackKey = workoutSetKey(exercise.id, targetSetIdx)
            val completedTagId = completedSet.tagId
                ?: submitted.activeTagsByExercise[exercise.id]?.firstOrNull()
                ?: exercise.workoutTagId
            val taggedDraftKey = tagScopedWorkoutSetDraftKey(draftKey, completedTagId)
            val taggedFallbackKey = tagScopedWorkoutSetDraftKey(fallbackKey, completedTagId)
            val consumedDraftKeys = setOf(draftKey, fallbackKey, taggedDraftKey, taggedFallbackKey)
            val recordedState = applyRecorded(submitted)
            val now = System.currentTimeMillis()
            val pendingOtherSideForInheritance = findPendingOtherSideName(recordedState.completedSets)
            fun withInheritedCounterpartDraft(
                drafts: Map<String, WorkoutSetDraft>,
                otherSide: String?,
            ): Map<String, WorkoutSetDraft> {
                if (otherSide == null) return drafts
                val otherDraftKey = workoutSetKey(exercise.id, targetSetIdx, otherSide)
                val taggedOtherDraftKey = tagScopedWorkoutSetDraftKey(otherDraftKey, completedTagId)
                if (drafts[otherDraftKey]?.isDirty == true || drafts[taggedOtherDraftKey]?.isDirty == true) {
                    return drafts
                }
                val inheritedWeight = (completedSet.originalLoad ?: completedSet.weight)
                    ?.takeIf { it > 0.0 }
                    ?.toLiveNumberString()
                val inheritedValue = when (resolvedUnitMode) {
                    UnitModeV2.TIME -> completedSet.timeSeconds?.takeIf { it > 0 }?.toString()
                    UnitModeV2.DISTANCE, UnitModeV2.CUSTOM -> completedLiveQuantity(completedSet, resolvedUnitMode)
                        ?.takeIf { it > 0.0 }
                        ?.toLiveNumberString()
                    UnitModeV2.REPS -> completedSet.reps.takeIf { it > 0 }?.toString()
                }
                val inheritedDraft = WorkoutSetDraft(
                    weightText = inheritedWeight,
                    weightManuallyFixed = !inheritedWeight.isNullOrBlank(),
                    valueText = inheritedValue,
                    loadMode = resolvedLoadMode,
                    selectedSide = otherSide,
                    // Invariante LV8: nunca preseleccionar esfuerzo ni fallo en Lado 2.
                    intensityText = null,
                    effortMode = sanitizeEffortMode(
                        completedSet.actualIntensityMode,
                        fallback = if (completedSet.rpe != null) IntensityMode.RPE else IntensityMode.RIR,
                    ),
                    reachedFailure = false,
                    tagId = completedTagId,
                    isDirty = true,
                    updatedAtMs = now,
                )
                return drafts + (otherDraftKey to inheritedDraft) + (taggedOtherDraftKey to inheritedDraft)
            }
            val recordedCandidate = recordedState.copy(
                setDrafts = if (isOpenTechnique) {
                    val committed = (submitted.setDrafts[draftKey] ?: WorkoutSetDraft(tagId = completedTagId))
                        .withCommittedTechniqueProgress(report.techniqueProgress)
                    submitted.setDrafts + (draftKey to committed) + (taggedDraftKey to committed)
                } else {
                    withInheritedCounterpartDraft(
                        submitted.setDrafts - consumedDraftKeys,
                        pendingOtherSideForInheritance,
                    )
                },
                persistedLoadModeBySet = submitted.persistedLoadModeBySet + (fallbackKey to resolvedLoadMode),
                persistedLoadModeByExercise = submitted.persistedLoadModeByExercise + (exercise.id to resolvedLoadMode),
            )
            val recorderSettings = repository.settings.value
            val calibrationRecord = if (isOpenTechnique) null else (buildRecordedApreCalibration(
                recordedCandidate, exercise, targetSetIdx, completedSet, now,
                recorderSettings.resolvedEquipmentInventory(), recorderSettings,
            )
                ?: if (performedPurpose == SetPurpose.CALIBRATOR && !completedSet.skipped) {
                withContext(Dispatchers.IO) {
                    buildRecordedCalibration(
                        recordedCandidate, exercise, targetSetIdx, completedSet,
                        repository.history.value, repository.calibrationDecisions.accepted(now, completedSet.id), now,
                        recorderSettings.resolvedEquipmentInventory(), recorderSettings,
                    )
                }
            } else null)
            val candidate = prepareRecordedState(recordedCandidate.copy(calibrationDecisions = if (isOpenTechnique) submitted.calibrationDecisions else replaceRecordedCalibration(
                submitted.calibrationDecisions, completedSet.id, calibrationRecord, now)))
            val publishRecorded: () -> Unit = {
                updateState { current ->
                    val baseRemainingDrafts = if (isOpenTechnique) {
                        val committed = (current.setDrafts[draftKey] ?: WorkoutSetDraft(tagId = completedTagId))
                            .withCommittedTechniqueProgress(report.techniqueProgress)
                        current.setDrafts + (draftKey to committed) + (taggedDraftKey to committed)
                    } else current.setDrafts.filter { (draftId, draft) ->
                        draftId !in consumedDraftKeys || submitted.setDrafts[draftId] != draft
                    }
                    val remainingDrafts = if (isOpenTechnique) baseRemainingDrafts else {
                        withInheritedCounterpartDraft(baseRemainingDrafts, pendingOtherSideForInheritance)
                    }
                    current.copy(
                        completedSets = current.completedSets + candidate.completedSets,
                        contextualPerformanceCache = candidate.contextualPerformanceCache,
                        globalPerformanceCache = candidate.globalPerformanceCache,
                        // Room has confirmed this record. Closing here avoids waiting for
                        // rest, suggestions and other post-commit effects to return.
                        showUltraFastSheet = false,
                        currentExerciseIdx = candidate.currentExerciseIdx,
                        currentSetIdx = candidate.currentSetIdx,
                        activeStepKey = candidate.activeStepKey,
                        setAdvancedFeedback = current.setAdvancedFeedback + (key to report),
                        planDeviations = current.planDeviations + newDeviations,
                        setJustLoggedKey = key,
                        lastSetOutcomeV2 = candidate.lastSetOutcomeV2,
                        lastHomologatedResultV3 = candidate.lastHomologatedResultV3,
                        imbalanceNotice = candidate.imbalanceNotice,
                        continuityFeedbackExerciseId = candidate.continuityFeedbackExerciseId,
                        setDrafts = remainingDrafts,
                        persistedLoadModeBySet = current.persistedLoadModeBySet + (fallbackKey to resolvedLoadMode),
                        persistedLoadModeByExercise = current.persistedLoadModeByExercise + (exercise.id to resolvedLoadMode),
                        calibrationDecisions = candidate.calibrationDecisions,
                        calibrationError = null,
                    )
                }
            }
            val persistResult = ports.persistOngoingStateAndAwait(candidate, publishRecorded)
            if (!persistResult.succeeded) {
                val cause = (persistResult as? WorkoutPersistResult.Failed)?.cause
                    ?: IllegalStateException("El entreno ya no está activo.")
                ports.onRecordingRejected("No se pudo guardar la serie. Tus datos se conservan; vuelve a registrar para reintentar.")
                return RecordSetResult.PersistenceFailed(cause)
            }
            durableResult = if (wasExistingSet) RecordSetResult.Updated(key) else RecordSetResult.Created(key)
            if (persistResult is WorkoutPersistResult.UiPublicationFailed) publishRecorded()
            // Each reported phase is already durable. The card advances only after this acknowledgement.
            // Ordinary progression, calibration and between-set rest belong to the explicit close.
            if (isOpenTechnique) return checkNotNull(durableResult)
            evaluatedContextKeys.add(contextKey)
            fun ancillary(name: String, effect: () -> Unit) {
                try { effect() } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (error: Throwable) {
                    KpknDiagnosticLogger.event(
                        namespace = "workout", name = "set_post_commit_effect_failed",
                        fields = mapOf("setKey" to key, "effect" to name, "exceptionType" to error.javaClass.name),
                    )
                }
            }
            ancillary("load_profile") { ports.persistLoadModeToProfile(exercise.id, resolvedLoadMode) }
            if (weight > 0.0) ancillary("manual_load_override") {
                ports.registerManualLoadOverride(exercise.id, targetSetIdx, resolvedSide, weight)
            }
            ancillary("load_suggestions") { ports.refreshLoadSuggestions(getState(), onlyExerciseId = exercise.id) }

            KpknDiagnosticLogger.event(
                namespace = "workout",
                name = "set_recorded",
                fields = mapOf(
                    "sessionId" to state.session?.id,
                    "exerciseId" to exercise.id,
                    "exerciseName" to exercise.name,
                    "setIndex" to targetSetIdx,
                    "weight" to weight,
                    "value" to value,
                    "unitMode" to resolvedUnitMode.name,
                    "loadMode" to resolvedLoadMode.name,
                    "side" to resolvedSide,
                    "rpe" to completedSet.rpe,
                    "rir" to completedSet.rir,
                    "isFailure" to (completedSet.isFailure || outcome.reachedFailure),
                    "metricType" to outcome.metricType,
                    "metricValue" to outcome.metricValue,
                    "wasExistingSet" to wasExistingSet,
                    "setKey" to key,
                    "operation" to if (wasExistingSet) "replace" else "insert",
                    "actualIntensityMode" to completedSet.actualIntensityMode?.name,
                    "actualIntensityValue" to completedSet.actualIntensityValue,
                    "plannedIntensityMode" to plannedSet?.intensityMode?.name,
                    "plannedIntensityValue" to plannedSet?.let { set ->
                        set.targetPercentageRM
                            ?: set.targetRPE
                            ?: set.targetRIR?.toDouble()
                            ?: set.amrapMinimumReps?.takeIf { set.purpose.isAmrap }?.toDouble()
                    },
                    "techniqueScope" to plannedSet?.techniqueScope()?.name,
                    "scheduledTechnique" to scheduledPlan?.kind?.name,
                    "scheduledPauseSeconds" to scheduledPlan?.pauseSeconds,
                    "scheduledDropKg" to scheduledPlan?.dropKg,
                    "scheduledFollowUps" to scheduledPlan?.followUpCount,
                    "reportedRpe" to completedSet.rpe,
                    "isFailedSet" to completedSet.isFailedSet,
                ),
            )

            val wasLastSet = targetSetIdx == exercise.sets.lastIndex

            val postUpdateCompleted = getState().completedSets
            val unilateralPendingOtherSide = isUnilateralExercise && resolvedSide != null &&
                com.example.kpkn.domain.workout.completionKeysForSet(exercise.id, targetSetIdx,
                    exercise.expectedSidesForSetIndex(targetSetIdx)).any { it !in postUpdateCompleted || postUpdateCompleted[it]?.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN }
            val stateAfterLoggedSet = getState()
            val nextStepForRest = ports.nextIncompleteStepAfter(stateAfterLoggedSet)
            // An execution error is a recoverable state, not a completed route:
            // keep the cursor on the red card so Revertir can remove the
            // placeholder without racing the pager/rest timer.
            val techniqueStillOpen = completedSet.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN && plannedSet?.isStackedIntensityTechnique() == true && (
                (plannedSet.isDropSet && report.dropSets.isEmpty()) ||
                    (plannedSet.isRestPause && report.restPauses.isEmpty())
                )
            if (!amrapActive && !isExecutionError && !unilateralPendingOtherSide && advancesExecution && !techniqueStillOpen) {
                // A legacy/one-phase scheduled set still gets its deterministic
                // next-load prescription even when the UI did not need to
                // collect explicit follow-up rows.
                val scheduledChain = scheduledPlan?.let { plan ->
                    if (plannedSet?.isInlineEditorScheduledTechnique() == true) {
                        // The inline card submits the main phase together with
                        // all follow-up rows.  At that point the cursor is on
                        // the final phase, so there is no technique load to
                        // leak into the next independent set.
                        val followUpsRecorded = when (plan.kind) {
                            ScheduledTechniqueKind.DROP_SET -> completedSet.dropSets.size
                            ScheduledTechniqueKind.REST_PAUSE -> completedSet.restPauses.size
                        }
                        (if (followUpsRecorded >= plan.followUpCount) plan.phaseCount - 1 else 0) to plan.phaseCount
                    } else {
                        fun sameKind(candidate: com.example.kpkn.data.models.ExerciseSet): Boolean =
                            candidate.isVolumeReplacedTechnique() &&
                                !candidate.isInlineEditorScheduledTechnique() &&
                                candidate.scheduledTechniquePlan()?.kind == plan.kind
                        var first = targetSetIdx
                        while (first > 0 && sameKind(exercise.sets[first - 1])) first -= 1
                        var last = targetSetIdx
                        while (last < exercise.sets.lastIndex && sameKind(exercise.sets[last + 1])) last += 1
                        (targetSetIdx - first) to (last - first + 1)
                    }
                }
                val scheduledPhase = scheduledChain?.first ?: 0
                val scheduledPhaseCount = scheduledChain?.second
                val scheduledNext = scheduledPlan?.let {
                    plannedSet?.resolveScheduledTechniqueExecution(
                        phaseIndex = scheduledPhase,
                        currentLoad = weight,
                        normalRestSeconds = exercise.restTime?.takeIf { seconds -> seconds > 0 }
                            ?: com.example.kpkn.domain.workout.RestDefaults.SECONDS,
                        unitMode = resolvedUnitMode,
                        phaseCountOverride = scheduledPhaseCount,
                        actualIntensityMode = completedSet.actualIntensityMode,
                        actualIntensityValue = completedSet.actualIntensityValue,
                        loadMode = resolvedLoadMode,
                    )
                }
                val nextCanonicalIndex = targetSetIdx + 1
                if (scheduledNext?.nextLoad != null && nextCanonicalIndex < exercise.sets.size) {
                    ports.applyScheduledLoadOverride(
                        exerciseId = exercise.id,
                        setIdx = nextCanonicalIndex,
                        side = resolvedSide,
                        load = scheduledNext.nextLoad,
                    )
                } else if (nextCanonicalIndex < exercise.sets.size) {
                    val nextSet = exercise.sets[nextCanonicalIndex]
                    val chainedNextLoad = if (nextSet.isChainedVolumeReplaced() && weight > 0.0) {
                        val nextPlan = nextSet.scheduledTechniquePlan()
                        when {
                            nextSet.isDropSet -> nextDropInputLoad(
                                current = weight,
                                dropKg = nextPlan?.dropKg ?: ScheduledTechniqueDefaults.DROP_KG,
                                mode = resolvedLoadMode,
                            )
                            nextSet.isRestPause -> weight
                            else -> null
                        }
                    } else {
                        null
                    }
                    if (chainedNextLoad != null) {
                        ports.applyScheduledLoadOverride(
                            exerciseId = exercise.id,
                            setIdx = nextCanonicalIndex,
                            side = resolvedSide,
                            load = chainedNextLoad,
                        )
                    }
                }
                // Keep the live cursor on the next pending step while the
                // authored rest runs. Calling nextSet with no remaining step
                // opens the final summary too early, before that rest ends.
                nextStepForRest?.let { nextStep ->
                    val nextExerciseIdx = allExercises.indexOfFirst { it.id == nextStep.exerciseId }
                    if (nextExerciseIdx >= 0 && nextExerciseIdx != getState().currentExerciseIdx) {
                        // The navigator also presents any required exercise
                        // feedback; stopRest=false keeps the upcoming rest alive.
                        ports.nextSet(stopRest = false, expectedOriginExerciseId = exercise.id)
                    } else {
                        ports.selectWorkoutStep(nextStep.stepKey, preserveRest = true)
                    }
                }
            }

            val baseRest = exercise.restTime?.takeIf { it >= 0 } ?: com.example.kpkn.domain.workout.RestDefaults.SECONDS
            val scheduledPhaseForRest = if (scheduledPlan != null &&
                plannedSet?.isInlineEditorScheduledTechnique() == true &&
                completedSet.techniqueStatus != com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN
            ) {
                scheduledPlan.phaseCount - 1
            } else {
                val plan = scheduledPlan
                if (plan == null || plannedSet?.isInlineEditorScheduledTechnique() == true) {
                    0
                } else {
                    var first = targetSetIdx
                    while (first > 0) {
                        val previous = exercise.sets[first - 1]
                        if (!previous.isVolumeReplacedTechnique() || previous.isInlineEditorScheduledTechnique() ||
                            previous.scheduledTechniquePlan()?.kind != plan.kind
                        ) break
                        first -= 1
                    }
                    targetSetIdx - first
                }
            }
            val scheduledPhaseCountForRest = if (scheduledPlan != null &&
                plannedSet?.isInlineEditorScheduledTechnique() != true
            ) {
                var first = targetSetIdx
                var last = targetSetIdx
                while (first > 0) {
                    val previous = exercise.sets[first - 1]
                    if (!previous.isVolumeReplacedTechnique() || previous.isInlineEditorScheduledTechnique() ||
                        previous.scheduledTechniquePlan()?.kind != scheduledPlan.kind
                    ) break
                    first -= 1
                }
                while (last < exercise.sets.lastIndex) {
                    val next = exercise.sets[last + 1]
                    if (!next.isVolumeReplacedTechnique() || next.isInlineEditorScheduledTechnique() ||
                        next.scheduledTechniquePlan()?.kind != scheduledPlan.kind
                    ) break
                    last += 1
                }
                last - first + 1
            } else {
                null
            }
            val scheduledExecutionForRest = scheduledPlan?.let {
                plannedSet?.resolveScheduledTechniqueExecution(
                    phaseIndex = scheduledPhaseForRest,
                    currentLoad = weight,
                    normalRestSeconds = baseRest,
                    unitMode = resolvedUnitMode,
                    phaseCountOverride = scheduledPhaseCountForRest,
                    actualIntensityMode = completedSet.actualIntensityMode,
                    actualIntensityValue = completedSet.actualIntensityValue,
                    loadMode = resolvedLoadMode,
                )
            }
            val scheduledRestForCurrent = scheduledExecutionForRest?.restAfterSeconds
            val sessionForRest = state.session?.let { ports.sessionForActiveMode(it, state.activeMode) }
            val supersetGroup = sessionForRest?.effectiveSupersetGroupFor(exercise)?.takeUnless { it.isOptional }
            val sameSupersetRound = nextStepForRest?.supersetGroupId != null &&
                nextStepForRest.supersetGroupId == exercise.supersetGroupRefOrLegacyId() &&
                nextStepForRest.exerciseId != exercise.id &&
                nextStepForRest.supersetRoundIndex == targetSetIdx
            val restKind = when {
                unilateralPendingOtherSide -> RestTimerKind.BETWEEN_SIDES
                sameSupersetRound -> RestTimerKind.SUPERSET_INTRA
                supersetGroup != null -> RestTimerKind.SUPERSET_ROUND
                else -> RestTimerKind.STANDARD
            }
            val nextPlannedSetForRest = nextStepForRest
                ?.takeIf { it.exerciseId == exercise.id && it.type == WorkoutStepType.WORKING_SET }
                ?.setIndex
                ?.let { exercise.sets.getOrNull(it) }
                ?: exercise.sets.getOrNull(targetSetIdx + 1)
            val nextChainedRest = when {
                nextPlannedSetForRest.isChainedVolumeReplaced() && nextPlannedSetForRest?.isDropSet == true -> 0
                nextPlannedSetForRest.isChainedVolumeReplaced() && nextPlannedSetForRest?.isRestPause == true ->
                    nextPlannedSetForRest.scheduledTechniquePlan()?.pauseSeconds
                        ?: ScheduledTechniqueDefaults.REST_PAUSE_SECONDS
                else -> null
            }
            val plannedRestForKind = when (restKind) {
                RestTimerKind.BETWEEN_SIDES -> exercise.restBetweenSidesSeconds ?: 0
                RestTimerKind.SUPERSET_INTRA -> supersetGroup?.roundRestBetweenExercises?.get(targetSetIdx)
                    ?: supersetGroup?.restBetweenExercises
                    ?: exercise.supersetRestBetween
                    ?: 0
                RestTimerKind.SUPERSET_ROUND -> supersetGroup?.roundRestAfterSuperset?.get(targetSetIdx)
                    ?: supersetGroup?.restAfterSuperset
                    ?: exercise.supersetRestAfter
                    ?: baseRest
                RestTimerKind.WARMUP -> exercise.warmupSets.getOrNull(targetSetIdx)?.restBetween ?: baseRest
                RestTimerKind.STANDARD -> {
                    val currentSetRest = exercise.sets.getOrNull(targetSetIdx)?.restAfterSeconds?.takeIf { it >= 0 }
                    when {
                        scheduledExecutionForRest?.hasFollowUp == true -> scheduledRestForCurrent
                            ?: ScheduledTechniqueDefaults.REST_PAUSE_SECONDS
                        nextChainedRest != null -> nextChainedRest
                        scheduledRestForCurrent != null -> scheduledRestForCurrent
                        else -> currentSetRest ?: baseRest
                    }
                }
            }
            val dbInfo = resolveCatalogExerciseInfo(
                catalogConfigurationId = exercise.catalogConfigurationId,
                exerciseDbId = exercise.exerciseDbId,
                exerciseId = exercise.exerciseId,
                exerciseName = exercise.name,
            )
            val settings = repository.settings.value
            val completedWorkingUnits = getState().completedSets.keys.mapNotNull { k ->
                parseCompletedSetKey(k)?.let { "${it.exerciseId}_${it.setIdx}" }
            }.distinct().size
            val effectiveRpeForRest: Double? = when {
                completedSet.isFailure || report.reachedFailure -> 10.0
                completedSet.rpe != null -> completedSet.rpe
                completedSet.actualIntensityMode == IntensityMode.RPE -> completedSet.actualIntensityValue
                completedSet.actualIntensityMode == IntensityMode.RIR ->
                    (completedSet.rir?.toDouble() ?: completedSet.actualIntensityValue)?.let { 10.0 - it }
                completedSet.rir != null -> (10.0 - completedSet.rir)
                else -> null
            }
            val targetRpeForRest: Double? = when {
                plannedSet?.isFailure == true || plannedSet?.intensityMode == IntensityMode.FAILURE -> 10.0
                plannedSet?.targetRPE != null -> plannedSet.targetRPE
                plannedSet?.targetRIR != null -> (10.0 - plannedSet.targetRIR)
                else -> null
            }
            val restRecommendation = com.example.kpkn.domain.workout.SuggestedRestEngine.suggest(
                com.example.kpkn.domain.workout.SuggestedRestInput(
                    plannedRestSeconds = plannedRestForKind.coerceAtLeast(0),
                    restKind = restKind.name,
                    isChainedTechniqueTransition = nextChainedRest != null ||
                        scheduledExecutionForRest?.hasFollowUp == true,
                    actualReps = actualReps,
                    targetRepsMin = plannedRepRange?.min,
                    targetRepsMax = plannedRepRange?.max,
                    actualRpe = effectiveRpeForRest,
                    targetRpe = targetRpeForRest,
                    reachedFailure = completedSet.isFailure || report.reachedFailure,
                    technicalBreak = report.isFailedSet || report.executionError,
                    hasPartials = report.isPartial || (report.partialReps ?: 0) > 0,
                    isAmrap = amrapActive,
                    hadStackedTechnique = report.dropSets.isNotEmpty() || report.restPauses.isNotEmpty(),
                    exerciseType = dbInfo?.type,
                    bodyPart = dbInfo?.bodyPart,
                ),
            )
            val adaptiveRest = restRecommendation.seconds
            if (advancesExecution) {
                val nextPlannedSet = exercise.sets.getOrNull(targetSetIdx + 1)
                val nextIsChained = nextPlannedSet.isChainedVolumeReplaced()
                val plannedRest = when (restKind) {
                    RestTimerKind.SUPERSET_INTRA,
                    RestTimerKind.SUPERSET_ROUND,
                    RestTimerKind.BETWEEN_SIDES,
                    RestTimerKind.WARMUP,
                    -> plannedRestForKind.coerceAtLeast(0)
                    RestTimerKind.STANDARD -> when {
                        wasLastSet && nextStepForRest == null -> plannedRestForKind.coerceAtLeast(0)
                        nextIsChained && nextPlannedSet?.isDropSet == true -> 0
                        nextIsChained && nextPlannedSet?.isRestPause == true -> plannedRestForKind.coerceAtLeast(0)
                        else -> plannedRestForKind.coerceAtLeast(0)
                    }
                }
                val adjustedPlanned = ports.adjustRestTimeForPace(plannedRest)
                val adjustedAdaptive = if (restKind == RestTimerKind.SUPERSET_INTRA) {
                    ports.adjustRestTimeForPace(plannedRestForKind.coerceAtLeast(0))
                } else {
                    ports.adjustRestTimeForPace(adaptiveRest)
                        .coerceAtMost(com.example.kpkn.domain.workout.SuggestedRestEngine.MAX_SUGGESTED_REST_SECONDS)
                }

                // Drop/rest-pause pauses run inside the card. Do not start the
                // originally planned between-set rest until those techniques
                // have actually been recorded.
                val techniqueStillOpen = completedSet.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN && plannedSet?.isStackedIntensityTechnique() == true && (
                    (plannedSet.isDropSet && report.dropSets.isEmpty()) ||
                        (plannedSet.isRestPause && report.restPauses.isEmpty())
                    )
                val effectivePlanned = if (techniqueStillOpen) 0 else adjustedPlanned
                val effectiveAdaptive = adjustedAdaptive.coerceAtLeast(0)
                val effectiveReason = restRecommendation.reason?.takeIf {
                    effectiveAdaptive != effectivePlanned && effectiveAdaptive > 0
                }

                val pendingSuggestion = PendingRestSuggestion(
                    plannedSeconds = effectivePlanned,
                    adaptiveSeconds = effectiveAdaptive,
                    exerciseName = displayWorkoutExerciseName(exercise),
                    exerciseId = exercise.id,
                    lastSet = completedSet,
                    advancedFeedback = report,
                    reason = effectiveReason,
                )
                updateState { it.copy(pendingRestSuggestion = pendingSuggestion) }
                if (effectivePlanned > 0 && !(isExecutionError && !wasLastSet)) {
                    ports.startRestTimer(
                        seconds = effectivePlanned,
                        advanceOnFinish = false,
                        lastSet = completedSet,
                        advancedFeedback = report,
                        kind = restKind,
                    )
                } else if (effectivePlanned <= 0 && nextStepForRest == null &&
                    !techniqueStillOpen && !isExecutionError && !amrapActive && !unilateralPendingOtherSide
                ) {
                    // A final authored rest of 0 still needs the normal finish
                    // transition. No timer will fire to open feedback/summary.
                    ports.nextSet(stopRest = false)
                }
            }

            if (isExecutionError && !wasLastSet && !getState().showPostExerciseSheet) {
                updateState {
                    it.copy(
                        showExecutionErrorDiscomfortSheet = true,
                        isRestTimerRunning = false,
                        restModalState = null,
                        pendingRestSuggestion = null,
                    )
                }
            }

            if (amrapActive) updateState { it.copy(isRestMinimized = true) }
            ports.checkPaceCoachAlert()
            ports.onSetRecordedMilestone(exercise, weight, actualReps)
            return checkNotNull(durableResult)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Throwable) {
            val committed = durableResult ?: throw error
            KpknDiagnosticLogger.event(
                namespace = "workout", name = "set_post_commit_effect_failed",
                fields = mapOf("setKey" to recordingKey, "exceptionType" to error.javaClass.name),
            )
            return committed
        } finally {
            finishRecording(recordingKey)
            updateState { current ->
                if (current.recordingSetKey == recordingKey) {
                    current.copy(recordingSetKey = null)
                } else {
                    current
                }
            }
        }
    }

    private fun buildCompletedSetKey(exerciseId: String, setIdx: Int, side: String?): String = when (side) {
        "left" -> "${exerciseId}_${setIdx}_L"
        "right" -> "${exerciseId}_${setIdx}_R"
        else -> "${exerciseId}_$setIdx"
    }

    private fun ExerciseSet?.isChainedVolumeReplaced(): Boolean =
        this != null && isVolumeReplacedTechnique() && !isInlineEditorScheduledTechnique()

    private fun counterpartSide(side: String): String = if (side == "left") "right" else "left"
}

internal fun completedSetContentMatches(
    existing: CompletedSet,
    next: CompletedSet,
    requestedNotes: String?,
): Boolean {
    val oldPayload = existing.recordedPayloadV3
    val newPayload = next.recordedPayloadV3
    if (oldPayload != null && newPayload != null) {
        val oldFacts = oldPayload.copy(
            actualValue = oldPayload.actualValue ?: completedLiveQuantity(existing, oldPayload.unitMode),
            plannedRepRange = null,
            plannedTargetSnapshot = null,
        )
        val newFacts = newPayload.copy(plannedRepRange = null, plannedTargetSnapshot = null)
        return oldFacts == newFacts &&
            (existing.techniqueStatus ?: com.example.kpkn.data.models.RecordedTechniqueStatus.COMPLETED) ==
                (next.techniqueStatus ?: com.example.kpkn.data.models.RecordedTechniqueStatus.COMPLETED) &&
            existing.dropSets == next.dropSets &&
            existing.restPauses == next.restPauses &&
            existing.isPartial == next.isPartial &&
            existing.partialReps == next.partialReps &&
            existing.skipped == next.skipped &&
            existing.subTagIds == next.subTagIds &&
            existing.recordedRomTarget == next.recordedRomTarget &&
            existing.notes == (requestedNotes ?: existing.notes)
    }
    // Legacy logs may not carry recordedPayloadV3.  Compare every user
    // visible field that can be edited so an old set cannot accept a
    // no-op replacement merely because its compact payload is absent.
    return existing.weight == next.weight &&
        existing.side == next.side &&
        existing.reps == next.reps &&
        existing.timeSeconds == next.timeSeconds &&
        existing.rpe == next.rpe &&
        existing.rir == next.rir &&
        existing.isFailure == next.isFailure &&
        existing.isFailedSet == next.isFailedSet &&
        existing.failureReason == next.failureReason &&
        existing.actualIntensityMode == next.actualIntensityMode &&
        existing.actualIntensityValue == next.actualIntensityValue &&
        existing.purpose == next.purpose &&
        existing.loadMode == next.loadMode &&
        existing.originalLoad == next.originalLoad &&
        existing.contextKey == next.contextKey &&
        existing.amrapPerformed == next.amrapPerformed &&
        existing.amrapMinimumReps == next.amrapMinimumReps &&
        existing.amrapBelowMinimum == next.amrapBelowMinimum &&
        existing.techniqueStatus == next.techniqueStatus &&
        existing.dropSets == next.dropSets &&
        existing.restPauses == next.restPauses &&
        existing.isPartial == next.isPartial &&
        existing.partialReps == next.partialReps &&
        existing.skipped == next.skipped &&
        existing.subTagIds == next.subTagIds &&
        existing.recordedRomTarget == next.recordedRomTarget &&
        existing.notes == (requestedNotes ?: existing.notes)
}
