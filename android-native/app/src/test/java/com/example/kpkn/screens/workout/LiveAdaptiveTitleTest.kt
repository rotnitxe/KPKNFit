package com.example.kpkn.screens.workout

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.kpkn.ui.theme.KPKNTheme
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
class LiveAdaptiveTitleTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun longExerciseTitleScalesDownToFitWithinFixedHeaderBudget() {
        var measuredHeightDp = Float.MAX_VALUE
        rule.setContent {
            val density = LocalDensity.current
            KPKNTheme {
                Box(
                    modifier = Modifier
                        .width(340.dp)
                        .onGloballyPositioned { coords ->
                            measuredHeightDp = with(density) { coords.size.height.toDp().value }
                        },
                ) {
                    WorkoutExerciseContextBlock(
                        exerciseName = "Extensión de Cuádriceps en Máquina Unilateral Panatta Pro",
                        exerciseChips = listOf("Unilateral", "Panatta"),
                        ultraFastApplied = false,
                        onUltraFastClick = {},
                        isSuperset = false,
                        activeMainTags = emptyList(),
                        activeMainTagLabels = emptyMap(),
                        activeSubTags = emptyList(),
                        onTagClick = {},
                        onOpenTagList = {},
                        onToggleVoice = {},
                        voiceSessionEnabled = false,
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("workout-header-exercise").assertIsDisplayed()
        assertTrue(
            "El bloque completo del título largo no debe exceder el presupuesto del header (medido=${measuredHeightDp}dp)",
            measuredHeightDp <= 86f,
        )
    }

    @Test
    fun titleContainerHeightMatchesBetweenShortAndVeryLongNames() {
        var title by mutableStateOf("Sentadilla")
        var measuredHeight = 0
        rule.setContent {
            KPKNTheme {
                Box(modifier = Modifier.width(340.dp)) {
                    WorkoutExerciseContextBlock(
                        exerciseName = title,
                        exerciseChips = emptyList(),
                        ultraFastApplied = false,
                        onUltraFastClick = {},
                        isSuperset = false,
                        activeMainTags = emptyList(),
                        activeMainTagLabels = emptyMap(),
                        activeSubTags = emptyList(),
                        onTagClick = {},
                        onOpenTagList = {},
                        onToggleVoice = {},
                        voiceSessionEnabled = false,
                        modifier = Modifier.onGloballyPositioned { measuredHeight = it.size.height },
                    )
                }
            }
        }
        rule.waitForIdle()
        val shortHeight = measuredHeight

        rule.runOnUiThread {
            title = "Extensión de Cuádriceps en Máquina Unilateral Panatta Pro"
        }
        rule.waitForIdle()
        val longHeight = measuredHeight

        val maxDeltaPx = 60 // ~20dp max variance between 1-line and compact 2-line inside fixed max container
        assertTrue(
            "El título largo ($longHeight px) empujó demasiado frente al corto ($shortHeight px)",
            (longHeight - shortHeight) <= maxDeltaPx,
        )
    }
}
