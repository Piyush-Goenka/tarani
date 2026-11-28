package com.cohelper.voice.capture

import com.cohelper.core.model.Lang
import com.cohelper.core.model.SttRequest
import com.cohelper.core.model.SttResponse
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.Heard
import com.cohelper.fakes.FakeBackendClient
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class CloudSpeechInputTest {

    private val backend = FakeBackendClient()

    private fun TestScope.input(samples: ShortArray) = CloudSpeechInput(recorder(samples), backend, emptyFlow())

    private fun uploadedWavBytes(): Int = Base64.getDecoder().decode(backend.sttRequests.single().audio_b64).size

    @Test
    fun returnsHeardFromBackend() = runTest {
        backend.sttReplies += Result.success(SttResponse("mandir ke liye auto", Lang.HI, "hin", 0.91, "elevenlabs"))
        assertEquals(Heard("mandir ke liye auto", Lang.HI, 0.91f, rawLanguage = "hin"), input(speech(1_000)).listen())
        val req = backend.requests.single() as SttRequest
        assertEquals("audio/wav", req.mime); assertNull(req.hint_language); assertEquals("RIFF", String(Base64.getDecoder().decode(req.audio_b64), 0, 4))
    }

    @Test
    fun emptyRecordingSkipsBackend() = runTest {
        assertNull(input(silence(10_000)).listen()); assertTrue(backend.requests.isEmpty())
    }

    @Test
    fun backendFailureThrows() = runTest {
        backend.sttReplies += Result.failure(BackendError("network", "down"))
        assertFailsWith<BackendError> { input(speech(1_000)).listen() }
    }

    @Test
    fun blankTextReturnsNull() = runTest {
        backend.sttReplies += Result.success(SttResponse("  ", null, null, 0.0, "elevenlabs"))
        assertNull(input(speech(1_000)).listen())
    }

    @Test
    fun listenMaxMsLimitsTheRecording() = runTest {
        backend.sttReplies += Result.success(SttResponse("haan", Lang.HI, "hin", 0.9, "elevenlabs"))
        input(speech(20_000)).listen(maxMs = 7_000)
        assertEquals(44 + 7_000 * 32, uploadedWavBytes())
    }

    @Test
    fun shortAnswerEndsSoonAfterSpeech() = runTest {
        backend.sttReplies += Result.success(SttResponse("haan", Lang.HI, "hin", 0.9, "elevenlabs"))
        val started = testScheduler.timeSource.markNow()
        assertEquals("haan", input(speech(300) + silence(10_000)).listen(maxMs = 7_000)?.text)
        assertTrue(started.elapsedNow() <= 1_500.milliseconds, "a 300 ms answer took ${started.elapsedNow()}")
        assertEquals(44 + (300 + 1_200) * 32, uploadedWavBytes())
    }

    @Test
    fun requestKeepsTheLongerTrailingSilence() = runTest {
        backend.sttReplies += Result.success(SttResponse("mandir ke liye auto bula do", Lang.HI, "hin", 0.9, "elevenlabs"))
        // A 2 s pause mid-sentence does not end a request; 2.5 s of silence after the speech does.
        input(speech(1_000) + silence(2_000) + speech(1_000) + silence(10_000)).listen()
        assertEquals(44 + (1_000 + 2_000 + 1_000 + 2_500) * 32, uploadedWavBytes())
    }

    @Test
    fun stopSignalsEndTheRecording() = runTest {
        backend.sttReplies += Result.success(SttResponse("ruko", Lang.HI, "hin", 0.8, "elevenlabs"))
        CloudSpeechInput(recorder(speech(10_000)), backend, flowAfter(500)).listen()
        assertTrue(uploadedWavBytes() <= 44 + 9_600 * 2)
    }

    @Test
    fun micFailureThrowsBackendErrorWithoutCallingBackend() = runTest {
        val busyMic = object : PcmSource {
            override fun start() = throw MicUnavailableException("another app holds the microphone")
            override fun read(buffer: ShortArray): Int = error("never started")
            override fun stop() = Unit
        }
        val error = assertFailsWith<BackendError> { CloudSpeechInput(recorder(busyMic), backend, emptyFlow()).listen() }
        assertEquals(CloudSpeechInput.MIC_UNAVAILABLE, error.code)
        assertTrue(backend.requests.isEmpty())
    }
}
