package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.RepRange
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.SessionPart
import com.example.kpkn.data.models.UnilateralMode
import com.example.kpkn.data.models.UnilateralTarget
import com.example.kpkn.data.models.effectiveRepRange
import com.example.kpkn.data.models.effectiveRepRangeForSide
import com.example.kpkn.data.models.effectiveTargetRepsForSide
import org.junit.Assert.assertEquals
import org.junit.Test

class UnilateralTargetRepsTest {

    @Test
    fun effectiveRepRangeForSidePrioritizesFixedSideTargetOverStaleRootFive() {
        val set = ExerciseSet(
            id = "s1",
            targetReps = 5,
            leftTarget = UnilateralTarget(targetReps = 8),
            rightTarget = UnilateralTarget(targetRepsRange = RepRange(6, 10)),
        )

        assertEquals(RepRange(8, 8), set.leftTarget?.effectiveRepRange())
        assertEquals(RepRange(8, 8), set.effectiveRepRangeForSide("left"))
        assertEquals(8, set.effectiveTargetRepsForSide("left"))
        assertEquals(RepRange(6, 10), set.effectiveRepRangeForSide("right"))
        assertEquals(10, set.effectiveTargetRepsForSide("right"))
        assertEquals(RepRange(5, 5), set.effectiveRepRangeForSide(null))
    }

    @Test
    fun seriesOptionsSummaryShowsSideRepTargetInsteadOfStaleRootFive() {
        val exercise = Exercise(
            id = "ex-uni",
            name = "Extensión unilateral",
            unilateralMode = UnilateralMode.UNILATERAL_PAIRED,
            sets = listOf(
                ExerciseSet(
                    id = "s1",
                    targetReps = 5,
                    weight = 60.0,
                    leftTarget = UnilateralTarget(targetReps = 8, weight = 60.0),
                    rightTarget = UnilateralTarget(targetReps = 8, weight = 60.0),
                ),
            ),
        )

        val summary = seriesOptionsSummary(exercise, setIndex = 0, completedSets = emptyMap())
        assertEquals("60\u00A0kg\u00A0×\u00A08", summary.detail)
    }

    @Test
    fun reconcileRuntimeUpdatesPendingDraftFromFiveToEightButKeepsManualUserEntry() {
        val beforeSet = ExerciseSet(
            id = "s1",
            targetReps = 5,
            leftTarget = UnilateralTarget(targetReps = 5),
            rightTarget = UnilateralTarget(targetReps = 5),
        )
        val afterSet = ExerciseSet(
            id = "s1",
            targetReps = 8,
            leftTarget = UnilateralTarget(targetReps = 8),
            rightTarget = UnilateralTarget(targetReps = 8),
        )
        val beforeEx = Exercise(
            id = "ex1",
            name = "Curl",
            unilateralMode = UnilateralMode.UNILATERAL_PAIRED,
            sets = listOf(beforeSet),
        )
        val afterEx = beforeEx.copy(sets = listOf(afterSet))
        val beforeSession = Session(id = "sess", name = "A", parts = listOf(SessionPart(id = "p1", name = "Main", exercises = listOf(beforeEx))))
        val afterSession = beforeSession.copy(parts = listOf(SessionPart(id = "p1", name = "Main", exercises = listOf(afterEx))))

        val runtime = LiveEditRuntime(
            persistedLoadModeBySet = emptyMap(),
            persistedLoadModeByExercise = emptyMap(),
            setDrafts = mapOf(
                workoutSetKey("ex1", 0, "left") to WorkoutSetDraft(valueText = "5", isDirty = false),
                workoutSetKey("ex1", 0, "right") to WorkoutSetDraft(valueText = "12", isDirty = true),
            ),
        )

        val reconciled = reconcileRuntimeWithPlanEdit(
            previous = beforeSession,
            next = afterSession,
            completedSets = emptyMap<String, Any>(),
            exerciseTags = emptyMap(),
            runtime = runtime,
        )

        assertEquals("8", reconciled.setDrafts[workoutSetKey("ex1", 0, "left")]?.valueText)
        assertEquals("12", reconciled.setDrafts[workoutSetKey("ex1", 0, "right")]?.valueText)
    }
}
