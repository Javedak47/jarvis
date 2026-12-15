package com.jarvis.assistant.routines

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.jarvis.assistant.R
import com.jarvis.assistant.Settings
import com.jarvis.assistant.router.FastActionExecutor
import com.jarvis.assistant.ui.RoutinesActivity
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

/** A wall-clock daily reminder or a one-time reminder for a saved routine. */
data class RoutineSchedule(
    val id: String,
    val routineId: String,
    val routineName: String,
    val triggerAtMillis: Long,
    val hour: Int,
    val minute: Int,
    val daily: Boolean,
) {
    init {
        require(id.isNotBlank() && routineId.isNotBlank() && routineName.isNotBlank())
        require(hour in 0..23 && minute in 0..59 && triggerAtMillis > 0)
    }

    fun json() = JSONObject()
        .put("id", id).put("routineId", routineId).put("routineName", routineName)
        .put("triggerAt", triggerAtMillis).put("hour", hour).put("minute", minute)
        .put("daily", daily)

    companion object {
        fun once(routine: Routine, atMillis: Long) = RoutineSchedule(
            UUID.randomUUID().toString(), routine.id, routine.name, atMillis,
            Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).hour,
            Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).minute, false,
        )

        fun daily(routine: Routine, hour: Int, minute: Int, now: ZonedDateTime = ZonedDateTime.now()): RoutineSchedule {
            require(hour in 0..23 && minute in 0..59)
            val next = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
                .let { if (it.isAfter(now)) it else it.plusDays(1) }
            return RoutineSchedule(UUID.randomUUID().toString(), routine.id, routine.name,
                next.toInstant().toEpochMilli(), hour, minute, true)
        }

        fun read(value: JSONObject) = RoutineSchedule(
            value.getString("id"), value.getString("routineId"), value.getString("routineName"),
            value.getLong("triggerAt"), value.getInt("hour"), value.getInt("minute"),
            value.optBoolean("daily", false),
        )
    }
}

class RoutineScheduleStore(context: Context) {
    private val prefs = context.getSharedPreferences("routine_schedules", Context.MODE_PRIVATE)

    @Synchronized fun all(): List<RoutineSchedule> {
        val raw = prefs.getString("items", null) ?: return emptyList()
        val array = JSONArray(raw)
        return List(array.length()) { RoutineSchedule.read(array.getJSONObject(it)) }
    }

    @Synchronized fun get(id: String): RoutineSchedule? = all().firstOrNull { it.id == id }

    @Synchronized fun save(schedule: RoutineSchedule) {
        write(all().filterNot { it.id == schedule.id } + schedule)
    }

    @Synchronized fun remove(id: String) {
        write(all().filterNot { it.id == id })
    }

    @Synchronized fun removeForRoutine(routineId: String) {
        write(all().filterNot { it.routineId == routineId })
    }

    @Synchronized fun updateRoutine(routineId: String, name: String) {
        write(all().map { if (it.routineId == routineId) it.copy(routineName = name) else it })
    }

    /** Atomically claims a schedule window so duplicate alarm deliveries cannot execute twice. */
    @Synchronized fun claimExecutionWindow(scheduleId: String, windowKey: String): Boolean {
        val keys = JSONObject(prefs.getString("lastExecutedWindowKey", "{}") ?: "{}")
        if (keys.optString(scheduleId) == windowKey) return false
        keys.put(scheduleId, windowKey)
        return prefs.edit().putString("lastExecutedWindowKey", keys.toString()).commit()
    }

    private fun write(items: List<RoutineSchedule>) {
        val array = JSONArray()
        items.forEach { array.put(it.json()) }
        prefs.edit().putString("items", array.toString()).apply()
    }
}

object RoutineAlarmScheduler {
    private fun pendingIntent(context: Context, id: String): PendingIntent {
        val intent = Intent(context, RoutineScheduleReceiver::class.java)
            .setAction(RoutineScheduleReceiver.ACTION_FIRE).putExtra(RoutineScheduleReceiver.EXTRA_ID, id)
        return PendingIntent.getBroadcast(context, id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun schedule(context: Context, schedule: RoutineSchedule) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()
        val pending = pendingIntent(context, schedule.id)
        if (exactAllowed) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, schedule.triggerAtMillis, pending)
        else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, schedule.triggerAtMillis, pending)
    }

    fun cancel(context: Context, id: String) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val pending = pendingIntent(context, id)
        alarm.cancel(pending)
        pending.cancel()
        NotificationManagerCompat.from(context).cancel(id.hashCode())
    }

    fun notificationsAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun restore(context: Context) {
        val store = RoutineScheduleStore(context)
        val now = System.currentTimeMillis()
        store.all().forEach { saved ->
            // Keep a missed one-time reminder in storage until notifications are available again.
            if (!saved.daily && saved.triggerAtMillis <= now && !notificationsAllowed(context)) return@forEach
            val schedule = if (saved.daily) {
                val next = RoutineSchedule.daily(
                    Routine(saved.routineId, saved.routineName, listOf(RoutineStep.Timer(1))),
                    saved.hour, saved.minute,
                ).copy(id = saved.id)
                store.save(next)
                next
            } else saved
            schedule(context, schedule)
        }
    }

    fun cancelRoutine(context: Context, routineId: String) {
        val store = RoutineScheduleStore(context)
        store.all().filter { it.routineId == routineId }.forEach {
            cancel(context, it.id)
            store.remove(it.id)
        }
    }
}

/** Alarm callbacks only post a reminder. Running phone actions requires the user to tap Run. */
class RoutineScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val store = RoutineScheduleStore(context)
        val schedule = store.get(id) ?: return
        val notificationsAllowed = RoutineAlarmScheduler.notificationsAllowed(context)
        val routine = RoutineStore(context).all().firstOrNull { it.id == schedule.routineId }
        val safeAutoRun = routine != null && RoutineExecutionPolicy.canAutoExecute(routine)
        if (!notificationsAllowed && !safeAutoRun) return
        val windowKey = if (schedule.daily) java.time.LocalDate.now().toString() else "once:${schedule.id}"
        if (!store.claimExecutionWindow(schedule.id, windowKey)) return
        if (schedule.daily) {
            val next = RoutineSchedule.daily(
                Routine(schedule.routineId, schedule.routineName, listOf(RoutineStep.Timer(1))),
                schedule.hour, schedule.minute,
            ).copy(id = schedule.id)
            store.save(next)
            RoutineAlarmScheduler.schedule(context, next)
        } else {
            store.remove(id)
        }

        val autoExecuted = safeAutoRun && routine!!.steps.all { step ->
            val result = FastActionExecutor(context, Settings(context)) { null }.execute(step.command())
            result.handled && result.success
        }

        if (!notificationsAllowed) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(NotificationChannel(
                CHANNEL_ID, context.getString(R.string.routine_reminder_channel), NotificationManager.IMPORTANCE_HIGH,
            ))
        }
        val open = Intent(context, RoutinesActivity::class.java)
            .putExtra(RoutinesActivity.EXTRA_RUN_SCHEDULED_ROUTINE, schedule.routineName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val content = PendingIntent.getActivity(context, id.hashCode(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
             .setContentTitle(if (autoExecuted) "Routine completed" else context.getString(R.string.routine_reminder_title, schedule.routineName))
            .setContentText(if (autoExecuted) "Safe routine steps were executed." else "Review and confirm this routine in Jarvis before running it.")
            .setContentIntent(content)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Notification access can be revoked between the permission check and delivery.
        }
    }

    companion object {
        const val ACTION_FIRE = "com.jarvis.assistant.routines.FIRE"
        const val EXTRA_ID = "routine_schedule_id"
        const val CHANNEL_ID = "jarvis_routine_reminders"
    }
}


/** Re-registers saved alarms after reboot and recalculates daily wall-clock times after clock changes. */
class RoutineScheduleRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
            RoutineAlarmScheduler.restore(context)
        }
    }
}
