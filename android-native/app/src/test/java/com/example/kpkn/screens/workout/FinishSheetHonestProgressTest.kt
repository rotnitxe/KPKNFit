package com.example.kpkn.screens.workout

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.kpkn.data.models.CompletedExercise
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.InvolvedMuscle
import com.example.kpkn.data.models.MuscleRole
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.screens.onboarding.design.LocalWizardReducedMotion
import com.example.kpkn.ui.theme.KPKNTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class FinishSheetHonestProgressTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun lowerLoadThanPreviousWeekNeverClaimsProgressOrRecord() {
        val today = LocalDate.of(2026, 11, 18)
        val prevLog = WorkoutLog(
            id = "prev-week",
            programId = "p1",
            sessionId = "s1",
            sessionName = "Empuje",
            date = "2026-11-11T10:00:00Z",
            durationMinutes = 45,
            completedExercises = listOf(
                CompletedExercise(
                    exerciseId = "bench",
                    exerciseName = "Press Banca",
                    exerciseDbId = "bench_press",
                    sets = listOf(CompletedSet(id = "h1", weight = 100.0, reps = 5, rir = 2)),
                ),
            ),
        )
        val current = listOf(
            CompletedExercise(
                exerciseId = "bench",
                exerciseName = "Press Banca",
                exerciseDbId = "bench_press",
                sets = listOf(CompletedSet(id = "c1", weight = 85.0, reps = 5, rir = 2)),
            ),
        )
        val lifts = buildFinishLiftProgress(current, listOf(prevLog), today)
        val bench = lifts.single()
        assertTrue((bench.best?.weight ?: 0.0) < (bench.previousWeek?.weight ?: Double.MAX_VALUE))
        val model = buildFinishModel(
            name = "Empuje",
            completedExercises = current,
            durationMinutes = 40,
            effort = 7.0,
            presentation = FinishPresentationContext(history = listOf(prevLog), today = today),
            lifts = lifts,
            plannedSets = 1,
            targetMinutes = 45,
            durationSeconds = 2400,
            finishRecords = buildFinishRecords(current, listOf(prevLog)),
        )
        assertTrue("Un ejercicio con menor peso que la semana pasada jamás debe reportar aumento positivo", model.lifts.none { (it.deltaKg ?: 0.0) > 0.0 })
        assertEquals(0, model.records)
    }

    @Test
    fun unloggedBaselineVsLoggedRirDoesNotInflateE1rmGain() {
        val today = LocalDate.of(2026, 11, 18)
        val unloggedPrevLog = WorkoutLog(
            id = "prev-unlogged",
            programId = "p1",
            sessionId = "s1",
            sessionName = "Empuje",
            date = "2026-11-11T10:00:00Z",
            durationMinutes = 40,
            completedExercises = listOf(
                CompletedExercise(
                    exerciseId = "bench",
                    exerciseName = "Press Banca",
                    exerciseDbId = "bench_press",
                    sets = listOf(CompletedSet(id = "h1", weight = 100.0, reps = 5, rir = null, rpe = null)),
                ),
            ),
        )
        val loggedToday = listOf(
            CompletedExercise(
                exerciseId = "bench",
                exerciseName = "Press Banca",
                exerciseDbId = "bench_press",
                sets = listOf(CompletedSet(id = "c1", weight = 95.0, reps = 5, rir = 3)),
            ),
        )
        val lifts = buildFinishLiftProgress(loggedToday, listOf(unloggedPrevLog), today)
        val model = buildFinishModel(
            name = "Empuje",
            completedExercises = loggedToday,
            durationMinutes = 40,
            effort = 7.0,
            presentation = FinishPresentationContext(history = listOf(unloggedPrevLog), today = today),
            lifts = lifts,
            plannedSets = 1,
            targetMinutes = 45,
            durationSeconds = 2400,
            finishRecords = buildFinishRecords(loggedToday, listOf(unloggedPrevLog)),
        )
        assertTrue(
            "Levantar 95 kg × 5 tras 100 kg × 5 sin RIR anotado no debe inflar progreso ni crear récord",
            model.lifts.none { (it.deltaKg ?: 0.0) > 0.0 } && model.records == 0,
        )
    }

    @Test
    fun initialReferenceIsExcludedFromTrophyRecord() {
        val today = LocalDate.of(2026, 11, 18)
        val firstTime = listOf(
            CompletedExercise(
                exerciseId = "bench",
                exerciseName = "Press Banca",
                exerciseDbId = "bench_press",
                sets = listOf(CompletedSet(id = "c1", weight = 80.0, reps = 8, rir = 2)),
            ),
        )
        val records = buildFinishRecords(firstTime, emptyList())
        assertTrue(records.all { it.isInitialReference })
        val model = buildFinishModel(
            name = "Empuje",
            completedExercises = firstTime,
            durationMinutes = 35,
            effort = 7.5,
            presentation = FinishPresentationContext(today = today),
            lifts = buildFinishLiftProgress(firstTime, emptyList(), today),
            plannedSets = 1,
            targetMinutes = 40,
            durationSeconds = 2100,
            finishRecords = records,
        )
        assertNull("Una primera referencia no debe mostrarse como récord roto en el banner", model.record)
        assertEquals(0, model.records)
    }

    @Test
    fun muscleBarsRemainMonotonicWithDirectLessOrEqualTotal() {
        val exercises = listOf(
            CompletedExercise(
                exerciseId = "squat",
                exerciseName = "Sentadilla",
                effectiveMuscles = listOf(
                    InvolvedMuscle("Cuádriceps", role = MuscleRole.PRIMARY, volumeContribution = 1.0),
                    InvolvedMuscle("Glúteo", role = MuscleRole.SECONDARY, volumeContribution = 0.5),
                ),
                sets = (0 until 4).map { CompletedSet("sq-$it", weight = 120.0, reps = 6, rir = 2) },
            ),
            CompletedExercise(
                exerciseId = "curl",
                exerciseName = "Curl",
                effectiveMuscles = listOf(
                    InvolvedMuscle("Bíceps", role = MuscleRole.PRIMARY, volumeContribution = 1.0),
                ),
                sets = listOf(CompletedSet("c0", weight = 15.0, reps = 10, rir = 2)),
            ),
        )
        val model = buildFinishModel(
            name = "Full Body",
            completedExercises = exercises,
            durationMinutes = 45,
            effort = 8.0,
            presentation = FinishPresentationContext(),
            lifts = emptyList(),
            plannedSets = 5,
            targetMinutes = 50,
            durationSeconds = 2700,
            finishRecords = emptyList(),
        )
        val sortedTotals = model.muscles.map { it.total }
        assertEquals(sortedTotals.sortedDescending(), sortedTotals)
        assertTrue(model.muscles.all { it.direct <= it.total + 1e-6 })
    }

    @Test
    fun finishSheetSupportsPendingProgramChangesAndTransitionsSingleSheetFromReviewToSaved() {
        var saveChangesClicked = false
        var discardChangesClicked = false
        var confirmSaveClicked = false
        var finishDoneClicked = false
        val exercises = (0 until 6).map { idx ->
            CompletedExercise(
                exerciseId = "ex-$idx",
                exerciseName = "Ejercicio $idx",
                effectiveMuscles = listOf(InvolvedMuscle("Pecho")),
                sets = listOf(CompletedSet("s-$idx", weight = 90.0, reps = 6, rir = 2)),
            )
        }

        rule.setContent {
            CompositionLocalProvider(LocalWizardReducedMotion provides true) {
                KPKNTheme {
                    val savedState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    RecordedSessionFinishSheet(
                        name = "Empuje",
                        completedExercises = exercises,
                        durationMinutes = 40,
                        initialNotes = "",
                        saving = false,
                        presentation = FinishPresentationContext(today = LocalDate.of(2026, 11, 18)),
                        pendingProgramChangesCount = 2,
                        onSavePendingProgramChanges = { saveChangesClicked = true },
                        onDiscardPendingProgramChanges = { discardChangesClicked = true },
                        onNotes = {},
                        onAlbum = {},
                        onConfirm = { _, _ ->
                            confirmSaveClicked = true
                            savedState.value = true
                        },
                        onDismiss = {},
                        sessionSaved = savedState.value,
                        onFinishDone = { finishDoneClicked = true },
                    )
                }
            }
        }

        // Stage REVIEW: pending program changes card + save button.
        rule.onNodeWithTag("finish-pending-program-changes").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("finish-save-program-changes").performClick()
        rule.runOnIdle { assertTrue(saveChangesClicked) }

        rule.onNodeWithTag("finish-discard-program-changes").performClick()
        rule.runOnIdle { assertTrue(discardChangesClicked) }

        rule.onNodeWithTag("finish-save").performClick()
        rule.runOnIdle { assertTrue(confirmSaveClicked) }

        // Stage SAVED inside the same sheet: "Sesión guardada ✓", compact LazyRow story picker under "Ejercicio", and "Listo · Ir al inicio".
        rule.onNodeWithText("Sesión guardada", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Ejercicio").performClick()
        rule.onNodeWithTag("story-exercise-picker", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Listo · Ir al inicio").performClick()
        rule.runOnIdle { assertTrue(finishDoneClicked) }
    }
}
