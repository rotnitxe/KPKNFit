package com.example.kpkn.services.workout

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.example.kpkn.data.repository.ProgramRepository

class TimerNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val timerId = intent.getStringExtra(WorkoutRestAlertManager.EXTRA_TIMER_ID) ?: return
        val action = when (intent.action) {
            WorkoutRestForegroundService.ACTION_COMPLETE_SET,
            WorkoutRestForegroundService.ACTION_SKIP_TIMER -> TimerAction.SkipTimer
            WorkoutRestForegroundService.ACTION_ADD_TIME -> TimerAction.AddTime
            WorkoutRestForegroundService.ACTION_SUBTRACT_TIME -> TimerAction.SubtractTime
            else -> return
        }
        if (ActiveWorkoutHolder.get() != null) {
            ActiveWorkoutHolder.handleAction(action, timerId)
            return
        }
        // Background fallback (after "Pausar y salir" or process death while service survived):
        // update alarm/FGS/notification directly and patch persisted OngoingWorkoutState.
        val pendingResult = goAsync()
        val manager = WorkoutRestAlertManager(context.applicationContext)
        manager.launchOnPreferenceOwnerIo {
            try {
                manager.preloadPreferences()
                val updatedEndAt = manager.handleBackgroundTimerAction(action, timerId) ?: return@launchOnPreferenceOwnerIo
                val repo = runCatching { ProgramRepository.getInstance() }.getOrNull() ?: return@launchOnPreferenceOwnerIo
                if (repo.isReady.value && repo.ongoingWorkout.value != null) {
                    repo.updateOngoingWorkoutAndFlush { ongoing ->
                        if (updatedEndAt <= 0L) {
                            ongoing.copy(restModalState = null)
                        } else {
                            val modal = ongoing.restModalState ?: return@updateOngoingWorkoutAndFlush ongoing
                            val now = System.currentTimeMillis()
                            val newRemainingSec = ((updatedEndAt - now) / 1000L).toInt().coerceAtLeast(1)
                            val nextActiveSec = if (modal.startedAtMs > 0L) {
                                ((updatedEndAt - modal.startedAtMs) / 1000L).toInt().coerceAtLeast(1)
                            } else {
                                newRemainingSec
                            }
                            ongoing.copy(
                                restModalState = modal.copy(
                                    endsAtMs = updatedEndAt,
                                    activeSeconds = nextActiveSec,
                                    isManualOverride = true,
                                    pausedRemainingSeconds = null,
                                    elapsedRealtimeDeadlineMs = SystemClock.elapsedRealtime() + (updatedEndAt - now).coerceAtLeast(0L),
                                ),
                            )
                        }
                    }
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
