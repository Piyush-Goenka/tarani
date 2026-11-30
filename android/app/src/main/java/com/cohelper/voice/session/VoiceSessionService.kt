package com.cohelper.voice.session

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.cohelper.BuildConfig
import com.cohelper.R
import com.cohelper.appGraph
import com.cohelper.core.ports.PhraseKey
import com.cohelper.ui.MainActivity
import com.cohelper.ui.Routes
import com.cohelper.voice.capture.AudioRecordSource
import com.cohelper.voice.capture.MicLevels
import com.cohelper.voice.capture.MicUnavailableException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The microphone session (plan > Decisions 6): a foreground service of type microphone. While it runs,
 * Co-helper may record with another app in front, so the overlay mic works over Uber.
 *
 * - [start] it while Co-helper is on screen. From Android 11 a microphone service may use the microphone
 *   in the background only when it was started from the foreground, and from Android 12 most starts from
 *   the background are refused.
 * - It shows an ongoing notification with the TAP_TO_SPEAK text in the home language (a tap opens
 *   Co-helper) and a Stop action. Debug builds add "Test record 5 s", which records five seconds and shows
 *   their loudness in the notification: the device check that the microphone hears the parent while
 *   another app is in front (CH-13 step 7).
 * - It stops itself after [IDLE_TIMEOUT_MS] without a recording. Recordings report themselves through
 *   [noteRecording], and a new [start] counts as one.
 */
class VoiceSessionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var idleWatch: Job? = null
    private var testRecording: Job? = null
    private var inForeground = false

    /** The latest "Test record 5 s" result, shown under the main text in debug builds. */
    private var debugLine: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopSession()
            ACTION_TEST_RECORD -> when {
                !inForeground -> stopSelf() // a stale notification button: there is no session to test
                BuildConfig.DEBUG -> testRecord()
            }
            else -> if (enterForeground()) {
                noteRecording()
                watchIdle()
            } else {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        inForeground = false
        runningState.value = false
        super.onDestroy()
    }

    /** Shows the notification and enters the foreground. False when Android refuses. */
    private fun enterForeground(): Boolean = try {
        // The microphone type exists from Android 11. On Android 10 any foreground service may record.
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
        inForeground = true
        runningState.value = true
        true
    } catch (e: RuntimeException) {
        // SecurityException without RECORD_AUDIO (Android 14+), or ForegroundServiceStartNotAllowedException
        // (an IllegalStateException) when started from the background (Android 12+).
        Log.e(TAG, "the microphone session could not enter the foreground", e)
        false
    }

    private fun stopSession() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun watchIdle() {
        idleWatch?.cancel()
        idleWatch = scope.launch {
            while (true) {
                val idleMs = SystemClock.elapsedRealtime() - lastRecordingAt
                if (idleMs >= IDLE_TIMEOUT_MS) break
                delay(IDLE_TIMEOUT_MS - idleMs)
            }
            Log.i(TAG, "no recording for ${IDLE_TIMEOUT_MS / 60_000} minutes: ending the microphone session")
            stopSession()
        }
    }

    private fun testRecord() {
        if (testRecording?.isActive == true) return
        testRecording = scope.launch {
            noteRecording()
            showDebugLine("Test record 5 s: recording...")
            val result = try {
                withContext(Dispatchers.IO) { MicLevels.measure(AudioRecordSource(), durationMs = TEST_RECORD_MS) }.summary()
            } catch (e: MicUnavailableException) {
                "mic unavailable: ${e.message}"
            }
            noteRecording()
            Log.i(TAG, "Test record 5 s: $result")
            showDebugLine("Test record 5 s: $result")
        }
    }

    private fun showDebugLine(line: String) {
        debugLine = line
        if (inForeground) getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val graph = applicationContext.appGraph
        val lang = graph.settings.settings.value.homeLanguage
        val tapToSpeak = graph.phrases.get(PhraseKey.TAP_TO_SPEAK, lang)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(tapToSpeak)
            .setContentIntent(openHome())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, graph.phrases.get(PhraseKey.STOP_LABEL, lang), command(ACTION_STOP, REQUEST_STOP))
        if (BuildConfig.DEBUG) {
            builder.addAction(0, "Test record 5 s", command(ACTION_TEST_RECORD, REQUEST_TEST_RECORD))
            debugLine?.let { builder.setStyle(NotificationCompat.BigTextStyle().bigText("$tapToSpeak\n$it")) }
        }
        return builder.build()
    }

    private fun openHome(): PendingIntent = PendingIntent.getActivity(
        this,
        REQUEST_OPEN,
        MainActivity.intentFor(this, Routes.HOME),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun command(action: String, requestCode: Int): PendingIntent = PendingIntent.getService(
        this,
        requestCode,
        Intent(this, VoiceSessionService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        /** The session ends after this long without a recording or a new [start]: 30 minutes. */
        const val IDLE_TIMEOUT_MS = 30 * 60 * 1000L

        private const val TAG = "VoiceSession"
        private const val CHANNEL_ID = "voice_session"
        private const val CHANNEL_NAME = "Microphone session"
        private const val NOTIFICATION_ID = 1301
        private const val ACTION_STOP = "com.cohelper.voice.session.STOP"
        private const val ACTION_TEST_RECORD = "com.cohelper.voice.session.TEST_RECORD"
        private const val REQUEST_OPEN = 0
        private const val REQUEST_STOP = 1
        private const val REQUEST_TEST_RECORD = 2
        private const val TEST_RECORD_MS = 5_000L

        private val runningState = MutableStateFlow(false)

        /** True while the session is in the foreground, so recordings work with another app in front. */
        val running: StateFlow<Boolean> = runningState.asStateFlow()

        @Volatile
        private var lastRecordingAt = 0L

        /**
         * Starts the session, or refreshes it when it already runs. Call it while Co-helper is on screen
         * (CH-50 wires HomeViewModel.onScreenVisible to it). Does nothing without the RECORD_AUDIO
         * permission, and logs instead of crashing when Android refuses the start.
         */
        fun start(context: Context) {
            if (!micPermissionGranted(context)) {
                Log.w(TAG, "RECORD_AUDIO is not granted: the microphone session is not started")
                return
            }
            try {
                ContextCompat.startForegroundService(context, Intent(context, VoiceSessionService::class.java))
            } catch (e: IllegalStateException) {
                // ForegroundServiceStartNotAllowedException (Android 12+): not called from the foreground.
                Log.w(TAG, "the microphone session could not start", e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VoiceSessionService::class.java))
        }

        /** Marks a recording starting or ending, so the session does not stop for being idle. */
        fun noteRecording() {
            lastRecordingAt = SystemClock.elapsedRealtime()
        }

        fun micPermissionGranted(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
}
