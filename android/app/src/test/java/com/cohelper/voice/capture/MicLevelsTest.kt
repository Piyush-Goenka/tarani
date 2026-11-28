package com.cohelper.voice.capture

import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The "Test record 5 s" device check reads these numbers off the debug notification. */
class MicLevelsTest {

    @Test
    fun countsLoudFramesAndReportsRms() {
        val mic = ScriptedPcmSource(silence(2_000) + speech(1_000))
        val levels = MicLevels.measure(mic, durationMs = 5_000)
        assertEquals(50, levels.frames); assertEquals(10, levels.loudFrames)
        assertEquals(3000 / sqrt(2.0), levels.maxRms, 5.0)
        assertFalse(levels.silent); assertTrue(levels.summary().startsWith("not silent"))
        assertEquals(1 to 1, mic.starts to mic.stops)
    }

    @Test
    fun silenceIsReportedSilent() {
        val levels = MicLevels.measure(ScriptedPcmSource(silence(5_000)), durationMs = 5_000)
        assertTrue(levels.silent); assertTrue(levels.summary().startsWith("SILENT"))
    }
}
