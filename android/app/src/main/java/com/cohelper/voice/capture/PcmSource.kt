package com.cohelper.voice.capture

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.IOException
import kotlin.math.max

/** The one capture format in this package: 16 kHz, mono, 16-bit PCM, the format /stt receives. */
const val CAPTURE_SAMPLE_RATE = 16_000

/** A stream of 16 kHz mono 16-bit samples: the phone's microphone, or a script in tests. */
interface PcmSource {
    /** Opens the source. Throws [MicUnavailableException] when the microphone cannot be opened. */
    fun start()

    /**
     * Blocks until [buffer] is full, then returns the number of samples written to it: 0 when the source
     * has ended, negative (an AudioRecord error code) when it failed.
     */
    fun read(buffer: ShortArray): Int

    /** Releases the source. Safe to call more than once. */
    fun stop()
}

/** The microphone cannot record: RECORD_AUDIO is not granted, another app holds it, or it failed mid-recording. */
class MicUnavailableException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * The phone's microphone through [AudioRecord]: the VOICE_RECOGNITION source, 16 kHz, mono, 16-bit PCM.
 * Each [start] opens a new AudioRecord and each [stop] releases it, so the microphone is free (and the
 * privacy indicator off) between recordings. Use one instance from one coroutine at a time.
 */
class AudioRecordSource : PcmSource {

    private var record: AudioRecord? = null

    // The caller holds RECORD_AUDIO (setup asks for it, and VoiceSessionService checks it). Without the
    // permission the AudioRecord does not initialize, and this throws MicUnavailableException.
    @SuppressLint("MissingPermission")
    override fun start() {
        stop()
        val minBytes = AudioRecord.getMinBufferSize(CAPTURE_SAMPLE_RATE, CHANNEL, ENCODING)
        if (minBytes <= 0) throw MicUnavailableException("this phone cannot record 16 kHz mono (getMinBufferSize: $minBytes)")
        val opened = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, CAPTURE_SAMPLE_RATE, CHANNEL, ENCODING, max(minBytes, BUFFER_BYTES))
        } catch (e: RuntimeException) {
            throw MicUnavailableException("could not open the microphone: ${e.message}", e)
        }
        if (opened.state != AudioRecord.STATE_INITIALIZED) {
            opened.release()
            throw MicUnavailableException("the microphone did not initialize (is RECORD_AUDIO granted?)")
        }
        try {
            opened.startRecording()
        } catch (e: IllegalStateException) {
            opened.release()
            throw MicUnavailableException("the microphone did not start: ${e.message}", e)
        }
        if (opened.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            opened.release()
            throw MicUnavailableException("the microphone is busy (another app may be recording)")
        }
        record = opened
    }

    override fun read(buffer: ShortArray): Int =
        record?.read(buffer, 0, buffer.size) ?: AudioRecord.ERROR_INVALID_OPERATION

    override fun stop() {
        val opened = record ?: return
        record = null
        try {
            opened.stop()
        } catch (e: IllegalStateException) {
            // Already stopped: releasing below is all that is left to do.
        } finally {
            opened.release()
        }
    }

    private companion object {
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

        /** One second of audio, so a reader that falls behind for a moment loses nothing. */
        const val BUFFER_BYTES = CAPTURE_SAMPLE_RATE * 2
    }
}
