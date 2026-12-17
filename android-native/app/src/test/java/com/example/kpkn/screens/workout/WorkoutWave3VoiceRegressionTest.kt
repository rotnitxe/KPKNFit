package com.example.kpkn.screens.workout

import com.example.kpkn.services.workout.TechniqueCaptureVoiceLink
import com.example.kpkn.services.workout.VoicePipelineStage
import com.example.kpkn.services.workout.VoiceSessionCommand
import com.example.kpkn.services.workout.WorkoutVoiceCommandParser
import com.example.kpkn.services.workout.WorkoutVoiceConfirmationPolicy
import com.example.kpkn.services.workout.WorkoutVoiceInstantCommands
import com.example.kpkn.services.workout.WorkoutVoiceIntentMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutWave3VoiceRegressionTest {

    @Test
    fun `P0-13 mobility timer and warmup report are gated outside their phases unless explicit`() {
        val timerInStrength = WorkoutVoiceIntentMatcher.match(
            transcript = "suma 15 segundos al timer",
            stage = VoicePipelineStage.LISTENING,
            isTimeMode = false,
            isUnilateral = false,
            isRestTimerActive = false,
            showPostExerciseSheet = false,
            showFinishSheet = false,
            isMobilityPhase = false,
            isWarmupPhase = false,
        )
        assertFalse(timerInStrength is VoiceSessionCommand.AdjustMobilityTimer)

        val warmupInStrength = WorkoutVoiceIntentMatcher.match(
            transcript = "pesado con 60 kilos",
            stage = VoicePipelineStage.LISTENING,
            isTimeMode = false,
            isUnilateral = false,
            isRestTimerActive = false,
            showPostExerciseSheet = false,
            showFinishSheet = false,
            isMobilityPhase = false,
            isWarmupPhase = false,
        )
        assertFalse(warmupInStrength is VoiceSessionCommand.RecordWarmupEffortAndLoad)

        val timerInMobility = WorkoutVoiceIntentMatcher.match(
            transcript = "suma 15 segundos al timer",
            stage = VoicePipelineStage.LISTENING,
            isTimeMode = false,
            isUnilateral = false,
            isRestTimerActive = false,
            showPostExerciseSheet = false,
            showFinishSheet = false,
            isMobilityPhase = true,
            isWarmupPhase = false,
        )
        assertTrue(timerInMobility is VoiceSessionCommand.AdjustMobilityTimer)
    }

    @Test
    fun `P1-27 negative or unknown confidence does not auto-confirm`() {
        val interpretation = WorkoutVoiceInterpretation(
            transcript = "80 por 8",
            weightKg = 80.0,
            metricValue = 8,
            fields = setOf(WorkoutVoiceField.WEIGHT, WorkoutVoiceField.VALUE),
        )
        assertFalse(
            WorkoutVoiceConfirmationPolicy.shouldAutoConfirm(
                interpretation = interpretation,
                asrConfidence = -1f,
                confidenceKnown = true,
            ),
        )
        assertFalse(
            WorkoutVoiceConfirmationPolicy.shouldAutoConfirm(
                interpretation = interpretation,
                asrConfidence = -1f,
                confidenceKnown = false,
            ),
        )
    }

    @Test
    fun `P1-28 extractFirstVoiceNumber stops at first contiguous number`() {
        assertEquals(80.0, extractFirstVoiceNumber("80 kilos y 10 reps")!!, 0.01)
        assertEquals(82.5, extractFirstVoiceDecimalNumber("82 coma 5 kilos y 8 reps")!!, 0.01)
    }

    @Test
    fun `P1-30 instant partial ignores lone no during confirm wait and uses token boundaries`() {
        assertNull(
            WorkoutVoiceInstantCommands.match(
                partial = "no",
                confirmWait = true,
                restActive = false,
            ),
        )
        assertNull(
            WorkoutVoiceInstantCommands.match(
                partial = "no, era setenta",
                confirmWait = true,
                restActive = false,
            ),
        )
        assertEquals(
            VoiceSessionCommand.Cancel,
            WorkoutVoiceInstantCommands.match(
                partial = "cancelar",
                confirmWait = true,
                restActive = false,
            ),
        )
        assertEquals(
            VoiceSessionCommand.StopSpeaking,
            WorkoutVoiceInstantCommands.match(
                partial = "para",
                confirmWait = true,
                restActive = false,
            ),
        )
    }

    @Test
    fun `P1-31 spaced rest pause and drop set phrases still parse as techniques`() {
        val rp = WorkoutVoiceCommandParser.parseCommand(
            transcript = "80 por 8 con rest pause 15 segundos 4 reps",
            isTimeMode = false,
            isUnilateral = false,
            hasPendingConfirmation = false,
            isRestTimerActive = false,
            isMobilityPhase = false,
            isWarmupPhase = false,
        )
        assertTrue(rp is VoiceSessionCommand.RegisterSet)
        assertFalse((rp as VoiceSessionCommand.RegisterSet).interpretation.restPauses.isEmpty())

        val ds = WorkoutVoiceCommandParser.parseCommand(
            transcript = "80 por 8 con drop set 60 kilos 6 reps",
            isTimeMode = false,
            isUnilateral = false,
            hasPendingConfirmation = false,
            isRestTimerActive = false,
            isMobilityPhase = false,
            isWarmupPhase = false,
        )
        assertTrue(ds is VoiceSessionCommand.RegisterSet)
        assertFalse((ds as VoiceSessionCommand.RegisterSet).interpretation.dropSets.isEmpty())
    }

    @Test
    fun `P1-29 guide echo uses token boundaries instead of arbitrary substring matching`() {
        val handlers = TechniqueCaptureVoiceLink.Handlers(
            start = { com.example.kpkn.services.workout.TechniqueCaptureStartResult.STARTED },
            stop = { com.example.kpkn.services.workout.TechniqueCaptureStopResult.STOPPED },
        )
        TechniqueCaptureVoiceLink.attach(handlers)
        try {
            TechniqueCaptureVoiceLink.noteGuideSpoken("Buen encuadre listo", nowMs = 5_000L)
            assertFalse(TechniqueCaptureVoiceLink.isGuideEcho("no", nowMs = 5_500L))
            assertTrue(TechniqueCaptureVoiceLink.isGuideEcho("encuadre listo", nowMs = 5_500L))
            assertNotNull(TechniqueCaptureVoiceLink.guideSpeech.value)
        } finally {
            TechniqueCaptureVoiceLink.detach(handlers)
        }
    }
}
