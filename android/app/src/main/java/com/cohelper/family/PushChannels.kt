package com.cohelper.family

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings

/**
 * The two channels family pushes arrive on; CH-35 names one in android.notification.channel_id.
 * FamilyModule creates both at app start, whatever the role, because FCM can show a push before the
 * family screen has ever opened.
 */
object PushChannels {
    const val ALERTS = "alerts"
    const val DIGEST = "digest"

    /** The channel for a push of [kind]: the daily digest on [DIGEST], everything else on [ALERTS]. */
    fun forKind(kind: String): String = if (kind == PushPayload.KIND_DIGEST) DIGEST else ALERTS

    /** Alerts: high importance, sound, vibration, shown on the lock screen. The digest: default importance. */
    fun create(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val alerts = NotificationChannel(ALERTS, "Family alerts", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "High-risk events from your parent's phone, such as a missed medicine or a blocked payment screen."
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400)
            enableLights(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val digest = NotificationChannel(DIGEST, "Daily summary", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Once a day: what Co-helper did for your parent."
        }
        manager.createNotificationChannels(listOf(alerts, digest))
    }

    /**
     * True when alerts cannot appear: the app's notifications are off (on Android 13 and later that
     * includes a missing POST_NOTIFICATIONS permission), or the alerts channel is turned off.
     */
    fun alertsBlocked(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return true
        if (!manager.areNotificationsEnabled()) return true
        return manager.getNotificationChannel(ALERTS)?.importance == NotificationManager.IMPORTANCE_NONE
    }

    /** The settings screen that turns alerts back on: the alerts channel when only it is off, else the app's notifications. */
    fun settingsIntent(context: Context): Intent {
        val appEnabled = context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true
        val intent = if (appEnabled) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, ALERTS)
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        }
        return intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** The app's details page, for phones whose settings app has no notification screen to open directly. */
    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
