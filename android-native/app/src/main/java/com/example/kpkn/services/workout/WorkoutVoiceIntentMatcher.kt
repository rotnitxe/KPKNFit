package com.example.kpkn.services.workout

import com.example.kpkn.data.models.UnitModeV2

/**
 * Stage-aware grammar over [WorkoutVoiceCommandParser].
 * Illegal intents for the current stage become [VoiceSessionCommand.Unknown].
 */
object WorkoutVoiceIntentMatcher {

    fun match(
        transcript: String,
        stage: VoicePipelineStage,
        isTimeMode: Boolean,
        isUnilateral: Boolean,
        isRestTimerActive: Boolean,
        showPostExerciseSheet: Boolean,
        showFinishSheet: Boolean,
        pendingAddSetPersistence: Boolean = false,
        unitMode: UnitModeV2 = if (isTimeMode) UnitModeV2.TIME else UnitModeV2.REPS,
        customUnit: String? = null,
        trackRom: Boolean = false,
        allowCardioMetrics: Boolean = false,
        tagNames: Set<String> = emptySet(),
        isCardioTimerActive: Boolean = false,
        voiceFeedbackPromptActive: Boolean = false,
        captureActive: Boolean = false,
        isMobilityPhase: Boolean = true,
        isWarmupPhase: Boolean = true,
    ): VoiceSessionCommand {
        if (showFinishSheet) {
            return WorkoutVoiceCommandParser.parseFinalFeedbackCommand(transcript)
        }
        if (showPostExerciseSheet || voiceFeedbackPromptActive) {
            val feedbackCmd = WorkoutVoiceCommandParser.parseFeedbackCommand(
                transcript,
                bareNumberIsQuality = voiceFeedbackPromptActive,
            )
            // Serie dictada durante el prompt ("8 por 12"): no interceptar, sigue el parseo genérico.
            if (!feedbackCmd.isEmpty || !WorkoutVoiceCommandParser.looksLikeSetPattern(transcript)) {
                return feedbackCmd
            }
        }

        val parsed = WorkoutVoiceCommandParser.parseCommand(
            transcript = transcript,
            isTimeMode = isTimeMode,
            isUnilateral = isUnilateral,
            hasPendingConfirmation = stage == VoicePipelineStage.CONFIRM_WAIT,
            isRestTimerActive = isRestTimerActive,
            pendingAddSetPersistence = pendingAddSetPersistence,
            unitMode = unitMode,
            customUnit = customUnit,
            trackRom = trackRom,
            allowCardioMetrics = allowCardioMetrics,
            tagNames = tagNames,
            isCardioTimerActive = isCardioTimerActive,
            captureActive = captureActive,
            isMobilityPhase = isMobilityPhase,
            isWarmupPhase = isWarmupPhase,
        )

        return when (stage) {
            VoicePipelineStage.CONFIRM_WAIT -> when (parsed) {
                is VoiceSessionCommand.Confirm,
                is VoiceSessionCommand.Cancel,
                is VoiceSessionCommand.StopSpeaking,
                is VoiceSessionCommand.RegisterSet,
                is VoiceSessionCommand.ApplyTag,
                is VoiceSessionCommand.AddSetSessionOnly,
                is VoiceSessionCommand.AddSetPermanent,
                is VoiceSessionCommand.StartVideoCapture,
                is VoiceSessionCommand.StartVideoCaptureAnyway,
                is VoiceSessionCommand.StopVideoCapture,
                -> parsed
                else -> VoiceSessionCommand.Unknown(transcript)
            }
            VoicePipelineStage.LISTENING,
            VoicePipelineStage.ERROR_RECOVERY,
            VoicePipelineStage.PROCESSING -> {
                if (isRestTimerActive) {
                    when (parsed) {
                        is VoiceSessionCommand.SkipRest,
                        is VoiceSessionCommand.UseAdaptiveRest,
                        is VoiceSessionCommand.AdjustRestTime,
                        is VoiceSessionCommand.UndoLastSet,
                        is VoiceSessionCommand.EditLastSet,
                        is VoiceSessionCommand.RestStatus,
                        is VoiceSessionCommand.StopSpeaking,
                        is VoiceSessionCommand.TurnOffVoice,
                        is VoiceSessionCommand.SuggestWeight,
                        is VoiceSessionCommand.SuggestWeightReasoned,
                        is VoiceSessionCommand.WhatExercise,
                        is VoiceSessionCommand.PaceStatus,
                        is VoiceSessionCommand.SetPacingAlertMode,
                        is VoiceSessionCommand.FatigueAdvice,
                        -> parsed
                        else -> {
                            if (parsed is VoiceSessionCommand.SkipExercise) {
                                VoiceSessionCommand.SkipRest
                            } else {
                                parsed
                            }
                        }
                    }
                } else {
                    parsed
                }
            }
            VoicePipelineStage.TTS_SPEAKING -> when (parsed) {
                is VoiceSessionCommand.StopSpeaking -> parsed
                is VoiceSessionCommand.StartVideoCapture,
                is VoiceSessionCommand.StartVideoCaptureAnyway,
                is VoiceSessionCommand.StopVideoCapture,
                -> parsed
                else -> VoiceSessionCommand.Unknown(transcript)
            }
            VoicePipelineStage.MIC_BUSY,
            VoicePipelineStage.RECONNECTING,
            VoicePipelineStage.RECOVERING,
            VoicePipelineStage.FAILED,
            VoicePipelineStage.DISABLED -> VoiceSessionCommand.Unknown(transcript)
        }
    }
}
