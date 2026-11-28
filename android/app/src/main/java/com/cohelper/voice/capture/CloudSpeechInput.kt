package com.cohelper.voice.capture

import com.cohelper.core.model.SttRequest
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.SpeechInput
import kotlinx.coroutines.flow.Flow
import java.util.Base64
import kotlin.coroutines.cancellation.CancellationException

/**
 * [SpeechInput] through the backend: records one utterance with [recorder], wraps it as 16 kHz WAV and
 * sends it to /stt with the language left unset, so the provider detects it (plan > Speech defaults).
 *
 * [stopSignals] ends a recording early (CH-50 passes the overlay's mic and stop presses). Every listen
 * subscribes to it afresh, so it must not replay old presses: the press that started a listen would
 * otherwise end it at once.
 */
class CloudSpeechInput(
    private val recorder: PushToTalkRecorder,
    private val backend: BackendClient,
    private val stopSignals: Flow<Unit>,
) : SpeechInput {

    /**
     * Null when nothing was said: the recording held no speech, or the transcript is blank. Throws
     * [BackendError] when /stt fails, and BackendError [MIC_UNAVAILABLE] when the microphone cannot record.
     */
    override suspend fun listen(maxMs: Long): Heard? {
        val pcm = try {
            recorder.record(maxMs = maxMs.coerceAtMost(MAX_UPLOAD_MS), stop = stopSignals)
        } catch (e: MicUnavailableException) {
            throw BackendError(MIC_UNAVAILABLE, e.message ?: "the microphone is unavailable")
        }
        if (pcm.isEmpty()) return null

        val request = SttRequest(
            audio_b64 = Base64.getEncoder().encodeToString(WavEncoder.encodePcm16Mono(pcm)),
            mime = WAV_MIME,
            hint_language = null,
        )
        val reply = backend.stt(request).getOrElse { e ->
            throw if (e is BackendError || e is CancellationException) e else BackendError(BackendError.NETWORK, e.toString())
        }
        val text = reply.text.trim()
        if (text.isEmpty()) return null
        return Heard(text, reply.language, reply.confidence.toFloat(), rawLanguage = reply.raw_language)
    }

    companion object {
        /** The BackendError code for a microphone that cannot record (no permission, or another app holds it). */
        const val MIC_UNAVAILABLE = "mic_unavailable"

        const val WAV_MIME = "audio/wav"

        /** /stt takes at most 1.5 MB of audio; 45 s of 16 kHz 16-bit mono WAV is 1.44 MB. */
        const val MAX_UPLOAD_MS = 45_000L
    }
}
