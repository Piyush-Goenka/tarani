package com.cohelper.voice.output

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.model.Lang
import com.cohelper.core.model.TtsRequest
import com.cohelper.core.model.TtsResponse
import com.cohelper.core.net.NetworkHealth
import com.cohelper.core.net.RecordingBackendHealth
import com.cohelper.core.net.WindowedBackendHealth
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.PhraseKey
import com.cohelper.fakes.FakeBackendClient
import com.cohelper.fakes.FakeSpeechOutput
import com.cohelper.fakes.fixture
import com.cohelper.net.HttpBackendClient
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class) // currentTime, to assert on virtual time
class CloudSpeechOutputTest {

    private val backend = FakeBackendClient()
    private val player = RecordingAudioPlayer()
    private val fallback = FakeSpeechOutput()

    /** This test's own network signal and clock, so no test reaches the app-wide NetworkHealth. */
    private val health = WindowedBackendHealth()
    private var now = 1_764_300_000_000L
    private val output = CloudSpeechOutput(backend, player, fallback, health = health, clock = { now })
    private val audio = fixture<TtsResponse>("tts.response.tamil")

    @Test
    fun requestsSpeed085AndLanguage() = runTest {
        val golden = fixture<TtsRequest>("tts.request.tamil")
        backend.ttsReplies += Result.success(audio)

        output.speak(golden.text, Lang.TA)

        assertEquals(listOf(TtsRequest(golden.text, Lang.TA, 0.85)), backend.ttsRequests)
        assertEquals(golden, backend.ttsRequests.single())
        val played = player.played.single()
        assertEquals("audio/mpeg", played.mime)
        assertContentEquals(Base64.getDecoder().decode(audio.audio_b64), played.bytes)
        assertTrue(fallback.spoken.isEmpty())
        assertNull(output.lastFallbackReason)
    }

    @Test
    fun fallsBackToAndroidTtsOnBackendError() = runTest {
        backend.ttsReplies += Result.failure(BackendError(BackendError.NETWORK, "down"))

        output.speak("மருந்து சாப்பிடும் நேரம்.", Lang.TA)

        assertEquals(listOf(FakeSpeechOutput.Spoken("மருந்து சாப்பிடும் நேரம்.", Lang.TA)), fallback.spoken)
        assertTrue(player.played.isEmpty())
        assertEquals(BackendError.NETWORK, output.lastFallbackReason)
    }

    @Test
    fun longTextIsSplitAtSentenceEnds() = runTest {
        val text = repeatSentence("मंदिर के लिए ऑटो दस मिनट में आ रहा है।", atLeast = 700)
        assertTrue(text.length in 700..740)
        repeat(2) { backend.ttsReplies += Result.success(audio) }

        output.speak(text, Lang.HI)

        val sent = backend.ttsRequests
        assertEquals(2, sent.size)
        for (request in sent) {
            assertTrue(request.text.length <= 600, "${request.text.length} characters")
            assertTrue(request.text.endsWith("।"))
            assertEquals(Lang.HI, request.language)
            assertEquals(0.85, request.speed)
        }
        assertEquals(text, sent.joinToString(" ") { it.text })
        assertEquals(2, player.played.size)
    }

    // Beyond the card.

    @Test
    fun emptyOrUndecodableAudioFallsBack() = runTest {
        backend.ttsReplies += Result.success(TtsResponse(audio_b64 = "", mime = "audio/mpeg", provider = "elevenlabs"))
        backend.ttsReplies += Result.success(TtsResponse(audio_b64 = "not base64!", mime = "audio/mpeg", provider = "elevenlabs"))

        output.speak("हाँ या नहीं?", Lang.HI)
        output.speak("ठीक है।", Lang.HI)

        assertEquals(listOf("हाँ या नहीं?", "ठीक है।"), fallback.spokenTexts)
        assertTrue(player.played.isEmpty())
    }

    @Test
    fun playerFailureFallsBack() = runTest {
        backend.ttsReplies += Result.success(audio)
        player.failure = IOException("MediaPlayer error 1/-1004")

        output.speak("ஆட்டோ வருகிறது.", Lang.TA)

        assertEquals(listOf(FakeSpeechOutput.Spoken("ஆட்டோ வருகிறது.", Lang.TA)), fallback.spoken)
    }

    @Test
    fun failureMidwayHandsTheRestToTheFallback() = runTest {
        val text = repeatSentence("Your auto will reach the temple gate in ten minutes.", atLeast = 1_300)
        backend.ttsReplies += Result.success(audio)
        backend.ttsReplies += Result.failure(BackendError(BackendError.NETWORK, "down"))

        output.speak(text, Lang.EN)

        // The first part played from the cloud; once the cloud failed, the phone's voice spoke the rest.
        assertEquals(2, backend.ttsRequests.size)
        assertEquals(1, player.played.size)
        assertEquals(text, backend.ttsRequests.first().text + " " + fallback.spokenTexts.single())
        assertEquals(Lang.EN, fallback.spoken.single().lang)
    }

    @Test
    fun slowCloudFallsBackInsteadOfWaiting() = runTest {
        backend.latencyMs = 60_000
        backend.ttsReplies += Result.success(audio)

        output.speak("नेटवर्क धीमा है।", Lang.HI)

        assertEquals(listOf("नेटवर्क धीमा है।"), fallback.spokenTexts)
        assertEquals(CloudSpeechOutput.CLOUD_TIMEOUT_MS, currentTime)
        assertEquals("timeout", output.lastFallbackReason)
    }

    @Test
    fun blankTextSpeaksNothing() = runTest {
        output.speak("  \n ", Lang.HI)

        assertTrue(backend.requests.isEmpty())
        assertTrue(fallback.spoken.isEmpty())
    }

    @Test
    fun stopSilencesTheRestOfALongText() = runTest {
        val text = repeatSentence("Your auto will reach the temple gate in ten minutes.", atLeast = 1_300)
        repeat(3) { backend.ttsReplies += Result.success(audio) }
        player.onPlay = { output.stop() }

        output.speak(text, Lang.EN)

        assertEquals(1, backend.ttsRequests.size)
        assertEquals(1, player.stopCalls)
        assertEquals(1, fallback.stopCalls)
        assertTrue(fallback.spoken.isEmpty())
    }

    @Test
    fun speedMustStayInTheContractRange() {
        assertFailsWith<IllegalArgumentException> { CloudSpeechOutput(backend, player, fallback, speed = 1.5) }
    }

    @Test
    fun splitterKeepsNumbersWholeAndBreaksLongRunsAtSpaces() {
        assertEquals(listOf("Fare Rs. 240.50 only."), splitForSpeech("  Fare Rs. 240.50 only.  ", 600))
        // The "." inside 240.50 is not a sentence end.
        assertEquals(
            listOf("Rs. 240.50 is the fare.", "Shall I book?"),
            splitForSpeech("Rs. 240.50 is the fare. Shall I book?", 25),
        )
        // A run with no sentence end breaks at spaces, and a word longer than the limit is cut.
        val words = List(30) { "auto" }.joinToString(" ")
        val parts = splitForSpeech(words, 40)
        assertTrue(parts.all { it.length <= 40 })
        assertEquals(words, parts.joinToString(" "))
        assertEquals(listOf("a".repeat(40), "a".repeat(40), "a".repeat(20)), splitForSpeech("a".repeat(100), 40))
        assertEquals(emptyList<String>(), splitForSpeech(" \t ", 600))
    }

    // CH-27: the network phrase within 20 s (plan > Review Focus 3).

    @Test
    fun networkPhraseSpokenLocallyAfterNetworkFailure() = runTest {
        // A stalled /stt has just failed with "network", so /tts would most likely stall as well.
        health.recordNetworkFailure(now)
        backend.latencyMs = Long.MAX_VALUE // a /tts call would never answer
        val phrase = DefaultPhrases.get(PhraseKey.NETWORK_PROBLEM, Lang.HI)

        output.speak(phrase, Lang.HI)

        assertTrue(backend.ttsRequests.isEmpty(), "/tts was never called")
        assertEquals(listOf(FakeSpeechOutput.Spoken(phrase, Lang.HI)), fallback.spoken)
        assertEquals(0L, currentTime, "the phone's voice spoke at once, without waiting for the cloud")
        assertEquals(CloudSpeechOutput.NETWORK_RECENT, output.lastFallbackReason)
        assertTrue(player.played.isEmpty())
    }

    @Test
    fun cloudVoiceResumesAfterWindow() = runTest {
        health.recordNetworkFailure(now)
        now += WindowedBackendHealth.DEFAULT_WINDOW_MS - 1
        output.speak("नेटवर्क की दिक्कत है।", Lang.HI)
        assertEquals(CloudSpeechOutput.NETWORK_RECENT, output.lastFallbackReason)

        // Once the minute is over, the cloud voice is asked again.
        now += 1
        backend.ttsReplies += Result.success(audio)
        output.speak("ऑटो आ रहा है।", Lang.HI)

        assertEquals(listOf("ऑटो आ रहा है।"), backend.ttsRequests.map { it.text })
        assertEquals(1, player.played.size)
        assertEquals(listOf("नेटवर्क की दिक्कत है।"), fallback.spokenTexts)
        assertNull(output.lastFallbackReason)
    }

    @Test
    fun ttsNetworkFailureIsRecorded() = runTest {
        val recorded = RecordingBackendHealth()
        val timed = CloudSpeechOutput(backend, player, fallback, health = recorded, clock = { currentTime })
        // A /tts that fails with "network" ...
        backend.ttsReplies += Result.failure(BackendError(BackendError.NETWORK, "down"))
        timed.speak("नेटवर्क नहीं है।", Lang.HI)
        // ... and one that gives no answer within the cloud limit are both network failures, each
        // stamped when it happened.
        backend.latencyMs = 60_000
        backend.ttsReplies += Result.success(audio)
        timed.speak("नेटवर्क धीमा है।", Lang.HI)

        assertEquals(listOf(0L, CloudSpeechOutput.CLOUD_TIMEOUT_MS), recorded.failures)
        assertTrue(recorded.successes.isEmpty())
        assertEquals(listOf("नेटवर्क नहीं है।", "नेटवर्क धीमा है।"), fallback.spokenTexts)
    }

    // Beyond the card.

    @Test
    fun aTtsNetworkFailureSendsTheNextSentencesStraightToThePhoneVoice() = runTest {
        backend.ttsReplies += Result.failure(BackendError(BackendError.NETWORK, "down"))

        output.speak("नेटवर्क नहीं है।", Lang.HI)
        output.speak("थोड़ी देर बाद फिर से कोशिश कीजिए।", Lang.HI)

        assertEquals(1, backend.ttsRequests.size, "the second sentence did not ask the cloud")
        assertEquals(listOf("नेटवर्क नहीं है।", "थोड़ी देर बाद फिर से कोशिश कीजिए।"), fallback.spokenTexts)
        assertEquals(CloudSpeechOutput.NETWORK_RECENT, output.lastFallbackReason)
    }

    @Test
    fun otherTtsFailuresAreNotNetworkFailures() = runTest {
        // The network carried each of these answers; the trouble was somewhere else.
        val recorded = RecordingBackendHealth()
        val other = CloudSpeechOutput(backend, player, fallback, health = recorded, clock = { now })
        val codes = listOf("provider_error", "rate_limited", "internal", BackendError.BAD_RESPONSE, BackendError.NOT_CONFIGURED)
        for (code in codes) backend.ttsReplies += Result.failure(BackendError(code, "not the network"))
        backend.ttsReplies += Result.success(TtsResponse(audio_b64 = "", mime = "audio/mpeg", provider = "elevenlabs"))

        repeat(codes.size + 1) { other.speak("ठीक है।", Lang.HI) }

        assertTrue(recorded.failures.isEmpty(), recorded.failures.toString())
        assertEquals(codes.size + 1, backend.ttsRequests.size)
        assertEquals(codes.size + 1, fallback.spoken.size)
    }

    @Test
    fun aNetworkFailureElsewhereSendsTheRestOfALongTextToThePhoneVoice() = runTest {
        val text = repeatSentence("Your auto will reach the temple gate in ten minutes.", atLeast = 1_300)
        repeat(3) { backend.ttsReplies += Result.success(audio) }
        // While the first part plays, another call (an /stt, a log upload) fails with "network".
        player.onPlay = { health.recordNetworkFailure(now) }

        output.speak(text, Lang.EN)

        assertEquals(1, backend.ttsRequests.size)
        assertEquals(1, player.played.size)
        assertEquals(text, backend.ttsRequests.single().text + " " + fallback.spokenTexts.single())
        assertEquals(CloudSpeechOutput.NETWORK_RECENT, output.lastFallbackReason)
    }

    @Test
    fun theDefaultsShareOneSignalWithTheHttpClient() = runTest {
        // NetModule and VoiceOutputModule build both classes with their defaults, so a network failure
        // on any backend call sends the next sentence to the phone's voice at once.
        NetworkHealth.recordSuccess(Long.MAX_VALUE)
        assertFalse(NetworkHealth.networkRecentlyFailed(System.currentTimeMillis()), "the app-wide signal starts clear")
        val gone = MockWebServer().apply { start() }
        val base = gone.url("/").toString()
        gone.shutdown()
        try {
            val stt = HttpBackendClient(base, "k", { "tok" }).stt(fixture("stt.request.hindi"))
            assertEquals(BackendError.NETWORK, (stt.exceptionOrNull() as BackendError).code)

            val defaults = CloudSpeechOutput(backend, player, fallback)
            backend.ttsReplies += Result.success(audio)
            defaults.speak("नेटवर्क नहीं है।", Lang.HI)

            assertTrue(backend.ttsRequests.isEmpty())
            assertEquals(listOf("नेटवर्क नहीं है।"), fallback.spokenTexts)
            assertEquals(CloudSpeechOutput.NETWORK_RECENT, defaults.lastFallbackReason)
        } finally {
            NetworkHealth.recordSuccess(Long.MAX_VALUE) // leave the app-wide signal clear
        }
    }

    private fun repeatSentence(sentence: String, atLeast: Int): String = buildString {
        while (length < atLeast) {
            if (isNotEmpty()) append(' ')
            append(sentence)
        }
    }
}

/** Records what it was asked to play. [failure] makes play throw; [onPlay] runs after each recorded play. */
private class RecordingAudioPlayer : AudioPlayer {
    class Played(val bytes: ByteArray, val mime: String)

    val played = mutableListOf<Played>()
    var failure: Exception? = null
    var onPlay: () -> Unit = {}
    var stopCalls = 0

    override suspend fun play(bytes: ByteArray, mime: String) {
        failure?.let { throw it }
        played += Played(bytes, mime)
        onPlay()
    }

    override fun stop() {
        stopCalls++
    }
}
