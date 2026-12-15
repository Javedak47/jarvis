package com.jarvis.assistant.routines

import android.app.Application
import android.Manifest
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.jarvis.assistant.ui.RoutinesActivity
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoutineSchedulingTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val store = RoutineScheduleStore(app)

    @Before fun reset() {
        app.getSharedPreferences("routine_schedules", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun oneTimeSchedulePersistsAndCanBeCancelled() {
        val routine = Routine.study
        val at = System.currentTimeMillis() + 60_000
        val schedule = RoutineSchedule.once(routine, at)
        store.save(schedule)

        assertEquals(schedule, RoutineScheduleStore(app).all().single())
        RoutineAlarmScheduler.schedule(app, schedule)
        RoutineAlarmScheduler.cancel(app, schedule.id)
        store.remove(schedule.id)

        assertTrue(store.all().isEmpty())
    }

    @Test fun dailyScheduleUsesNextLocalWallClockTime() {
        val zone = ZoneId.of("Asia/Kolkata")
        val now = ZonedDateTime.of(2026, 12, 14, 10, 0, 0, 0, zone)
        val schedule = RoutineSchedule.daily(Routine.study, 9, 15, now)

        val next = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(schedule.triggerAtMillis), zone)
        assertEquals(2026, next.year)
        assertEquals(12, next.monthValue)
        assertEquals(15, next.dayOfMonth)
        assertEquals(9, next.hour)
        assertEquals(15, next.minute)
        assertTrue(schedule.daily)
    }

    @Test fun dailyScheduleKeepsWallClockAcrossDaylightSavingTransition() {
        val zone = ZoneId.of("America/New_York")
        val now = ZonedDateTime.of(2026, 3, 7, 23, 0, 0, 0, zone)
        val schedule = RoutineSchedule.daily(Routine.study, 7, 30, now)
        val next = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(schedule.triggerAtMillis), zone)

        assertEquals(8, next.dayOfMonth)
        assertEquals(7, next.hour)
        assertEquals(30, next.minute)
    }

    @Test fun editingRoutineNameUpdatesExistingReminderAndDeletingCancelsIt() {
        val schedule = RoutineSchedule.daily(Routine.study, 8, 0)
        store.save(schedule)
        store.updateRoutine(Routine.study.id, "Morning focus")
        assertEquals("Morning focus", store.all().single().routineName)

        RoutineAlarmScheduler.cancelRoutine(app, Routine.study.id)
        assertTrue(store.all().isEmpty())
    }

    @Test fun firingOneTimeReminderConsumesItAndDailyReminderReschedules() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val once = RoutineSchedule.once(Routine.study, System.currentTimeMillis() + 1000)
        store.save(once)
        RoutineScheduleReceiver().onReceive(app, Intent(RoutineScheduleReceiver.ACTION_FIRE)
            .putExtra(RoutineScheduleReceiver.EXTRA_ID, once.id))
        assertNull(store.get(once.id))

        val daily = RoutineSchedule.daily(Routine.study, 23, 59)
        store.save(daily)
        RoutineScheduleReceiver().onReceive(app, Intent(RoutineScheduleReceiver.ACTION_FIRE)
            .putExtra(RoutineScheduleReceiver.EXTRA_ID, daily.id))
        val updated = requireNotNull(store.get(daily.id))
        assertTrue(updated.daily)
        assertEquals(daily.id, updated.id)
    }
    @Test fun executionWindowIsClaimedOnlyOnceAndSafePolicyIsConservative() {
        val schedule = RoutineSchedule.daily(Routine.study, 23, 59)
        store.save(schedule)
        assertTrue(store.claimExecutionWindow(schedule.id, "2026-12-15"))
        assertFalse(store.claimExecutionWindow(schedule.id, "2026-12-15"))
        assertTrue(store.claimExecutionWindow(schedule.id, "2026-12-16"))

        val safe = Routine("safe", "Quiet volume", listOf(RoutineStep.Volume(25)))
        val reviewRequired = Routine("review", "Study", listOf(RoutineStep.Volume(25), RoutineStep.Timer(20)))
        assertTrue(RoutineExecutionPolicy.canAutoExecute(safe))
        assertFalse(RoutineExecutionPolicy.canAutoExecute(reviewRequired))
    }

}
