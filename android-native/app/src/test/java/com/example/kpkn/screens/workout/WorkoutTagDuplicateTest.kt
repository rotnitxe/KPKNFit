package com.example.kpkn.screens.workout

import com.example.kpkn.data.db.KpknDatabase
import com.example.kpkn.data.models.CompletedExercise
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.domain.workout.WorkoutTagResolver
import com.example.kpkn.testsupport.RoomTestRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutTagDuplicateTest {

    @get:Rule
    val roomRule = RoomTestRule()
    private var fixture: LiveSessionVmFixture? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        LiveSessionVmFixture.resetTrainingObservationRepository()
    }

    @After
    fun tearDown() {
        try {
            fixture?.close()
            LiveSessionVmFixture.resetTrainingObservationRepository()
            ProgramRepository.closeInstance()
            KpknDatabase.closeInstance()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun duplicateDetectionIsCaseAndAccentInsensitive() {
        val existing = listOf(
            WorkoutTag(id = "1", name = "Máquina A", exerciseKey = "bench"),
            WorkoutTag(id = "2", name = "Default", exerciseKey = "bench", isDefault = true),
        )
        val clash = existing.firstOrNull { WorkoutTagResolver.namesMatch(it.name, "maquina  a") }
        assertNotNull(clash)
        assertEquals("Máquina A", clash!!.name)
        assertNotNull(existing.firstOrNull { WorkoutTagResolver.namesMatch(it.name, "default") })
        assertTrue(WorkoutTagResolver.identityMatches("Tobillera", "Panatta", "tobillera", "  panatta "))
        assertFalse(WorkoutTagResolver.identityMatches("Tobillera", "Panatta", "Tobillera", "Gym80"))
        assertFalse(WorkoutTagResolver.identityMatches("Tobillera", null, "Tobillera", "Technogym"))
    }

    @Test
    fun sameNameWithDistinctBrandIsAllowedAndKeepsHistoriesIsolated() = runBlocking {
        val exercise = Exercise(
            id = "cable_kick",
            exerciseDbId = "cable_kick_db",
            name = "Patada en polea",
            sets = listOf(ExerciseSet("s0", targetReps = 12)),
        )
        val vm = LiveSessionVmFixture(Session(id = "tag-brand-session", name = "Glúteo", exercises = listOf(exercise)))
            .prepare().also { fixture = it }.open()

        val first = vm.createTag(exercise.id, "Tobillera", TagSetupInput(machineBrand = "Marca A"))
        assertTrue(first is CreateTagResult.Created)
        val tagA = (first as CreateTagResult.Created).tag

        val second = vm.createTag(exercise.id, "Tobillera", TagSetupInput(machineBrand = "Marca B"))
        assertTrue("Mismo nombre con distinta marca debe permitirse", second is CreateTagResult.Created)
        val tagB = (second as CreateTagResult.Created).tag
        assertNotEquals(tagA.id, tagB.id)

        val duplicateSameBrand = vm.createTag(exercise.id, "tobillera", TagSetupInput(machineBrand = " marca  a "))
        assertTrue("Mismo nombre y misma marca sigue bloqueado", duplicateSameBrand is CreateTagResult.Duplicate)

        assertEquals("Marca A", vm.profileForTag(exercise.id, tagA.id)?.machineBrand)
        assertEquals("Marca B", vm.profileForTag(exercise.id, tagB.id)?.machineBrand)

        val logs = listOf(
            WorkoutLog(
                id = "logA",
                programId = "p1",
                sessionId = "sA",
                sessionName = "A",
                date = "2026-10-02T10:00:00Z",
                durationMinutes = 30,
                exerciseTagIds = mapOf(exercise.id to tagA.id),
                exerciseTags = mapOf(exercise.id to tagA.name),
                completedExercises = listOf(
                    CompletedExercise(
                        exerciseId = exercise.id,
                        exerciseDbId = exercise.exerciseDbId,
                        exerciseName = exercise.name,
                        sets = listOf(CompletedSet(id = "ca", weight = 25.0, reps = 12, tagId = tagA.id, tagName = tagA.name)),
                    ),
                ),
            ),
            WorkoutLog(
                id = "logB",
                programId = "p1",
                sessionId = "sB",
                sessionName = "B",
                date = "2026-10-01T10:00:00Z",
                durationMinutes = 30,
                exerciseTagIds = mapOf(exercise.id to tagB.id),
                exerciseTags = mapOf(exercise.id to tagB.name),
                completedExercises = listOf(
                    CompletedExercise(
                        exerciseId = exercise.id,
                        exerciseDbId = exercise.exerciseDbId,
                        exerciseName = exercise.name,
                        sets = listOf(CompletedSet(id = "cb", weight = 40.0, reps = 10, tagId = tagB.id, tagName = tagB.name)),
                    ),
                ),
            ),
        )
        assertEquals(
            25.0 to 12,
            WorkoutTagLastLoad.lastWorkingLoad(tagA, emptyList(), logs) { it.completedExercises.firstOrNull() },
        )
        assertEquals(
            40.0 to 10,
            WorkoutTagLastLoad.lastWorkingLoad(tagB, emptyList(), logs) { it.completedExercises.firstOrNull() },
        )
    }
}
