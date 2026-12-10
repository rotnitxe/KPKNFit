package com.example.kpkn.screens.onboarding

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.kpkn.data.models.PlanDirection
import com.example.kpkn.domain.nutrition.EerSex
import com.example.kpkn.domain.nutrition.PlanTuning
import com.example.kpkn.domain.nutrition.PlanTuningContext
import com.example.kpkn.domain.nutrition.PlanValues
import com.example.kpkn.domain.nutrition.WizardPacePreset
import com.example.kpkn.domain.onboarding.SetupAnswerProvenance
import com.example.kpkn.domain.onboarding.SetupStepGraph
import com.example.kpkn.domain.onboarding.SetupStepId
import com.example.kpkn.domain.onboarding.SetupStepProgress
import com.example.kpkn.domain.onboarding.WizChatAnswerSource
import com.example.kpkn.screens.onboarding.design.WizardNutritionPlanCallbacks
import com.example.kpkn.screens.onboarding.design.WizardNutritionPlanModel
import com.example.kpkn.screens.onboarding.design.WizardNutritionPlanPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h1400dp-xxhdpi")
class SetupWizardAccessibilityAndProposalTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun sampleTuning(edited: Boolean = false): PlanTuning {
        val context = PlanTuningContext(weightKg = 80.0, eerKcal = 2500.0, direction = PlanDirection.DEFICIT, sex = EerSex.MALE)
        val base = PlanValues(kcal = 2100, proteinG = 165, carbsG = 220, fatG = 62)
        val live = if (edited) base.copy(kcal = 2200, carbsG = 245) else base
        return PlanTuning(context = context, baseline = base, values = live)
    }

    private fun callbacks(onToggle: () -> Unit = {}, onReset: () -> Unit = {}) = WizardNutritionPlanCallbacks(
        onProtein = {},
        onCarbs = {},
        onFat = {},
        onPaceRate = {},
        onPacePreset = {},
        onChangeFinished = {},
        onReset = onReset,
        onSelectDay = {},
        onToggleEditing = onToggle,
    )

    @Test
    fun `wizardDockNoteFor explica bloqueos y pasos opcionales sin dejar silencios`() {
        val blankName = SetupWizardState(draft = SetupWizardDraft(name = "", ageYears = null))
        assertEquals(
            "Escribe tu nombre y edad para continuar.",
            wizardDockNoteFor(SetupStepId.NAME, SetupStepId.NAME, keepsLaterAnswers = false, blankName, nutritionPlanBlocked = false, weighInEditorOpen = false),
        )

        val missingHeight = SetupWizardState(draft = SetupWizardDraft(heightCm = null, weightKg = 75.0))
        assertEquals(
            "Indica tu estatura y peso actual para continuar.",
            wizardDockNoteFor(SetupStepId.HEIGHT, SetupStepId.HEIGHT, keepsLaterAnswers = false, missingHeight, nutritionPlanBlocked = false, weighInEditorOpen = false),
        )

        val weighIns = SetupWizardState(
            draft = SetupWizardDraft(stepProgress = SetupStepProgress(currentStepId = SetupStepId.NUTRITION_WEIGH_INS)),
        )
        assertEquals(
            "Guarda o cierra el pesaje para continuar.",
            wizardDockNoteFor(SetupStepId.NUTRITION_WEIGH_INS, SetupStepId.NUTRITION_WEIGH_INS, keepsLaterAnswers = false, weighIns, nutritionPlanBlocked = false, weighInEditorOpen = true),
        )
        assertEquals(
            "Opcional: toca ✓ para omitir y continuar.",
            wizardDockNoteFor(SetupStepId.NUTRITION_WEIGH_INS, SetupStepId.NUTRITION_WEIGH_INS, keepsLaterAnswers = false, weighIns, nutritionPlanBlocked = false, weighInEditorOpen = false),
        )

        val blockedCal = SetupWizardState(draft = SetupWizardDraft())
        assertEquals(
            "Ajusta tu ritmo calórico para poder continuar.",
            wizardDockNoteFor(SetupStepId.NUTRITION_RESULT, SetupStepId.NUTRITION_RESULT, keepsLaterAnswers = false, blockedCal, nutritionPlanBlocked = true, weighInEditorOpen = false),
        )

        val keepsLater = SetupWizardState(draft = SetupWizardDraft())
        assertEquals(
            "Tus respuestas siguientes se conservan.",
            wizardDockNoteFor(SetupStepId.NAME, SetupStepId.NAME, keepsLaterAnswers = true, keepsLater, nutritionPlanBlocked = false, weighInEditorOpen = false),
        )

        val noPlan = SetupWizardState(
            draft = SetupWizardDraft(
                stepProgress = SetupStepProgress(currentStepId = SetupStepId.PLAN),
                programRoute = SetupProgramRoute.CUSTOMIZABLE,
                selectedCatalogId = null,
            ),
        )
        assertEquals(
            "Elige un programa o aplázalo abajo.",
            wizardDockNoteFor(SetupStepId.PLAN, SetupStepId.PLAN, keepsLaterAnswers = false, noPlan, nutritionPlanBlocked = false, weighInEditorOpen = false),
        )
    }

    @Test
    fun `confirmar pasos opcionales vacios valida bien y guarda ABSENT sin fabricar datos`() {
        val optionalSteps = listOf(
            SetupStepId.NUTRITION_DIRECTION,
            SetupStepId.NUTRITION_TARGET,
            SetupStepId.NUTRITION_HISTORY_CONTEXT,
            SetupStepId.NUTRITION_WEIGH_INS,
        )
        optionalSteps.forEach { step ->
            val draft = SetupWizardDraft()
            val checks = SetupWizardValidation.validateStep(draft, step)
            assertTrue("$step debe validar ok cuando está vacío", checks.none { it.isBlocking })

            val confirmed = draft.confirmCurrentStep(step)
            assertEquals("$step provenance", SetupAnswerProvenance.USER_DECLARED, confirmed.stepProgress.answers[step])
            val confirmedChecks = SetupWizardValidation.validateStep(confirmed, step)
            assertTrue("$step sigue válido sin bloquear", confirmedChecks.none { it.isBlocking })
            assertTrue("$step conserva estado vacío sin fabricar datos", confirmed.isOptionalStepEmpty(step))
            SetupStepGraph.questionForStep(step)?.let { question ->
                val mirror = confirmed.wizChat.acceptedAnswers.firstOrNull { it.questionId == question }
                assertEquals("$step mirror source", WizChatAnswerSource.OMITTED, mirror?.source)
            }
            assertNull("no fabrica direction", confirmed.nutritionDraft?.direction)
            assertNull("no fabrica targetWeightText", confirmed.nutritionDraft?.targetWeightText?.takeIf { it.isNotBlank() })
            assertNull("no fabrica weightTrend", confirmed.weightTrend)
            assertTrue("no fabrica historicalWeighIns", confirmed.historicalWeighIns.isEmpty())
        }
    }

    @Test
    fun `panel nutricional muestra PROPUESTA DE KPKN y oculta deslizadores hasta pulsar editar`() {
        var toggles = 0
        rule.setContent {
            WizardNutritionPlanPanel(
                model = WizardNutritionPlanModel(tuning = sampleTuning(edited = false), editingOpen = false, isRecommendation = true),
                callbacks = callbacks(onToggle = { toggles++ }),
            )
        }
        rule.onNodeWithTag("setup-nutrition-proposal-banner").assertIsDisplayed()
        rule.onNodeWithText("PROPUESTA DE KPKN").assertIsDisplayed()
        rule.onNodeWithTag("setup-nutrition-macro-summary").assertIsDisplayed()
        rule.onNodeWithTag("setup-nutrition-pace-summary").assertIsDisplayed()
        rule.onNodeWithTag("setup-nutrition-edit-toggle").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithTag("setup-nutrition-protein").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithTag("setup-nutrition-carbs").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithTag("setup-nutrition-fat").fetchSemanticsNodes().isEmpty())
        assertTrue(rule.onAllNodesWithTag("setup-nutrition-reset").fetchSemanticsNodes().isEmpty())

        rule.onNodeWithTag("setup-nutrition-edit-toggle").performClick()
        assertEquals(1, toggles)
    }

    @Test
    fun `panel nutricional en modo edicion muestra deslizadores y boton de restablecer cuando fue editado`() {
        var resets = 0
        rule.setContent {
            WizardNutritionPlanPanel(
                model = WizardNutritionPlanModel(tuning = sampleTuning(edited = true), editingOpen = true, isRecommendation = true),
                callbacks = callbacks(onReset = { resets++ }),
            )
        }
        rule.onNodeWithText("PROPUESTA EDITADA POR TI").assertIsDisplayed()
        rule.onNodeWithTag("setup-nutrition-protein").assertIsDisplayed()
        rule.onNodeWithTag("setup-nutrition-carbs").assertIsDisplayed()
        rule.onNodeWithTag("setup-nutrition-fat").assertIsDisplayed()
        rule.onNodeWithTag("setup-nutrition-reset").assertIsDisplayed().performClick()
        assertEquals(1, resets)
        rule.onNodeWithText("Listo, ocultar edición").assertIsDisplayed()
    }
}
