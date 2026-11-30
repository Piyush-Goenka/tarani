package com.cohelper.reminders

import android.content.Context
import android.util.Log
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.Reminder
import java.time.ZonedDateTime

/** [ReminderEffects] on the phone: the notification, ReminderSpeakService, WorkManager and AlarmManager. */
internal class AndroidReminderEffects(
    private val context: Context,
    private val scheduler: ReminderScheduler,
    private val notifications: ReminderNotifications,
    private val escalation: EscalationQueue,
    /** Speaks inside the app's process; used when Android refuses to start the foreground service. */
    private val speakInProcess: (String, Lang) -> Unit,
) : ReminderEffects {

    override fun showReminder(occurrence: Occurrence, prompt: String, takenLabel: String) {
        if (!notifications.showReminder(occurrence, prompt, takenLabel)) {
            Log.w(TAG, "notifications are off, so the reminder card was not shown (setup > permissions)")
        }
    }

    override fun startSpeaking(occurrence: Occurrence, text: String, lang: Lang) {
        try {
            ReminderSpeakService.start(context, occurrence.id, text, lang)
        } catch (e: IllegalStateException) {
            // Android 12+ can refuse a foreground service started from the background.
            Log.w(TAG, "speaking without the foreground service", e)
            speakInProcess(text, lang)
        } catch (e: SecurityException) {
            Log.w(TAG, "speaking without the foreground service", e)
            speakInProcess(text, lang)
        }
    }

    override fun enqueueEscalation(occurrence: Occurrence, plan: EscalationPlan, nowMillis: Long) =
        escalation.enqueue(occurrence, plan, nowMillis)

    override fun cancelEscalation(occurrenceId: String) = escalation.cancel(occurrenceId)

    override fun dismissReminder(reminderId: String) = notifications.cancel(reminderId)

    override fun scheduleNext(reminder: Reminder, after: ZonedDateTime) = scheduler.schedule(reminder, after)

    private companion object {
        const val TAG = "CoHelperReminders"
    }
}
