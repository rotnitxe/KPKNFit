package com.example.kpkn.domain.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestedRestEngineTest {

    @Test
    fun capsSuggestedRestAt300SecondsEvenForHeavyCompoundAtFailure() {
        val result = SuggestedRestEngine.suggest(
            SuggestedRestInput(
                plannedRestSeconds = 270,
                actualReps = 4,
                actualRpe = 10.0,
                reachedFailure = true,
                hasPartials = true,
                exerciseType = "Básico",
                bodyPart = "lower",
            ),
        )
        assertTrue(result.seconds <= SuggestedRestEngine.MAX_SUGGESTED_REST_SECONDS)
        assertEquals(300, result.seconds)
        assertFalse(result.reason.isNullOrBlank())

        val cappedFromExcessPlan = SuggestedRestEngine.suggest(
            SuggestedRestInput(
                plannedRestSeconds = 360,
                actualReps = 5,
                actualRpe = 8.0,
                exerciseType = "Básico",
            ),
        )
        assertEquals(300, cappedFromExcessPlan.seconds)
        assertFalse(cappedFromExcessPlan.reason.isNullOrBlank())
    }

    @Test
    fun increasesRestForHeavyBasicAtHighRpeOrFailureWithReason() {
        val result = SuggestedRestEngine.suggest(
            SuggestedRestInput(
                plannedRestSeconds = 120,
                actualReps = 5,
                actualRpe = 9.5,
                exerciseType = "Básico",
                bodyPart = "lower",
            ),
        )
        assertTrue("Expected upward rest suggestion > 120, was ${result.seconds}", result.seconds > 120)
        assertTrue(result.seconds <= 300)
        assertFalse(result.reason.isNullOrBlank())
    }

    @Test
    fun decreasesRestForIsolationOrLowRpeWithReason() {
        val lowRpeResult = SuggestedRestEngine.suggest(
            SuggestedRestInput(
                plannedRestSeconds = 120,
                actualReps = 12,
                actualRpe = 6.5,
                exerciseType = "Aislamiento",
            ),
        )
        assertTrue("Expected downward rest suggestion < 120, was ${lowRpeResult.seconds}", lowRpeResult.seconds < 120)
        assertFalse(lowRpeResult.reason.isNullOrBlank())

        val controlledHighRepIsolation = SuggestedRestEngine.suggest(
            SuggestedRestInput(
                plannedRestSeconds = 90,
                actualReps = 16,
                actualRpe = 7.5,
                exerciseType = "Aislamiento",
            ),
        )
        assertTrue(
            "Expected downward rest suggestion < 90, was ${controlledHighRepIsolation.seconds}",
            controlledHighRepIsolation.seconds < 90,
        )
        assertFalse(controlledHighRepIsolation.reason.isNullOrBlank())
    }

    @Test
    fun bypassesChainedTransitionsAndSpecialRestKinds() {
        val dropSetTransition = SuggestedRestEngine.suggest(
            SuggestedRestInput(
                plannedRestSeconds = 0,
                isChainedTechniqueTransition = true,
                actualReps = 4,
                reachedFailure = true,
                exerciseType = "Básico",
            ),
        )
        assertEquals(0, dropSetTransition.seconds)
        assertNull(dropSetTransition.reason)

        val restPauseTransition = SuggestedRestEngine.suggest(
            SuggestedRestInput(
                plannedRestSeconds = 15,
                isChainedTechniqueTransition = true,
                actualReps = 3,
                reachedFailure = true,
                exerciseType = "Básico",
            ),
        )
        assertEquals(15, restPauseTransition.seconds)
        assertNull(restPauseTransition.reason)

        val betweenSides = SuggestedRestEngine.suggest(
            SuggestedRestInput(
                plannedRestSeconds = 30,
                restKind = "BETWEEN_SIDES",
                reachedFailure = true,
                exerciseType = "Básico",
            ),
        )
        assertEquals(30, betweenSides.seconds)
        assertNull(betweenSides.reason)

        val supersetIntra = SuggestedRestEngine.suggest(
            SuggestedRestInput(
                plannedRestSeconds = 20,
                restKind = "SUPERSET_INTRA",
                actualRpe = 10.0,
                exerciseType = "Básico",
            ),
        )
        assertEquals(20, supersetIntra.seconds)
        assertNull(supersetIntra.reason)

        val warmup = SuggestedRestEngine.suggest(
            SuggestedRestInput(
                plannedRestSeconds = 45,
                restKind = "WARMUP",
                actualRpe = 9.5,
                exerciseType = "Básico",
            ),
        )
        assertEquals(45, warmup.seconds)
        assertNull(warmup.reason)
    }
}
