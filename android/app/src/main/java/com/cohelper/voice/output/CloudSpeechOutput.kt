package com.cohelper.voice.output

import com.cohelper.core.model.Lang
import com.cohelper.core.model.TtsRequest
import com.cohelper.core.model.TtsResponse
import com.cohelper.core.net.BackendHealth
import com.cohelper.core.net.NetworkHealth
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.SpeechOutput
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The cloud voice (plan > Global Constraints > Speech defaults): /tts speaks with ElevenLabs
 * eleven_v4_turbo at [speed], 0.85 by default, a slower pace for the parent.
 *
 * - Text longer than [MAX_TTS_CHARS] (the /tts limit) is split at sentence ends ("।", ".", "?", "!")
 *   and spoken part by part, in order.
 * - When /tts fails, returns empty or broken audio, takes longer than [cloudTimeoutMs], or the audio
 *   cannot be played, [fallback] (the phone's own voice) speaks the rest of the text in the same
 *   language, and the cloud is not asked again for that text.
 * - While [health] says the network recently failed, /tts is not asked at all: [fallback] speaks at
 *   once, so after a stalled call the parent hears the network phrase within 20 s instead of after
 *   another [cloudTimeoutMs] (CH-27, plan > Review Focus 3). This is checked before each part.
 * - A /tts call that fails with "network", or gets no answer within [cloudTimeoutMs], is reported to
 *   [health] as a network failure, stamped by [clock]. The default, the app-wide NetworkHealth, is the
 *   one HttpBackendClient reports to, and a 2xx answer to any backend call clears it.
 * - [stop] silences everything at once: the clip playing, the fallback, and every part not yet spoken.
 * - Calls speak one at a time, in the order they arrive.
 */
class CloudSpeechOutput(
    private val backend: BackendClient,
    private val player: AudioPlayer,
    private val fallback: SpeechOutput,
    private val speed: Double = DEFAULT_SPEED,
    private val cloudTimeoutMs: Long = CLOUD_TIMEOUT_MS,
    private val health: BackendHealth = NetworkHealth,
    private val clock: () -> Long = System::currentTimeMillis,
) : SpeechOutput {

    init {
        require(speed in MIN_SPEED..MAX_SPEED) { "speed $speed is outside the /tts range $MIN_SPEED to $MAX_SPEED" }
    }

    private val turn = Mutex()
    private val stops = AtomicInteger()

    /**
     * Why the last [speak] fell back to the phone's voice: a BackendError code such as "network",
     * or "timeout", "bad_audio", "empty_audio", "player: ..." or [NETWORK_RECENT] (the cloud was not
     * asked). Null when the cloud voice spoke it all.
     */
    @Volatile
    var lastFallbackReason: String? = null
        private set

    override suspend fun speak(text: String, lang: Lang) {
        val parts = splitForSpeech(text, MAX_TTS_CHARS)
        if (parts.isEmpty()) return
        val stopsAtStart = stops.get()
        turn.withLock {
            lastFallbackReason = null
            for ((index, part) in parts.withIndex()) {
                if (stops.get() != stopsAtStart) return
                val failure = if (health.networkRecentlyFailed(clock())) {
                    NETWORK_RECENT
                } else {
                    speakFromCloud(part, lang, stopsAtStart) ?: continue
                }
                if (stops.get() != stopsAtStart) return
                lastFallbackReason = failure
                fallback.speak(parts.subList(index, parts.size).joinToString(" "), lang)
                return
            }
        }
    }

    override fun stop() {
        stops.incrementAndGet()
        player.stop()
        fallback.stop()
    }

    /** Fetches and plays one part. Returns null when it played (or was stopped), else why it could not. */
    private suspend fun speakFromCloud(part: String, lang: Lang, stopsAtStart: Int): String? {
        val reply = try {
            withTimeoutOrNull(cloudTimeoutMs) { backend.tts(TtsRequest(part, lang, speed)) } ?: return networkFailed(TIMEOUT)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return failureFor(e)
        }
        val response = reply.getOrElse { return failureFor(it) }
        val audio = decode(response) ?: return "bad_audio"
        if (audio.isEmpty()) return "empty_audio"
        if (stops.get() != stopsAtStart) return null
        return try {
            player.play(audio, response.mime)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "player: ${e.message ?: e::class.simpleName}"
        }
    }

    private fun decode(response: TtsResponse): ByteArray? =
        try {
            Base64.getDecoder().decode(response.audio_b64)
        } catch (e: IllegalArgumentException) {
            null
        }

    /** Why [error] kept the cloud voice from speaking. A "network" failure is reported to [health] as well. */
    private fun failureFor(error: Throwable): String {
        val reason = (error as? BackendError)?.code ?: error::class.simpleName ?: "error"
        return if (reason == BackendError.NETWORK) networkFailed(reason) else reason
    }

    /** Reports a network failure to [health], so the next sentences skip /tts, and returns [reason]. */
    private fun networkFailed(reason: String): String {
        health.recordNetworkFailure(clock())
        return reason
    }

    companion object {
        /** plan > Global Constraints > Speech defaults. */
        const val DEFAULT_SPEED = 0.85

        /** The speeds /tts accepts (contracts/schemas/tts.schema.json). */
        const val MIN_SPEED = 0.7
        const val MAX_SPEED = 1.2

        /** The longest text one /tts request takes. */
        const val MAX_TTS_CHARS = 600

        /** How long to wait for /tts before the phone's voice speaks instead. */
        const val CLOUD_TIMEOUT_MS = 6_000L

        /** [lastFallbackReason] when the network had recently failed, so /tts was not asked. */
        const val NETWORK_RECENT = "network_recent"

        /** [lastFallbackReason] when /tts gave no answer within [CLOUD_TIMEOUT_MS]. */
        private const val TIMEOUT = "timeout"
    }
}

/** "।" and "॥" always end a sentence; ".", "?" and "!" only before a space or the end, so "240.50" stays whole. */
private const val SENTENCE_ENDS = ".?!।॥"
private const val DANDAS = "।॥"

/**
 * [text] in parts of at most [maxChars] characters, in order, each trimmed and none blank. Whole
 * sentences share a part while they fit; a sentence longer than [maxChars] breaks at spaces, and a
 * single word longer than that is cut. A text that fits is one part. A line break also ends a sentence.
 */
internal fun splitForSpeech(text: String, maxChars: Int): List<String> {
    require(maxChars > 0) { "maxChars must be positive" }
    val whole = text.trim()
    if (whole.isEmpty()) return emptyList()
    if (whole.length <= maxChars) return listOf(whole)

    val parts = mutableListOf<String>()
    // Whole sentences, each with the spaces that follow it; it never starts with a space.
    val current = StringBuilder()
    fun flush() {
        val part = current.trim()
        if (part.isNotEmpty()) parts += part.toString()
        current.setLength(0)
    }
    for (sentence in sentencesOf(whole)) {
        if (current.length + sentence.trimEnd().length <= maxChars) {
            current.append(sentence)
            continue
        }
        flush()
        if (sentence.trimEnd().length <= maxChars) current.append(sentence) else parts += breakAtSpaces(sentence.trim(), maxChars)
    }
    flush()
    return parts
}

/** [text] cut after each sentence end, keeping the spaces after it with the sentence. */
private fun sentencesOf(text: String): List<String> {
    val sentences = mutableListOf<String>()
    var start = 0
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (c !in SENTENCE_ENDS && c != '\n') {
            i++
            continue
        }
        var end = i + 1
        while (end < text.length && text[end] in SENTENCE_ENDS) end++
        val endsSentence = c == '\n' || text.substring(i, end).any { it in DANDAS } ||
            end == text.length || text[end].isWhitespace()
        if (endsSentence) {
            while (end < text.length && text[end].isWhitespace()) end++
            sentences += text.substring(start, end)
            start = end
        }
        i = end
    }
    if (start < text.length) sentences += text.substring(start)
    return sentences
}

/** [text] (trimmed, longer than [maxChars]) in pieces of at most [maxChars], broken at the last space that fits. */
private fun breakAtSpaces(text: String, maxChars: Int): List<String> {
    val pieces = mutableListOf<String>()
    var rest = text
    while (rest.length > maxChars) {
        val space = (maxChars downTo 1).firstOrNull { rest[it].isWhitespace() }
        // No space: cut the word, but never between the two halves of a surrogate pair.
        val cut = space ?: (if (rest[maxChars - 1].isHighSurrogate()) maxChars - 1 else maxChars).coerceAtLeast(1)
        pieces += rest.substring(0, cut).trimEnd()
        rest = rest.substring(cut).trimStart()
    }
    if (rest.isNotEmpty()) pieces += rest
    return pieces
}
