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
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.TrainingMode
import com.example.kpkn.data.models.UnilateralMode
import com.example.kpkn.domain.workout.BodyAsymmetryEvidence
import com.example.kpkn.domain.workout.ImbalanceSide
import com.example.kpkn.domain.workout.ImbalanceSource
import com.example.kpkn.domain.workout.UnilateralImbalanceReport
import com.example.kpkn.screens.onboarding.design.LocalWizardReducedMotion
import com.example.kpkn.screens.workout.components.SetInputCardV2
import com.example.kpkn.ui.theme.KPKNTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h880dp-xxhdpi")
class WorkoutImbalanceUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val report = UnilateralImbalanceReport(
        exerciseId = "ext",
        exerciseName = "Extensión de Cuádriceps",
        laggingSide = ImbalanceSide.LEFT,
        dominantSide = ImbalanceSide.RIGHT,
        source = ImbalanceSource.BOTH,
        performanceDeltaPercent = 15.0,
        bodyEvidence = BodyAsymmetryEvidence(
            segmentLabel = "Muslo",
            leftCm = 57.5,
            rightCm = 59.5,
            diffCm = 2.0,
            diffPercent = 3.4,
            laggingSide = ImbalanceSide.LEFT,
        ),
        bannerTitle = "Desbalance en Extensión de Cuádriceps · Lado izquierda",
        bannerSubtitle = "Rendimiento −15% en lado izquierda · Muslo: I 57,5 cm vs D 59,5 cm (−2 cm)",
        sideSymbolTooltip = "Lado izquierda más rezagado",
    )

    private fun card(activeSide: String, onSymbolClick: () -> Unit = {}) {
        val set = ExerciseSet(id = "s1", targetReps = 10)
        val exercise = Exercise(
            id = "ext",
            name = "Extensión de Cuádriceps",
            trainingMode = TrainingMode.REPS,
            unilateralMode = UnilateralMode.UNILATERAL_PAIRED,
            sets = listOf(set),
        )
        rule.setContent {
            CompositionLocalProvider(LocalWizardReducedMotion provides true) {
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
                                initialBodyWeight = 75.0,
                                recordActionHolder = RecordActionHolder(),
                                onShowHistory = {},
                                onSetBodyWeight = {},
                                activeSide = activeSide,
                                sideLocked = true,
                                unilateralImbalance = report,
                                onImbalanceSymbolClick = onSymbolClick,
                                onRecordV2 = { _, _, _, _, _, _, _, _, _, onResult ->
                                    onResult(RecordSetResult.Created("ext_0_L"))
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun laggingSideDisplaysPersistentSymbolAndReopensExplanationOnTap() {
        var clicks = 0
        card(activeSide = "left", onSymbolClick = { clicks++ })

        rule.onNodeWithTag("live-card-side").assertIsDisplayed()
        rule.onNodeWithTag("unilateral-imbalance-side-badge").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun dominantSideDoesNotDisplayLaggingSymbol() {
        card(activeSide = "right")

        rule.onNodeWithTag("live-card-side").assertIsDisplayed()
        rule.onNodeWithTag("unilateral-imbalance-side-badge").assertDoesNotExist()
    }
}
