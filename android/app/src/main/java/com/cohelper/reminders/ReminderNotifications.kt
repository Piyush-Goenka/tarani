package com.cohelper.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cohelper.R

/**
 * The reminder notifications.
 *
 * - Channel [CHANNEL_REMINDERS] (high importance): the reminder itself. Its full-screen intent opens
 *   ReminderActivity over the lock screen when the phone allows it, otherwise it shows as heads-up.
 * - Channel [CHANNEL_VOICE] (low importance): shown for the few seconds ReminderSpeakService speaks.
 */
class ReminderNotifications(context: Context) {

    private val context: Context = context.applicationContext
    private val manager = NotificationManagerCompat.from(this.context)

    /** Creates both channels. Safe to call again; the user's own changes to a channel are kept. */
    fun ensureChannels() {
        val reminders = NotificationChannel(CHANNEL_REMINDERS, "Medicine reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Says each medicine reminder aloud and shows the card with the Le liya button."
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val voice = NotificationChannel(CHANNEL_VOICE, "Reminder voice", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shown for a few seconds while a reminder is spoken."
            setShowBadge(false)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(reminders, voice))
    }

    /** POST_NOTIFICATIONS is a runtime permission from Android 13 (API 33); the user can also turn the app off. */
    fun notificationsAllowed(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return manager.areNotificationsEnabled()
    }

    /** NotificationManager.canUseFullScreenIntent is API 34+. Below that, the manifest permission is enough. */
    fun fullScreenAllowed(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        } else {
            true
        }

    /**
     * Posts the reminder for [occurrence] with [prompt] and the "Le liya" action ([takenLabel]); posting it
     * again alerts again. False when notifications are off.
     */
    fun showReminder(occurrence: Occurrence, prompt: String, takenLabel: String): Boolean {
        ensureChannels()
        if (!notificationsAllowed()) return false
        val openCard = PendingIntent.getActivity(
            context, 0, ReminderActivity.intentFor(context, occurrence, prompt),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val taken = PendingIntent.getBroadcast(
            context, 0, ReminderReceiver.takenIntent(context, occurrence),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(occurrence.label)
            .setContentText(prompt)
            .setStyle(NotificationCompat.BigTextStyle().bigText(prompt))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(occurrence.firedAtMillis)
            .setShowWhen(true)
            .setContentIntent(openCard)
            .addAction(0, takenLabel, taken)
        if (fullScreenAllowed()) builder.setFullScreenIntent(openCard, true)
        return try {
            manager.notify(notificationId(occurrence.reminderId), builder.build())
            true
        } catch (e: SecurityException) {
            false
        }
    }

    fun cancel(reminderId: String) = manager.cancel(notificationId(reminderId))

    /** The quiet notification ReminderSpeakService runs under while it speaks [text]. */
    fun speakingNotification(text: String): Notification {
        ensureChannels()
        return NotificationCompat.Builder(context, CHANNEL_VOICE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val CHANNEL_REMINDERS = "reminders"
        const val CHANNEL_VOICE = "reminder_voice"

        /** The speaking notification's id; reminders use 22000 to 22999. */
        const val SPEAKING_NOTIFICATION_ID = 21_999

        /** One notification per reminder, so a repeat or the next day's firing replaces the last one. */
        fun notificationId(reminderId: String): Int = 22_000 + Math.floorMod(reminderId.hashCode(), 1_000)
    }
}
