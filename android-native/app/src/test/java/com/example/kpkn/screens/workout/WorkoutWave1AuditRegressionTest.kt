package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.WeekVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutWave1AuditRegressionTest {

    @Test
    fun `P0-02 restoreWorkoutPlan clamps out-of-bounds cursor and trims pendingStructuralChanges`() {
        val ex1 = Exercise(
            id = "ex1",
            name = "Press banca",
            sets = listOf(ExerciseSet(id = "s1", targetReps = 8)),
        )
        val ex2 = Exercise(
            id = "ex2",
            name = "Remo",
            sets = listOf(ExerciseSet(id = "s2", targetReps = 10), ExerciseSet(id = "s3", targetReps = 10)),
        )
        val snapshotSession = Session(id = "sess", name = "A", exercises = listOf(ex1))
        val mutatedSession = Session(id = "sess", name = "A", exercises = listOf(ex1, ex2))

        val change = PendingStructuralChange.AddExercise(
            afterExerciseId = "ex1",
            newExerciseId = "ex2",
            newExerciseName = "Remo",
        )
        val snapshot = GodModeUndoSnapshot(
            label = "Agregar ejercicio",
            session = snapshotSession,
            currentExerciseIdx = 0,
            currentSetIdx = 0,
            activeStepKey = "ex1_0",
            activeMode = WeekVariant.A,
            pendingStructuralChangesCount = 0,
        )
        val state = WorkoutUiState(
            session = mutatedSession,
            activeMode = WeekVariant.A,
            currentExerciseIdx = 1,
            currentSetIdx = 1,
            activeStepKey = "ex2_1",
            pendingStructuralChanges = listOf(change),
            pendingStructuralPersistence = change,
            setDrafts = mapOf("ex1_0" to WorkoutSetDraft(weightText = "80")),
        )

        val restored = restoreWorkoutPlan(state, snapshot)

        assertEquals(0, restored.currentExerciseIdx)
        assertEquals(0, restored.currentSetIdx)
        assertEquals("ex1_0", restored.activeStepKey)
        assertTrue(restored.pendingStructuralChanges.isEmpty())
        assertNull(restored.pendingStructuralPersistence)
        assertEquals("80", restored.setDrafts["ex1_0"]?.weightText)
    }

    @Test
    fun `P0-02 restoreWorkoutPlan clamps cursor even when snapshot index exceeds restored sets`() {
        val singleSetEx = Exercise(
            id = "ex1",
            name = "Sentadilla",
            sets = listOf(ExerciseSet(id = "s1", targetReps = 5)),
        )
        val snapshot = GodModeUndoSnapshot(
            label = "Quitar",
            session = Session(id = "sess", name = "A", exercises = listOf(singleSetEx)),
            currentExerciseIdx = 4,
            currentSetIdx = 3,
            activeStepKey = "missing_3",
            activeMode = WeekVariant.A,
            pendingStructuralChangesCount = 1,
        )
        val state = WorkoutUiState(
            session = Session(id = "sess", name = "A", exercises = listOf(singleSetEx)),
            activeMode = WeekVariant.A,
            pendingStructuralChanges = listOf(
                PendingStructuralChange.AddSet(exerciseId = "ex1", exerciseName = "Sentadilla"),
                PendingStructuralChange.AddSet(exerciseId = "ex1", exerciseName = "Sentadilla"),
            ),
        )

        val restored = restoreWorkoutPlan(state, snapshot)

        assertEquals(0, restored.currentExerciseIdx)
        assertEquals(0, restored.currentSetIdx)
        assertEquals("ex1_0", restored.activeStepKey)
        assertEquals(1, restored.pendingStructuralChanges.size)
    }

    @Test
    fun `P0-04 pendingReplacementSets returns empty when all sets are completed`() {
        val source = Exercise(
            id = "ex1",
            name = "Press",
            sets = listOf(ExerciseSet(id = "s1"), ExerciseSet(id = "s2")),
        )
        val replacement = Exercise(
            id = "ex1",
            name = "Press inclinado",
            sets = listOf(ExerciseSet(id = "r1"), ExerciseSet(id = "r2")),
        )
        val completed = mapOf(
            "ex1_0" to CompletedSet(id = "cs1", weight = 80.0, reps = 8),
            "ex1_1" to CompletedSet(id = "cs2", weight = 80.0, reps = 8),
        )

        val pending = pendingReplacementSets(source, replacement, completed, emptySet())
        assertTrue(pending.isEmpty())
    }
}
