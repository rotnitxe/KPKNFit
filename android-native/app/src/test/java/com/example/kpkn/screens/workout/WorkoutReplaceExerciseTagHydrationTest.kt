package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseMuscleInfo
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.WeekVariant
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.domain.exercises.resolvedCanonicalExerciseId
import com.example.kpkn.domain.workout.WorkoutTagResolver
import com.example.kpkn.testsupport.RoomTestRule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class WorkoutReplaceExerciseTagHydrationTest {

    @get:Rule
    val roomRule = RoomTestRule()

    private var fixture: StructuralControllerFixture? = null

    @After
    fun tearDown() {
        if (fixture != null) {
            StructuralControllerFixture.close()
            fixture = null
        }
    }

    @Test
    fun replacingExerciseInLiveSessionRestoresDefaultTagAndExistingRepoTags() = runBlocking {
        val original = Exercise(
            id = "slot-1",
            name = "Press inclinado con mancuernas",
            catalogDefinitionId = "incline_bench_press",
            catalogConfigurationId = "incline_bench_press__dumbbell",
            sets = listOf(ExerciseSet(id = "s0", targetReps = 10, weight = 30.0)),
        )
        val initialDefault = WorkoutTagResolver.withNormalized(
            WorkoutTag(
                id = "tag-orig-default",
                name = WorkoutTagResolver.DEFAULT_TAG_NAME,
                exerciseKey = original.resolvedCanonicalExerciseId(),
                ownsUntaggedHistory = true,
                isDefault = true,
            ),
        )
        val fx = StructuralControllerFixture.open(
            WorkoutUiState(
                session = Session(id = "sess-1", name = "Upper", exercises = listOf(original)),
                activeMode = WeekVariant.A,
                userCreatedTags = mapOf(original.resolvedCanonicalExerciseId() to listOf(initialDefault)),
                exerciseTags = mapOf(original.id to WorkoutTagResolver.DEFAULT_TAG_NAME),
                activeTagsByExercise = mapOf(original.id to listOf(initialDefault.id)),
            ),
        )
        fixture = fx

        val replacementInfo = ExerciseMuscleInfo(
            id = "t_bar_row__machine_close",
            name = "Remo en Barra T",
            equipment = "Máquina",
            catalogRevision = "rev-2",
            catalogDefinitionId = "t_bar_row",
            catalogConfigurationId = "t_bar_row__machine_close",
        )
        val extraTag = WorkoutTagResolver.withNormalized(
            WorkoutTag(
                id = "tag-tbar-narrow",
                name = "Agarre neutro cerrado",
                exerciseKey = "t_bar_row__machine_close",
                isDefault = false,
            ),
        )
        fx.repository.upsertWorkoutTag(extraTag)

        fx.controller.replaceExercise(original.id, replacementInfo)

        val updatedState = fx.state
        val replaced = fx.exercise(original.id)
        val newExKey = replaced.resolvedCanonicalExerciseId()
        val hydratedTags = updatedState.userCreatedTags[newExKey].orEmpty()

        assertEquals(WorkoutTagResolver.DEFAULT_TAG_NAME, updatedState.exerciseTags[original.id])
        val activeTagIds = updatedState.activeTagsByExercise[original.id].orEmpty()
        assertEquals(1, activeTagIds.size)
        val activeTag = hydratedTags.firstOrNull { it.id == activeTagIds.single() }
        assertNotNull(activeTag)
        assertTrue(activeTag!!.isDefault)
        assertTrue(hydratedTags.any { it.id == extraTag.id })
        assertFalse(updatedState.activeContextProfileByExerciseId[original.id].isNullOrBlank())
        val activeProfileId = updatedState.activeContextProfileByExerciseId[original.id]!!
        assertEquals(activeTag.id, updatedState.contextProfilesV3[activeProfileId]?.tagId)
    }
}
