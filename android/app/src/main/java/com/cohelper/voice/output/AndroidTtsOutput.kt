package com.cohelper.voice.output

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.SpeechOutput
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The phone's own voice (Android [TextToSpeech]): the offline fallback behind [CloudSpeechOutput].
 *
 * - It speaks at [speechRate], 0.85 by default, the same slower pace as the cloud voice.
 * - Each reply language uses its Indian locale ([localeFor]: hi-IN, ta-IN, ...). When the phone has no
 *   voice for that locale, the en-IN voice speaks the text instead.
 * - The engine starts when this object is built, so it is ready by the time the cloud first fails.
 *   Without a working engine, [speak] returns without a sound; the prompt is still shown on screen.
 * - Calls speak one at a time; [stop] silences the current one and drops what was waiting.
 */
class AndroidTtsOutput(context: Context, private val speechRate: Float = DEFAULT_RATE) : SpeechOutput {

    private val appContext = context.applicationContext
    private val focus = SpeechFocus(appContext)
    private val started = CompletableDeferred<Boolean>()
    private val turn = Mutex()
    private val stops = AtomicInteger()
    private val ids = AtomicLong()
    private val waiting = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    @Volatile
    private var engine: TextToSpeech? = null

    /** The voice the last [speak] used, such as "ta-IN" or "en-IN (no ta-IN voice)"; null when it said nothing. */
    @Volatile
    var lastVoice: String? = null
        private set

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) = finished(utteranceId)

        @Suppress("OVERRIDE_DEPRECATION") // still abstract, so it must be implemented
        override fun onError(utteranceId: String?) = finished(utteranceId)

        override fun onError(utteranceId: String?, errorCode: Int) = finished(utteranceId)

        override fun onStop(utteranceId: String?, interrupted: Boolean) = finished(utteranceId)
    }

    init {
        Handler(Looper.getMainLooper()).post { startEngine() }
    }

    override suspend fun speak(text: String, lang: Lang) {
        val parts = splitForSpeech(text, MAX_INPUT_CHARS)
        if (parts.isEmpty()) return
        val stopsAtStart = stops.get()
        val tts = readyEngine()
        turn.withLock {
            lastVoice = null
            if (tts == null || stops.get() != stopsAtStart) return
            lastVoice = chooseVoice(tts, lang)
            focus.acquire()
            try {
                for (part in parts) {
                    if (stops.get() != stopsAtStart) return
                    say(tts, part)
                }
            } finally {
                focus.release()
            }
        }
    }

    override fun stop() {
        stops.incrementAndGet()
        runCatching { engine?.stop() }
        waiting.values.forEach { it.complete(Unit) }
    }

    /**
     * One line per reply language saying whether this phone can speak it offline, for the debug screen
     * and the CH-14 device check.
     */
    suspend fun voiceReport(): String {
        val tts = readyEngine() ?: return "The phone's text-to-speech engine did not start."
        val voices = runCatching { tts.voices.orEmpty() }.getOrDefault(emptySet())
        val lines = Lang.entries.map { lang ->
            val locale = localeFor(lang)
            val offline = voices.count { voice ->
                voice.locale.language == locale.language && !voice.isNetworkConnectionRequired &&
                    voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
            }
            val status = when {
                offline > 0 -> "offline voice ($offline)"
                hasVoice(tts, locale) -> "voice listed, may need the network"
                else -> "no voice, so en-IN speaks it"
            }
            "${lang.code} (${locale.toLanguageTag()}): $status"
        }
        return (listOf("Engine: ${tts.defaultEngine ?: "unknown"}") + lines).joinToString("\n")
    }

    /** Main thread. Settings made before the engine is ready are kept and apply once it is. */
    private fun startEngine() {
        try {
            val tts = TextToSpeech(appContext) { status -> started.complete(status == TextToSpeech.SUCCESS) }
            tts.setOnUtteranceProgressListener(progress)
            tts.setAudioAttributes(SpeechAudio.ATTRIBUTES)
            tts.setSpeechRate(speechRate)
            engine = tts
        } catch (e: Exception) {
            started.complete(false)
        }
    }

    /** The engine once it has started, or null when it failed or is still starting after [START_TIMEOUT_MS]. */
    private suspend fun readyEngine(): TextToSpeech? {
        val ok = withTimeoutOrNull(START_TIMEOUT_MS) { started.await() } ?: false
        return if (ok) engine else null
    }

    /** Sets the voice for [lang], or en-IN when the phone has none, and says which one it set. */
    private fun chooseVoice(tts: TextToSpeech, lang: Lang): String {
        val wanted = localeFor(lang)
        if (hasVoice(tts, wanted) && tts.setLanguage(wanted) >= TextToSpeech.LANG_AVAILABLE) return wanted.toLanguageTag()
        tts.setLanguage(FALLBACK_LOCALE)
        return "${FALLBACK_LOCALE.toLanguageTag()} (no ${wanted.toLanguageTag()} voice)"
    }

    private fun hasVoice(tts: TextToSpeech, locale: Locale): Boolean =
        tts.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE

    /** Speaks one part and suspends until the engine reports it done, stopped or failed. */
    private suspend fun say(tts: TextToSpeech, part: String) {
        val id = "co-helper-${ids.incrementAndGet()}"
        val done = CompletableDeferred<Unit>()
        waiting[id] = done
        try {
            if (tts.speak(part, TextToSpeech.QUEUE_ADD, null, id) != TextToSpeech.SUCCESS) return
            withTimeoutOrNull(longestWaitMs(part)) { done.await() }
        } catch (e: CancellationException) {
            runCatching { tts.stop() }
            throw e
        } finally {
            waiting.remove(id)
        }
    }

    private fun finished(utteranceId: String?) {
        if (utteranceId != null) waiting[utteranceId]?.complete(Unit)
    }

    companion object {
        /** The same slower pace as the cloud voice's speed 0.85. */
        const val DEFAULT_RATE = 0.85f

        /** How long the first [speak] waits for the engine to start. */
        const val START_TIMEOUT_MS = 8_000L

        /** TextToSpeech takes at most 4000 characters per call (getMaxSpeechInputLength). */
        private const val MAX_INPUT_CHARS = 3_900

        private val FALLBACK_LOCALE: Locale = Locale.forLanguageTag("en-IN")

        /** The Indian locale of a reply language: hi-IN, en-IN, bn-IN, ta-IN, te-IN, mr-IN, ..., or-IN. */
        fun localeFor(lang: Lang): Locale = Locale.forLanguageTag("${lang.code}-IN")

        /** A generous limit: speech at rate 0.85 takes well under 200 ms per character. */
        private fun longestWaitMs(part: String): Long = 10_000L + part.length * 200L
    }
}
