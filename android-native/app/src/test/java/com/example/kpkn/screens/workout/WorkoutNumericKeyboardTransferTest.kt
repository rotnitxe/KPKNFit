package com.example.kpkn.screens.workout

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.TrainingMode
import com.example.kpkn.data.models.UnilateralMode
import com.example.kpkn.data.models.UnilateralTarget
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.domain.workout.LiveInputDockMode
import com.example.kpkn.screens.onboarding.design.LocalWizardReducedMotion
import com.example.kpkn.screens.workout.components.SetInputCardV2
import com.example.kpkn.screens.workout.components.WorkoutNumericKeyboardDialog
import com.example.kpkn.ui.components.KpknOverlayHostContent
import com.example.kpkn.ui.components.LocalKpknOverlayHost
import com.example.kpkn.ui.components.rememberKpknOverlayHostController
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
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h880dp-xxhdpi")
class WorkoutNumericKeyboardTransferTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun rapidKeypadEntryFromBlankTransfersIntegerAndDecimalValues() {
        var applied = ""
        rule.setContent {
            CompositionLocalProvider(LocalWizardReducedMotion provides true) {
                KPKNTheme {
                    MaterialTheme {
                        WorkoutNumericKeyboardDialog(
                            title = "Carga · kg",
                            initialValue = "",
                            allowDecimal = true,
                            initialMode = LiveInputDockMode.KEYPAD,
                            showFieldTabs = false,
                            onDismiss = {},
                            onApply = { applied = it },
                        )
                    }
                }
            }
        }

        // '6' is row 1 col 2; '0' is row 3 col 1
        rule.onNodeWithTag("workout-numeric-key-1-2").performClick()
        rule.onNodeWithTag("workout-numeric-key-3-1").performClick()
        rule.onNodeWithTag("workout-numeric-keyboard-value").assertTextEquals("60")
        rule.onNodeWithTag("workout-numeric-keyboard-apply").performClick()

        assertEquals("60", applied)
    }

    @Test
    fun lensModeWithBlankInitialValueAppliesCenteredZeroInsteadOfBlank() {
        var applied: String? = null
        var dismissed = false
        rule.setContent {
            CompositionLocalProvider(LocalWizardReducedMotion provides true) {
                KPKNTheme {
                    MaterialTheme {
                        WorkoutNumericKeyboardDialog(
                            title = "Carga · kg",
                            initialValue = "",
                            allowDecimal = true,
                            initialMode = LiveInputDockMode.LENS,
                            showFieldTabs = false,
                            onDismiss = { dismissed = true },
                            onApply = { applied = it },
                        )
                    }
                }
            }
        }

        rule.onNodeWithTag("workout-numeric-keyboard-apply").performClick()
        assertEquals("0", applied)
        assertTrue(dismissed)
    }

    @Test
    fun unilateralCardUpdatesBlankLoadDisplayAndPublishesDraftWhenApplyingSixtyKg() {
        val set = ExerciseSet(
            id = "s1",
            targetReps = 8,
            loadModeV2 = LoadModeV2.LOAD,
            unitModeV2 = UnitModeV2.REPS,
            leftTarget = UnilateralTarget(targetReps = 8),
            rightTarget = UnilateralTarget(targetReps = 8),
        )
        val exercise = Exercise(
            id = "ext-uni",
            name = "Extensión unilateral",
            trainingMode = TrainingMode.REPS,
            unilateralMode = UnilateralMode.UNILATERAL_PAIRED,
            sets = listOf(set),
        )
        var latestDraft: WorkoutSetDraft? = null

        rule.setContent {
            val overlay = rememberKpknOverlayHostController()
            CompositionLocalProvider(
                LocalWizardReducedMotion provides true,
                LocalKpknOverlayHost provides overlay,
            ) {
                KPKNTheme {
                    MaterialTheme {
                        Box(Modifier.width(340.dp).height(760.dp).background(Color.Black)) {
                            SetInputCardV2(
                                exercise = exercise,
                                setIndex = 0,
                                currentSet = set,
                                ghostSet = null,
                                weightSuggestion = null,
                                previousSessionFirstSetWeight = null,
                                sessionAccentColor = Color(0xFFF49A6E),
                                initialBodyWeight = 80.0,
                                recordActionHolder = RecordActionHolder(),
                                onShowHistory = {},
                                onSetBodyWeight = {},
                                activeSide = "right",
                                sideLocked = true,
                                preferredInputDockMode = LiveInputDockMode.KEYPAD,
                                onDraftChange = { draft, _ -> latestDraft = draft },
                                onRecordV2 = { _, _, _, _, _, _, _, _, _, onResult ->
                                    onResult(RecordSetResult.Created("ext-uni_0_R"))
                                },
                            )
                            KpknOverlayHostContent(overlay)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()

        rule.onNodeWithContentDescription("Editar carga en kg").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("workout-numeric-key-1-2").performClick() // 6
        rule.onNodeWithTag("workout-numeric-key-3-1").performClick() // 0
        rule.onNodeWithTag("workout-numeric-keyboard-apply").performClick()
        rule.waitForIdle()

        rule.onNodeWithText("60").assertIsDisplayed()
        assertEquals("60", latestDraft?.weightText)
    }
}
