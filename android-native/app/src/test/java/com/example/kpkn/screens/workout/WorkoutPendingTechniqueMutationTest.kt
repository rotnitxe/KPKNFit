package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.*
import com.example.kpkn.domain.sessionassistant.SeriesTechnique
import com.example.kpkn.domain.sessionassistant.applyMarkedSeriesTechnique
import com.example.kpkn.domain.sessionassistant.applyQuickSeriesTechnique
import com.example.kpkn.domain.sessionassistant.withTechnique
import com.example.kpkn.domain.workout.MyoRepsPreset
import com.example.kpkn.domain.workout.SetTechniqueScope
import com.example.kpkn.domain.workout.isInlineEditorScheduledTechnique
import com.example.kpkn.domain.workout.resolveScheduledTechniqueExecution
import com.example.kpkn.domain.workout.scheduledTechniquePlan
import com.example.kpkn.domain.workout.techniqueScope
import org.junit.Assert.*
import org.junit.Test

class WorkoutPendingTechniqueMutationTest {
    @Test fun assistedDropsIncreaseHelpInBothMarkedAndScheduledFlows() {
        val sets = listOf(ExerciseSet("base", weight = 30.0, loadModeV2 = LoadModeV2.ASSISTED),
            ExerciseSet("drop", weight = 30.0, loadModeV2 = LoadModeV2.ASSISTED))
        assertEquals(35.0, applyMarkedSeriesTechnique(sets, setOf(1), SeriesTechnique.DROPSET)[1].weight!!, 0.0)
        val scheduled = sets[0].copy(isDropSet = true, plannedIntensityTechniques = listOf(
            PlannedTechnique("scheduled", TechniqueType.DROP_SET, params = mapOf("betweenMarked" to "true", "weightPcts" to "-5", "count" to "1"))))
        val next = scheduled.resolveScheduledTechniqueExecution(
            currentLoad = 30.0, normalRestSeconds = 90, loadMode = LoadModeV2.ASSISTED)
        assertEquals(35.0, next!!.nextLoad!!, 0.0)
    }
    @Test fun aBatchChangesBothExercisesAndProtectsAnOutOfOrderOrHalfRecordedSet() {
        val a = Exercise("a", "A", sets = listOf(ExerciseSet("a0"), ExerciseSet("a1")))
        val b = Exercise("b", "B", isUnilateral = true, sets = listOf(ExerciseSet("b0"), ExerciseSet("b1")))
        val state = WorkoutUiState(session = Session("s", "S", exercises = listOf(a, b)), currentSetIdx = 1,
            completedSets = mapOf("a_1" to CompletedSet("done"), "b_0_L" to CompletedSet("left", side = "left")))
        val changed = pendingTechniqueMutation(state, setOf("a", "b"), SeriesTechnique.REST_PAUSE)!!
        val changedA = changed.allExercises().first { it.id == "a" }
        val changedB = changed.allExercises().first { it.id == "b" }
        assertTrue(changedA.sets.first { it.id == "a0" }.isRestPause)
        assertEquals(a.sets[1], changedA.sets.first { it.id == "a1" })
        assertEquals(b.sets[0], changedB.sets.first { it.id == "b0" })
        assertTrue(changedB.sets.first { it.id == "b1" }.isRestPause)
    }

    @Test fun convertingS2ToS4AsDropSetAndRestPauseMakesAllTargetSetsChainedVolumeReplaced() {
        val ex = Exercise(
            id = "ex1",
            name = "Press",
            sets = List(4) { i -> ExerciseSet("s$i", targetReps = 10, weight = 60.0) },
        )
        val state = WorkoutUiState(session = Session("s", "S", exercises = listOf(ex)))

        val dropSession = pendingTechniqueMutation(
            state = state,
            exerciseIds = setOf("ex1"),
            technique = SeriesTechnique.DROPSET,
            requested = mapOf("ex1" to setOf(1, 2, 3)),
        )!!
        val dropSets = dropSession.allExercises().single().sets
        assertEquals(SetTechniqueScope.NONE, dropSets[0].techniqueScope())
        assertFalse(dropSets[0].isDropSet)
        for (idx in 1..3) {
            val s = dropSets[idx]
            assertEquals(SetTechniqueScope.VOLUME_REPLACED, s.techniqueScope())
            assertTrue(s.isDropSet)
            assertFalse(s.isInlineEditorScheduledTechnique())
            val params = s.plannedIntensityTechniques.first().params
            assertEquals("true", params["chainSet"])
            assertEquals("true", params["betweenMarked"])
        }
        assertEquals(55.0, dropSets[1].weight!!, 0.01)
        assertEquals(50.0, dropSets[2].weight!!, 0.01)
        assertEquals(45.0, dropSets[3].weight!!, 0.01)

        val rpSession = pendingTechniqueMutation(
            state = state,
            exerciseIds = setOf("ex1"),
            technique = SeriesTechnique.REST_PAUSE,
            requested = mapOf("ex1" to setOf(1, 2, 3)),
        )!!
        val rpSets = rpSession.allExercises().single().sets
        assertEquals(SetTechniqueScope.NONE, rpSets[0].techniqueScope())
        assertFalse(rpSets[0].isRestPause)
        for (idx in 1..3) {
            val s = rpSets[idx]
            assertEquals(SetTechniqueScope.VOLUME_REPLACED, s.techniqueScope())
            assertTrue(s.isRestPause)
            assertFalse(s.isInlineEditorScheduledTechnique())
            val params = s.plannedIntensityTechniques.first().params
            assertEquals("true", params["chainSet"])
            assertEquals("true", params["betweenMarked"])
        }
    }

    @Test fun soloS2AsDropSetOrRestPauseIsChainedVolumeReplacedWithExpectedLoadAndPause() {
        val ex = Exercise(
            id = "ex1",
            name = "Curl",
            sets = List(3) { i -> ExerciseSet("s$i", targetReps = 10, weight = 80.0, restAfterSeconds = 180) },
        )
        val state = WorkoutUiState(session = Session("s", "S", exercises = listOf(ex)))

        val soloDrop = pendingTechniqueMutation(state, setOf("ex1"), SeriesTechnique.DROPSET, mapOf("ex1" to setOf(1)))!!
            .allExercises().single().sets[1]
        assertEquals(SetTechniqueScope.VOLUME_REPLACED, soloDrop.techniqueScope())
        assertTrue(soloDrop.isDropSet)
        assertFalse(soloDrop.isInlineEditorScheduledTechnique())
        assertEquals(75.0, soloDrop.weight!!, 0.01)

        val soloRp = pendingTechniqueMutation(state, setOf("ex1"), SeriesTechnique.REST_PAUSE, mapOf("ex1" to setOf(1)))!!
            .allExercises().single().sets[1]
        assertEquals(SetTechniqueScope.VOLUME_REPLACED, soloRp.techniqueScope())
        assertTrue(soloRp.isRestPause)
        assertFalse(soloRp.isInlineEditorScheduledTechnique())
        assertEquals(15, soloRp.scheduledTechniquePlan()?.pauseSeconds)

        val quickDrop = applyQuickSeriesTechnique(ex, emptyMap(), fromIndex = 1, technique = SeriesTechnique.DROPSET)
        assertEquals(SetTechniqueScope.NONE, quickDrop.sets[0].techniqueScope())
        assertEquals(SetTechniqueScope.VOLUME_REPLACED, quickDrop.sets[1].techniqueScope())
        assertEquals(75.0, quickDrop.sets[1].weight!!, 0.01)
    }

    @Test fun inlineEditorRestPauseStaysInlineScheduledEvenWith180sRestAfterSeconds() {
        val base = ExerciseSet(id = "inline-rp", targetReps = 12, weight = 50.0)
        val inlineRp = MyoRepsPreset.applyTo(base).copy(restAfterSeconds = 180)
        assertTrue(inlineRp.isRestPause)
        assertTrue(inlineRp.isInlineEditorScheduledTechnique())
        assertEquals("true", inlineRp.plannedIntensityTechniques.first().params["inlineEditor"])
    }
}
