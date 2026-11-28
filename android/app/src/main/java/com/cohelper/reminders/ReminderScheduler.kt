package com.cohelper.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.edit
import com.cohelper.core.ports.Reminder
import com.cohelper.ui.MainActivity
import com.cohelper.ui.Routes
import java.time.ZonedDateTime

/**
 * Registers reminder alarms: one AlarmManager.setAlarmClock alarm per enabled reminder, at its next time.
 * Alarm clocks ring at the exact minute even in Doze, and the status bar shows the next one.
 *
 * - Exact alarms need no permission on Android 10 and 11. On 12 and 13 the user can revoke them
 *   (SCHEDULE_EXACT_ALARM); from 13 the manifest's USE_EXACT_ALARM grants them. When they are not
 *   allowed, the alarm is set inexact with setAndAllowWhileIdle, so the reminder still rings, perhaps late.
 * - The ids of the scheduled reminders are kept in SharedPreferences, so a removed reminder's alarm is cancelled.
 */
class ReminderScheduler(context: Context) {

    private val context: Context = context.applicationContext
    private val alarms: AlarmManager = this.context.getSystemService(AlarmManager::class.java)
    private val prefs: SharedPreferences = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Sets the next alarm of every enabled reminder, and cancels the alarms of reminders removed or switched off. */
    fun scheduleAll(reminders: List<Reminder>, now: ZonedDateTime) {
        val planned = ReminderMath.nextAlarms(reminders, now)
        val keep = planned.map { it.first.id }.toSet()
        (scheduledIds() - keep).forEach(::cancel)
        planned.forEach { (reminder, at) -> set(alarmFor(reminder, at)) }
        saveIds(keep)
    }

    /** Sets [reminder]'s next alarm after [after] (it just rang), or cancels it when it is off or has no valid time. */
    fun schedule(reminder: Reminder, after: ZonedDateTime) {
        val at = if (reminder.enabled) ReminderMath.nextTrigger(reminder.times, after) else null
        if (at == null) {
            cancel(reminder.id)
            saveIds(scheduledIds() - reminder.id)
        } else {
            set(alarmFor(reminder, at))
            saveIds(scheduledIds() + reminder.id)
        }
    }

    /** Cancels every reminder alarm, the debug test reminder included. */
    fun cancelAll() {
        (scheduledIds() + TEST_ID).forEach(::cancel)
        saveIds(emptySet())
    }

    /** The debug test reminder: one alarm at [atMillis] that rings once and escalates with demo timings. */
    fun scheduleTest(label: String, atMillis: Long) =
        set(ReminderAlarm(TEST_ID, label, atMillis, oneShot = true, forceDemo = true))

    /** Whether alarms can ring at the exact minute. AlarmManager.canScheduleExactAlarms is API 31+. */
    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    /** Whether [reminderId] has an alarm registered right now. False after a reboot until BootReceiver runs. */
    fun isScheduled(reminderId: String): Boolean =
        PendingIntent.getBroadcast(
            context, 0, ReminderReceiver.fireIntent(context, reminderId),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) != null

    private fun alarmFor(reminder: Reminder, at: ZonedDateTime) =
        ReminderAlarm(reminder.id, reminder.label, at.toInstant().toEpochMilli())

    private fun set(alarm: ReminderAlarm) {
        val operation = PendingIntent.getBroadcast(
            context, 0, ReminderReceiver.fireIntent(context, alarm),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (canScheduleExact()) {
            try {
                alarms.setAlarmClock(AlarmManager.AlarmClockInfo(alarm.scheduledAtMillis, openAppIntent()), operation)
                return
            } catch (e: SecurityException) {
                // Exact alarms were revoked between the check and the call: fall back to inexact below.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.scheduledAtMillis, operation)
    }

    private fun cancel(reminderId: String) {
        PendingIntent.getBroadcast(
            context, 0, ReminderReceiver.fireIntent(context, reminderId),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )?.let { operation ->
            alarms.cancel(operation)
            operation.cancel()
        }
    }

    /** What tapping the alarm in the status bar or on the lock screen opens: the app. */
    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context, REQUEST_OPEN_APP, MainActivity.intentFor(context, Routes.HOME),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun scheduledIds(): Set<String> = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty().toSet()

    private fun saveIds(ids: Set<String>) = prefs.edit { putStringSet(KEY_IDS, ids) }

    companion object {
        /** The reminder id of the debug test reminder. Real reminder ids are UUIDs. */
        const val TEST_ID = "test-reminder"

        private const val PREFS = "cohelper_reminder_alarms"
        private const val KEY_IDS = "scheduled_reminder_ids"
        private const val REQUEST_OPEN_APP = 2201
    }
}
