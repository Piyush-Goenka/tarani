package com.cohelper.voice.capture

import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SilenceDetectorTest {

    @Test
    fun zerosAreSilent() {
        assertEquals(0.0, SilenceDetector.rms(ShortArray(1_600)))
        assertTrue(SilenceDetector.isSilent(ShortArray(1_600)))
    }

    @Test
    fun sineAt3000IsNotSilent() {
        val sine = ShortArray(1_600) { (3000 * sin(2 * PI * 440 * it / 16_000)).roundToInt().toShort() }
        assertEquals(3000 / sqrt(2.0), SilenceDetector.rms(sine), 5.0)
        assertFalse(SilenceDetector.isSilent(sine))
    }

    @Test
    fun emptyFrameIsSilentNotNaN() {
        assertEquals(0.0, SilenceDetector.rms(ShortArray(0)))
        assertTrue(SilenceDetector.isSilent(ShortArray(0)))
    }
}
