package com.example.kpkn.domain.workout

import com.example.kpkn.data.models.CompletedExercise
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.screens.workout.WorkoutTagLastLoad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LiveSetHistoryResolverTest {

    private val bodyToneId = "11111111-1111-4111-8111-111111111111"
    private val panattaId = "22222222-2222-4222-8222-222222222222"
    private val emptyNewTagId = "33333333-3333-4333-8333-333333333333"

    private fun tag(id: String, name: String, key: String = "hip_thrust__machine", isDefault: Boolean = false) =
        WorkoutTagResolver.withNormalized(
            WorkoutTag(
                id = id,
                name = name,
                exerciseKey = key,
                isDefault = isDefault,
                ownsUntaggedHistory = isDefault,
            ),
        )

    private fun hipThrustExercise(configId: String? = "hip_thrust__machine") = Exercise(
        id = "ex-hip",
        name = "Hip Thrust",
        exerciseDbId = "hip_thrust",
        catalogDefinitionId = "hip_thrust",
        catalogConfigurationId = configId,
        sets = listOf(
            ExerciseSet(id = "s0", targetReps = 5, weight = 140.0, loadModeV2 = LoadModeV2.LOAD),
            ExerciseSet(id = "s1", targetReps = 5, weight = 140.0, loadModeV2 = LoadModeV2.LOAD),
            ExerciseSet(id = "s2", targetReps = 5, weight = 120.0, loadModeV2 = LoadModeV2.LOAD),
        ),
    )

    @Test
    fun previousSetForSelectsNewestChronologicalLogMatchingSetIndex() {
        val bodyTone = tag(bodyToneId, "BodyTone")
        val olderLog = WorkoutLog(
            id = "log-older",
            programId = "p1",
            sessionId = "s1",
            sessionName = "Pierna",
            date = "2026-10-01T10:00:00Z",
            durationMinutes = 45,
            completedExercises = listOf(
                CompletedExercise(
                    exerciseId = "ex-hip",
                    exerciseName = "Hip Thrust",
                    exerciseDbId = "hip_thrust",
                    catalogDefinitionId = "hip_thrust",
                    catalogConfigurationId = "hip_thrust__machine",
                    sets = listOf(
                        CompletedSet(id = "o0", weight = 12.0, reps = 5, tagId = bodyToneId, tagName = "BodyTone", setIndex = 0),
                    ),
                ),
            ),
        )
        val newerLog = WorkoutLog(
            id = "log-newer",
            programId = "p1",
            sessionId = "s1",
            sessionName = "Pierna",
            date = "2026-10-08T10:00:00Z",
            durationMinutes = 45,
            completedExercises = listOf(
                CompletedExercise(
                    exerciseId = "ex-hip",
                    exerciseName = "Hip Thrust",
                    exerciseDbId = "hip_thrust",
                    catalogDefinitionId = "hip_thrust",
                    catalogConfigurationId = "hip_thrust__machine",
                    sets = listOf(
                        CompletedSet(id = "n-warm", weight = 10.0, reps = 8, isWarmup = true, tagId = bodyToneId, tagName = "BodyTone", setIndex = 0),
                        CompletedSet(id = "n0", weight = 20.0, reps = 5, tagId = bodyToneId, tagName = "BodyTone", setIndex = 0),
                    ),
                ),
            ),
        )

        val resolved = LiveSetHistoryResolver.previousSetFor(
            exercise = hipThrustExercise(),
            setIdx = 0,
            activeTag = bodyTone,
            allTags = listOf(bodyTone),
            // Pass oldest-first to verify resolver sorts chronologically.
            logsNewestFirst = listOf(olderLog, newerLog),
        )
        assertNotNull(resolved)
        assertEquals(20.0, resolved!!.weight, 0.0)
        assertEquals("n0", resolved.id)
    }

    @Test
    fun switchingToBrandNewTagReturnsNullWithoutCrossTagLeakage() {
        val bodyTone = tag(bodyToneId, "BodyTone")
        val brandNew = tag(emptyNewTagId, "BodyTone (II)")
        val logWithBodyTone = WorkoutLog(
            id = "log-bt",
            programId = "p1",
            sessionId = "s1",
            sessionName = "Pierna",
            date = "2026-10-08T10:00:00Z",
            durationMinutes = 45,
            completedExercises = listOf(
                CompletedExercise(
                    exerciseId = "ex-hip",
                    exerciseName = "Hip Thrust",
                    exerciseDbId = "hip_thrust",
                    catalogDefinitionId = "hip_thrust",
                    catalogConfigurationId = "hip_thrust__machine",
                    sets = listOf(
                        CompletedSet(id = "bt0", weight = 160.0, reps = 5, tagId = bodyToneId, tagName = "BodyTone", setIndex = 0),
                    ),
                ),
            ),
        )

        val resolved = LiveSetHistoryResolver.previousSetFor(
            exercise = hipThrustExercise(),
            setIdx = 0,
            activeTag = brandNew,
            allTags = listOf(bodyTone, brandNew),
            logsNewestFirst = listOf(logWithBodyTone),
        )
        assertNull("Una etiqueta nueva sin historial jamás debe heredar la carga de BodyTone", resolved)
    }

    @Test
    fun unilateralHistorySeparatesLeftAndRightSides() {
        val panatta = tag(panattaId, "Panatta", key = "leg_extension__machine")
        val exercise = Exercise(
            id = "ex-leg",
            name = "Extensión Cuádriceps",
            exerciseDbId = "leg_extension",
            catalogConfigurationId = "leg_extension__machine",
            isUnilateral = true,
            sets = listOf(ExerciseSet(id = "s0", targetReps = 10, loadModeV2 = LoadModeV2.LOAD)),
        )
        val log = WorkoutLog(
            id = "log-uni",
            programId = "p1",
            sessionId = "s1",
            sessionName = "Quads",
            date = "2026-10-08T10:00:00Z",
            durationMinutes = 40,
            completedExercises = listOf(
                CompletedExercise(
                    exerciseId = "ex-leg",
                    exerciseName = "Extensión Cuádriceps",
                    exerciseDbId = "leg_extension",
                    catalogConfigurationId = "leg_extension__machine",
                    sets = listOf(
                        CompletedSet(id = "l0", weight = 35.0, reps = 10, side = "left", tagId = panattaId, setIndex = 0),
                        CompletedSet(id = "r0", weight = 40.0, reps = 10, side = "right", tagId = panattaId, setIndex = 0),
                    ),
                ),
            ),
        )

        val leftPrev = LiveSetHistoryResolver.previousSetFor(
            exercise = exercise,
            setIdx = 0,
            side = "left",
            activeTag = panatta,
            allTags = listOf(panatta),
            logsNewestFirst = listOf(log),
        )
        val rightPrev = LiveSetHistoryResolver.previousSetFor(
            exercise = exercise,
            setIdx = 0,
            side = "right",
            activeTag = panatta,
            allTags = listOf(panatta),
            logsNewestFirst = listOf(log),
        )
        assertEquals(35.0, leftPrev!!.weight, 0.0)
        assertEquals(40.0, rightPrev!!.weight, 0.0)
    }

    @Test
    fun topWorkingSetFormatsTopSetLabelOverLowerBackOffSet() {
        val bodyTone = tag(bodyToneId, "BodyTone")
        val log = WorkoutLog(
            id = "log-top",
            programId = "p1",
            sessionId = "s1",
            sessionName = "Glúteo",
            date = "2026-10-09T10:00:00Z",
            durationMinutes = 50,
            completedExercises = listOf(
                CompletedExercise(
                    exerciseId = "ex-hip",
                    exerciseName = "Hip Thrust",
                    exerciseDbId = "hip_thrust",
                    catalogConfigurationId = "hip_thrust__machine",
                    sets = listOf(
                        CompletedSet(id = "top", weight = 160.0, reps = 5, tagId = bodyToneId, tagName = "BodyTone", setIndex = 0),
                        CompletedSet(id = "backoff1", weight = 145.0, reps = 6, tagId = bodyToneId, tagName = "BodyTone", setIndex = 1),
                        CompletedSet(id = "backoff2", weight = 130.0, reps = 8, tagId = bodyToneId, tagName = "BodyTone", setIndex = 2),
                    ),
                ),
            ),
        )

        val top = LiveSetHistoryResolver.topWorkingSetForTag(
            exercise = hipThrustExercise(),
            tag = bodyTone,
            allTags = listOf(bodyTone),
            currentSessionSetsNewestLast = emptyList(),
            historicalLogsNewestFirst = listOf(log),
        )
        assertNotNull(top)
        assertEquals(160.0, top!!.weight, 0.0)
        assertEquals(5, top.reps)

        val label = WorkoutTagLastLoad.label(
            tagId = bodyTone.id,
            tagName = bodyTone.name,
            currentSessionSetsNewestLast = emptyList(),
            historicalLogsNewestFirst = listOf(log),
            matchingExercise = { l -> LiveSetHistoryResolver.matchingCompletedExercise(l, hipThrustExercise()) },
        )
        assertEquals("Top set · 160 kg × 5", label)
    }

    @Test
    fun matchingCompletedExerciseIsolatesCatalogConfigurationId() {
        val dumbbellPress = hipThrustExercise(configId = "bench_press__dumbbell")
        val barbellLog = WorkoutLog(
            id = "log-bb",
            programId = "p1",
            sessionId = "s1",
            sessionName = "Empuje",
            date = "2026-10-08T10:00:00Z",
            durationMinutes = 40,
            completedExercises = listOf(
                CompletedExercise(
                    exerciseId = "ex-hip",
                    exerciseName = "Hip Thrust",
                    exerciseDbId = "hip_thrust",
                    catalogConfigurationId = "hip_thrust__barbell",
                    sets = listOf(CompletedSet(id = "bb0", weight = 180.0, reps = 5)),
                ),
            ),
        )

        assertNull(LiveSetHistoryResolver.matchingCompletedExercise(barbellLog, dumbbellPress))
    }
}
