package com.cohelper.voice.output

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Plays one clip of speech audio, such as a /tts answer. */
interface AudioPlayer {
    /** Suspends until the clip has played to the end or [stop] is called. Throws when it cannot be played. */
    suspend fun play(bytes: ByteArray, mime: String)

    /** Ends the clip that is playing, and any clip about to start; their [play] calls return normally. */
    fun stop()
}

/**
 * Plays /tts audio (MP3 or WAV) with [MediaPlayer]. Each clip is written to a file in the app's cache
 * directory, played on the main thread, and deleted when [play] returns. One clip plays at a time: a
 * new clip ends the one before it. Other apps' audio ducks while a clip plays.
 *
 * A watchdog ends a clip a few seconds after its expected length, so a player that never reports
 * completion cannot hold the conversation forever.
 */
class MediaPlayerAudioPlayer(context: Context) : AudioPlayer {

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val focus = SpeechFocus(appContext)
    private val stops = AtomicInteger()

    /** The clip now playing. Read and written on the main thread only. */
    private var current: Playback? = null

    override suspend fun play(bytes: ByteArray, mime: String) {
        if (bytes.isEmpty()) return
        val stopsAtStart = stops.get()
        val file = withContext(Dispatchers.IO) {
            File.createTempFile("speech-", suffixFor(mime), appContext.cacheDir).apply { writeBytes(bytes) }
        }
        try {
            withContext(Dispatchers.Main) {
                if (stops.get() == stopsAtStart) playFile(file)
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { file.delete() }
        }
    }

    override fun stop() {
        stops.incrementAndGet()
        main.post { current?.finish(null) }
    }

    /** Main thread. */
    private suspend fun playFile(file: File): Unit = suspendCancellableCoroutine { cont ->
        current?.finish(null)
        val playback = Playback(cont)
        current = playback
        cont.invokeOnCancellation { main.post { playback.finish(null) } }
        playback.start(file)
    }

    /** One clip. Created, called back and finished on the main thread. */
    private inner class Playback(private val cont: CancellableContinuation<Unit>) {
        private val player = MediaPlayer()
        private var finished = false
        private val watchdog = Runnable { finish(null) }

        fun start(file: File) {
            try {
                player.setAudioAttributes(SpeechAudio.ATTRIBUTES)
                player.setOnPreparedListener { prepared ->
                    if (finished) return@setOnPreparedListener
                    focus.acquire()
                    prepared.start()
                    val lengthMs = prepared.duration.takeIf { it > 0 }?.toLong() ?: UNKNOWN_LENGTH_MS
                    main.postDelayed(watchdog, lengthMs + WATCHDOG_SLACK_MS)
                }
                player.setOnCompletionListener { finish(null) }
                player.setOnErrorListener { _, what, extra ->
                    finish(IOException("MediaPlayer error $what/$extra"))
                    true
                }
                player.setDataSource(file.path)
                player.prepareAsync()
            } catch (e: Exception) {
                finish(e)
            }
        }

        /** Releases the player and the audio focus once. A null [error] means the clip ended or was stopped. */
        fun finish(error: Exception?) {
            if (finished) return
            finished = true
            main.removeCallbacks(watchdog)
            runCatching { player.release() }
            focus.release()
            if (current === this) current = null
            if (cont.isActive) {
                if (error == null) cont.resume(Unit) else cont.resumeWithException(error)
            }
        }
    }

    private companion object {
        /** How long to let a clip play when MediaPlayer cannot tell its length. */
        const val UNKNOWN_LENGTH_MS = 60_000L
        const val WATCHDOG_SLACK_MS = 3_000L

        fun suffixFor(mime: String): String = if (mime.lowercase().contains("wav")) ".wav" else ".mp3"
    }
}

/** How Co-helper's voice plays: as speech on the media stream, like the phone's own text-to-speech. */
internal object SpeechAudio {
    val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
}

/** Asks other apps to duck while Co-helper speaks, and hands the audio focus back afterwards. */
internal class SpeechFocus(context: Context) {
    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val request: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(SpeechAudio.ATTRIBUTES)
        .build()

    fun acquire() {
        runCatching { audioManager?.requestAudioFocus(request) }
    }

    fun release() {
        runCatching { audioManager?.abandonAudioFocusRequest(request) }
    }
}
