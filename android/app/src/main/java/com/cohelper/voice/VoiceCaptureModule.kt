package com.cohelper.voice

import com.cohelper.AppGraph
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.SpeechInput
import com.cohelper.voice.capture.AudioRecordSource
import com.cohelper.voice.capture.CloudSpeechInput
import com.cohelper.voice.capture.MicLevels
import com.cohelper.voice.capture.PcmSource
import com.cohelper.voice.capture.PushToTalkRecorder
import com.cohelper.voice.session.VoiceSessionService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Voice capture (CH-13): [speechInput] records one utterance from the microphone (16 kHz WAV, ending on
 * silence) and sends it to /stt through the backend client.
 *
 * [stopSignals] ends a recording early. AppGraph passes the overlay's MicPressed and StopPressed events
 * ([overlayStopSignals]), a flow without replay, so the press that started a listen does not end it.
 *
 * Recording with another app in front needs [VoiceSessionService] running; ConversationModule starts it each
 * time the home screen becomes visible. Every recording counts as activity, so the session does not stop for
 * being idle.
 */
class VoiceCaptureModule(
    private val graph: AppGraph,
    private val stopSignals: Flow<Unit> = emptyFlow(),
) {
    private val recorder: PushToTalkRecorder by lazy { PushToTalkRecorder(SessionActivitySource(AudioRecordSource())) }

    val speechInput: SpeechInput by lazy { CloudSpeechInput(recorder, graph.net.backend, stopSignals) }

    val debugActions: List<DebugAction> = listOf(
        DebugAction("Start mic session") { startSession() },
        DebugAction("Stop mic session") {
            VoiceSessionService.stop(graph.context)
            "Mic session stopped."
        },
        DebugAction("Test record 5 s (Co-helper in front)") {
            withContext(Dispatchers.IO) { MicLevels.measure(AudioRecordSource()) }.summary()
        },
        DebugAction("Listen once and send to /stt") {
            val heard = speechInput.listen()
            if (heard == null) {
                "Nothing heard: no speech in the recording, or a blank transcript."
            } else {
                "Heard \"${heard.text}\" (language ${heard.language?.code ?: "none"}, " +
                    "provider code ${heard.rawLanguage ?: "none"}, confidence ${heard.confidence})"
            }
        },
    )

    private suspend fun startSession(): String {
        if (!VoiceSessionService.micPermissionGranted(graph.context)) {
            return "Microphone permission is off. Allow it for Co-helper in Android settings, then try again."
        }
        VoiceSessionService.start(graph.context)
        val running = withTimeoutOrNull(3_000) { VoiceSessionService.running.first { it } } != null
        return if (running) {
            "Mic session running. Open another app (Uber), pull down the notifications and press " +
                "\"Test record 5 s\" on the Co-helper notification."
        } else {
            "The mic session did not start within 3 s. See logcat tag VoiceSession."
        }
    }
}

/**
 * The overlay's mic and stop presses as [VoiceCaptureModule]'s stop signals: MicPressed and StopPressed only,
 * each as Unit. [events] (the overlay's events) is read only when a listen subscribes, so building the graph
 * does not build the overlay. The overlay's events replay nothing, so a listen never sees the press that
 * started it. ConversationModule handles the same presses for the controller; this only ends a recording.
 */
fun overlayStopSignals(events: () -> Flow<OverlayEvent>): Flow<Unit> =
    flow { emitAll(events()) }
        .filter { it == OverlayEvent.MicPressed || it == OverlayEvent.StopPressed }
        .map { }

/** The microphone, telling the session about each recording so it does not stop for being idle. */
private class SessionActivitySource(private val mic: PcmSource) : PcmSource by mic {
    override fun start() {
        VoiceSessionService.noteRecording()
        mic.start()
    }

    override fun stop() {
        mic.stop()
        VoiceSessionService.noteRecording()
    }
}
