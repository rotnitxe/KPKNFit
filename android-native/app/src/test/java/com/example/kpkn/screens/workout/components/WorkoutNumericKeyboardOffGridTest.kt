package com.example.kpkn.screens.workout.components

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import com.example.kpkn.domain.calculations.LoadRounding
import com.example.kpkn.domain.workout.LiveInputDockEngine
import com.example.kpkn.domain.workout.LiveInputDockMode
import com.example.kpkn.domain.workout.LiveInputFieldKind
import com.example.kpkn.screens.onboarding.design.LocalWizardReducedMotion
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
class WorkoutNumericKeyboardOffGridTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun presetOptionsMatchBetweenSettingsAndDock() {
        assertEquals(LoadRounding.KG_INCREMENT_OPTIONS, LiveInputDockEngine.PRESET_LOAD_STEPS_KG)
        assertEquals(listOf(0.25, 0.5, 1.0, 1.25, 2.0, 2.5, 5.0), LiveInputDockEngine.PRESET_LOAD_STEPS_KG)
    }

    @Test
    fun gridAnchorOffsetPreservesOffGridStartingLoads() {
        // 13.0 kg with step 2.5 kg sits 0.5 kg above 12.5 kg -> grid anchor = 0.5 so ticks fall on 10.5, 13.0, 15.5.
        val anchor = LiveInputDockEngine.gridAnchorOffset(currentValue = 13.0, step = 2.5, min = 0.0)
        assertEquals(0.5, anchor, 1e-4)
        // Multiple of step (15.0 kg with 2.5 kg) yields 0.0 offset.
        assertEquals(0.0, LiveInputDockEngine.gridAnchorOffset(currentValue = 15.0, step = 2.5, min = 0.0), 1e-4)
        // 135 kg with step 2 kg -> odd integers (anchor = 1.0 -> 131, 133, 135, 137).
        assertEquals(1.0, LiveInputDockEngine.gridAnchorOffset(currentValue = 135.0, step = 2.0, min = 0.0), 1e-4)
    }

    @Test
    fun cancelRevertsCustomStepChangeToInitialStep() {
        var applied: String? = null
        var dismissed = false
        var externalStep = 2.5
        rule.setContent {
            CompositionLocalProvider(LocalWizardReducedMotion provides true) {
                KPKNTheme {
                    MaterialTheme {
                        var step by remember { mutableDoubleStateOf(externalStep) }
                        WorkoutNumericKeyboardDialog(
                            title = "Carga · kg",
                            initialValue = "80",
                            allowDecimal = true,
                            initialMode = LiveInputDockMode.LENS,
                            allowCustomLoadStep = true,
                            loadStepKg = step,
                            onLoadStepKgChange = {
                                step = it
                                externalStep = it
                            },
                            onDismiss = { dismissed = true },
                            onApply = { applied = it },
                        )
                    }
                }
            }
        }

        // Open step drawer via displayed "± 2,5" chip and pick 5 kg.
        rule.onNodeWithContentDescription("Desplegar incrementos de carga").performClick()
        rule.onNodeWithText("5 kg").performClick()
        assertEquals(5.0, externalStep, 1e-4)

        // Cancel must revert external step back to 2.5 kg.
        rule.onNodeWithText("Cancelar").performClick()
        rule.runOnIdle {
            assertTrue(dismissed)
            assertEquals(null, applied)
            assertEquals(2.5, externalStep, 1e-4)
        }
    }

    @Test
    fun otroCustomStepCommitsViaImeDoneAndShowsCleanTwoButtonFooter() {
        var stepValue = 2.5
        var applied: String? = null
        rule.setContent {
            CompositionLocalProvider(LocalWizardReducedMotion provides true) {
                KPKNTheme {
                    MaterialTheme {
                        var step by remember { mutableDoubleStateOf(stepValue) }
                        WorkoutNumericKeyboardDialog(
                            title = "Carga · kg",
                            initialValue = "60",
                            allowDecimal = true,
                            initialMode = LiveInputDockMode.LENS,
                            allowCustomLoadStep = true,
                            loadStepKg = step,
                            onLoadStepKgChange = {
                                step = it
                                stepValue = it
                            },
                            onDismiss = {},
                            onApply = { applied = it },
                        )
                    }
                }
            }
        }

        rule.onNodeWithText("Cancelar").assertIsDisplayed()
        rule.onNodeWithTag("workout-numeric-keyboard-apply").assertIsDisplayed()
        // Step chip visible in LENS + WEIGHT mode.
        rule.onNodeWithContentDescription("Desplegar incrementos de carga").performClick()
        rule.onNodeWithText("Otro").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("1,25")
        rule.onNode(hasSetTextAction()).performImeAction()
        rule.runOnIdle {
            assertEquals(1.25, stepValue, 1e-4)
        }
        rule.onNodeWithTag("workout-numeric-keyboard-apply").performClick()
        rule.runOnIdle {
            assertEquals("60", applied)
        }
    }
}
