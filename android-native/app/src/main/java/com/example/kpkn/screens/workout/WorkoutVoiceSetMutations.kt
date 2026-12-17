package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.performedPurpose
import com.example.kpkn.domain.workout.LoadSuggestionEngine
import com.example.kpkn.services.workout.VoiceSetEditPatch
import com.example.kpkn.services.workout.VoiceUndoPayload
import kotlin.math.roundToLong

/*
 * Pure state transformations behind the voice "undo last set" / "edit last set" commands.
 *
 * They live next to the workout UI state (they need WorkoutUiState, so they cannot sit in domain/)
 * but import nothing from android.*. WorkoutVoiceSetMutationController applies the SAME function
 * to the snapshot written to Room and to the live UI state published after Room acknowledged it,
 * so the two can never diverge.
 */

/** The completed set an edit patch will modify, with the key it is stored under. */
internal data class VoiceEditTarget(val key: String, val set: CompletedSet)

/**
 * Picks the set a spoken correction refers to.
 *
 * - Prefers the set that was just logged, but only while it still exists (a dangling
 *   `setJustLoggedKey` left behind by an undo must not make the edit fail).
 * - Falls back to the most recently stored set.
 * - `patch.side` selects the sibling of a unilateral set. It is ignored for bilateral sets, and
 *   when the requested side was never recorded there is no target (the old code silently edited
 *   the other side instead).
 */
internal fun resolveVoiceEditTarget(state: WorkoutUiState, patch: VoiceSetEditPatch): VoiceEditTarget? {
    val baseKey = state.setJustLoggedKey?.takeIf { it in state.completedSets }
        ?: state.completedSets.keys.lastOrNull()
        ?: return null
    val requestedSide = patch.side
    val key = if (requestedSide == null || !(baseKey.endsWith("_L") || baseKey.endsWith("_R"))) {
        baseKey
    } else {
        val stem = baseKey.dropLast(2)
        if (requestedSide.equals("left", ignoreCase = true)) "${stem}_L" else "${stem}_R"
    }
    val set = state.completedSets[key] ?: return null
    return VoiceEditTarget(key, set)
}

/**
 * Applies the spoken correction to [current].
 *
 * `CompletedSet.weight` stores the NORMALISED load (bodyweight / weighted / assisted aware, see
 * WorkoutPerformanceHomologationEngine.computeNormalizedLoad) while `recordedPayloadV3` stores the
 * load the athlete typed. Progression and load suggestions read the payload first, so both are
 * rewritten together:
 *
 * - weight: absolute or delta over the INPUT load, clamped at 0, never edited for BODYWEIGHT sets;
 * - metric: the recorded unit, with decimal distance/custom values retained;
 * - intensity: RPE and RIR exclude each other; %RM is not an effort report and is ignored.
 *
 * Derived statistics are replayed by the mutation owner before the same candidate is committed.
 *
 * Returns [current] unchanged when the patch alters nothing.
 */
internal fun voiceEditEffortError(patch: VoiceSetEditPatch): String? {
    val value = patch.intensityValue ?: return null
    val mode = when (patch.intensityKind) {
        WorkoutVoiceIntensityKind.RPE -> IntensityMode.RPE
        WorkoutVoiceIntensityKind.RIR -> IntensityMode.RIR
        else -> return null
    }
    return recordingEffortError(value, SetAdvancedFeedback(actualIntensityMode = mode, actualIntensityValue = value))
}

internal fun applyVoiceEditPatch(current: CompletedSet, patch: VoiceSetEditPatch): CompletedSet {
    if (voiceEditEffortError(patch) != null) return current
    if (listOfNotNull(patch.weightKg, patch.weightDeltaKg, patch.intensityValue, patch.quantityValue).any { !it.isFinite() }) return current
    val payload = current.recordedPayloadV3
    var set = current
    var nextPayload = payload
    var editedNormalizedLoad: Double? = null
    var editedEquivalentReps: Int? = null

    // Without a payload the set predates load modes: weight is the typed load.
    val loadMode = if (payload == null) LoadModeV2.LOAD else LoadSuggestionEngine.resolvedLoadMode(current)
    val requestedInput: Double? = when {
        patch.weightKg != null -> patch.weightKg
        patch.weightDeltaKg != null -> LoadSuggestionEngine.inputLoad(current, loadMode) + patch.weightDeltaKg
        else -> null
    }?.coerceAtLeast(0.0)?.roundedLoad()
    if (requestedInput != null && loadMode != LoadModeV2.BODYWEIGHT) {
        val bodyKg = payload?.bodyWeightSnapshot?.takeIf { it > 0.0 } ?: 0.0
        val normalized = when (loadMode) {
            LoadModeV2.LOAD, LoadModeV2.BODYWEIGHT -> requestedInput
            LoadModeV2.LASTRE -> bodyKg + requestedInput
            LoadModeV2.ASSISTED -> (bodyKg - requestedInput).coerceAtLeast(0.0)
        }.roundedLoad()
        set = set.copy(
            weight = normalized,
            originalLoad = if (loadMode == LoadModeV2.LASTRE || loadMode == LoadModeV2.ASSISTED) {
                requestedInput
            } else {
                requestedInput.takeIf { current.originalLoad != null }
            },
        )
        nextPayload = nextPayload?.let { recorded ->
            if (loadMode == LoadModeV2.ASSISTED) {
                recorded.copy(assistedLoad = requestedInput.takeIf { it > 0.0 }, externalLoad = null)
            } else {
                recorded.copy(externalLoad = requestedInput.takeIf { it > 0.0 }, assistedLoad = null)
            }
        }
        editedNormalizedLoad = normalized
    }

    val metric = (patch.quantityValue ?: patch.metricValue?.toDouble())?.takeIf { it.isFinite() && it > 0 }
    if (metric != null) {
        val unit = payload?.unitMode ?: when {
            current.timeSeconds != null -> UnitModeV2.TIME
            current.distanceKm != null -> UnitModeV2.DISTANCE
            else -> UnitModeV2.REPS
        }
        if (metric != completedLiveQuantity(current, unit)) {
        when (unit) {
            UnitModeV2.TIME -> {
                set = set.copy(timeSeconds = metric.toInt())
                nextPayload = nextPayload?.copy(durationSeconds = metric.toInt(), actualValue = metric.toInt().toDouble())
                editedEquivalentReps = maxOf(1, metric.toInt() / 5)
            }
            UnitModeV2.REPS -> {
                if (metric % 1.0 != 0.0 || metric > Int.MAX_VALUE) return current
                set = set.copy(reps = metric.toInt())
                nextPayload = nextPayload?.copy(completedReps = metric.toInt(), actualValue = metric)
                editedEquivalentReps = metric.toInt()
            }
            UnitModeV2.DISTANCE, UnitModeV2.CUSTOM -> {
                if (unit == UnitModeV2.DISTANCE) set = set.copy(distanceKm = metric / 1000.0)
                nextPayload = nextPayload?.copy(actualValue = metric)
            }
        }
        set = set.copy(homologatedResultV3 = set.homologatedResultV3?.copy(actualValue = metric),
            setOutcomeV2 = set.setOutcomeV2?.copy(actualValue = metric))
        }
    }

    val intensity = patch.intensityValue
    if (intensity != null) {
        when (patch.intensityKind) {
            WorkoutVoiceIntensityKind.RPE -> {
                val keepFailure = intensity >= 10.0 && current.isFailure
                set = set.copy(
                    rpe = intensity,
                    rir = null,
                    isFailure = keepFailure,
                    actualIntensityMode = IntensityMode.RPE,
                    actualIntensityValue = intensity,
                )
                nextPayload = nextPayload?.copy(
                    actualIntensityMode = IntensityMode.RPE,
                    actualIntensityValue = intensity,
                    reachedFailure = keepFailure,
                )
            }
            WorkoutVoiceIntensityKind.RIR -> {
                val reserve = intensity.toInt().coerceAtLeast(0)
                val keepFailure = reserve == 0 && current.isFailure
                set = set.copy(
                    rpe = null,
                    rir = reserve,
                    isFailure = keepFailure,
                    actualIntensityMode = IntensityMode.RIR,
                    actualIntensityValue = reserve.toDouble(),
                )
                nextPayload = nextPayload?.copy(
                    actualIntensityMode = IntensityMode.RIR,
                    actualIntensityValue = reserve.toDouble(),
                    reachedFailure = keepFailure,
                )
            }
            WorkoutVoiceIntensityKind.PERCENT_RM, null -> Unit
        }
    }

    if (editedNormalizedLoad != null || editedEquivalentReps != null) {
        set = set.copy(
            homologatedResultV3 = set.homologatedResultV3?.let { result ->
                result.copy(
                    augeEquivalentLoad = editedNormalizedLoad ?: result.augeEquivalentLoad,
                    augeEquivalentReps = editedEquivalentReps ?: result.augeEquivalentReps,
                )
            },
            setOutcomeV2 = set.setOutcomeV2?.let { outcome ->
                outcome.copy(
                    augeEquivalentLoad = editedNormalizedLoad ?: outcome.augeEquivalentLoad,
                    augeEquivalentReps = editedEquivalentReps ?: outcome.augeEquivalentReps,
                )
            },
        )
    }
    val updated = if (nextPayload === payload) set else set.copy(recordedPayloadV3 = nextPayload)
    return if (metric != null) updated.withUpdatedAmrapMinimumResult() else updated
}

/** A rep correction changes the minimum result, while the original RM/PR evaluation stays archived. */
internal fun CompletedSet.withUpdatedAmrapMinimumResult(): CompletedSet {
    val unit = recordedPayloadV3?.unitMode ?: when {
        timeSeconds != null -> UnitModeV2.TIME
        distanceKm != null -> UnitModeV2.DISTANCE
        else -> UnitModeV2.REPS
    }
    if (unit != UnitModeV2.REPS || performedPurpose()?.isAmrap != true) return this
    val minimum = amrapMinimumReps?.takeIf { it > 0 }
    val below = minimum != null && reps < minimum
    val nextDebt = (minimum?.minus(reps) ?: 0).coerceAtLeast(0).toDouble()
    if (amrapBelowMinimum == below && debt == nextDebt &&
        (setOutcomeV2?.debt ?: nextDebt) == nextDebt &&
        (homologatedResultV3?.debt ?: nextDebt) == nextDebt) return this
    return copy(
        amrapBelowMinimum = below,
        debt = nextDebt,
        setOutcomeV2 = setOutcomeV2?.copy(debt = nextDebt),
        homologatedResultV3 = homologatedResultV3?.copy(debt = nextDebt),
    )
}

/**
 * Removes the voice-registered set and returns the cursor to it, with the same derived-state reset
 * [WorkoutViewModel.revertExecutionError] performs: rest, finish / post-exercise sheets, "just
 * logged" pointers, last outcome and per-set feedback. Live energy is recomputed by the caller
 * because it needs the settings.
 */
internal fun applyVoiceUndo(
    state: WorkoutUiState,
    payload: VoiceUndoPayload,
    exercises: List<Exercise>,
): WorkoutUiState {
    val key = payload.setKey
    val remaining = state.completedSets - key
    val exerciseIdx = exercises.indexOfFirst { it.id == payload.exerciseId }
        .takeIf { it >= 0 } ?: state.currentExerciseIdx
    // Plan deviations carry no side: keep them while the counterpart side of the same set still exists.
    val hasCounterpart = listOf(
        workoutSetKey(payload.exerciseId, payload.setIdx, "left"),
        workoutSetKey(payload.exerciseId, payload.setIdx, "right"),
        workoutSetKey(payload.exerciseId, payload.setIdx),
    ).any { it != key && it in remaining }
    return state.copy(
        completedSets = remaining,
        setAdvancedFeedback = state.setAdvancedFeedback - key,
        planDeviations = if (hasCounterpart) {
            state.planDeviations
        } else {
            state.planDeviations.filterNot { it.exerciseId == payload.exerciseId && it.setIdx == payload.setIdx }
        },
        currentExerciseIdx = exerciseIdx,
        currentSetIdx = payload.setIdx,
        activeStepKey = WorkoutStepRules.workingStepKey(payload.exerciseId, payload.setIdx, payload.side),
        editingState = state.editingState?.takeUnless { it.setKey == key },
        setJustLoggedKey = state.setJustLoggedKey?.takeUnless { it == key },
        pendingRestSuggestion = null,
        restModalState = null,
        isRestTimerRunning = false,
        restTimerTotal = 0,
        isRestMinimized = false,
        showFinishSheet = false,
        showPostExerciseSheet = false,
        postExerciseTargetIdx = -1,
        postExerciseFeedbackTarget = null,
        pendingPostExerciseIdx = -1,
        pendingPostExerciseId = null,
        pendingPostExerciseTargetStepKey = null,
        continuityTransitionTarget = null,
        continuityFeedbackExerciseId = null,
        lastSetOutcomeV2 = null,
        lastHomologatedResultV3 = null,
        imbalanceNotice = null,
    )
}

private fun Double.roundedLoad(): Double = (this * 1000.0).roundToLong() / 1000.0
