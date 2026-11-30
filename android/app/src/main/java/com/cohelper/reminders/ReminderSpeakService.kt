package com.cohelper.reminders

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.cohelper.appGraph
import com.cohelper.core.model.Lang
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Speaks a reminder aloud in the home language, then stops (manifest: foregroundServiceType="mediaPlayback").
 * It runs in the foreground so Android keeps the app alive while the voice plays, after the alarm's
 * broadcast has returned. Requests are spoken one at a time, in order, and one whose occurrence was taken
 * by then is skipped.
 */
class ReminderSpeakService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val oneAtATime = Mutex()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val text = intent?.getStringExtra(EXTRA_TEXT).orEmpty()
        val lang = intent?.getStringExtra(EXTRA_LANG)?.let(Lang::fromCode) ?: Lang.EN
        val occurrenceId = intent?.getStringExtra(EXTRA_OCCURRENCE)
        // Every start must reach startForeground quickly, or Android stops the app.
        goForeground(text)
        scope.launch {
            oneAtATime.withLock { speakUnlessTaken(text, lang, occurrenceId) }
            stopSelf(startId) // stops only once the latest request is done
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun goForeground(text: String) {
        try {
            ServiceCompat.startForeground(
                this,
                ReminderNotifications.SPEAKING_NOTIFICATION_ID,
                appGraph.reminders.notifications.speakingNotification(text),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } catch (e: RuntimeException) {
            Log.w(TAG, "could not run in the foreground, speaking anyway", e)
        }
    }

    private suspend fun speakUnlessTaken(text: String, lang: Lang, occurrenceId: String?) {
        if (text.isBlank()) return
        val graph = appGraph
        val speech = graph.voiceOutput.speechOutput
        try {
            if (occurrenceId != null && graph.reminders.store.isTaken(occurrenceId)) return
            val finished = withTimeoutOrNull(ReminderCoordinator.SPEAK_TIMEOUT_MS) { speech.speak(text, lang) }
            if (finished == null) speech.stop()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "could not speak the reminder", e)
        }
    }

    companion object {
        private const val TAG = "CoHelperReminders"
        private const val EXTRA_TEXT = "com.cohelper.reminders.extra.SPEAK_TEXT"
        private const val EXTRA_LANG = "com.cohelper.reminders.extra.SPEAK_LANG"
        private const val EXTRA_OCCURRENCE = "com.cohelper.reminders.extra.SPEAK_OCCURRENCE"

        /**
         * Says [text] in [lang] for [occurrenceId]. Throws IllegalStateException when Android 12 or later
         * refuses a foreground service from the background (an alarm that just rang is allowed).
         */
        fun start(context: Context, occurrenceId: String, text: String, lang: Lang) {
            val intent = Intent(context, ReminderSpeakService::class.java)
                .putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_LANG, lang.code)
                .putExtra(EXTRA_OCCURRENCE, occurrenceId)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
