package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.ApreBlockReference
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.PrReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutPrescriptionDeltaTest {

    @Test
    fun `exercise level snapshot propagates apreBlock prFor1RM and customUnit`() {
        val beforeEx = Exercise(id = "ex", name = "Press banca")
        val afterEx = beforeEx.copy(
            apreBlock = ApreBlockReference(xrmReps = 6, setIds = listOf("s1", "s2", "s3", "s4"), incrementKg = 5.0),
            prFor1RM = PrReference(weight = 100.0, reps = 5),
            customUnit = "brazadas",
        )
        val futureEx = Exercise(id = "ex-future", name = "Press banca")
        val updated = applyExerciseLevelPrescriptionSnapshot(
            current = futureEx,
            before = ExerciseLevelPrescriptionSnapshot.from(beforeEx),
            after = ExerciseLevelPrescriptionSnapshot.from(afterEx),
            source = false,
        )
        assertEquals(afterEx.apreBlock, updated.apreBlock)
        assertEquals(afterEx.prFor1RM, updated.prFor1RM)
        assertEquals("brazadas", updated.customUnit)
    }

    @Test
    fun `future occurrence numeric deltas are clamped safely`() {
        val beforeSet = ExerciseSet(id = "s0", targetReps = 10, weight = 50.0, targetRIR = 3)
        val afterSet = beforeSet.copy(targetReps = 4, weight = 30.0, targetRIR = 1)
        val delta = PrescriptionSetDelta(
            setOrdinal = 0,
            targetSetId = "s0",
            before = SetPrescriptionSnapshot.from(beforeSet),
            after = SetPrescriptionSnapshot.from(afterSet),
        )
        val lighterFuture = ExerciseSet(id = "s-fut", targetReps = 4, weight = 10.0, targetRIR = 1)
        val patched = delta.applyTo(lighterFuture, source = false)!!
        assertEquals(1, patched.targetReps)
        assertEquals(0.0, patched.weight ?: -1.0, 0.0)
        assertEquals(0, patched.targetRIR)
        assertTrue(patched.targetRIR!! in 0..10)
    }

    @Test
    fun `exiting apreBlock clears apreBlock in snapshot`() {
        val beforeEx = Exercise(
            id = "ex",
            name = "Press",
            apreBlock = ApreBlockReference(6, listOf("s1", "s2", "s3", "s4")),
        )
        val afterEx = beforeEx.copy(apreBlock = null)
        val futureEx = Exercise(
            id = "ex-future",
            name = "Press",
            apreBlock = ApreBlockReference(6, listOf("s1", "s2", "s3", "s4")),
        )
        val updated = applyExerciseLevelPrescriptionSnapshot(
            current = futureEx,
            before = ExerciseLevelPrescriptionSnapshot.from(beforeEx),
            after = ExerciseLevelPrescriptionSnapshot.from(afterEx),
            source = false,
        )
        assertNull(updated.apreBlock)
    }
}
