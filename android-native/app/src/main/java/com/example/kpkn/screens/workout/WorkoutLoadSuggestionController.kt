package com.example.kpkn.screens.workout

import com.example.kpkn.data.exercises.catalogExerciseIndex
import com.example.kpkn.data.exercises.sharedLoadConfigurationId
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.isEffectivelyUnilateral
import com.example.kpkn.data.models.resolveMuscleVolumeContribution
import com.example.kpkn.domain.calculations.LoadRoundDirection
import com.example.kpkn.domain.calculations.LoadRounding
import com.example.kpkn.domain.calculations.calculateSuggestedLoad
import com.example.kpkn.domain.calculations.percentLoadReferenceKg
import com.example.kpkn.data.protocols.LoadBasis
import com.example.kpkn.domain.exercises.ExerciseMuscleResolver
import com.example.kpkn.domain.workout.BaseLoadPolicy
import com.example.kpkn.domain.workout.LiveSetHistoryResolver
import com.example.kpkn.domain.workout.LoadSuggestionEngine
import com.example.kpkn.domain.workout.WorkoutTagResolver
import com.example.kpkn.data.models.WorkoutContextProfile
import com.example.kpkn.data.models.SharedLoadReferenceKind
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.data.models.plannedRepAnchor
import com.example.kpkn.data.models.toUnitModeV2
import com.example.kpkn.data.repository.SharedExerciseLoadReferenceRepository
import com.example.kpkn.domain.performance.StrengthModel
import com.example.kpkn.domain.workout.WorkoutSetLoadAdaptation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal fun mergeIncrementalLoadSuggestions(
    previous: Map<String, WorkoutLoadSuggestionUi>,
    rebuilt: Map<String, WorkoutLoadSuggestionUi>,
    onlyExerciseId: String?,
): Map<String, WorkoutLoadSuggestionUi> {
    if (onlyExerciseId.isNullOrBlank()) return rebuilt
    val prefix = "${onlyExerciseId}_"
    return previous.filterKeys { !it.startsWith(prefix) } + rebuilt
}

internal data class SessionExerciseSetSnapshot(
    val setIndex: Int,
    val completedSet: CompletedSet,
)

/**
 * Contextual load suggestions, refresh, and auto-regulation weight adapter.
 */
class WorkoutLoadSuggestionController(
    private val performanceRangeStore: PerformanceRangeStore? = null,
    private val scope: CoroutineScope,
    private val getState: () -> WorkoutUiState,
    private val updateState: ((WorkoutUiState) -> WorkoutUiState) -> Unit,
    private val ports: Ports,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val equipmentInventory: () -> com.example.kpkn.data.models.EquipmentInventory? = { null },
    private val sharedLoadReferences: SharedExerciseLoadReferenceRepository? = null,
) {
    interface Ports {
        fun visibleExercises(state: WorkoutUiState): List<Exercise>
        fun isSetDone(completedSets: Map<String, CompletedSet>, exerciseId: String, setIdx: Int, isUnilateral: Boolean): Boolean
        fun effectiveLoadModeForExercise(exercise: Exercise, setIdx: Int? = null): LoadModeV2
        fun canonicalExerciseKey(exercise: Exercise): String
        fun getWeightSuggestion(exercise: Exercise, setIdx: Int, activeTag: String? = null): WeightSuggestion?
        fun getExerciseHistory(exerciseDbId: String, limit: Int = 10, preferredTag: String? = null): List<ExerciseHistoryEntry>
        fun activeContextProfile(exerciseId: String): WorkoutContextProfile?
        fun lastComparableSet(
            exercise: Exercise,
            setIdx: Int,
            side: String?,
            tagId: String?,
            loadMode: LoadModeV2,
            unitMode: UnitModeV2,
        ): CompletedSet? = null

        fun lastComparableSet(
            exercise: Exercise,
            setIdx: Int,
            side: String?,
            tagId: String?,
            loadMode: LoadModeV2,
            unitMode: UnitModeV2,
            skipInSessionFallback: Boolean,
        ): CompletedSet? = lastComparableSet(
            exercise = exercise,
            setIdx = setIdx,
            side = side,
            tagId = tagId,
            loadMode = loadMode,
            unitMode = unitMode,
        )

        fun loadIncrementKg(exercise: Exercise, setIdx: Int): Double? = null
    }

    fun getContextualLoadSuggestion(
        exercise: Exercise,
        setIdx: Int,
        activeTag: String? = null,
        side: String? = null,
    ): WorkoutLoadSuggestionUi? {
        val state = getState()
        val key = workoutSetKey(exercise.id, setIdx, side)
        return state.loadSuggestions[key]
            ?: if (side != null) state.loadSuggestions[workoutSetKey(exercise.id, setIdx)] else null
            ?: buildLoadSuggestionForSet(exercise, setIdx, activeTag, side)
    }

    fun refreshLoadSuggestions(
        state: WorkoutUiState = getState(),
        trackPulses: Boolean = true,
        onlyExerciseId: String? = null,
    ) {
        if (onlyExerciseId != null) {
            applyLoadSuggestionRefresh(state, trackPulses, onlyExerciseId)
            return
        }
        scope.launch(computeDispatcher) {
            applyLoadSuggestionRefresh(getState(), trackPulses, onlyExerciseId = null)
        }
    }

    private fun applyLoadSuggestionRefresh(
        state: WorkoutUiState,
        trackPulses: Boolean,
        onlyExerciseId: String?,
    ) {
        val exercises = ports.visibleExercises(state).let { list ->
            if (onlyExerciseId != null) list.filter { it.id == onlyExerciseId } else list
        }
        val previousSuggestions = state.loadSuggestions
        val nowMs = System.currentTimeMillis()
        val rebuilt = buildMap {
            exercises.forEach { exercise ->
                exercise.sets.indices.forEach { setIdx ->
                    if (ports.isSetDone(state.completedSets, exercise.id, setIdx, exercise.isEffectivelyUnilateral())) return@forEach
                    if (exercise.isEffectivelyUnilateral()) {
                        listOf("left", "right").forEach { side ->
                            buildLoadSuggestionForSet(exercise, setIdx, state.exerciseTags[exercise.id], side)?.let { suggestion ->
                                put(workoutSetKey(exercise.id, setIdx, side), suggestion)
                            }
                        }
                    } else {
                        buildLoadSuggestionForSet(exercise, setIdx, state.exerciseTags[exercise.id], null)?.let { suggestion ->
                            put(workoutSetKey(exercise.id, setIdx), suggestion)
                        }
                    }
                }
            }
        }
        val suggestions = mergeIncrementalLoadSuggestions(previousSuggestions, rebuilt, onlyExerciseId)
        val pulseTokens = if (!trackPulses) {
            emptyMap()
        } else {
            val preserved = state.loadSuggestionPulseTokens
                .filterKeys { it in suggestions.keys }
                .filterValues { token -> isWorkoutPulseActive(token, nowMs) }
            val changed = suggestions.mapNotNull { (key, suggestion) ->
                val previous = previousSuggestions[key]
                val hasChanged = previous != null && (
                    kotlin.math.abs(previous.suggestedWeight - suggestion.suggestedWeight) >= 0.25 ||
                        previous.reason != suggestion.reason ||
                        previous.isRecalculated != suggestion.isRecalculated ||
                        previous.suggestedLoadMode != suggestion.suggestedLoadMode
                    )
                if (hasChanged) key to nowMs else null
            }.toMap()
            preserved + changed
        }
        updateState {
            it.copy(
                loadSuggestions = suggestions,
                loadSuggestionPulseTokens = pulseTokens,
            )
        }
    }

    /** Only authored plan values and explicitly accepted protocol/calibration proposals. */
    fun getWeightSuggestionWithAutoRegulation(
        exercise: Exercise,
        setIdx: Int,
        activeTag: String? = null,
        side: String? = null,
    ): WeightSuggestion? = buildLoadSuggestionForSet(exercise, setIdx, activeTag, side)?.let {
        WeightSuggestion(
            suggestedWeight = it.suggestedWeight,
            reason = it.reason,
            suggestedLoadMode = it.suggestedLoadMode,
            isCalibrationAssignment = it.isCalibrationAssignment,
            isDownwardAdjustment = it.isDownwardAdjustment,
            referenceLoadKg = it.referenceLoadKg,
        )
    }

    fun getWarmupWorkingWeightAnchor(exercise: Exercise, activeTag: String? = null): Double? =
        getWeightSuggestionWithAutoRegulation(exercise, 0, activeTag)?.suggestedWeight?.takeIf { it > 0.0 }

    internal fun canInheritAuthoredLoadForActiveTag(
        state: WorkoutUiState,
        exercise: Exercise,
        activeTag: String?,
    ): Boolean {
        val tagId = state.activeTagsByExercise[exercise.id]?.firstOrNull() ?: exercise.workoutTagId
        val exKey = ports.canonicalExerciseKey(exercise)
        val exerciseTags = state.userCreatedTags[exKey].orEmpty()
        val activeTagObj: WorkoutTag? = tagId?.let { id -> exerciseTags.firstOrNull { it.id == id } }
            ?: activeTag?.takeIf { it.isNotBlank() }?.let { token ->
                WorkoutTagResolver.resolveTag(token, exerciseTags)
            }
        return when {
            activeTagObj != null ->
                activeTagObj.isDefault || activeTagObj.ownsUntaggedHistory || exercise.workoutTagId == activeTagObj.id
            tagId != null ->
                WorkoutTagResolver.isDefaultName(activeTag) || exercise.workoutTagId == tagId
            !activeTag.isNullOrBlank() ->
                WorkoutTagResolver.isDefaultName(activeTag) || exercise.workoutTagId == activeTag
            else -> true
        }
    }

    private fun withBaseLoadFloor(
        suggestion: WorkoutLoadSuggestionUi,
        exercise: Exercise,
        activeTagObj: WorkoutTag?,
        tagId: String?,
        mode: LoadModeV2,
    ): WorkoutLoadSuggestionUi {
        val baseLoadKg = BaseLoadPolicy.resolvedFromProfile(ports.activeContextProfile(exercise.id))
        val effectiveTagId = activeTagObj?.id ?: tagId
        val floor = BaseLoadPolicy.floorForLoadSuggestion(
            loadMode = mode,
            activeTagId = effectiveTagId,
            engineSuggestedKg = suggestion.suggestedWeight,
            taggedProfileBaseLoadKg = baseLoadKg,
            tagDisplayName = activeTagObj?.name,
        ) ?: return suggestion
        return suggestion.copy(
            suggestedWeight = floor.suggestedWeight,
            reason = floor.reason,
        )
    }

    private fun buildLoadSuggestionForSet(
        exercise: Exercise,
        setIdx: Int,
        activeTag: String?,
        side: String?,
    ): WorkoutLoadSuggestionUi? {
        val state = getState()
        val mode = ports.effectiveLoadModeForExercise(exercise, setIdx)
        val live = calibrationLoadForSet(state, exercise, setIdx, side)
        val accepted = if (live == null) acceptedCalibrationLoad(
            state, exercise, setIdx, side, System.currentTimeMillis(), equipmentInventory()) else null
        if (live != null || accepted != null) return WorkoutLoadSuggestionUi(
            suggestedWeight = live?.weight ?: checkNotNull(accepted),
            originalWeight = live?.originalWeight ?: checkNotNull(accepted),
            reason = if (live?.calibrated == true) "Calibración del protocolo activo"
                else if (accepted != null) "Referencia de calibración aceptada" else "Carga del plan conservada",
            isRecalculated = live?.calibrated == true || accepted != null,
            suggestedLoadMode = mode,
            isCalibrationAssignment = true)
        // APRE/progression owns its native proposal and confirmation workflow.
        if (LoadSuggestionEngine.shouldDeferToNativeProgression(exercise, setIdx, side)) return null
        val set = exercise.sets.getOrNull(setIdx) ?: return null
        val tagId = state.activeTagsByExercise[exercise.id]?.firstOrNull() ?: exercise.workoutTagId
        val exKey = ports.canonicalExerciseKey(exercise)
        val exerciseTags = state.userCreatedTags[exKey].orEmpty()
        val activeTagObj: WorkoutTag? = tagId?.let { id -> exerciseTags.firstOrNull { it.id == id } }
            ?: activeTag?.takeIf { it.isNotBlank() }?.let { token ->
                WorkoutTagResolver.resolveTag(token, exerciseTags)
            }
        val tagResetAtMs = activeTagObj?.historyResetAtIso?.let { iso ->
            runCatching { java.time.Instant.parse(iso).toEpochMilli() }.getOrNull()
        }
        val canInheritAuthored = canInheritAuthoredLoadForActiveTag(state, exercise, activeTag)
        val baseSetKey = workoutSetKey(exercise.id, setIdx, side)
        val manual = tagId?.let { state.manualLoadOverrides[tagScopedWorkoutSetDraftKey(baseSetKey, it)] }
            ?: if (side != null && tagId != null) state.manualLoadOverrides[tagScopedWorkoutSetDraftKey(workoutSetKey(exercise.id, setIdx), tagId)] else null
            ?: state.manualLoadOverrides[baseSetKey]?.takeIf { canInheritAuthored || tagId == null }
            ?: if (side != null && (canInheritAuthored || tagId == null)) state.manualLoadOverrides[workoutSetKey(exercise.id, setIdx)] else null
        val shared = if (manual == null) sharedReferenceWeight(state, exercise, setIdx, set, mode, tagResetAtMs) else null
        val apreBlock = com.example.kpkn.domain.training.resolveLiveApreBlock(exercise)
        if (apreBlock != null && setIdx in apreBlock.indices) {
            val sideWeight = if (side != null) {
                if (side == "left") set.leftTarget?.weight else set.rightTarget?.weight
            } else null
            val authoredApreWeight = sideWeight?.takeIf { it.isFinite() && it > 0.0 }
                ?: calculateSuggestedLoad(exercise, set)
                ?: set.weight?.takeIf { it.isFinite() && it > 0.0 }
                ?: set.consolidatedWeight?.takeIf { it.isFinite() && it > 0.0 }
            val apreWeight = (manual
                ?: shared?.takeIf { !canInheritAuthored }
                ?: authoredApreWeight.takeIf { canInheritAuthored })
                ?: return null
            if (!apreWeight.isFinite() || apreWeight <= 0.0) return null
            return WorkoutLoadSuggestionUi(
                suggestedWeight = apreWeight,
                originalWeight = apreWeight,
                reason = when {
                    manual != null -> "Carga manual confirmada"
                    shared != null && !canInheritAuthored -> "Referencia inteligente de la etiqueta"
                    else -> "Carga del plan"
                },
                isRecalculated = false,
                source = when {
                    manual != null -> WorkoutLoadSuggestionSource.MANUAL_BASE
                    shared != null && !canInheritAuthored -> WorkoutLoadSuggestionSource.SHARED_REFERENCE
                    else -> WorkoutLoadSuggestionSource.PROGRAM
                },
                suggestedLoadMode = mode,
            )
        }
        val authored = if (canInheritAuthored) {
            calculateSuggestedLoad(exercise, set) ?: set.weight ?: set.consolidatedWeight
                ?: exercise.consolidatedWeight?.weightKg
        } else null
        val homologated = if (authored == null && manual == null && shared == null) {
            homologatedHistoryWeight(state, exercise, set, mode, tagResetAtMs)
        } else null
        val unitMode = set.unitModeV2 ?: exercise.trainingMode.toUnitModeV2()
        val stepKg = ports.loadIncrementKg(exercise, setIdx)?.takeIf { it.isFinite() && it > 0.0 }
            ?: LoadRounding.DEFAULT_INCREMENT_KG
        val activeMachineBrand = ports.activeContextProfile(exercise.id)?.machineBrand
        val effectiveTagForSession = activeTagObj ?: tagId?.let { id ->
            WorkoutTag(
                id = id,
                name = activeTag ?: state.exerciseTags[exercise.id].orEmpty(),
                ownsUntaggedHistory = WorkoutTagResolver.isDefaultName(activeTag),
            )
        }
        val priorSetEntries = state.completedSets.entries
            .mapNotNull { (key, completed) ->
                val parsed = parseCompletedSetKey(key) ?: return@mapNotNull null
                if (parsed.exerciseId != exercise.id || parsed.setIdx >= setIdx) return@mapNotNull null
                if (exercise.sets.getOrNull(parsed.setIdx)?.isIneffective == true) return@mapNotNull null
                if (side != null && parsed.side != null && parsed.side != side) return@mapNotNull null
                if (effectiveTagForSession != null) {
                    val hasTagMeta = !completed.tagId.isNullOrBlank() || !completed.tagName.isNullOrBlank()
                    val matchesTag = if (hasTagMeta) {
                        LiveSetHistoryResolver.setMatchesTagStrict(
                            set = completed,
                            tag = effectiveTagForSession,
                            allTags = exerciseTags.ifEmpty { listOf(effectiveTagForSession) },
                            logExerciseTag = null,
                            logExerciseTagId = null,
                            activeMachineBrand = activeMachineBrand,
                        )
                    } else {
                        canInheritAuthored
                    }
                    if (!matchesTag) return@mapNotNull null
                }
                parsed.setIdx to completed
            }
            .sortedBy { it.first }
        val priorSetsInSession = priorSetEntries.map { it.second }
        val lastCompletedSetIdx = priorSetEntries.lastOrNull { (_, completed) ->
            !completed.isWarmup && !completed.skipped &&
                completed.techniqueStatus != com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN &&
                completed.dropSets.isEmpty() && completed.restPauses.isEmpty() &&
                completed.weight > 0.0 && completed.reps > 0
        }?.first ?: (setIdx - 1)
        val intraSession = if (manual == null && mode == LoadModeV2.LOAD && unitMode == UnitModeV2.REPS && priorSetsInSession.isNotEmpty()) {
            WorkoutSetLoadAdaptation.suggestNextSetLoad(
                priorSetsInSession = priorSetsInSession,
                nextSet = set,
                previousPlannedSet = exercise.sets.getOrNull(lastCompletedSetIdx),
                expectedSide = side,
                expectedLoadMode = mode,
                expectedUnitMode = unitMode,
                stepKg = stepKg,
            )
        } else null
        if (intraSession != null) {
            return withBaseLoadFloor(
                WorkoutLoadSuggestionUi(
                    suggestedWeight = intraSession.weightKg,
                    originalWeight = authored ?: intraSession.weightKg,
                    reason = intraSession.reason,
                    isRecalculated = intraSession.isAdjusted,
                    source = if (intraSession.isAdjusted) WorkoutLoadSuggestionSource.ADAPTATION else WorkoutLoadSuggestionSource.HISTORY,
                    suggestedLoadMode = mode,
                    isDownwardAdjustment = intraSession.isDownwardAdjustment,
                    referenceLoadKg = intraSession.referenceLoadKg,
                ),
                exercise = exercise,
                activeTagObj = activeTagObj,
                tagId = tagId,
                mode = mode,
            )
        }
        val previousActual = if (manual == null && mode == LoadModeV2.LOAD && unitMode == UnitModeV2.REPS) {
            ports.lastComparableSet(
                exercise = exercise,
                setIdx = setIdx,
                side = side,
                tagId = tagId,
                loadMode = mode,
                unitMode = unitMode,
                skipInSessionFallback = priorSetsInSession.isNotEmpty(),
            )
        } else null
        val crossSession = if (manual == null && previousActual != null && mode == LoadModeV2.LOAD && unitMode == UnitModeV2.REPS) {
            WorkoutSetLoadAdaptation.suggestCrossSessionLoad(
                previousActual = previousActual,
                targetSet = set,
                authoredWeight = authored,
                stepKg = stepKg,
            )
        } else null
        if (crossSession != null) {
            val fellBackToEarlierSet = setIdx > 0 &&
                com.example.kpkn.domain.workout.EffectiveSetFatigueModel.isEffectivePlannedSet(set) &&
                (previousActual?.setIndex?.let { it < setIdx } ?: true)
            val decayedCrossWeight = if (fellBackToEarlierSet) {
                val retention = com.example.kpkn.domain.workout.EffectiveSetFatigueModel.cumulativePlannedRetention(exercise, set, side)
                if (retention < 0.999) {
                    LoadRounding.roundToStep(crossSession.weightKg * retention, stepKg, LoadRoundDirection.NEAREST)
                } else crossSession.weightKg
            } else crossSession.weightKg
            val authoredDiffers = authored != null && kotlin.math.abs(decayedCrossWeight - authored) >= 0.01
            val isFatigueDownward = crossSession.isDownwardAdjustment || decayedCrossWeight < crossSession.weightKg - 1e-4
            return withBaseLoadFloor(
                WorkoutLoadSuggestionUi(
                    suggestedWeight = decayedCrossWeight,
                    originalWeight = authored ?: crossSession.referenceLoadKg,
                    reason = crossSession.reason ?: "Último antecedente comparable de la etiqueta",
                    isRecalculated = isFatigueDownward || authoredDiffers,
                    source = if (isFatigueDownward) {
                        WorkoutLoadSuggestionSource.ADAPTATION
                    } else {
                        WorkoutLoadSuggestionSource.HISTORY
                    },
                    suggestedLoadMode = mode,
                    isDownwardAdjustment = isFatigueDownward,
                    referenceLoadKg = crossSession.referenceLoadKg,
                ),
                exercise = exercise,
                activeTagObj = activeTagObj,
                tagId = tagId,
                mode = mode,
            )
        }
        val value = (manual
            ?: (if (canInheritAuthored) (authored ?: shared) else shared)
            ?: homologated?.suggestedWeightKg
            ?: if (mode == LoadModeV2.BODYWEIGHT) 0.0 else null)
            ?: return null
        if (!value.isFinite() || value < 0.0) return null
        val suggestedWeight = when {
            manual != null -> manual
            mode == LoadModeV2.BODYWEIGHT || value <= 0.0 -> value
            else -> LoadRounding.roundToStep(value, stepKg, LoadRoundDirection.NEAREST)
        }
        val baseSuggestion = WorkoutLoadSuggestionUi(
            suggestedWeight = suggestedWeight,
            originalWeight = authored ?: homologated?.ownReferenceWeightKg ?: suggestedWeight,
            reason = when {
                manual != null -> "Carga manual confirmada"
                authored != null -> "Carga del plan"
                shared != null -> "Referencia inteligente de la etiqueta"
                homologated != null -> "Carga homologada · referencia propia ${homologated.ownReferenceWeightKg.toTrimmedNumberString()} kg"
                else -> "Carga del plan"
            },
            isRecalculated = false,
            source = when {
                manual != null -> WorkoutLoadSuggestionSource.MANUAL_BASE
                authored != null -> WorkoutLoadSuggestionSource.PROGRAM
                shared != null -> WorkoutLoadSuggestionSource.SHARED_REFERENCE
                homologated != null -> WorkoutLoadSuggestionSource.HOMOLOGATED
                else -> WorkoutLoadSuggestionSource.PROGRAM
            },
            suggestedLoadMode = mode,
            isDownwardAdjustment = false,
            referenceLoadKg = null,
        )
        return if (manual != null) baseSuggestion else withBaseLoadFloor(baseSuggestion, exercise, activeTagObj, tagId, mode)
    }

    private fun sharedReferenceWeight(
        state: WorkoutUiState,
        exercise: Exercise,
        setIdx: Int,
        set: com.example.kpkn.data.models.ExerciseSet,
        mode: LoadModeV2,
        tagResetAtMs: Long? = null,
    ): Double? {
        val store = sharedLoadReferences ?: return null
        val configurationId = sharedLoadConfigurationId(exercise) ?: return null
        val exerciseKey = ports.canonicalExerciseKey(exercise)
        val tagId = state.activeTagsByExercise[exercise.id]?.firstOrNull() ?: exercise.workoutTagId
        val unit = set.unitModeV2 ?: exercise.trainingMode.toUnitModeV2()
        val convention = set.loadQuantityConvention.takeUnless {
            it == com.example.kpkn.data.models.LoadQuantityConvention.UNSPECIFIED
        } ?: exercise.loadQuantityConvention
        val requestedKind = if (set.loadBasis == LoadBasis.PERCENT_TM || exercise.smartLoadBasis == com.example.kpkn.data.models.SmartLoadBasis.TRAINING_MAX) {
            SharedLoadReferenceKind.TRAINING_MAX
        } else null
        val identities = store.references.value.filter { ref ->
            ref.exerciseKey == exerciseKey && ref.configurationId == configurationId && ref.tagId == tagId &&
                ref.unitMode == unit && ref.loadMode == mode && ref.quantityConvention == convention &&
                (tagResetAtMs == null || ref.sourceAtMs <= 0L || ref.sourceAtMs >= tagResetAtMs)
        }
        val reference = when (requestedKind) {
            SharedLoadReferenceKind.TRAINING_MAX -> identities.firstOrNull { it.kind == requestedKind }
            else -> identities.firstOrNull { it.kind == SharedLoadReferenceKind.ESTIMATED_PR }
                ?: identities.firstOrNull { it.kind == SharedLoadReferenceKind.ONE_RM }
        } ?: return null
        val capacity = reference.suggestedValueKg()
        val projection = when (reference.kind) {
            SharedLoadReferenceKind.TRAINING_MAX -> exercise.copy(referenceTrainingMax = capacity)
            else -> exercise.copy(reference1RM = capacity)
        }
        return calculateSuggestedLoad(projection, set)
            ?: if (requestedKind == SharedLoadReferenceKind.TRAINING_MAX && set.targetPercentageRM != null) {
                (capacity * set.targetPercentageRM / 100.0).takeIf { it.isFinite() && it > 0.0 }
            } else StrengthModel.weightFor(capacity, set)
    }

    private data class HomologatedLoadSuggestion(val suggestedWeightKg: Double, val ownReferenceWeightKg: Double)

    private fun homologatedHistoryWeight(
        state: WorkoutUiState,
        exercise: Exercise,
        set: com.example.kpkn.data.models.ExerciseSet,
        mode: LoadModeV2,
        tagResetAtMs: Long? = null,
    ): HomologatedLoadSuggestion? {
        if (mode != LoadModeV2.LOAD || (set.unitModeV2 ?: exercise.trainingMode.toUnitModeV2()) != UnitModeV2.REPS) return null
        val store = sharedLoadReferences ?: return null
        val destinationTagId = state.activeTagsByExercise[exercise.id]?.firstOrNull() ?: exercise.workoutTagId ?: return null
        val configurationId = sharedLoadConfigurationId(exercise) ?: return null
        val exerciseKey = ports.canonicalExerciseKey(exercise)
        val convention = set.loadQuantityConvention.takeUnless {
            it == com.example.kpkn.data.models.LoadQuantityConvention.UNSPECIFIED
        } ?: exercise.loadQuantityConvention
        val rows = store.references.value.filter { row ->
            row.kind == SharedLoadReferenceKind.OBSERVED_SESSION && row.exerciseKey == exerciseKey &&
                row.configurationId == configurationId && row.unitMode == UnitModeV2.REPS &&
                row.loadMode == LoadModeV2.LOAD && row.quantityConvention == convention && row.tagId != null
        }
        val destinationRow = rows.firstOrNull { it.tagId == destinationTagId } ?: return null
        val destination = destinationRow.comparableObservations
            .filter { tagResetAtMs == null || it.observedAtMs >= tagResetAtMs }
            .map {
                com.example.kpkn.domain.workout.WorkoutTagCapacityObservation(it.sessionId, it.observedAtMs, it.capacityKg)
            }
        if (destination.isEmpty()) return null
        val ownCapacity = com.example.kpkn.domain.workout.WorkoutTagLoadHomologation.destinationCapacityKg(destination) ?: return null
        val source = rows.asSequence().filter { it.tagId != destinationTagId }.mapNotNull { row ->
            val observations = row.comparableObservations.map {
                com.example.kpkn.domain.workout.WorkoutTagCapacityObservation(it.sessionId, it.observedAtMs, it.capacityKg)
            }
            val adjusted = com.example.kpkn.domain.workout.WorkoutTagLoadHomologation.adjustedDestinationCapacityKg(
                destinationTagId, row.tagId.orEmpty(), destination, observations,
            ) ?: return@mapNotNull null
            val mostRecent = observations.maxOfOrNull { it.observedAtMs } ?: return@mapNotNull null
            Triple(adjusted, mostRecent, row.tagId.orEmpty())
        }.maxByOrNull { it.second } ?: return null
        val adjustedWeight = StrengthModel.weightFor(source.first, set)?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        val ownWeight = StrengthModel.weightFor(ownCapacity, set)?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        return HomologatedLoadSuggestion(adjustedWeight, ownWeight)
    }
}
