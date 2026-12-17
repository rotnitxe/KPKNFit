package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.UnilateralMode
import com.example.kpkn.data.models.UnilateralSideOrder
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.WorkoutContextProfile
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.domain.exercises.resolvedCanonicalExerciseId
import com.example.kpkn.domain.workout.WorkoutSetLoadAdaptation
import com.example.kpkn.domain.workout.WorkoutTagResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveLoadConsistencyAuditTest {

    private val bodyToneId = "11111111-1111-4111-8111-111111111111"
    private val emptyNewTagId = "22222222-2222-4222-8222-222222222222"

    @Test
    fun switchingToBrandNewTagDropsPreviousTagSuggestionAndPrevents30KgJump() {
        val hipThrust = Exercise(
            id = "ex-hip",
            name = "Hip Thrust",
            exerciseDbId = "hip_thrust",
            catalogConfigurationId = "hip_thrust__machine",
            sets = listOf(
                ExerciseSet(id = "s0", targetReps = 5, weight = 160.0, loadModeV2 = LoadModeV2.LOAD),
            ),
        )
        val canonicalKey = hipThrust.resolvedCanonicalExerciseId()
        val bodyTone = WorkoutTagResolver.withNormalized(
            WorkoutTag(id = bodyToneId, name = "BodyTone", exerciseKey = canonicalKey, isDefault = false),
        )
        val brandNew = WorkoutTagResolver.withNormalized(
            WorkoutTag(id = emptyNewTagId, name = "BodyTone (II)", exerciseKey = canonicalKey, isDefault = false),
        )
        var state = WorkoutUiState(
            session = Session(id = "sess", name = "Glúteo", exercises = listOf(hipThrust)),
            userCreatedTags = mapOf(canonicalKey to listOf(bodyTone, brandNew)),
            exerciseTags = mapOf(hipThrust.id to bodyTone.name),
            activeTagsByExercise = mapOf(hipThrust.id to listOf(bodyTone.id)),
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller = WorkoutLoadSuggestionController(
                scope = scope,
                getState = { state },
                updateState = { transform -> state = transform(state) },
                computeDispatcher = Dispatchers.Unconfined,
                ports = object : WorkoutLoadSuggestionController.Ports {
                    override fun visibleExercises(state: WorkoutUiState) = state.session?.allExercises().orEmpty()
                    override fun isSetDone(completedSets: Map<String, CompletedSet>, exerciseId: String, setIdx: Int, isUnilateral: Boolean) = false
                    override fun effectiveLoadModeForExercise(exercise: Exercise, setIdx: Int?) = LoadModeV2.LOAD
                    override fun canonicalExerciseKey(exercise: Exercise) = exercise.resolvedCanonicalExerciseId()
                    override fun getWeightSuggestion(exercise: Exercise, setIdx: Int, activeTag: String?) = null
                    override fun getExerciseHistory(exerciseDbId: String, limit: Int, preferredTag: String?): List<ExerciseHistoryEntry> =
                        emptyList()
                    override fun activeContextProfile(exerciseId: String): WorkoutContextProfile? = null
                    override fun lastComparableSet(
                        exercise: Exercise,
                        setIdx: Int,
                        side: String?,
                        tagId: String?,
                        loadMode: LoadModeV2,
                        unitMode: UnitModeV2,
                    ): CompletedSet? = if (tagId == bodyToneId) {
                        CompletedSet(id = "prev-bt", weight = 160.0, reps = 6, rir = 1, tagId = bodyToneId, setIndex = 0)
                    } else null

                    override fun loadIncrementKg(exercise: Exercise, setIdx: Int) = 2.5
                },
            )

            // Under BodyTone (non-authored / history present): adaptive progression works on BodyTone history.
            val underBodyTone = controller.getContextualLoadSuggestion(hipThrust, 0, activeTag = bodyTone.name)
            assertNotNull(underBodyTone)
            assertTrue(
                "No debe inventar saltos de +30 kg sobre la carga real previa (160 kg): ${underBodyTone!!.suggestedWeight}",
                underBodyTone.suggestedWeight in 160.0..170.0,
            )

            // Switch to empty brand-new tag BodyTone (II).
            state = state.copy(
                exerciseTags = mapOf(hipThrust.id to brandNew.name),
                activeTagsByExercise = mapOf(hipThrust.id to listOf(brandNew.id)),
            )
            controller.refreshLoadSuggestions(state)
            val underNewTag = controller.getContextualLoadSuggestion(hipThrust, 0, activeTag = brandNew.name)
            assertNull("Una etiqueta nueva sin historial ni referencia no debe heredar ni sugerir +30 kg desde BodyTone", underNewTag)
            assertTrue(state.loadSuggestions.isEmpty())
            assertTrue(controller.canInheritAuthoredLoadForActiveTag(state, hipThrust, bodyTone.name).not())
            assertTrue(controller.canInheritAuthoredLoadForActiveTag(state, hipThrust, brandNew.name).not())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun crossSessionLoadRespectsConfiguredIncrementAndBounds() {
        val previous = CompletedSet(
            id = "prev",
            weight = 160.0,
            reps = 6,
            rir = 1,
            tagId = bodyToneId,
            setIndex = 0,
        )
        val target = ExerciseSet(
            id = "s0",
            targetReps = 5,
            targetRIR = 2,
            weight = 160.0,
            loadModeV2 = LoadModeV2.LOAD,
        )
        val result = WorkoutSetLoadAdaptation.suggestCrossSessionLoad(
            previousActual = previous,
            targetSet = target,
            authoredWeight = 160.0,
            stepKg = 2.5,
        )
        assertNotNull(result)
        assertNotEquals(190.0, result!!.weightKg, 0.01)
        assertTrue(result.weightKg in 160.0..170.0)
        assertEquals(0.0, result.weightKg % 2.5, 1e-4)
    }

    @Test
    fun restNextSetSummaryMatchesLiveSuggestedLoadInsteadOfStaleAuthoredWeight() {
        val hipThrust = Exercise(
            id = "ex-hip",
            name = "Hip Thrust",
            sets = listOf(
                ExerciseSet(id = "s0", targetReps = 5, weight = 160.0, loadModeV2 = LoadModeV2.LOAD),
                ExerciseSet(id = "s1", targetReps = 5, weight = 160.0, loadModeV2 = LoadModeV2.LOAD),
                ExerciseSet(id = "s2", targetReps = 5, weight = 160.0, loadModeV2 = LoadModeV2.LOAD),
            ),
        )
        val summary = restNextSetSummary(
            exercises = listOf(hipThrust),
            currentExerciseIdx = 0,
            currentSetIdx = 2,
            justLoggedExerciseId = hipThrust.id,
            nameOf = { it.name },
            resolvedLoad = { _, setIdx, _ ->
                if (setIdx == 2) {
                    ResolvedSetLoadUi(
                        weightKg = 152.5,
                        reason = "Ajuste por fatiga",
                        isDownwardAdjustment = true,
                    )
                } else null
            },
        )
        assertNotNull(summary)
        assertEquals(152.5, summary!!.loadKg!!, 0.0)
        assertTrue(summary.isDownwardAdjustment)
    }

    @Test
    fun restNextSetSummaryRespectsUnilateralActiveStepSideLoad() {
        val unilateralCurl = Exercise(
            id = "ex-curl",
            name = "Curl Unilateral",
            isUnilateral = true,
            unilateralMode = UnilateralMode.UNILATERAL_PAIRED,
            unilateralSideOrder = UnilateralSideOrder.LEFT_RIGHT,
            sets = listOf(
                ExerciseSet(id = "s0", targetReps = 10, weight = 12.0, loadModeV2 = LoadModeV2.LOAD),
            ),
        )
        val rightNext = restNextSetSummary(
            exercises = listOf(unilateralCurl),
            currentExerciseIdx = 0,
            currentSetIdx = 0,
            justLoggedExerciseId = unilateralCurl.id,
            nameOf = { it.name },
            activeStepKey = workoutSetKey(unilateralCurl.id, 0, "right"),
            suggestedKgForSide = { _, _, side -> if (side == "right") 15.0 else 12.0 },
        )
        assertNotNull(rightNext)
        assertEquals(15.0, rightNext!!.loadKg!!, 0.0)
    }
}
