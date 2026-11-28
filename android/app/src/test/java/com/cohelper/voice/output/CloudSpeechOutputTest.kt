package com.cohelper.voice.output

import com.cohelper.core.model.Lang
import com.cohelper.core.model.TtsRequest
import com.cohelper.core.model.TtsResponse
import com.cohelper.core.ports.BackendError
import com.cohelper.fakes.FakeBackendClient
import com.cohelper.fakes.FakeSpeechOutput
import com.cohelper.fakes.fixture
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class) // currentTime, to assert on virtual time
class CloudSpeechOutputTest {

    private val backend = FakeBackendClient()
    private val player = RecordingAudioPlayer()
    private val fallback = FakeSpeechOutput()
    private val output = CloudSpeechOutput(backend, player, fallback)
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
