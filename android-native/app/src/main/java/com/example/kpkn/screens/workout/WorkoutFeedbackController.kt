package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.PostExerciseFeedback

/**
 * Post-exercise feedback sheets, readiness computation, and related session state.
 */
class WorkoutFeedbackController(
    private val getState: () -> WorkoutUiState,
    private val updateState: ((WorkoutUiState) -> WorkoutUiState) -> Unit,
    private val ports: Ports,
) {
    interface Ports {
        fun visibleExercises(state: WorkoutUiState): List<Exercise>
        fun canonicalExerciseKey(exercise: Exercise): String
        fun getExerciseHistory(exerciseDbId: String, limit: Int, preferredTag: String?): List<ExerciseHistoryEntry>
        fun buildPostExerciseFeedbackTarget(state: WorkoutUiState, exercise: Exercise): PostExerciseFeedbackTarget?
        fun firstIncompleteStepForExercise(state: WorkoutUiState, exercise: Exercise): WorkoutStep?
        fun buildEditingStateForPosition(
            completedSets: Map<String, CompletedSet>,
            exercise: Exercise?,
            setIdx: Int,
            preferredSide: String? = null,
        ): WorkoutEditingState?
        fun persistOngoingState()
        fun openFinishSheet()
        fun showDeferredReplacementPromptIfNeeded(exerciseId: String)
        fun startRestTimer(
            seconds: Int,
            advanceOnFinish: Boolean,
            lastSet: CompletedSet?,
            advancedFeedback: SetAdvancedFeedback?,
        )
        fun stopRestTimer()
    }

    fun requestPostExerciseFeedback(exerciseIdx: Int) {
        updateState { state ->
            val exercise = ports.visibleExercises(state).getOrNull(exerciseIdx)
            state.copy(
                showPostExerciseSheet = true,
                postExerciseTargetIdx = exerciseIdx,
                postExerciseFeedbackTarget = exercise?.let { ports.buildPostExerciseFeedbackTarget(state, it) },
            )
        }
    }

    fun savePostExerciseFeedback(feedback: PostExerciseFeedback) {
        savePostExerciseFeedbacks(listOf(feedback))
    }

    fun savePostExerciseFeedbacks(feedbacks: List<PostExerciseFeedback>) {
        if (feedbacks.isEmpty()) {
            dismissPostExerciseSheet()
            return
        }
        val feedbackIds = feedbacks.map { it.exerciseId }.toSet()
        updateState {
            val updatedCompletedSets = backfillCompletedSetIntensityFromPostExerciseFeedbacks(it.completedSets, feedbacks)
            it.copy(
                completedSets = updatedCompletedSets,
                postExerciseFeedbackByExerciseId = it.postExerciseFeedbackByExerciseId + feedbacks.associateBy { feedback -> feedback.exerciseId },
                showPostExerciseSheet = false,
                postExerciseTargetIdx = -1,
                postExerciseFeedbackTarget = null,
                continuityFeedbackExerciseId = it.continuityFeedbackExerciseId.takeUnless { id -> id in feedbackIds },
            )
        }
        feedbacks.forEach { ports.showDeferredReplacementPromptIfNeeded(it.exerciseId) }
        advanceAfterPostExerciseFeedback()
    }

    /** «Ahora no»: deja el feedback pendiente en continuidad y avanza al siguiente ejercicio pendiente sin tocar el descanso ni borrar el borrador. */
    fun deferPostExerciseSheet() {
        val state = getState()
        if (!state.showPostExerciseSheet) return
        val visible = ports.visibleExercises(state)
        val completedExerciseId = when (val target = state.postExerciseFeedbackTarget) {
            is PostExerciseFeedbackTarget.Single -> target.exerciseId
            is PostExerciseFeedbackTarget.SupersetGroup -> target.exerciseIds.firstOrNull()
            null -> visible.getOrNull(state.postExerciseTargetIdx)?.id ?: visible.getOrNull(state.currentExerciseIdx)?.id
        }
        val hasPendingNext = state.pendingPostExerciseId != null || state.pendingPostExerciseIdx >= 0
        if (hasPendingNext) {
            updateState {
                it.copy(
                    showPostExerciseSheet = false,
                    postExerciseTargetIdx = -1,
                    postExerciseFeedbackTarget = null,
                    continuityFeedbackExerciseId = completedExerciseId ?: it.continuityFeedbackExerciseId,
                )
            }
            advanceAfterPostExerciseFeedback()
            return
        }
        updateState {
            it.copy(
                showPostExerciseSheet = false,
                continuityFeedbackExerciseId = completedExerciseId ?: it.continuityFeedbackExerciseId,
            )
        }
        ports.persistOngoingState()
    }

    fun dismissPostExerciseSheet() {
        val state = getState()
        val visible = ports.visibleExercises(state)
        val targetExercises = state.postExerciseFeedbackTarget
            ?.let { target ->
                when (target) {
                    is PostExerciseFeedbackTarget.Single -> visible.filter { it.id == target.exerciseId }
                    is PostExerciseFeedbackTarget.SupersetGroup -> target.exerciseIds.mapNotNull { id -> visible.firstOrNull { it.id == id } }
                }
            }
            ?.takeIf { it.isNotEmpty() }
            ?: visible.getOrNull(state.postExerciseTargetIdx)?.let { listOf(it) }
            ?: emptyList()
        val exerciseIds = targetExercises.map { it.id }.toSet()
        updateState {
            it.copy(
                showPostExerciseSheet = false,
                postExerciseTargetIdx = -1,
                postExerciseFeedbackTarget = null,
                continuityFeedbackExerciseId = it.continuityFeedbackExerciseId.takeUnless { id -> id in exerciseIds },
            )
        }
        exerciseIds.forEach { exerciseId ->
            ports.showDeferredReplacementPromptIfNeeded(exerciseId)
        }
        advanceAfterPostExerciseFeedback()
    }

    fun dismissExecutionErrorDiscomfortSheet(discomfortIds: List<String>) {
        val state = getState()
        val exercise = ports.visibleExercises(state).getOrNull(state.currentExerciseIdx) ?: run {
            updateState { it.copy(showExecutionErrorDiscomfortSheet = false) }
            return
        }
        updateState {
            val existing = it.postExerciseFeedbackByExerciseId[exercise.id]
            val mergedDiscomfortIds = ((existing?.discomfortIds.orEmpty()) + discomfortIds).distinct()
            it.copy(
                postExerciseFeedbackByExerciseId = it.postExerciseFeedbackByExerciseId + (exercise.id to PostExerciseFeedback(
                    exerciseId = exercise.id,
                    exerciseDbId = existing?.exerciseDbId ?: ports.canonicalExerciseKey(exercise),
                    canonicalExerciseId = existing?.canonicalExerciseId,
                    exerciseName = existing?.exerciseName ?: displayWorkoutExerciseName(exercise),
                    technicalQuality = existing?.technicalQuality ?: 5,
                    discomfortIds = mergedDiscomfortIds,
                    notes = existing?.notes,
                    perceivedIntensityRpe = existing?.perceivedIntensityRpe,
                    perceivedFailure = existing?.perceivedFailure ?: false,
                    stillPresentDiscomfortIds = existing?.stillPresentDiscomfortIds.orEmpty(),
                    limitingFactors = existing?.limitingFactors.orEmpty(),
                )),
                showExecutionErrorDiscomfortSheet = false,
            )
        }
        val pending = state.pendingRestSuggestion
        if (pending != null && !state.isRestTimerRunning) {
            ports.startRestTimer(
                seconds = pending.plannedSeconds,
                advanceOnFinish = false,
                lastSet = pending.lastSet,
                advancedFeedback = pending.advancedFeedback,
            )
        }
    }

    private fun advanceAfterPostExerciseFeedback() {
        val state = getState()
        val allExercises = ports.visibleExercises(state)
        val pending = if (state.pendingPostExerciseId != null) {
            allExercises.indexOfFirst { it.id == state.pendingPostExerciseId }.takeIf { it >= 0 } ?: -1
        } else {
            state.pendingPostExerciseIdx
        }
        when {
            pending >= 0 -> {
                val nextExercise = allExercises.getOrNull(pending)
                val pinnedStep = state.pendingPostExerciseTargetStepKey?.let { pinnedKey ->
                    nextExercise?.let { ex ->
                        ports.firstIncompleteStepForExercise(state, ex)?.takeIf { it.stepKey == pinnedKey }
                    }
                }
                val nextStep = pinnedStep ?: nextExercise?.let { ports.firstIncompleteStepForExercise(state, it) }
                val nextSetIdx = nextStep?.setIndex ?: 0
                val isNextCardio = nextExercise?.cardioDetails != null
                updateState {
                    it.copy(
                        currentExerciseIdx = pending,
                        currentSetIdx = nextSetIdx,
                        activeStepKey = nextStep?.stepKey ?: if (isNextCardio && nextExercise != null) WorkoutStepRules.cardioStepKey(nextExercise.id, nextSetIdx) else null,
                        pendingPostExerciseIdx = -1,
                        pendingPostExerciseId = null,
                        pendingPostExerciseTargetStepKey = null,
                        showPostExerciseSheet = false,
                        postExerciseTargetIdx = -1,
                        postExerciseFeedbackTarget = null,
                        isRestTimerRunning = if (isNextCardio) false else it.isRestTimerRunning,
                        isRestMinimized = if (isNextCardio) false else it.isRestMinimized,
                        restModalState = if (isNextCardio) null else it.restModalState,
                        editingState = if (nextExercise != null && nextStep?.type == WorkoutStepType.WORKING_SET)
                            ports.buildEditingStateForPosition(it.completedSets, nextExercise, nextSetIdx)
                        else null,
                    )
                }
                if (isNextCardio) ports.stopRestTimer()
            }
            pending == -2 && state.isRestTimerRunning -> {
                updateState {
                    it.copy(
                        showPostExerciseSheet = false,
                        postExerciseTargetIdx = -1,
                        postExerciseFeedbackTarget = null,
                        pendingPostExerciseId = null,
                        pendingPostExerciseTargetStepKey = null,
                    )
                }
            }
            pending == -2 -> {
                updateState {
                    it.copy(
                        pendingPostExerciseId = null,
                        pendingPostExerciseTargetStepKey = null,
                    )
                }
                ports.openFinishSheet()
            }
            state.pendingPostExerciseId != null -> {
                updateState {
                    it.copy(
                        pendingPostExerciseIdx = -1,
                        pendingPostExerciseId = null,
                        pendingPostExerciseTargetStepKey = null,
                        showPostExerciseSheet = false,
                        postExerciseTargetIdx = -1,
                        postExerciseFeedbackTarget = null,
                    )
                }
            }
        }
        ports.persistOngoingState()
    }
}
