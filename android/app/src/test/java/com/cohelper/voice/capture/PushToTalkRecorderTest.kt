package com.cohelper.voice.capture

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PushToTalkRecorderTest {

    @Test
    fun stopsAfterTrailingSilence() = runTest {
        assertEquals(16_000 + 40_000, recorder(speech(1_000) + silence(3_000)).record().size)
    }

    @Test
    fun capsAtMaxMs() = runTest {
        assertEquals(480_000, recorder(speech(40_000)).record(maxMs = 30_000).size)
    }

    @Test
    fun stopSignalEndsImmediately() = runTest {
        assertTrue(recorder(speech(10_000)).record(stop = flowAfter(500)).size in 1..9_600)
    }

    @Test
    fun silenceOnlyReturnsEmpty() = runTest {
        assertEquals(0, recorder(silence(10_000)).record().size)
    }

    @Test
    fun stopBeforeAnySpeechReturnsEmpty() = runTest {
        assertEquals(0, recorder(silence(5_000) + speech(5_000)).record(stop = flowAfter(1_000)).size)
    }

    @Test
    fun releasesTheMicOnEveryPath() = runTest {
        val finished = ScriptedPcmSource(speech(1_000))
        recorder(finished).record()

        val cancelled = ScriptedPcmSource(speech(10_000))
        val job = launch { recorder(cancelled).record() }
        delay(500) // virtual time: the recording is mid-way when it is cancelled
        job.cancelAndJoin()

        assertEquals(1 to 1, finished.starts to finished.stops)
        assertEquals(1 to 1, cancelled.starts to cancelled.stops)
    }

    @Test
    fun overlappingRecordingsTakeTurnsOnTheMic() = runTest {
        val mic = ScriptedPcmSource(speech(1_000) + silence(3_000) + speech(1_000))
        val shared = recorder(mic)
        val first = launch { shared.record() }
        val second = launch { shared.record() }
        first.join(); second.join()
        assertEquals(listOf("start", "stop", "start", "stop"), mic.calls)
    }
}
