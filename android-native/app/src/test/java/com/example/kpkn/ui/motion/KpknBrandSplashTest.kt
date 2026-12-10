package com.example.kpkn.ui.motion

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class KpknBrandSplashTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun splashDesmontaYLlamaOnFinishedUnaVezAlCompletar() {
        var showSplash by mutableStateOf(true)
        var finishCalls by mutableIntStateOf(0)
        var underlyingClicks by mutableIntStateOf(0)

        rule.mainClock.autoAdvance = false
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                Button(
                    onClick = { underlyingClicks++ },
                    modifier = Modifier.align(Alignment.Center).testTag("underlying_btn"),
                ) {
                    Text("Debajo")
                }
                if (showSplash) {
                    KpknBrandSplash(
                        onFinished = {
                            finishCalls++
                            showSplash = false
                        },
                    )
                }
            }
        }

        rule.mainClock.advanceTimeByFrame()
        // Avanza pasado el final de APILAR (3600ms) + HOLD (350ms) para iniciar el desvanecimiento.
        repeat(80) {
            rule.mainClock.advanceTimeBy(55)
            rule.mainClock.advanceTimeByFrame()
        }
        // Avanza pasado FADE_OUT_MS (280ms) + failsafe (100ms).
        repeat(15) {
            rule.mainClock.advanceTimeBy(32)
            rule.mainClock.advanceTimeByFrame()
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        assertFalse("El splash debería desmontarse al finalizar", showSplash)
        assertEquals("onFinished debe invocarse exactamente una vez", 1, finishCalls)
        rule.onNodeWithContentDescription("KPKN").assertDoesNotExist()

        rule.onNodeWithTag("underlying_btn").performTouchInput {
            down(center)
            moveBy(Offset(1f, 1f))
            up()
        }
        assertEquals(1, underlyingClicks)
    }

    @Test
    fun splashLiberaToquesAlSaltarYDesmontaUnaSolaVez() {
        var showSplash by mutableStateOf(true)
        var finishCalls by mutableIntStateOf(0)
        var underlyingClicks by mutableIntStateOf(0)

        rule.mainClock.autoAdvance = false
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                Button(
                    onClick = { underlyingClicks++ },
                    modifier = Modifier.align(Alignment.Center).testTag("underlying_btn"),
                ) {
                    Text("Debajo")
                }
                if (showSplash) {
                    KpknBrandSplash(
                        onFinished = {
                            finishCalls++
                            showSplash = false
                        },
                    )
                }
            }
        }

        rule.mainClock.advanceTimeByFrame()
        // Espera más allá de SKIP_AFTER_MS (700ms).
        repeat(20) {
            rule.mainClock.advanceTimeBy(45)
            rule.mainClock.advanceTimeByFrame()
        }

        // Toque para omitir el splash.
        rule.onNodeWithContentDescription("KPKN").performTouchInput {
            down(center)
            up()
        }
        rule.mainClock.advanceTimeByFrame()

        // Durante el fade-out (leaving == true), el splash ya no debe tragarse los toques al botón de debajo.
        rule.onNodeWithTag("underlying_btn").performTouchInput {
            down(center)
            moveBy(Offset(1f, 0f))
            up()
        }
        assertTrue("El botón subyacente debe recibir toques en cuanto empieza la salida", underlyingClicks >= 1)

        // Completa el fade-out + failsafe.
        repeat(15) {
            rule.mainClock.advanceTimeBy(32)
            rule.mainClock.advanceTimeByFrame()
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        assertFalse("El splash debería desmontarse tras omitirse", showSplash)
        assertEquals("onFinished debe invocarse exactamente una vez", 1, finishCalls)
        rule.onNodeWithContentDescription("KPKN").assertDoesNotExist()
    }
}
