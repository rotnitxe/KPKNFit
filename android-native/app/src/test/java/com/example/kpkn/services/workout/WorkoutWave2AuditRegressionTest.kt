package com.example.kpkn.services.workout

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.kpkn.services.cardio.CardioGpsForegroundService
import com.example.kpkn.services.cardio.CardioGpsStatus
import com.example.kpkn.services.cardio.CardioGpsTracker
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34], application = Application::class)
class WorkoutWave2AuditRegressionTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        WorkoutRestForegroundService.startGate.resetForTests()
    }

    @After
    fun tearDown() {
        WorkoutRestAlertManager(app).cancelRestAlerts(cancelFinished = true)
        WorkoutRestForegroundService.startGate.resetForTests()
    }

    @Test
    fun `P0-15 foreground and background GPS commands never crash when OS blocks startService or startForegroundService`() {
        val blockingContext = object : android.content.ContextWrapper(app) {
            override fun startForegroundService(service: Intent?): android.content.ComponentName? {
                throw IllegalStateException("Background FGS start blocked")
            }

            override fun startService(service: Intent?): android.content.ComponentName? {
                throw IllegalStateException("Background startService blocked")
            }
        }
        CardioGpsForegroundService.start(blockingContext, "prog::sess::ex1::0")
        CardioGpsForegroundService.resume(blockingContext, "prog::sess::ex1::0")
        CardioGpsForegroundService.pause(blockingContext, "prog::sess::ex1::0")
        CardioGpsForegroundService.stop(blockingContext, "prog::sess::ex1::0")
    }

    @Test
    fun `P1-17 rest foreground notification omits duplicate Hecho action and background adjustments preserve timerId`() {
        val intent = Intent(app, WorkoutRestForegroundService::class.java).apply {
            action = WorkoutRestForegroundService.ACTION_START
            putExtra(WorkoutRestAlertManager.EXTRA_TIMER_ID, "timer-1")
            putExtra(WorkoutRestForegroundService.EXTRA_SESSION_NAME, "Push")
            putExtra(WorkoutRestForegroundService.EXTRA_EXERCISE_NAME, "Press")
            putExtra(WorkoutRestForegroundService.EXTRA_END_AT, System.currentTimeMillis() + 60_000L)
        }
        val controller = Robolectric.buildService(WorkoutRestForegroundService::class.java, intent)
        controller.create().startCommand(0, 1)
        val notification = shadowOf(app.getSystemService(NotificationManager::class.java))
            .getNotification(WorkoutRestForegroundService.NOTIF_ID)
        assertNotNull(notification)
        val actionTitles = notification!!.actions.orEmpty().map { it.title.toString() }
        assertEquals(3, actionTitles.size)
        assertTrue(actionTitles.contains("−15 s"))
        assertTrue(actionTitles.contains("+15 s"))
        assertTrue(actionTitles.none { it.equals("Hecho", ignoreCase = true) })
        controller.destroy()
    }

    @Test
    fun `P1-17 background add time preserves timerId so subsequent skip succeeds`() = runBlocking {
        val manager = WorkoutRestAlertManager(app)
        manager.preloadPreferences()
        val timerId = manager.scheduleRestEnd(
            durationSeconds = 60,
            sessionName = "Pierna",
            exerciseName = "Sentadilla",
        )
        val extendedEnd = manager.handleBackgroundTimerAction(TimerAction.AddTime, timerId)
        assertNotNull(extendedEnd)
        assertTrue((extendedEnd ?: 0L) > System.currentTimeMillis() + 65_000L)

        // Same timerId must still match for SubtractTime and SkipTimer.
        val skipped = manager.handleBackgroundTimerAction(TimerAction.SkipTimer, timerId)
        assertEquals(0L, skipped)

        // After skip, stale timerId is rejected cleanly.
        assertNull(manager.handleBackgroundTimerAction(TimerAction.AddTime, timerId))
    }
}
