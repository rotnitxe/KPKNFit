package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.CustomIntensityPhrase
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.HapticIntensity
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.PreparationReport
import com.example.kpkn.data.models.PreparationReportUnit
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.UnilateralSideOrder
import com.example.kpkn.domain.workout.SupersetRules
import com.example.kpkn.domain.workout.WorkoutStructuralEditor
import com.example.kpkn.services.cardio.milestoneNotificationId
import com.example.kpkn.services.workout.VoiceSessionCommand
import com.example.kpkn.services.workout.WorkoutVoiceCommandParser
import com.example.kpkn.services.workout.WorkoutVoiceCustomPhraseRewriter
import com.example.kpkn.services.workout.shouldScheduleWorkoutRestPrealert
import com.example.kpkn.services.workout.workoutCompletionVibrationAmplitudes
import com.example.kpkn.services.workout.workoutCompletionVibrationPattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutWave6AuditRegressionTest {

    @Test
    fun `P2-01 preservePreparationReports matches longest exercise id prefix first`() {
        val ex1 = Exercise(id = "ex1", name = "Press", sets = listOf(ExerciseSet(id = "s1", targetReps = 8)))
        val ex10 = Exercise(id = "ex10", name = "Remo", sets = listOf(ExerciseSet(id = "s2", targetReps = 10)))
        val sessionBefore = Session(id = "sess", name = "A", exercises = listOf(ex1, ex10))
        // Remove ex10 only; ex1 stays intact. If ex1 matched "ex10_prep", report would stay unarchived!
        val sessionAfter = Session(id = "sess", name = "A", exercises = listOf(ex1))
        val state = WorkoutUiState(
            session = sessionBefore,
            preparationReports = mapOf(
                "ex10_prep" to PreparationReport(value = 10.0, unit = PreparationReportUnit.REPS, weightKg = 40.0, reps = 10),
                "ex1_prep" to PreparationReport(value = 8.0, unit = PreparationReportUnit.REPS, weightKg = 60.0, reps = 8),
            ),
        )

        val preserved = preservePreparationReports(state, sessionAfter)
        assertTrue(preserved.containsKey("ex1_prep"))
        assertTrue(preserved.keys.any { it.startsWith("archived:") && it.endsWith(":ex10_prep") })
    }

    @Test
    fun `P2-02 isStackedTechniqueStillOpen ignores negative indices and blank side`() {
        val ex = Exercise(id = "ex1", name = "Curl", sets = listOf(ExerciseSet(id = "s1", targetReps = 10)))
        assertFalse(isStackedTechniqueStillOpen(ex, -1, emptyMap(), "  "))
    }

    @Test
    fun `P2-08 completionKeysForRoadmapSet respects RIGHT_LEFT unilateral order`() {
        val ex = Exercise(
            id = "ex1",
            name = "Zancada",
            isUnilateral = true,
            unilateralSideOrder = UnilateralSideOrder.RIGHT_LEFT,
            sets = listOf(ExerciseSet(id = "s1", targetReps = 10)),
        )
        assertEquals(listOf("ex1_0_R", "ex1_0_L"), WorkoutStepRules.completionKeysForRoadmapSet(ex, 0))
    }

    @Test
    fun `P2-09 createSuperset ignores blank groupId and P2-10 reorderExercisesByIds deduplicates ids`() {
        val ex1 = Exercise(id = "e1", name = "A")
        val ex2 = Exercise(id = "e2", name = "B")
        val session = Session(id = "s", name = "S", exercises = listOf(ex1, ex2))

        assertEquals(session, SupersetRules.createSuperset(session, "  ", listOf("e1", "e2"), 60, 120))
        val reordered = WorkoutStructuralEditor.reorderExercisesByIds(session, null, listOf("e2", "e2", "e1"))
        assertEquals(listOf("e2", "e1"), reordered.exercises.map { it.id })
    }

    @Test
    fun `P2-12 vibration amplitudes match pattern length and prealert guards zero duration`() {
        HapticIntensity.entries.forEach { intensity ->
            assertEquals(
                workoutCompletionVibrationPattern(intensity).size,
                workoutCompletionVibrationAmplitudes(intensity).size,
            )
        }
        assertFalse(shouldScheduleWorkoutRestPrealert(0, 3))
        assertFalse(shouldScheduleWorkoutRestPrealert(10, -1))
        assertTrue(shouldScheduleWorkoutRestPrealert(10, 3))
    }

    @Test
    fun `P2-14 milestoneNotificationId produces distinct positive ids for negative string hashes`() {
        val id1 = milestoneNotificationId("abc-neg-hash", 1)
        val id2 = milestoneNotificationId("abc-neg-hash", 2)
        assertTrue(id1 >= 1)
        assertTrue(id2 >= 1)
        assertTrue(id1 != id2)
    }

    @Test
    fun `P2-18 custom phrase rewriter matches longer phrases first and parser rejects blank transcript`() {
        val phrases = listOf(
            CustomIntensityPhrase(phrase = "duro", kind = "RPE", value = 8.0),
            CustomIntensityPhrase(phrase = "muy duro ya", kind = "RPE", value = 9.5),
            CustomIntensityPhrase(phrase = "roto nan", kind = "RPE", value = Double.NaN),
        )
        val rewritten = WorkoutVoiceCustomPhraseRewriter.rewrite("10 reps muy duro ya roto nan", phrases)
        assertTrue(rewritten.contains("rpe 9.5"))
        assertFalse(rewritten.contains("NaN"))
        assertEquals(
            VoiceSessionCommand.Unknown(""),
            WorkoutVoiceCommandParser.parseCommand("   ", false, false, false, false),
        )
    }

    @Test
    fun `P2-19 buildIntensityCarouselItems clamps out-of-range targetRir cleanly`() {
        val items = buildIntensityCarouselItems(
            plannedIntensityMode = IntensityMode.RIR,
            reportedIntensityMode = IntensityMode.RIR,
            targetRir = 250,
            targetRpe = null,
            preferredFallback = IntensityMode.RIR,
        )
        // Clamped targetRir=10 -> maxRir=13 (14 numeric items 13..0 + FALLO = 15 items)
        assertEquals(15, items.size)
    }
}
