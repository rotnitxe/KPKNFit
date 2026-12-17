package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.UnilateralSideOrder
import com.example.kpkn.domain.biomechanics.framing.FramingSpec
import com.example.kpkn.domain.biomechanics.kinematics.ViewKind
import com.example.kpkn.domain.workout.LiveInputDockEngine
import com.example.kpkn.domain.workout.LiveInputFieldKind
import com.example.kpkn.domain.workout.expectedSideNamesForSetIndex
import com.example.kpkn.screens.workout.technique.FramingCheckController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutWave5AuditRegressionTest {

    @Test
    fun `P1-34 defaultMaxValue allows realistic bounds above 500`() {
        assertEquals(86_400.0, LiveInputDockEngine.defaultMaxValue(LiveInputFieldKind.TIME_MM_SS), 0.0)
        assertEquals(100_000.0, LiveInputDockEngine.defaultMaxValue(LiveInputFieldKind.QUANTITY), 0.0)
        assertEquals(2_000.0, LiveInputDockEngine.defaultMaxValue(LiveInputFieldKind.WEIGHT), 0.0)
        assertEquals(999.0, LiveInputDockEngine.defaultMaxValue(LiveInputFieldKind.REPS), 0.0)
    }

    @Test
    fun `P1-11 pager coordinator clears stale target on page shrink and guards monotonic tokens`() {
        val coordinator = WorkoutPagerSyncCoordinator()
        assertEquals(WorkoutPagerSettlementOrigin.INITIAL, coordinator.onSettledPage(0))

        val firstToken = coordinator.beginProgrammaticScrollToken(3)
        val secondToken = coordinator.beginProgrammaticScrollToken(2)
        // Old coroutine cancellation must not clear the newer target's token.
        coordinator.clearProgrammaticScrollToken(2, firstToken)
        assertEquals(WorkoutPagerSettlementOrigin.PROGRAMMATIC, coordinator.onSettledPage(2))

        // Shrinking page count below pending target clears the stale programmatic lock.
        coordinator.beginProgrammaticScrollToken(4)
        coordinator.reconcilePageCount(totalPages = 2)
        assertEquals(WorkoutPagerSettlementOrigin.USER, coordinator.onSettledPage(1))

        assertTrue(secondToken > firstToken)
    }

    @Test
    fun `P1-40 closeDrawersWithoutExercise clears orphaned replace and superset anchors`() {
        val state = WorkoutStructureSheetsState().apply {
            replaceTargetExerciseId = "gone-ex"
            showReplaceExercisePicker = true
            replaceCardioTargetExerciseId = "gone-cardio"
            showReplaceCardioPicker = true
            createSupersetFromCatalogAnchorId = "gone-ss"
        }

        val closed = state.closeDrawersWithoutExercise(
            visibleIds = setOf("kept-ex"),
            sessionIds = setOf("kept-ex"),
        )

        assertTrue(closed)
        assertNull(state.replaceTargetExerciseId)
        assertFalse(state.showReplaceExercisePicker)
        assertNull(state.replaceCardioTargetExerciseId)
        assertFalse(state.showReplaceCardioPicker)
        assertNull(state.createSupersetFromCatalogAnchorId)
    }

    @Test
    fun `P1-47 FramingCheckController close is idempotent`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val controller = FramingCheckController(
            scope = scope,
            spec = FramingSpec(
                preferredViews = setOf(ViewKind.SIDE),
                needsPlate = false,
                needsFeet = false,
            ),
        )
        controller.close()
        controller.close()
        scope.cancel()
    }

    @Test
    fun `P1-33 expectedSideNamesForSetIndex respects side order and selects first pending side`() {
        val ex = Exercise(
            id = "ex-uni",
            name = "Curl unilateral",
            isUnilateral = true,
            unilateralSideOrder = UnilateralSideOrder.RIGHT_LEFT,
            sets = listOf(ExerciseSet(id = "s1", targetReps = 10)),
        )
        val sideNames = ex.expectedSideNamesForSetIndex(0)
        assertEquals(listOf("right", "left"), sideNames)

        val completed = setOf(WorkoutStepRules.workingStepKey("ex-uni", 0, "right"))
        val selected = sideNames.firstOrNull { side ->
            WorkoutStepRules.workingStepKey("ex-uni", 0, side) !in completed
        }
        assertEquals("left", selected)
    }
}
