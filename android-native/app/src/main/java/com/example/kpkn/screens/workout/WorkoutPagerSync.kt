package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.Exercise
import com.example.kpkn.domain.workout.expectedSidesForSetIndex

/**
 * Origin of a settled pager event. The first value emitted by snapshotFlow is
 * the pager's current position, not a user gesture.
 */
internal enum class WorkoutPagerSettlementOrigin {
    INITIAL,
    PROGRAMMATIC,
    USER,
}

/**
 * Small state machine that keeps a programmatic state -> pager scroll from
 * being interpreted as a pager -> state selection.
 *
 * In particular, a stale settled page may be observed while a new cursor is
 * already authoritative. Once a target is registered, every settled page is
 * ignored until that target settles (or the request is explicitly cleared).
 */
internal class WorkoutPagerSyncCoordinator {
    private var hasObservedInitialPage = false
    private var programmaticTargetPage: Int? = null
    private var programmaticToken: Long = 0L

    fun beginProgrammaticScroll(targetPage: Int) {
        programmaticToken++
        programmaticTargetPage = targetPage
    }

    fun beginProgrammaticScrollToken(targetPage: Int): Long {
        programmaticToken++
        programmaticTargetPage = targetPage
        return programmaticToken
    }

    fun clearProgrammaticScroll(targetPage: Int? = null) {
        if (targetPage == null || programmaticTargetPage == targetPage) {
            programmaticTargetPage = null
        }
    }

    fun clearProgrammaticScrollToken(targetPage: Int, token: Long) {
        if (programmaticToken == token && programmaticTargetPage == targetPage) {
            programmaticTargetPage = null
        }
    }

    fun reconcilePageCount(totalPages: Int) {
        val target = programmaticTargetPage ?: return
        if (totalPages <= 0 || target !in 0 until totalPages) {
            programmaticTargetPage = null
        }
    }

    fun onSettledPage(page: Int): WorkoutPagerSettlementOrigin {
        if (!hasObservedInitialPage) {
            hasObservedInitialPage = true
            if (programmaticTargetPage == page) {
                programmaticTargetPage = null
            }
            return WorkoutPagerSettlementOrigin.INITIAL
        }

        val target = programmaticTargetPage
        if (target != null) {
            if (target == page) {
                programmaticTargetPage = null
            }
            return WorkoutPagerSettlementOrigin.PROGRAMMATIC
        }

        return WorkoutPagerSettlementOrigin.USER
    }
}

internal fun workoutPagerStepKey(
    exerciseId: String,
    page: WorkoutSetSwipePage,
): String = when (page.type) {
    LivePageType.CARDIO -> WorkoutStepRules.cardioStepKey(exerciseId, page.setIndex)
    LivePageType.NORMAL -> WorkoutStepRules.workingStepKey(exerciseId, page.setIndex, page.side)
    LivePageType.WARMUP -> page.stepKey
        ?: page.warmupSetId?.let { WorkoutStepRules.warmupStepKey(exerciseId, it) }
        .orEmpty()
    LivePageType.MOBILITY -> page.stepKey
        ?: page.mobilityId?.let { WorkoutStepRules.mobilityStepKey(exerciseId, it, 0) }
        .orEmpty()
    LivePageType.REST -> ""
}

internal fun activePagerStepType(
    state: WorkoutUiState,
    exercise: Exercise,
): WorkoutStepType? {
    val activeKey = state.activeStepKey ?: return null
    if (WorkoutStepRules.cardioSetIndices(exercise).any { setIndex ->
            activeKey == WorkoutStepRules.cardioStepKey(exercise.id, setIndex)
        }
    ) {
        return WorkoutStepType.CARDIO
    }
    val isWorking = exercise.sets.indices.any { setIdx ->
        WorkoutStepRules.workingStepKey(exercise.id, setIdx) == activeKey ||
            exercise.expectedSidesForSetIndex(setIdx).any { side ->
                WorkoutStepRules.workingStepKey(exercise.id, setIdx, side) == activeKey
            }
    }
    return WorkoutStepType.WORKING_SET.takeIf { isWorking }
}

/**
 * User swipes freely across prep and working pages in the continuous carousel.
 * Programmatic/initial settles never rewrite the cursor.
 */
internal fun shouldSyncSettledPagerPage(
    origin: WorkoutPagerSettlementOrigin,
    activeStepKey: String?,
    activeStepType: WorkoutStepType?,
    targetStepKey: String,
): Boolean {
    if (origin != WorkoutPagerSettlementOrigin.USER) return false
    if (targetStepKey.isBlank() || targetStepKey == activeStepKey) return false
    return true
}

/**
 * The canonical step can still be mobility after the user already swiped to
 * approximation (or another page). Never yank the pager back in that case.
 */
internal fun shouldIgnoreCanonicalMobilityScroll(
    canonicalType: LivePageType?,
    settledType: LivePageType?,
): Boolean = canonicalType == LivePageType.MOBILITY &&
    settledType != null &&
    settledType != LivePageType.MOBILITY
