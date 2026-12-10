package com.example.kpkn.screens.workout.swarm

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kpkn.MainActivity
import com.example.kpkn.data.models.RecordedTechniqueStatus
import com.example.kpkn.screens.workout.WorkoutViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Phase1UnilateralAndTechniquesSwarmTest {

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
    fun unilateralAutoAdvanceImbalanceBadgeAndSingleSideSkip() {
        if (harness.processDeathMode.isNotEmpty()) return
        val vm = harness.launchLiveSession(compose)
        activeVm = vm

        // Saltar al ejercicio unilateral (índice 1)
        compose.runOnUiThread { vm.selectExercise(1) }
        compose.waitUntil(10_000) {
            vm.uiState.value.activeStepKey == "${SwarmContract.UNI_ID}_0_R"
        }

        // Debe aparecer el badge de desbalance corporal/rendimiento en el lado izquierdo cuando corresponda o tras asimetría
        // Primero registramos Derecho (35 kg x 12) y verificamos auto-avance a Izquierdo (_0_L)
        frontNodeWithTag(compose, "live-card-reps").performTouchInput { click(center) }
        compose.waitUntil(10_000) { hasTag(compose, "workout-numeric-keyboard") }
        if (hasText(compose, "Teclado")) compose.onNodeWithText("Teclado", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("workout-numeric-key-0-0", useUnmergedTree = true).performClick() // 1
        compose.onNodeWithTag("workout-numeric-key-0-1", useUnmergedTree = true).performClick() // 2
        compose.onNodeWithTag("workout-numeric-keyboard-apply", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { !hasTag(compose, "workout-numeric-keyboard") }

        frontNodeWithTag(compose, "live-effort-track").performTouchInput { click(center) }
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()

        val rightKey = "${SwarmContract.UNI_ID}_0_R"
        compose.waitUntil(15_000) {
            vm.uiState.value.completedSets.containsKey(rightKey) &&
                vm.uiState.value.activeStepKey == "${SwarmContract.UNI_ID}_0_L"
        }
        dismissRestIfRunning(compose, vm)

        // En lado Izquierdo (rezagado por BodyObservation THIGH_LEFT=57.5 vs 59.5 y menos reps=8), verificar badge visible
        compose.waitUntil(10_000) { hasTag(compose, "unilateral-imbalance-side-badge") }
        captureSwarmScreenshot("f2_unilateral_imbalance_badge")

        frontNodeWithTag(compose, "live-card-reps").performTouchInput { click(center) }
        compose.waitUntil(10_000) { hasTag(compose, "workout-numeric-keyboard") }
        if (hasText(compose, "Teclado")) compose.onNodeWithText("Teclado", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("workout-numeric-key-2-1", useUnmergedTree = true).performClick() // 8
        compose.onNodeWithTag("workout-numeric-keyboard-apply", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000) { !hasTag(compose, "workout-numeric-keyboard") }

        frontNodeWithTag(compose, "live-effort-failure").performClick()
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()

        val leftKey = "${SwarmContract.UNI_ID}_0_L"
        compose.waitUntil(15_000) { vm.uiState.value.completedSets.containsKey(leftKey) }
        runBlocking { withTimeout(15_000) { vm.flushOngoingForBackgroundAndAwait() } }
        dismissRestIfRunning(compose, vm)

        val rightSet = requireNotNull(vm.uiState.value.completedSets[rightKey])
        val leftSet = requireNotNull(vm.uiState.value.completedSets[leftKey])
        assertEquals(12, rightSet.reps)
        assertEquals(8, leftSet.reps)
        assertEquals("right", rightSet.side)
        assertEquals("left", leftSet.side)
        assertTrue(leftSet.isFailure)
        assertEquals(false, rightSet.isFailure)

        // Probar salto de un solo lado en la serie 2 (_1_R) y verificar que avanza a _1_L sin bucle fantasma
        compose.waitUntil(10_000) { vm.uiState.value.activeStepKey == "${SwarmContract.UNI_ID}_1_R" }
        compose.runOnUiThread { vm.skipSet() }
        compose.waitUntil(10_000) { vm.uiState.value.activeStepKey == "${SwarmContract.UNI_ID}_1_L" }
        LiveSessionInvariantChecker.assertStepInvariants("f2_unilateral_skip_single_side", vm.uiState.value, harness.repository, verifyRoomParity = true)
    }

    @Test
    fun guidedDropSetRestPauseAndAmrapCaptureThroughUi() {
        if (harness.processDeathMode.isNotEmpty()) return
        val vm = harness.launchLiveSession(compose)
        activeVm = vm

        compose.runOnUiThread { vm.selectExercise(2) }
        compose.waitUntil(10_000) {
            vm.uiState.value.activeStepKey == "${SwarmContract.TECH_ID}_0"
        }

        // S0: Drop-set guiado -> registrar serie principal
        frontNodeWithTag(compose, "live-effort-track").performTouchInput { click(center) }
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()

        val dropKey = "${SwarmContract.TECH_ID}_0"
        compose.waitUntil(15_000) {
            vm.uiState.value.completedSets[dropKey]?.techniqueStatus == RecordedTechniqueStatus.OPEN &&
                hasTag(compose, "guided-technique-inline-banner")
        }
        captureSwarmScreenshot("f2_guided_dropset_open_banner")

        // Registrar 1er drop (se guarda en completedSets / setDrafts[dropKey].techniqueProgress hasta completar el último tramo)
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) {
            vm.uiState.value.completedSets[dropKey]?.dropSets?.size == 1 ||
                vm.uiState.value.setDrafts[dropKey]?.techniqueProgress?.dropRows?.size == 1 ||
                hasText(compose, "Registrar drop-set 2/2", substring = true)
        }
        // Registrar 2do drop para completar técnica
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()
        compose.waitUntil(15_000) {
            vm.uiState.value.completedSets[dropKey]?.techniqueStatus == RecordedTechniqueStatus.COMPLETED &&
                vm.uiState.value.activeStepKey == "${SwarmContract.TECH_ID}_1"
        }
        assertEquals(2, vm.uiState.value.completedSets[dropKey]?.dropSets?.size)
        dismissRestIfRunning(compose, vm)

        // S1: Rest-pause guiado (pausa 4 s) -> registrar principal -> esperar o saltar/completar 1 tramo y cerrar
        frontNodeWithTag(compose, "live-effort-track").performTouchInput { click(center) }
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()
        val rpKey = "${SwarmContract.TECH_ID}_1"
        compose.waitUntil(15_000) {
            vm.uiState.value.completedSets[rpKey]?.techniqueStatus == RecordedTechniqueStatus.OPEN &&
                hasTag(compose, "guided-technique-inline-banner")
        }
        // Esperar los 4 s de pausa técnica hasta salir de RestPauseCountdown y habilitar el tramo de reps
        compose.waitUntil(12_000) {
            hasText(compose, "Registrar rest-pause", substring = true) &&
                !hasText(compose, "Pausa ·", substring = true)
        }
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) {
            vm.uiState.value.completedSets[rpKey]?.restPauses?.size == 1 ||
                vm.uiState.value.setDrafts[rpKey]?.techniqueProgress?.restPauseRows?.size == 1 ||
                hasText(compose, "Rest-pause · tramo 2 de 2", substring = true)
        }
        // Cerrar con Omitir resto preservando la principal y 1 tramo
        frontNodeWithTag(compose, "guided-technique-finish").performClick()
        compose.waitUntil(15_000) {
            vm.uiState.value.completedSets[rpKey]?.techniqueStatus == RecordedTechniqueStatus.COMPLETED &&
                vm.uiState.value.activeStepKey == "${SwarmContract.TECH_ID}_2"
        }
        assertEquals(1, vm.uiState.value.completedSets[rpKey]?.restPauses?.size)
        dismissRestIfRunning(compose, vm)

        // S2: AMRAP -> verificar badge y registrar
        compose.waitUntil(10_000) { hasTag(compose, "amrap-purpose-badge") }
        captureSwarmScreenshot("f2_amrap_card")
        frontNodeWithTag(compose, "live-effort-failure").performClick()
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()

        val amrapKey = "${SwarmContract.TECH_ID}_2"
        compose.waitUntil(15_000) { vm.uiState.value.completedSets.containsKey(amrapKey) }
        runBlocking { withTimeout(15_000) { vm.flushOngoingForBackgroundAndAwait() } }

        val amrapSet = requireNotNull(vm.uiState.value.completedSets[amrapKey])
        assertTrue("AMRAP debe marcar amrapPerformed", amrapSet.amrapPerformed)
        LiveSessionInvariantChecker.assertStepInvariants("f2_techniques_amrap", vm.uiState.value, harness.repository, verifyRoomParity = true)
    }

    @Test
    fun processDeathMidOpenTechniqueRecoversSameIdAndClosesCleanly() {
        val dropKey = "${SwarmContract.TECH_ID}_0"
        if (harness.processDeathMode == "cleanup") return

        if (harness.processDeathMode == "resume") {
            runBlocking { withTimeout(10_000) { harness.repository.ongoingWorkout.first { it != null } } }
            val beforeOngoing = requireNotNull(harness.repository.ongoingWorkout.value) {
                "La sesión viva con técnica OPEN debe sobrevivir al force-stop"
            }
            val persistedOpenSet = requireNotNull(beforeOngoing.completedSets[dropKey]) {
                "La observación OPEN del Drop-set debe sobrevivir en Room"
            }
            assertEquals(RecordedTechniqueStatus.OPEN, persistedOpenSet.techniqueStatus)
            val originalId = persistedOpenSet.id

            val vm = harness.launchLiveSession(compose, resumeExisting = true)
            activeVm = vm

            compose.waitUntil(20_000) { hasTag(compose, "guided-technique-inline-banner") }
            captureSwarmScreenshot("f2_process_death_recovered_open_technique")
            assertEquals(originalId, vm.uiState.value.completedSets[dropKey]?.id)

            // Cerrar anticipadamente con "Omitir resto" y verificar mismo UUID sin duplicados
            frontNodeWithTag(compose, "guided-technique-finish").performClick()
            compose.waitUntil(15_000) {
                vm.uiState.value.completedSets[dropKey]?.techniqueStatus == RecordedTechniqueStatus.SKIPPED
            }
            runBlocking { withTimeout(15_000) { vm.flushOngoingForBackgroundAndAwait() } }

            val closed = requireNotNull(vm.uiState.value.completedSets[dropKey])
            assertEquals("El UUID de la observación OPEN debe conservarse al cerrar tras muerte de proceso", originalId, closed.id)
            assertTrue(closed.dropSets.isEmpty())
            assertEquals(1, vm.uiState.value.completedSets.values.count { it.id == originalId })
            LiveSessionInvariantChecker.assertStepInvariants("f2_process_death_resume", vm.uiState.value, harness.repository, verifyRoomParity = true)
            return
        }

        // Fase seed (o corrida directa si se invoca sin qaSwarmMode)
        val vm = harness.launchLiveSession(compose)
        activeVm = vm
        compose.runOnUiThread { vm.selectExercise(2) }
        compose.waitUntil(10_000) { vm.uiState.value.activeStepKey == dropKey }

        frontNodeWithTag(compose, "live-effort-track").performTouchInput { click(center) }
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()
        compose.waitUntil(15_000) {
            vm.uiState.value.completedSets[dropKey]?.techniqueStatus == RecordedTechniqueStatus.OPEN &&
                hasTag(compose, "guided-technique-inline-banner")
        }
        runBlocking { withTimeout(15_000) { vm.flushOngoingForBackgroundAndAwait() } }
        val openSet = requireNotNull(vm.uiState.value.completedSets[dropKey])
        assertEquals(RecordedTechniqueStatus.OPEN, openSet.techniqueStatus)
        assertNull(openSet.notes)
        LiveSessionInvariantChecker.assertStepInvariants("f2_process_death_seed", vm.uiState.value, harness.repository, verifyRoomParity = true)
    }
}
