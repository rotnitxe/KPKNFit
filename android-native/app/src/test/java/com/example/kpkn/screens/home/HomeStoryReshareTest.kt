package com.example.kpkn.screens.home

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.kpkn.data.models.CompletedExercise
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Program
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.screens.home.design.HomeHeroActions
import com.example.kpkn.screens.home.design.HomeHeroMode
import com.example.kpkn.screens.home.design.HomeHeroState
import com.example.kpkn.screens.home.design.HomeSessionHero
import com.example.kpkn.screens.onboarding.design.LocalWizardReducedMotion
import com.example.kpkn.screens.workout.WorkoutStoryOptions
import com.example.kpkn.screens.workout.buildWorkoutStoryDataFromLog
import com.example.kpkn.screens.workout.renderWorkoutStoryPages
import com.example.kpkn.ui.theme.KPKNTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h740dp-xxhdpi")
class HomeStoryReshareTest {

    @get:Rule
    val rule = createComposeRule()

    private fun sampleLog(exerciseCount: Int): WorkoutLog {
        val exercises = (1..exerciseCount).map { idx ->
            CompletedExercise(
                exerciseId = "ex-$idx",
                exerciseName = "Ejercicio unilateral o compuesto número $idx",
                sets = listOf(
                    CompletedSet(id = "s-$idx-1", weight = 50.0 + idx, reps = 8, rpe = 8.0),
                    CompletedSet(id = "s-$idx-2", weight = 50.0 + idx, reps = 8, rpe = 8.5),
                ),
            )
        }
        return WorkoutLog(
            id = "log-1",
            programId = "prog-1",
            sessionId = "sess-1",
            sessionName = "Torso Hipertrofia",
            date = "2026-11-24T18:30:00Z",
            durationMinutes = 62,
            completedExercises = exercises,
            totalVolume = 6840.0,
            sessionEffortRpe = 8.5,
        )
    }

    @Test
    fun homeHeroShowsShareStoryPillOnlyWhenCompletedAndInvokesCallback() {
        var clicked = 0
        rule.setContent {
            CompositionLocalProvider(LocalWizardReducedMotion provides true) {
                KPKNTheme {
                    MaterialTheme {
                        HomeSessionHero(
                            state = HomeHeroState(
                                key = "done-1",
                                mode = HomeHeroMode.DONE,
                                kicker = "HOY · DÍA 2 DE 4",
                                title = "Quads / Triceps",
                            ),
                            actions = HomeHeroActions(onShareStory = { clicked++ }),
                        )
                    }
                }
            }
        }

        rule.onNodeWithTag("home-hero-share-story").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(1, clicked) }
    }

    @Test
    fun homeHeroHidesShareStoryPillWhenNotDone() {
        rule.setContent {
            CompositionLocalProvider(LocalWizardReducedMotion provides true) {
                KPKNTheme {
                    MaterialTheme {
                        HomeSessionHero(
                            state = HomeHeroState(
                                key = "today-1",
                                mode = HomeHeroMode.TODAY,
                                kicker = "HOY · DÍA 2 DE 4",
                                title = "Quads / Triceps",
                            ),
                            actions = HomeHeroActions(onShareStory = {}),
                        )
                    }
                }
            }
        }

        rule.onNodeWithTag("home-hero-share-story").assertDoesNotExist()
    }

    @Test
    fun buildStoryFromLogAndRenderAlwaysProducesOneSingleBitmapAcrossSizes() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val program = Program(id = "prog-1", name = "Fuerza Base")
        listOf(1, 8, 15).forEach { count ->
            val data = buildWorkoutStoryDataFromLog(
                log = sampleLog(count),
                program = program,
                history = emptyList(),
            )
            assertEquals("Torso Hipertrofia", data.sessionName)
            assertEquals(count, data.lifts.size)

            val bitmaps = renderWorkoutStoryPages(
                context = context,
                data = data,
                options = WorkoutStoryOptions(exerciseList = true),
            )
            try {
                assertEquals("Siempre 1 sola imagen para $count ejercicios", 1, bitmaps.size)
                assertTrue(bitmaps.first().width == 1080)
                assertTrue(bitmaps.first().height == 1920)
            } finally {
                bitmaps.forEach { it.recycle() }
            }
        }
    }
}
