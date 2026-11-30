package com.cohelper.voice.capture

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals

class WavEncoderTest {

    @Test
    fun headerIsCanonicalPcm16Mono() {
        val wav = WavEncoder.encodePcm16Mono(ShortArray(16_000))
        val b = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(wav, 0, 4)); assertEquals(36 + 32_000, b.getInt(4)); assertEquals("WAVE", String(wav, 8, 4))
        assertEquals(1, b.getShort(20).toInt()); assertEquals(1, b.getShort(22).toInt()); assertEquals(16_000, b.getInt(24))
        assertEquals(32_000, b.getInt(28)); assertEquals(2, b.getShort(32).toInt()); assertEquals(16, b.getShort(34).toInt())
        assertEquals("data", String(wav, 36, 4)); assertEquals(32_000, b.getInt(40)); assertEquals(44 + 32_000, wav.size)
    }

    @Test
    fun fmtChunkThenSamplesLowByteFirst() {
        val wav = WavEncoder.encodePcm16Mono(shortArrayOf(1, -2, Short.MAX_VALUE))
        val b = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("fmt ", String(wav, 12, 4)); assertEquals(16, b.getInt(16))
        assertEquals(44 + 6, wav.size); assertEquals(6, b.getInt(40))
        assertEquals(1, b.getShort(44).toInt()); assertEquals(-2, b.getShort(46).toInt()); assertEquals(Short.MAX_VALUE, b.getShort(48))
        assertEquals(1, wav[44].toInt()); assertEquals(0, wav[45].toInt())
    }
}
