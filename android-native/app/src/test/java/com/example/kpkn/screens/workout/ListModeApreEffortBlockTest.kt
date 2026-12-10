package com.example.kpkn.screens.workout

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.kpkn.data.models.ApreBlockReference
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.IntensityMetric
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.SetPurpose
import com.example.kpkn.data.models.TrainingMode
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.domain.training.Apre
import com.example.kpkn.domain.training.ApreVariant
import com.example.kpkn.screens.onboarding.design.LocalWizardReducedMotion
import com.example.kpkn.screens.sessioneditor.components.ExerciseModeSheetBody
import com.example.kpkn.ui.theme.KPKNTheme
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
@Config(sdk = [34], application = Application::class)
class ListModeApreEffortBlockTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun singleEffortScaleNeverMixesRirAndRpeWhenPreferredFallbackSet() {
        val setWithRir = ExerciseSet(
            id = "s0",
            targetReps = 8,
            targetRIR = 2,
            intensityMode = IntensityMode.RIR,
        )
        val settingsPreferRpe = resolvePreferredEffortMode(
            set = setWithRir.copy(intensityMode = null, targetRIR = null),
            exerciseOverride = null,
            settingsMetric = IntensityMetric.RPE,
        )
        assertEquals(IntensityMode.RPE, settingsPreferRpe)

        val rpeOnlyScale = buildEffortScale(
            plannedIntensityMode = IntensityMode.RPE,
            reportedIntensityMode = null,
            targetRir = null,
            targetRpe = 8.0,
            preferredFallback = IntensityMode.RPE,
        )
        assertTrue(
            "Con fallback RPE todas las opciones numéricas deben ser RPE, sin mezclar RIR",
            rpeOnlyScale.items.filter { !it.isFailure && it.display != "—" }.all { it.mode == IntensityMode.RPE },
        )

        val rirOnlyScale = buildEffortScale(
            plannedIntensityMode = IntensityMode.RIR,
            reportedIntensityMode = null,
            targetRir = 2,
            targetRpe = null,
            preferredFallback = IntensityMode.RIR,
        )
        assertTrue(
            "Con fallback RIR todas las opciones numéricas deben ser RIR, sin mezclar RPE",
            rirOnlyScale.items.filter { !it.isFailure && it.display != "—" }.all { it.mode == IntensityMode.RIR },
        )
    }

    @Test
    fun exerciseModeSheetExposesApreAndInvokesCallback() {
        var apreSelected = false
        rule.setContent {
            CompositionLocalProvider(LocalWizardReducedMotion provides true) {
                KPKNTheme {
                    ExerciseModeSheetBody(
                        current = TrainingMode.REPS,
                        onSelect = {},
                        onSelectApre = { apreSelected = true },
                    )
                }
            }
        }
        rule.onNodeWithText("APRE", substring = true).assertIsDisplayed().performClick()
        rule.runOnIdle { assertTrue(apreSelected) }
    }

    @Test
    fun liveEditSeriesBodyOpensModeSheetWithApreOption() {
        val exercise = Exercise(
            id = "sq",
            name = "Sentadilla",
            trainingMode = TrainingMode.REPS,
            sets = listOf(
                ExerciseSet(id = "s0", targetReps = 10, weight = 100.0, loadModeV2 = LoadModeV2.LOAD, unitModeV2 = UnitModeV2.REPS),
                ExerciseSet(id = "s1", targetReps = 6, weight = 120.0, loadModeV2 = LoadModeV2.LOAD, unitModeV2 = UnitModeV2.REPS),
            ),
        )
        rule.setContent {
            CompositionLocalProvider(LocalWizardReducedMotion provides true) {
                KPKNTheme {
                    LiveEditSeriesBody(
                        exercise = exercise,
                        reference1RM = null,
                        accentColor = Color.White,
                        initialSetIndex = 0,
                        onUpdateExercise = { it(exercise) },
                        onOpenSmartLoad = {},
                    )
                }
            }
        }
        rule.onNodeWithTag(LIVE_EDIT_MODE_TAG).assertIsDisplayed().performClick()
        rule.onNodeWithText("APRE", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun apreSetsSanitizeEffortModeBetweenSettingsAndExerciseOverride() {
        val apreS3 = ExerciseSet(
            id = "apre-s3",
            targetReps = null,
            amrapMinimumReps = ApreVariant.APRE_6.xrmReps,
            purpose = SetPurpose.AMRAP,
            intensityMode = IntensityMode.RIR,
            targetRIR = 1,
        )
        // Override exercise-level preference to RPE (user chose RPE in settings/exercise).
        val effective = resolvePreferredEffortMode(
            set = apreS3,
            exerciseOverride = IntensityMode.RPE,
            settingsMetric = IntensityMetric.RPE,
        )
        assertEquals(IntensityMode.RPE, effective)
        // Sanitizing FAILURE/null mode lands cleanly on the active normalized scale instead of RIR/RPE mismatch.
        assertEquals(IntensityMode.RPE, sanitizeEffortMode(null, fallback = effective))
        assertEquals(IntensityMode.RPE, sanitizeEffortMode(IntensityMode.FAILURE, fallback = effective))
        assertEquals(137.5, Apre.nextWeekXrmKg(135.0, 6, ApreVariant.APRE_6, targetRir = null, targetRpe = 8.0, incrementKg = 2.5), 0.0)
    }
}
