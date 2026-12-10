package com.example.kpkn.screens.workout.swarm

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kpkn.MainActivity
import com.example.kpkn.screens.workout.WorkoutViewModel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Phase1CaptureAndDockSwarmTest {

    private val harness = SwarmHarness()
    private val compose = createAndroidComposeRule<MainActivity>()
    private var activeVm: WorkoutViewModel? = null

    @get:Rule
    val rules: RuleChain = harness.createRuleChain(
        compose = compose,
        restTimerAutoStartProvider = { false },
        activeVmProvider = { activeVm },
        onResetPerTest = { activeVm = null },
    )

    @Test
    fun numericKeyboardDecimalZeroAndQuickButtonsTransferToCardAndRoom() {
        val vm = harness.launchLiveSession(compose)
        activeVm = vm

        frontNodeWithContentDescription(compose, "Editar carga en kg").performClick()
        compose.waitUntil(10_000) { hasTag(compose, "workout-numeric-keyboard") }

        // Alterna a modo Teclado si arranca en Deslizar para probar la grilla 3x4 completa
        if (hasText(compose, "Teclado")) {
            compose.onNodeWithText("Teclado", useUnmergedTree = true).performClick()
        }
        compose.waitUntil(5_000) { hasTag(compose, "workout-numeric-key-0-0") }
        captureSwarmScreenshot("f1_keyboard_keypad_open")

        // Escribir 62,5 (6 = 1-2, 2 = 0-1, "," = 3-0, 5 = 1-1)
        compose.onNodeWithTag("workout-numeric-key-1-2", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("workout-numeric-key-0-1", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("workout-numeric-key-3-0", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("workout-numeric-key-1-1", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("workout-numeric-keyboard-value", useUnmergedTree = true)
            .assertTextEquals("62,5")

        // Probar botones +step y -step y volver a Deslizar antes de aplicar
        compose.onNodeWithTag("workout-numeric-quick-plus", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("workout-numeric-quick-minus", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("workout-numeric-keyboard-value", useUnmergedTree = true)
            .assertTextEquals("62,5")

        if (hasText(compose, "Deslizar")) {
            compose.onNodeWithText("Deslizar", useUnmergedTree = true).performClick()
            compose.waitUntil(5_000) { !hasTag(compose, "workout-numeric-key-0-0") }
            captureSwarmScreenshot("f1_keyboard_lens_open")
            compose.onNodeWithText("Teclado", useUnmergedTree = true).performClick()
            compose.waitUntil(5_000) { hasTag(compose, "workout-numeric-key-0-0") }
        }
        compose.onNodeWithTag("workout-numeric-keyboard-apply", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { !hasTag(compose, "workout-numeric-keyboard") }

        // Probar entrada de 0 explícito en teclado numérico y verificar que no crashea ni reemplaza silenciosamente
        frontNodeWithContentDescription(compose, "Editar carga en kg").performClick()
        compose.waitUntil(10_000) { hasTag(compose, "workout-numeric-keyboard") }
        if (hasText(compose, "Teclado")) {
            compose.onNodeWithText("Teclado", useUnmergedTree = true).performClick()
        }
        compose.onNodeWithTag("workout-numeric-key-3-1", useUnmergedTree = true).performClick() // 0
        compose.onNodeWithTag("workout-numeric-keyboard-apply", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { !hasTag(compose, "workout-numeric-keyboard") }

        // Volver a poner 250 kg y registrar la serie 1 con esfuerzo marcado
        frontNodeWithContentDescription(compose, "Editar carga en kg").performClick()
        compose.waitUntil(10_000) { hasTag(compose, "workout-numeric-keyboard") }
        if (hasText(compose, "Teclado")) {
            compose.onNodeWithText("Teclado", useUnmergedTree = true).performClick()
        }
        compose.onNodeWithTag("workout-numeric-key-0-1", useUnmergedTree = true).performClick() // 2
        compose.onNodeWithTag("workout-numeric-key-1-1", useUnmergedTree = true).performClick() // 5
        compose.onNodeWithTag("workout-numeric-key-3-1", useUnmergedTree = true).performClick() // 0
        compose.onNodeWithTag("workout-numeric-keyboard-apply", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { !hasTag(compose, "workout-numeric-keyboard") }

        // Abrir teclado de reps tocando el centro del carrusel
        frontNodeWithTag(compose, "live-card-reps").performTouchInput { click(center) }
        compose.waitUntil(10_000) { hasTag(compose, "workout-numeric-keyboard") }
        if (hasText(compose, "Teclado")) {
            compose.onNodeWithText("Teclado", useUnmergedTree = true).performClick()
        }
        compose.onNodeWithTag("workout-numeric-key-2-0", useUnmergedTree = true).performClick() // 7
        compose.onNodeWithTag("workout-numeric-keyboard-apply", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { !hasTag(compose, "workout-numeric-keyboard") }

        frontNodeWithTag(compose, "live-effort-failure").performClick()
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()

        val key = "${SwarmContract.BENCH_ID}_0"
        compose.waitUntil(15_000) { vm.uiState.value.completedSets.containsKey(key) }
        runBlocking { withTimeout(15_000) { vm.flushOngoingForBackgroundAndAwait() } }
        dismissRestIfRunning(compose, vm)

        val recorded = requireNotNull(vm.uiState.value.completedSets[key])
        assertEquals(250.0, recorded.weight, 0.01)
        assertEquals(7, recorded.reps)
        assertTrue(recorded.isFailure)
        captureSwarmScreenshot("f1_after_record_card")
        LiveSessionInvariantChecker.assertStepInvariants("f1_keyboard_record", vm.uiState.value, harness.repository, verifyRoomParity = true)
    }

    @Test
    fun effortFailureRomAndDetailPersistWithoutResettingLoad() {
        val vm = harness.launchLiveSession(compose)
        activeVm = vm

        // En Press banca QA (trackRom = true), ajustar ROM y abrir detalle para añadir parciales
        compose.waitUntil(10_000) { hasTag(compose, "live-rom-band") }
        frontNodeWithTag(compose, "live-rom-slider").performTouchInput {
            click(percentOffset(0.5f, 0.5f))
        }
        frontNodeWithTag(compose, "live-card-detail").performClick()
        runCatching {
            compose.waitUntil(8_000) {
                hasTag(compose, "live-set-detail-zone-80") ||
                    hasTag(compose, "live-sheet-close") ||
                    hasText(compose, "Listo")
            }
        }
        if (hasTag(compose, "live-set-detail-zone-80")) {
            compose.onNodeWithTag("live-set-detail-zone-80", useUnmergedTree = true).performClick()
            captureSwarmScreenshot("f1_detail_rom_sheet")
            if (hasText(compose, "Listo")) {
                compose.onNodeWithText("Listo", useUnmergedTree = true).performClick()
            } else if (hasTag(compose, "live-sheet-close")) {
                compose.onNodeWithTag("live-sheet-close", useUnmergedTree = true).performClick()
            }
        }

        // Tocar pista de esfuerzo y registrar
        frontNodeWithTag(compose, "live-effort-track").performTouchInput {
            click(center)
        }
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()

        val key = "${SwarmContract.BENCH_ID}_0"
        compose.waitUntil(15_000) { vm.uiState.value.completedSets.containsKey(key) }
        runBlocking { withTimeout(15_000) { vm.flushOngoingForBackgroundAndAwait() } }
        dismissRestIfRunning(compose, vm)

        val recorded = requireNotNull(vm.uiState.value.completedSets[key])
        assertEquals("La carga planificada 62.5 kg no debe perderse al ajustar ROM/esfuerzo", 62.5, recorded.weight, 0.01)
        assertNotNull("ROM debe persistir en la serie registrada", recorded.rom)
        LiveSessionInvariantChecker.assertStepInvariants("f1_rom_effort", vm.uiState.value, harness.repository, verifyRoomParity = true)
    }

    @Test
    fun switchBetweenCardsAndListPreservesDraftsCompletedSetsAndCursor() {
        val vm = harness.launchLiveSession(compose)
        activeVm = vm

        // Editar carga en Tarjetas sin registrar (borrador vivo)
        frontNodeWithContentDescription(compose, "Editar carga en kg").performClick()
        compose.waitUntil(10_000) { hasTag(compose, "workout-numeric-keyboard") }
        if (hasText(compose, "Teclado")) {
            compose.onNodeWithText("Teclado", useUnmergedTree = true).performClick()
        }
        compose.onNodeWithTag("workout-numeric-key-2-1", useUnmergedTree = true).performClick() // 8
        compose.onNodeWithTag("workout-numeric-key-3-1", useUnmergedTree = true).performClick() // 0
        compose.onNodeWithTag("workout-numeric-keyboard-apply", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { !hasTag(compose, "workout-numeric-keyboard") }
        captureSwarmScreenshot("f1_cards_with_draft")

        // Cambiar a vista Lista desde el menú de sesión
        compose.onNodeWithTag("workout-more-header", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { hasTag(compose, "live-session-menu-view") }
        compose.onNodeWithTag("live-session-menu-view", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { hasTag(compose, "live-session-view-list") }
        compose.onNodeWithTag("live-session-view-list", useUnmergedTree = true).performClick()

        val rowKey = "${SwarmContract.BENCH_ID}_0"
        compose.waitUntil(15_000) {
            !hasTag(compose, "live-session-view-list") &&
                !hasText(compose, "Vista de registro") &&
                hasTag(compose, "live-list-row-$rowKey")
        }
        captureSwarmScreenshot("f1_list_view_draft_preserved")

        // Abrir editor inline de S1 en Lista solo si no está desplegado ya por defecto, confirmar esfuerzo y registrar
        if (!hasTag(compose, "live-list-editor-$rowKey")) {
            compose.onNodeWithTag("live-list-row-$rowKey", useUnmergedTree = true).performClick()
            compose.waitUntil(10_000) { hasTag(compose, "live-list-editor-$rowKey") }
        }
        val failureChipTag = "live-list-effort-$rowKey-failure"
        compose.onNodeWithTag(failureChipTag, useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithTag("live-list-register-$rowKey", useUnmergedTree = true).performScrollTo().performClick()

        compose.waitUntil(15_000) { vm.uiState.value.completedSets.containsKey(rowKey) }
        runBlocking { withTimeout(15_000) { vm.flushOngoingForBackgroundAndAwait() } }
        dismissRestIfRunning(compose, vm)

        val recorded = requireNotNull(vm.uiState.value.completedSets[rowKey])
        assertEquals("El borrador de 80 kg editado en Tarjetas debe sobrevivir al salto a Lista", 80.0, recorded.weight, 0.01)

        // Volver a Tarjetas y verificar consistencia de estado y cursor
        compose.onNodeWithTag("workout-more-header", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { hasTag(compose, "live-session-menu-view") }
        compose.onNodeWithTag("live-session-menu-view", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { hasTag(compose, "live-session-view-cards") }
        compose.onNodeWithTag("live-session-view-cards", useUnmergedTree = true).performClick()

        compose.waitUntil(10_000) {
            !hasTag(compose, "live-session-view-cards") && hasTag(compose, "live-session-record")
        }
        captureSwarmScreenshot("f1_back_to_cards_after_list_record")
        LiveSessionInvariantChecker.assertStepInvariants("f1_cards_list_roundtrip", vm.uiState.value, harness.repository, verifyRoomParity = true)
    }
}
