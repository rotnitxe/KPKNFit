package com.example.kpkn.domain.workout

import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.RecordedSetPayload
import com.example.kpkn.data.models.RepRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossSessionLoadAdaptationTest {

    @Test
    fun metRepsAndIntensityWithHigherPriorLoadNeverRegressesToLowerAuthoredWeight() {
        val previousActual = CompletedSet(
            id = "prev-1",
            weight = 85.0,
            reps = 8,
            rir = 2,
            recordedPayloadV3 = RecordedSetPayload(
                exerciseId = "ex-1",
                plannedRepRange = RepRange(8, 8),
            ),
        )
        val targetSet = ExerciseSet(
            id = "target-1",
            targetReps = 8,
            targetRIR = 2,
            weight = 70.0,
        )

        val result = WorkoutSetLoadAdaptation.suggestCrossSessionLoad(
            previousActual = previousActual,
            targetSet = targetSet,
            authoredWeight = 70.0,
            stepKg = 2.5,
        )

        assertNotNull(result)
        assertEquals(85.0, result!!.weightKg, 0.01)
        assertFalse(result.isDownwardAdjustment)
        assertEquals(85.0, result.referenceLoadKg, 0.01)
    }

    @Test
    fun e1rmProjectionAvoidsBlind20PercentDropWhenRepsMissOrRepTargetIncreases() {
        // Case B: missed planned 6 reps (got 3 @ RIR 0) with 180 kg -> realistic e1RM ~190.6 kg -> 162.5 kg (not 144 kg / -20%)
        val missedRepsActual = CompletedSet(
            id = "prev-2",
            weight = 180.0,
            reps = 3,
            rir = 0,
            recordedPayloadV3 = RecordedSetPayload(
                exerciseId = "ex-2",
                plannedRepRange = RepRange(6, 6),
            ),
        )
        val targetSet = ExerciseSet(
            id = "target-2",
            targetReps = 6,
            targetRIR = 0,
            weight = 180.0,
        )

        val result = WorkoutSetLoadAdaptation.suggestCrossSessionLoad(
            previousActual = missedRepsActual,
            targetSet = targetSet,
            authoredWeight = 180.0,
            stepKg = 2.5,
        )

        assertNotNull(result)
        assertTrue(
            "Expected realistic e1RM load in [160.0, 165.0], was ${result!!.weightKg}",
            result.weightKg in 160.0..165.0,
        )
        assertTrue("Must avoid -20% drop (144 kg), was ${result.weightKg}", result.weightKg > 144.0)
        assertTrue(result.isDownwardAdjustment)
        assertEquals(180.0, result.referenceLoadKg, 0.01)
    }

    @Test
    fun incompleteRomCapsSuggestionAtLeast15PercentDownward() {
        val incompleteRomActual = CompletedSet(
            id = "prev-3",
            weight = 100.0,
            reps = 8,
            rir = 2,
            rom = 80,
            recordedPayloadV3 = RecordedSetPayload(
                exerciseId = "ex-3",
                plannedRepRange = RepRange(8, 8),
                romPercent = 80,
            ),
        )
        val targetSet = ExerciseSet(
            id = "target-3",
            targetReps = 8,
            targetRIR = 2,
            weight = 100.0,
        )

        val result = WorkoutSetLoadAdaptation.suggestCrossSessionLoad(
            previousActual = incompleteRomActual,
            targetSet = targetSet,
            authoredWeight = 100.0,
            stepKg = 2.5,
        )

        assertNotNull(result)
        assertTrue("Expected <= 15% reduction cap (<= 85 kg), was ${result!!.weightKg}", result.weightKg <= 85.0 + 1e-4)
        assertEquals(85.0, result.weightKg, 0.01)
        assertTrue(result.isDownwardAdjustment)
        assertEquals(100.0, result.referenceLoadKg, 0.01)
    }
}
