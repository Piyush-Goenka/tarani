package com.cohelper.reminders

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * Speaks the reminder aloud (manifest: foregroundServiceType="mediaPlayback"). A stub until CH-22: it
 * stops at once. Nothing starts it as a foreground service yet.
 */
class ReminderSpeakService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
