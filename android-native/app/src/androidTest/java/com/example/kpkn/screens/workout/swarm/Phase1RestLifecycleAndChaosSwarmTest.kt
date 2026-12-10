package com.example.kpkn.screens.workout.swarm

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.kpkn.MainActivity
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.screens.workout.CompletedSetPatch
import com.example.kpkn.screens.workout.RestTimerKind
import com.example.kpkn.screens.workout.SetAdvancedFeedback
import com.example.kpkn.screens.workout.WorkoutViewModel
import com.example.kpkn.services.workout.VoiceSetEditPatch
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Phase1RestLifecycleAndChaosSwarmTest {

    private val harness = SwarmHarness()
    private val compose = createAndroidComposeRule<MainActivity>()
    private var activeVm: WorkoutViewModel? = null
    private var expectCleanFinish = false

    @get:Rule
    val rules: RuleChain = harness.createRuleChain(
        compose = compose,
        restTimerAutoStartProvider = { InstrumentationRegistry.getArguments().getString("qaChaosSeed") == null },
        activeVmProvider = { activeVm },
        expectCleanFinishProvider = { expectCleanFinish },
        onResetPerTest = {
            activeVm = null
            expectCleanFinish = false
        },
    )

    @Test
    fun restTimerStandardAndBetweenSidesAdjustmentsAndLifecycleResume() {
        val vm = harness.launchLiveSession(compose)
        activeVm = vm

        // Registrar S1 de Press banca (restTimerAutoStart = true) -> debe arrancar descanso STANDARD
        frontNodeWithTag(compose, "live-effort-track").performTouchInput { click(center) }
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()

        compose.waitUntil(15_000) {
            vm.uiState.value.isRestTimerRunning && hasTag(compose, "rest-fullscreen")
        }
        assertEquals(RestTimerKind.STANDARD, vm.uiState.value.restModalState?.kind)
        val initialTotal = vm.uiState.value.restTimerTotal
        captureSwarmScreenshot("f4_rest_fullscreen")

        // +15 s / -15 s (usar onLast() para apuntar al overlay fullscreen por encima de la tarjeta inline subyacente)
        if (hasTag(compose, "rest-plus")) {
            compose.onAllNodesWithTag("rest-plus", useUnmergedTree = true).onLast().performClick()
            compose.waitUntil(5_000) { vm.uiState.value.restTimerTotal >= initialTotal + 15 }
        }
        if (hasTag(compose, "rest-minus")) {
            compose.onAllNodesWithTag("rest-minus", useUnmergedTree = true).onLast().performClick()
        }

        // Minimizar y validar descanso minimizado
        if (hasTag(compose, "rest-minimize")) {
            compose.onAllNodesWithTag("rest-minimize", useUnmergedTree = true).onLast().performClick()
            compose.waitUntil(5_000) { vm.uiState.value.isRestMinimized }
            captureSwarmScreenshot("f4_rest_minimized")
        }

        // Simular background / resume del Activity lifecycle
        compose.runOnUiThread { vm.flushOngoingForBackground() }
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        Thread.sleep(600L)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertTrue("El descanso debe seguir activo tras volver a RESUMED", vm.uiState.value.isRestTimerRunning)

        // Expandir si quedó minimizado y terminar descanso
        if (hasTag(compose, "rest-expand")) {
            compose.onAllNodesWithTag("rest-expand", useUnmergedTree = true).onLast().performClick()
            compose.waitUntil(5_000) { !vm.uiState.value.isRestMinimized }
        }
        compose.waitUntil(5_000) { hasTag(compose, "rest-end") }
        compose.onAllNodesWithTag("rest-end", useUnmergedTree = true).onLast().performClick()
        compose.waitUntil(10_000) { !vm.uiState.value.isRestTimerRunning }

        // Ir a ejercicio unilateral (restBetweenSidesSeconds = 45) y registrar lado R -> debe iniciar descanso BETWEEN_SIDES
        compose.runOnUiThread { vm.selectExercise(1) }
        compose.waitUntil(10_000) { vm.uiState.value.activeStepKey == "${SwarmContract.UNI_ID}_0_R" }
        frontNodeWithTag(compose, "live-effort-track").performTouchInput { click(center) }
        compose.onNodeWithTag("live-session-record", useUnmergedTree = true).performClick()

        compose.waitUntil(15_000) {
            vm.uiState.value.isRestTimerRunning && vm.uiState.value.restModalState?.kind == RestTimerKind.BETWEEN_SIDES
        }
        captureSwarmScreenshot("f4_rest_between_sides")
        compose.runOnUiThread { vm.stopRestTimer() }
        compose.waitUntil(10_000) { !vm.uiState.value.isRestTimerRunning }
        assertEquals("${SwarmContract.UNI_ID}_0_L", vm.uiState.value.activeStepKey)

        LiveSessionInvariantChecker.assertStepInvariants("f4_rest_lifecycle", vm.uiState.value, harness.repository, verifyRoomParity = true)
    }

    @Test
    fun chaosWalkerSeededSequenceHoldsAllInvariants() {
        val args = InstrumentationRegistry.getArguments()
        val seed = args.getString("qaChaosSeed")?.toLongOrNull() ?: 1001L
        val steps = args.getString("qaChaosSteps")?.toIntOrNull() ?: 20
        val rng = Random(seed)
        val trace = mutableListOf<String>()

        val vm = harness.launchLiveSession(compose)
        activeVm = vm

        try {
            var usingListView = false
            for (stepIdx in 1..steps) {
                val state = vm.uiState.value
                val visible = state.session?.allExercises().orEmpty()
                val curEx = visible.getOrNull(state.currentExerciseIdx)
                val roll = rng.nextInt(100)

                val actionDesc = when {
                    roll < 30 && curEx != null -> {
                        val setIdx = state.currentSetIdx.coerceIn(0, (curEx.sets.size - 1).coerceAtLeast(0))
                        val side = when {
                            state.activeStepKey?.endsWith("_L") == true -> "left"
                            state.activeStepKey?.endsWith("_R") == true -> "right"
                            else -> null
                        }
                        val w = listOf(40.0, 62.5, 75.0, 100.0)[rng.nextInt(4)]
                        val r = rng.nextInt(4, 13)
                        val fail = rng.nextBoolean()
                        val res = runBlocking {
                            withContext(Dispatchers.Main.immediate) {
                                vm.recordSetV2(
                                    weight = w,
                                    value = r.toDouble(),
                                    intensity = if (fail) 10.0 else 2.0,
                                    advanced = SetAdvancedFeedback(reachedFailure = fail, rir = if (fail) 0 else 2),
                                    loadMode = LoadModeV2.LOAD,
                                    unitMode = UnitModeV2.REPS,
                                    side = side,
                                    setIdxOverride = setIdx,
                                    expectedExerciseId = curEx.id,
                                    expectedSetIdx = setIdx,
                                    expectedSide = side,
                                )
                            }
                        }
                        "record(${curEx.id}#$setIdx/$side ${w}x$r -> ${res.succeeded})"
                    }
                    roll < 42 && state.completedSets.isNotEmpty() -> {
                        val k = state.completedSets.keys.elementAt(rng.nextInt(state.completedSets.size))
                        val nextReps = rng.nextInt(3, 15)
                        vm.patchCompletedSet(k, CompletedSetPatch(edit = VoiceSetEditPatch(metricValue = nextReps)))
                        "patch($k -> reps=$nextReps)"
                    }
                    roll < 54 && curEx != null -> {
                        compose.runOnUiThread { vm.addSetToCurrentExercise(curEx.id) }
                        "addSet(${curEx.id})"
                    }
                    roll < 64 && curEx != null && curEx.sets.size > 1 -> {
                        val idx = curEx.sets.lastIndex
                        compose.runOnUiThread { vm.omitSet(curEx.id, idx) }
                        "omitSet(${curEx.id}#$idx)"
                    }
                    roll < 76 && visible.isNotEmpty() -> {
                        val nextExIdx = rng.nextInt(visible.size)
                        compose.runOnUiThread { vm.selectExercise(nextExIdx) }
                        "selectExercise($nextExIdx)"
                    }
                    roll < 86 -> {
                        dismissRestIfRunning(compose, vm)
                        if (hasTag(compose, "workout-more-header")) {
                            compose.onNodeWithTag("workout-more-header", useUnmergedTree = true).performClick()
                            runCatching { compose.waitUntil(3_000) { hasTag(compose, "live-session-menu-view") } }
                            if (hasTag(compose, "live-session-menu-view")) {
                                compose.onNodeWithTag("live-session-menu-view", useUnmergedTree = true).performClick()
                                val targetTag = if (usingListView) "live-session-view-cards" else "live-session-view-list"
                                if (hasTag(compose, targetTag)) {
                                    compose.onNodeWithTag(targetTag, useUnmergedTree = true).performClick()
                                    runCatching { compose.waitUntil(5_000) { !hasTag(compose, targetTag) } }
                                    usingListView = !usingListView
                                    "toggleView(${if (usingListView) "LIST" else "CARDS"})"
                                } else {
                                    "toggleView_missing($targetTag)"
                                }
                            } else {
                                androidx.test.espresso.Espresso.pressBack()
                                "menu_view_missing"
                            }
                        } else {
                            "more_header_not_visible"
                        }
                    }
                    roll < 94 -> {
                        compose.runOnUiThread {
                            if (vm.uiState.value.isRestTimerRunning) vm.stopRestTimer()
                            else vm.startRestTimer(seconds = 30)
                        }
                        "restToggle"
                    }
                    else -> {
                        runBlocking { withTimeout(10_000) { vm.flushOngoingForBackgroundAndAwait() } }
                        "flushRoom"
                    }
                }

                trace += "#$stepIdx: $actionDesc"
                compose.waitForIdle()
                runBlocking { withTimeout(10_000) { vm.flushOngoingForBackgroundAndAwait() } }
                LiveSessionInvariantChecker.assertStepInvariants(
                    stepLabel = "chaos(seed=$seed,step=$stepIdx)",
                    uiState = vm.uiState.value,
                    repository = harness.repository,
                    verifyRoomParity = true,
                )
            }

            // Garantizar al menos 1 serie registrada antes de probar cierre limpio al final del chaos walk
            if (vm.uiState.value.completedSets.isEmpty()) {
                runBlocking {
                    withContext(Dispatchers.Main.immediate) {
                        assertTrue(
                            vm.recordSetV2(
                                weight = 60.0,
                                value = 8.0,
                                intensity = 2.0,
                                loadMode = LoadModeV2.LOAD,
                                unitMode = UnitModeV2.REPS,
                                expectedExerciseId = vm.uiState.value.session!!.allExercises().first().id,
                                expectedSetIdx = 0,
                            ).succeeded,
                        )
                    }
                }
                compose.waitUntil(10_000) { vm.uiState.value.completedSets.isNotEmpty() }
            }

            val expectedKeysCount = vm.uiState.value.completedSets.values.count { !it.isWarmup }
            expectCleanFinish = true
            compose.runOnUiThread {
                vm.finishWorkout(
                    notes = "Chaos QA seed=$seed",
                    fatigueLevel = 0,
                    closingFeedback = com.example.kpkn.screens.workout.SessionClosingFeedback(
                        discomforts = emptyList(),
                    ),
                )
            }
            compose.waitUntil(30_000) { vm.uiState.value.isComplete && !vm.uiState.value.isFinishingWorkout }
            harness.scheduleColdReopenVerification(expectedSessionId = harness.sessionId) { _, logs ->
                val saved = logs.firstOrNull { it.sessionId == harness.sessionId }
                assertNotNull("Chaos seed=$seed debe guardar WorkoutLog en Room", saved)
                assertTrue(
                    "Chaos seed=$seed debe conservar series registradas (expected>0)",
                    saved!!.completedExercises.sumOf { it.sets.size } >= expectedKeysCount.coerceAtMost(1),
                )
            }
            activeVm = null
        } catch (error: Throwable) {
            throw AssertionError(
                "CHAOS_FAILURE seed=$seed steps=${trace.size}\nTRACE:\n${trace.joinToString("\n")}",
                error,
            )
        }
    }
}
