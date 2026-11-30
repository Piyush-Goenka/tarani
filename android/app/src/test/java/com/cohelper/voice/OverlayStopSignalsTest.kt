package com.cohelper.voice

import com.cohelper.core.model.Lang
import com.cohelper.core.model.SttResponse
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.YesNo
import com.cohelper.fakes.FakeBackendClient
import com.cohelper.fakes.FakeOverlayUi
import com.cohelper.voice.capture.CloudSpeechInput
import com.cohelper.voice.capture.recorder
import com.cohelper.voice.capture.speech
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** CH-50: a press on the overlay's mic or stop button ends a recording; a Yes / No tap does not. */
@OptIn(ExperimentalCoroutinesApi::class) // runCurrent
class OverlayStopSignalsTest {

    private val events = MutableSharedFlow<OverlayEvent>(extraBufferCapacity = 8)

    @Test
    fun micAndStopPressesAreStopSignalsAndChoiceTapsAreNot() = runTest {
        val got = mutableListOf<Unit>()
        backgroundScope.launch { overlayStopSignals { events }.collect { got += it } }
        runCurrent()

        events.emit(OverlayEvent.ChoiceTapped(YesNo.YES))
        runCurrent()
        assertTrue(got.isEmpty())
        events.emit(OverlayEvent.MicPressed)
        events.emit(OverlayEvent.StopPressed)
        runCurrent()
        assertEquals(2, got.size)
    }

    @Test
    fun aPressBeforeTheListenStartedIsNotReplayed() = runTest {
        events.tryEmit(OverlayEvent.MicPressed) // the press that started the listen
        var stopped = false
        backgroundScope.launch {
            overlayStopSignals { events }.first()
            stopped = true
        }
        runCurrent()
        assertFalse(stopped)
    }

    @Test
    fun theOverlayIsReadOnlyWhenAListenSubscribes() = runTest {
        var reads = 0
        val signals = overlayStopSignals {
            reads++
            events
        }
        assertEquals(0, reads)
        backgroundScope.launch { signals.first() }
        runCurrent()
        assertEquals(1, reads)
    }

    @Test
    fun aMicPressEndsTheRecordingEarlyAndAYesTapDoesNot() = runTest {
        val overlay = FakeOverlayUi()
        val backend = FakeBackendClient()
        repeat(2) { backend.sttReplies += Result.success(SttResponse("mandir ke liye auto", Lang.HI, "hin", 0.9, "elevenlabs")) }
        fun uploadedBytes(call: Int) = Base64.getDecoder().decode(backend.sttRequests[call].audio_b64).size

        // Ten seconds of speech; the parent presses the overlay mic ("done") after 1 s.
        launch {
            delay(1_000)
            overlay.emitWhenCollected(OverlayEvent.MicPressed)
        }
        CloudSpeechInput(recorder(speech(10_000)), backend, overlayStopSignals { overlay.events }).listen()
        assertTrue(uploadedBytes(0) <= 44 + 1_200 * 32, "recorded ${uploadedBytes(0)} bytes after a press at 1 s")

        // A Yes tap at 1 s is the confirmation buttons' business: the recording keeps all ten seconds of speech.
        launch {
            delay(1_000)
            overlay.emitWhenCollected(OverlayEvent.ChoiceTapped(YesNo.YES))
        }
        CloudSpeechInput(recorder(speech(10_000)), backend, overlayStopSignals { overlay.events }).listen()
        assertTrue(uploadedBytes(1) >= 44 + 10_000 * 32, "recorded only ${uploadedBytes(1)} bytes")
    }
}
