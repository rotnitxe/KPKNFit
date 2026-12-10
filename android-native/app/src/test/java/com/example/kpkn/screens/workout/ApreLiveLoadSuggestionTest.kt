package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.ApreBlockReference
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.SetPurpose
import com.example.kpkn.data.models.TrainingMode
import com.example.kpkn.data.models.WorkoutContextProfile
import com.example.kpkn.domain.calculations.calculateSuggestedLoad
import com.example.kpkn.domain.calibration.AcceptedCalibrationReference
import com.example.kpkn.domain.calibration.CalibrationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ApreLiveLoadSuggestionTest {

    private fun controllerFor(stateProvider: () -> WorkoutUiState): WorkoutLoadSuggestionController =
        WorkoutLoadSuggestionController(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            getState = stateProvider,
            updateState = {},
            ports = object : WorkoutLoadSuggestionController.Ports {
                override fun visibleExercises(state: WorkoutUiState): List<Exercise> = state.session?.exercises.orEmpty()
                override fun isSetDone(
                    completedSets: Map<String, CompletedSet>,
                    exerciseId: String,
                    setIdx: Int,
                    isUnilateral: Boolean,
                ): Boolean = completedSets.containsKey("${exerciseId}_$setIdx")

                override fun effectiveLoadModeForExercise(exercise: Exercise, setIdx: Int?): LoadModeV2 =
                    exercise.sets.getOrNull(setIdx ?: 0)?.loadModeV2 ?: LoadModeV2.LOAD

                override fun canonicalExerciseKey(exercise: Exercise): String = exercise.name.lowercase()
                override fun getWeightSuggestion(exercise: Exercise, setIdx: Int, activeTag: String?): WeightSuggestion? = null
                override fun getExerciseHistory(
                    exerciseDbId: String,
                    limit: Int,
                    preferredTag: String?,
                ): List<ExerciseHistoryEntry> = emptyList()

                override fun activeContextProfile(exerciseId: String): WorkoutContextProfile? = null
            },
        )

    private fun apre6Exercise(withWeights: Boolean = true): Exercise = Exercise(
        id = "ex-apre6",
        name = "Press Plano en Máquina Convergente",
        trainingMode = TrainingMode.REPS,
        reference1RM = 120.0,
        nativeProgressionManaged = false,
        apreBlock = ApreBlockReference(6, listOf("s1", "s2", "s3", "s4")),
        sets = listOf(
            ExerciseSet(id = "s1", targetReps = 10, weight = if (withWeights) 50.0 else null),
            ExerciseSet(id = "s2", targetReps = 6, weight = if (withWeights) 75.0 else null),
            ExerciseSet(
                id = "s3",
                targetReps = null,
                purpose = SetPurpose.AMRAP,
                amrapMinimumReps = 6,
                weight = if (withWeights) 100.0 else null,
            ),
            ExerciseSet(
                id = "s4",
                targetReps = null,
                purpose = SetPurpose.AMRAP,
                amrapMinimumReps = 6,
                weight = if (withWeights) 100.0 else null,
            ),
        ),
    )

    @Test
    fun apreBlockPreserves50_75_100_100PlanLoadsEvenWhenOneRmIsPresent() {
        val exercise = apre6Exercise(withWeights = true)
        assertEquals(50.0, calculateSuggestedLoad(exercise, exercise.sets[0])!!, 0.01)
        assertEquals(75.0, calculateSuggestedLoad(exercise, exercise.sets[1])!!, 0.01)
        assertEquals(100.0, calculateSuggestedLoad(exercise, exercise.sets[2])!!, 0.01)
        assertEquals(100.0, calculateSuggestedLoad(exercise, exercise.sets[3])!!, 0.01)

        val state = WorkoutUiState(session = Session(id = "s", name = "Test", exercises = listOf(exercise)))
        val controller = controllerFor { state }

        val s1 = controller.getContextualLoadSuggestion(exercise, 0)
        val s2 = controller.getContextualLoadSuggestion(exercise, 1)
        val s3 = controller.getContextualLoadSuggestion(exercise, 2)
        val s4 = controller.getContextualLoadSuggestion(exercise, 3)

        assertNotNull(s1)
        assertEquals(50.0, s1!!.suggestedWeight, 0.01)
        assertEquals(WorkoutLoadSuggestionSource.PROGRAM, s1.source)
        assertEquals(75.0, s2!!.suggestedWeight, 0.01)
        assertEquals(100.0, s3!!.suggestedWeight, 0.01)
        assertEquals(100.0, s4!!.suggestedWeight, 0.01)
    }

    @Test
    fun completingApreSet1DoesNotTriggerIntraSessionAdaptationOnSet2ThroughSet4() {
        val exercise = apre6Exercise(withWeights = true)
        val completed = mapOf(
            "ex-apre6_0" to CompletedSet(
                id = "c1",
                weight = 50.0,
                reps = 10,
                rpe = 6.0,
            ),
        )
        val state = WorkoutUiState(
            session = Session(id = "s", name = "Test", exercises = listOf(exercise)),
            completedSets = completed,
        )
        val controller = controllerFor { state }

        val s2 = controller.getContextualLoadSuggestion(exercise, 1)
        val s3 = controller.getContextualLoadSuggestion(exercise, 2)

        assertEquals(75.0, s2!!.suggestedWeight, 0.01)
        assertEquals(WorkoutLoadSuggestionSource.PROGRAM, s2.source)
        assertEquals(100.0, s3!!.suggestedWeight, 0.01)
    }

    @Test
    fun apreBlockWithNullSetWeightsComputesFromApre50And75RecipeNeverStrengthModel() {
        val exercise = apre6Exercise(withWeights = false)
        assertEquals(50.0, calculateSuggestedLoad(exercise, exercise.sets[0])!!, 0.01)
        assertEquals(75.0, calculateSuggestedLoad(exercise, exercise.sets[1])!!, 0.01)
        assertEquals(100.0, calculateSuggestedLoad(exercise, exercise.sets[2])!!, 0.01)
        assertEquals(100.0, calculateSuggestedLoad(exercise, exercise.sets[3])!!, 0.01)
    }

    @Test
    fun acceptedCalibrationReferenceDoesNotOverrideApreSets() {
        val exercise = apre6Exercise(withWeights = true)
        val state = WorkoutUiState(
            session = Session(id = "s", name = "Test", exercises = listOf(exercise)),
            acceptedCalibrationReferences = listOf(
                AcceptedCalibrationReference(
                    context = CalibrationContext(
                        configurationId = exercise.id,
                        equipmentKey = "${exercise.id}|LOAD|na|na|na|na",
                    ),
                    capacityKg = 140.0,
                    acceptedAtEpochMillis = 1L,
                ),
            ),
        )
        assertNull(acceptedCalibrationLoad(state, exercise, 0, null, now = 2L))
        assertNull(acceptedCalibrationLoad(state, exercise, 1, null, now = 2L))
    }
}
