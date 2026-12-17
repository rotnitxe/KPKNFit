package com.example.kpkn.domain.workout

import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.RecordedTechniqueStatus
import com.example.kpkn.data.models.UnitModeV2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutSetLoadAdaptationFatigueTest {
    @Test
    fun `series efectivas siguientes descienden por fatiga manteniendo redondeo al material`() {
        val prev = ExerciseSet("s0", targetReps = 5, targetRIR = 2)
        val target = ExerciseSet("s1", targetReps = 5, targetRIR = 2)
        val afterSet1 = WorkoutSetLoadAdaptation.suggestNextSetLoad(
            priorSetsInSession = listOf(CompletedSet("s0", weight = 170.0, reps = 5, rir = 1)),
            nextSet = target,
            previousPlannedSet = prev,
            stepKg = 2.5,
        )
        assertNotNull(afterSet1)
        assertTrue(afterSet1!!.weightKg < 170.0)
        assertTrue(afterSet1.isDownwardAdjustment)
        assertEquals(170.0, afterSet1.referenceLoadKg ?: 0.0, 0.0)
    }

    @Test
    fun `serie no efectiva no aplica ni dispara descenso por fatiga`() {
        val prev = ExerciseSet("s0", targetReps = 5, targetRIR = 2, isIneffective = true)
        val target = ExerciseSet("s1", targetReps = 5, targetRIR = 2)
        val afterWarmupOrIneffective = WorkoutSetLoadAdaptation.suggestNextSetLoad(
            priorSetsInSession = listOf(CompletedSet("s0", weight = 60.0, reps = 5, rir = 2)),
            nextSet = target,
            previousPlannedSet = prev,
            stepKg = 2.5,
        )
        assertNotNull(afterWarmupOrIneffective)
        assertEquals(60.0, afterWarmupOrIneffective!!.weightKg, 0.0)
        assertFalse(afterWarmupOrIneffective.isDownwardAdjustment)
    }

    @Test
    fun `exceso significativo de esfuerzo sugiere ajuste descendente`() {
        val target = ExerciseSet("s", targetReps = 5, targetRIR = 3)
        val afterSet = WorkoutSetLoadAdaptation.suggestNextSetLoad(
            priorSetsInSession = listOf(CompletedSet("s0", weight = 100.0, reps = 5, rir = 1)),
            nextSet = target,
            stepKg = 2.5,
        )
        assertNotNull(afterSet)
        assertTrue(afterSet!!.weightKg < 100.0)
        assertTrue(afterSet.isAdjusted)
        assertTrue(afterSet.isDownwardAdjustment)
        assertEquals(100.0, afterSet.referenceLoadKg ?: 0.0, 0.0)
    }

    @Test
    fun `serie moderada con carga ligera redondea al salto cuando el paso supera 8 por ciento`() {
        val suggestion = WorkoutSetLoadAdaptation.suggestNextSetLoad(
            priorSetsInSession = listOf(CompletedSet("s0", weight = 15.0, reps = 12, rir = 3)),
            nextSet = ExerciseSet("s1", targetReps = 12, targetRIR = 3),
            previousPlannedSet = ExerciseSet("s0", targetReps = 12, targetRIR = 3),
            stepKg = 2.5,
        )
        assertNotNull(suggestion)
        assertEquals(15.0, suggestion!!.weightKg, 0.0)
    }

    @Test
    fun `series normales ya completadas con techniqueStatus COMPLETED siguen siendo elegibles`() {
        val suggestion = WorkoutSetLoadAdaptation.suggestNextSetLoad(
            priorSetsInSession = listOf(
                CompletedSet(
                    id = "s0",
                    weight = 80.0,
                    reps = 5,
                    rir = 1,
                    techniqueStatus = RecordedTechniqueStatus.COMPLETED,
                ),
            ),
            nextSet = ExerciseSet("s1", targetReps = 5, targetRIR = 3),
            stepKg = 2.5,
        )
        assertNotNull(suggestion)
        assertTrue(suggestion!!.weightKg < 80.0)
        assertTrue(suggestion.isAdjusted)
    }

    @Test
    fun `la desigualdad RIR vs targetRPE detecta exceso real de esfuerzo`() {
        val actualHarder = CompletedSet("s0", weight = 100.0, reps = 5, rir = 0)
        val targetModerate = ExerciseSet("s1", targetReps = 5, targetRPE = 8.0)
        assertEquals(
            15,
            WorkoutSetLoadAdaptation.reductionPercent(
                actual = actualHarder,
                target = targetModerate,
                expectedSide = null,
                expectedLoadMode = LoadModeV2.LOAD,
                expectedUnitMode = UnitModeV2.REPS,
            ),
        )
    }
}
