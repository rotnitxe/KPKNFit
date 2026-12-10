package com.example.kpkn.screens.workout.swarm

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kpkn.MainActivity
import com.example.kpkn.data.exercises.exerciseCatalogSnapshot
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.screens.workout.CompletedSetPatch
import com.example.kpkn.screens.workout.WorkoutViewModel
import com.example.kpkn.services.workout.VoiceSetEditPatch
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
class Phase1MutationsDurabilityFinishSwarmTest {

    private val harness = SwarmHarness()
    private val compose = createAndroidComposeRule<MainActivity>()
    private var activeVm: WorkoutViewModel? = null
    private var expectCleanFinish = false

    @get:Rule
    val rules: RuleChain = harness.createRuleChain(
        compose = compose,
        restTimerAutoStartProvider = { false },
        activeVmProvider = { activeVm },
        expectCleanFinishProvider = { expectCleanFinish },
        onResetPerTest = {
            activeVm = null
            expectCleanFinish = false
        },
    )

    @Test
    fun outOfOrderRecordingEditAndReplacePreservesArchivedObservations() {
        val vm = harness.launchLiveSession(compose)
        activeVm = vm

        compose.runOnUiThread { vm.selectExercise(3) }
        compose.waitUntil(10_000) {
            vm.uiState.value.session?.allExercises()?.getOrNull(vm.uiState.value.currentExerciseIdx)?.id == SwarmContract.REPLACE_ID
        }

        // Registrar S3 (índice 2) fuera de orden primero, luego S1 (índice 0)
        runBlocking {
            withContext(Dispatchers.Main.immediate) {
                val r3 = vm.recordSetV2(
                    weight = 85.0,
                    value = 6.0,
                    intensity = 2.0,
                    loadMode = LoadModeV2.LOAD,
                    unitMode = UnitModeV2.REPS,
                    setIdxOverride = 2,
                    expectedExerciseId = SwarmContract.REPLACE_ID,
                    expectedSetIdx = 2,
                )
                assertTrue("Registro fuera de orden S3 debe triunfar", r3.succeeded)

                val r1 = vm.recordSetV2(
                    weight = 80.0,
                    value = 7.0,
                    intensity = 2.0,
                    loadMode = LoadModeV2.LOAD,
                    unitMode = UnitModeV2.REPS,
                    setIdxOverride = 0,
                    expectedExerciseId = SwarmContract.REPLACE_ID,
                    expectedSetIdx = 0,
                )
                assertTrue("Registro posterior S1 debe triunfar", r1.succeeded)
            }
        }
        val keyS3 = "${SwarmContract.REPLACE_ID}_2"
        val keyS1 = "${SwarmContract.REPLACE_ID}_0"
        compose.waitUntil(15_000) {
            vm.uiState.value.completedSets.containsKey(keyS3) && vm.uiState.value.completedSets.containsKey(keyS1)
        }
        val s3OriginalId = requireNotNull(vm.uiState.value.completedSets[keyS3]).id
        val s1OriginalId = requireNotNull(vm.uiState.value.completedSets[keyS1]).id

        // Corregir S3 y validar que conserva UUID
        vm.patchCompletedSet(keyS3, CompletedSetPatch(edit = VoiceSetEditPatch(metricValue = 5)))
        compose.waitUntil(10_000) { vm.uiState.value.completedSets[keyS3]?.reps == 5 }
        assertEquals(s3OriginalId, vm.uiState.value.completedSets[keyS3]?.id)
        dismissRestIfRunning(compose, vm)

        // Reemplazar ejercicio tras 2/4 hechas por otro del catálogo real via UI
        val replacement = exerciseCatalogSnapshot()
            .first { it.id != "back-squat" && it.name.isNotBlank() && !it.force.isNullOrBlank() }

        compose.onNodeWithTag("live-session-route", useUnmergedTree = true).performTouchInput { longClick() }
        compose.waitUntil(10_000) { hasTag(compose, "exercise-options-sheet") }
        compose.onNodeWithContentDescription("Reemplazar", useUnmergedTree = true).performClick()
        compose.waitUntil(20_000) { hasTag(compose, "live-replace-sheet") }
        compose.onNodeWithTag("live-replace-search", useUnmergedTree = true).performClick().performTextInput(replacement.name)
        compose.waitUntil(20_000) { hasTag(compose, "live-replace-option-${replacement.id}") }
        compose.onNodeWithTag("live-replace-option-${replacement.id}", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { hasTag(compose, "live-replace-preview") }
        compose.onNodeWithTag("live-replace-apply", useUnmergedTree = true).performClick()

        compose.waitUntil(15_000) {
            hasTag(compose, "live-replace-scope") ||
                vm.uiState.value.session?.allExercises()?.any { it.name == replacement.name } == true
        }
        if (hasTag(compose, "live-replace-scope")) {
            compose.onNodeWithText("Solo hoy", useUnmergedTree = true).performClick()
        }

        compose.waitUntil(20_000) {
            vm.uiState.value.session?.allExercises()?.any { it.name == replacement.name } == true
        }
        runBlocking { withTimeout(15_000) { vm.flushOngoingForBackgroundAndAwait() } }

        val replacedEx = vm.uiState.value.session!!.allExercises().first { it.name == replacement.name }
        assertEquals("El reemplazo tras 2/4 hechas debe recibir solo las 2 series pendientes", 2, replacedEx.sets.size)
        val ongoing = requireNotNull(harness.repository.ongoingWorkout.value)
        val archivedIds = ongoing.archivedCompletedExercises.flatMap { it.sets }.map { it.id }.toSet()
        assertTrue("La observación S1 archivada debe conservar su UUID", s1OriginalId in archivedIds)
        assertTrue("La observación S3 archivada debe conservar su UUID", s3OriginalId in archivedIds)

        // Probar omisión de otro ejercicio + deshacer del plan (GodMode undo) sin perder observaciones archivadas
        compose.runOnUiThread { vm.skipExercise(SwarmContract.BENCH_ID) }
        compose.waitUntil(10_000) { SwarmContract.BENCH_ID in vm.uiState.value.skippedExerciseIds }
        compose.runOnUiThread {
            val idx = (harness.repository.ongoingWorkout.value?.godModeUndoStack?.lastIndex ?: 0).coerceAtLeast(0)
            vm.revertGodModeChange(idx)
        }
        compose.waitUntil(10_000) { SwarmContract.BENCH_ID !in vm.uiState.value.skippedExerciseIds }
        val archivedAfterUndo = requireNotNull(harness.repository.ongoingWorkout.value).archivedCompletedExercises.flatMap { it.sets }.map { it.id }.toSet()
        assertTrue(s1OriginalId in archivedAfterUndo && s3OriginalId in archivedAfterUndo)
        LiveSessionInvariantChecker.assertStepInvariants("f3_replace_and_undo", vm.uiState.value, harness.repository, verifyRoomParity = true)
    }

    @Test
    fun finishFlowDoubleTapGuardStoryRoundtripAndColdReopenParity() {
        val vm = harness.launchLiveSession(compose)
        activeVm = vm

        // Registrar 2 series en press banca
        runBlocking {
            withContext(Dispatchers.Main.immediate) {
                assertTrue(
                    vm.recordSetV2(
                        weight = 65.0,
                        value = 8.0,
                        intensity = 8.0,
                        loadMode = LoadModeV2.LOAD,
                        unitMode = UnitModeV2.REPS,
                        advanced = com.example.kpkn.screens.workout.SetAdvancedFeedback(
                            actualIntensityMode = IntensityMode.RPE,
                            actualIntensityValue = 8.0,
                        ),
                        expectedExerciseId = SwarmContract.BENCH_ID,
                        expectedSetIdx = 0,
                    ).succeeded,
                )
                assertTrue(
                    vm.recordSetV2(
                        weight = 65.0,
                        value = 8.0,
                        intensity = 8.5,
                        loadMode = LoadModeV2.LOAD,
                        unitMode = UnitModeV2.REPS,
                        advanced = com.example.kpkn.screens.workout.SetAdvancedFeedback(
                            actualIntensityMode = IntensityMode.RPE,
                            actualIntensityValue = 8.5,
                        ),
                        expectedExerciseId = SwarmContract.BENCH_ID,
                        expectedSetIdx = 1,
                    ).succeeded,
                )
            }
        }
        compose.waitUntil(15_000) { vm.uiState.value.completedSets.size >= 2 }
        dismissRestIfRunning(compose, vm)

        // Abrir flujo de cierre desde el menú de sesión
        compose.onNodeWithTag("workout-more-header", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { hasText(compose, "Completar sesión") }
        compose.onNodeWithText("Completar sesión", useUnmergedTree = true).performClick()

        compose.waitUntil(15_000) { hasTag(compose, "finish-sheet") }
        captureSwarmScreenshot("f3_finish_sheet")
        compose.onNodeWithTag("finish-data", useUnmergedTree = true)
        compose.onNodeWithTag("finish-pending-series", useUnmergedTree = true)

        // Añadir nota en panel Notas y volver a FinishSheet
        compose.onNodeWithTag("finish-notes-open", useUnmergedTree = true).performClick()
        compose.waitUntil(10_000) { hasTag(compose, "finish-notes") }
        compose.onNodeWithTag("finish-notes", useUnmergedTree = true).performTextInput("Nota QA Fase 1")
        compose.onNodeWithTag("finish-notes-done", useUnmergedTree = true).performClick()

        // Abrir Historia y volver sin perder la nota ni disparar guardado
        compose.onNodeWithTag("finish-story-open", useUnmergedTree = true).performClick()
        compose.waitUntil(15_000) { hasTag(compose, "story-sheet") }
        captureSwarmScreenshot("f3_story_sheet")
        compose.onNodeWithContentDescription("Volver al resumen", useUnmergedTree = true).performClick()
        compose.waitUntil(15_000) { hasTag(compose, "finish-save") }

        // Doble tap rápido en Guardar sesión y verificar idempotencia + paridad Room post-reapertura
        expectCleanFinish = true
        compose.onNodeWithTag("finish-save", useUnmergedTree = true).performTouchInput {
            click()
            click()
        }
        compose.waitUntil(30_000) { vm.uiState.value.isComplete && !vm.uiState.value.isFinishingWorkout }

        harness.scheduleColdReopenVerification(expectedSessionId = harness.sessionId) { _, logs ->
            val savedLogs = logs.filter { it.sessionId == harness.sessionId }
            assertEquals("Doble tap no debe duplicar WorkoutLog para la misma sesión", 1, savedLogs.size)
            val saved = savedLogs.single()
            assertTrue("Las notas ingresadas antes de Historia deben guardarse", saved.notes?.contains("Nota QA Fase 1") == true || saved.sessionNotes.contains("Nota QA Fase 1"))
            val benchSets = saved.completedExercises.firstOrNull { it.exerciseId == SwarmContract.BENCH_ID }?.sets.orEmpty()
            assertEquals("Deben guardarse exactamente las 2 series registradas", 2, benchSets.size)
            assertFalse(benchSets.any { it.weight <= 0.0 })
        }
        activeVm = null
    }
}
