package com.cohelper.voice.capture

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Wraps raw 16-bit mono PCM in a canonical 44-byte WAV header: the "audio/wav" body /stt accepts. */
object WavEncoder {

    private const val HEADER_BYTES = 44
    private const val BYTES_PER_SAMPLE = 2

    fun encodePcm16Mono(pcm: ShortArray, sampleRate: Int = CAPTURE_SAMPLE_RATE): ByteArray {
        val dataBytes = pcm.size * BYTES_PER_SAMPLE
        val wav = ByteBuffer.allocate(HEADER_BYTES + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        wav.put(ascii("RIFF")).putInt(HEADER_BYTES - 8 + dataBytes).put(ascii("WAVE"))
        wav.put(ascii("fmt ")).putInt(16) // size of the fmt chunk below
            .putShort(1) // PCM
            .putShort(1) // mono
            .putInt(sampleRate)
            .putInt(sampleRate * BYTES_PER_SAMPLE) // byte rate
            .putShort(BYTES_PER_SAMPLE.toShort()) // block align
            .putShort(16) // bits per sample
        wav.put(ascii("data")).putInt(dataBytes)
        wav.asShortBuffer().put(pcm) // the view starts after the header and keeps little-endian order
        return wav.array()
    }

    private fun ascii(tag: String): ByteArray = tag.toByteArray(Charsets.US_ASCII)
}
