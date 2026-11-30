package com.cohelper.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.cohelper.appGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Receives the reminder alarms ([ACTION_FIRE], set by ReminderScheduler) and the notification's taken
 * action ([ACTION_TAKEN]). Not exported. The work runs in the app scope under goAsync, so it can wait for
 * the settings and DataStore; RemindersModule and ReminderCoordinator do the steps.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != ACTION_FIRE && action != ACTION_TAKEN) return
        val graph = context.appGraph
        val pending = goAsync()
        graph.appScope.launch {
            try {
                when (action) {
                    ACTION_FIRE -> alarmOf(intent)?.let { graph.reminders.onAlarm(it) }
                    ACTION_TAKEN -> intent.readOccurrence()?.let { graph.reminders.markTaken(it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "reminder broadcast $action failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.cohelper.reminders.action.FIRE"
        const val ACTION_TAKEN = "com.cohelper.reminders.action.TAKEN"

        private const val TAG = "CoHelperReminders"
        private const val SCHEME = "cohelper-reminder"
        private const val EXTRA_REMINDER_ID = "com.cohelper.reminders.extra.REMINDER_ID"
        private const val EXTRA_LABEL = "com.cohelper.reminders.extra.LABEL"
        private const val EXTRA_SCHEDULED_AT = "com.cohelper.reminders.extra.SCHEDULED_AT"
        private const val EXTRA_ONE_SHOT = "com.cohelper.reminders.extra.ONE_SHOT"
        private const val EXTRA_FORCE_DEMO = "com.cohelper.reminders.extra.FORCE_DEMO"

        /** The broadcast an alarm sends for [reminderId]. Its data URI gives each reminder its own PendingIntent. */
        fun fireIntent(context: Context, reminderId: String): Intent =
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).setData(uri("alarm", reminderId))

        fun fireIntent(context: Context, alarm: ReminderAlarm): Intent =
            fireIntent(context, alarm.reminderId)
                .putExtra(EXTRA_REMINDER_ID, alarm.reminderId)
                .putExtra(EXTRA_LABEL, alarm.label)
                .putExtra(EXTRA_SCHEDULED_AT, alarm.scheduledAtMillis)
                .putExtra(EXTRA_ONE_SHOT, alarm.oneShot)
                .putExtra(EXTRA_FORCE_DEMO, alarm.forceDemo)

        fun alarmOf(intent: Intent): ReminderAlarm? {
            val id = intent.getStringExtra(EXTRA_REMINDER_ID) ?: intent.data?.lastPathSegment ?: return null
            return ReminderAlarm(
                reminderId = id,
                label = intent.getStringExtra(EXTRA_LABEL).orEmpty(),
                scheduledAtMillis = intent.getLongExtra(EXTRA_SCHEDULED_AT, 0L),
                oneShot = intent.getBooleanExtra(EXTRA_ONE_SHOT, false),
                forceDemo = intent.getBooleanExtra(EXTRA_FORCE_DEMO, false),
            )
        }

        /** The notification's taken action for [occurrence]; one PendingIntent per occurrence. */
        fun takenIntent(context: Context, occurrence: Occurrence): Intent =
            Intent(context, ReminderReceiver::class.java)
                .setAction(ACTION_TAKEN)
                .setData(occurrenceUri(occurrence.id))
                .putOccurrence(occurrence)

        internal fun occurrenceUri(occurrenceId: String): Uri = uri("occurrence", occurrenceId)

        private fun uri(kind: String, id: String): Uri = Uri.Builder().scheme(SCHEME).authority(kind).appendPath(id).build()
    }
}

private const val EXTRA_OCCURRENCE_ID = "com.cohelper.reminders.extra.OCCURRENCE_ID"
private const val EXTRA_OCCURRENCE_REMINDER = "com.cohelper.reminders.extra.OCCURRENCE_REMINDER_ID"
private const val EXTRA_OCCURRENCE_LABEL = "com.cohelper.reminders.extra.OCCURRENCE_LABEL"
private const val EXTRA_OCCURRENCE_FIRED_AT = "com.cohelper.reminders.extra.OCCURRENCE_FIRED_AT"

/** Carries [occurrence] in this intent's extras (the card's intent and the notification's taken action). */
internal fun Intent.putOccurrence(occurrence: Occurrence): Intent =
    putExtra(EXTRA_OCCURRENCE_ID, occurrence.id)
        .putExtra(EXTRA_OCCURRENCE_REMINDER, occurrence.reminderId)
        .putExtra(EXTRA_OCCURRENCE_LABEL, occurrence.label)
        .putExtra(EXTRA_OCCURRENCE_FIRED_AT, occurrence.firedAtMillis)

internal fun Intent.readOccurrence(): Occurrence? {
    val id = getStringExtra(EXTRA_OCCURRENCE_ID) ?: return null
    val parsed = ReminderMath.parseOccurrenceId(id)
    return Occurrence(
        id = id,
        reminderId = getStringExtra(EXTRA_OCCURRENCE_REMINDER) ?: parsed?.first ?: id,
        label = getStringExtra(EXTRA_OCCURRENCE_LABEL).orEmpty(),
        firedAtMillis = getLongExtra(EXTRA_OCCURRENCE_FIRED_AT, parsed?.second ?: 0L),
    )
}
