package com.cohelper.voice.capture

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A microphone that plays a script: [samples] in order, then silence for ever, as a quiet room would.
 * Reads return at once; the recorder's pacing turns every frame into virtual time.
 */
class ScriptedPcmSource(private val samples: ShortArray) : PcmSource {
    /** "start" and "stop", in call order. */
    val calls = mutableListOf<String>()
    val starts: Int get() = calls.count { it == "start" }
    val stops: Int get() = calls.count { it == "stop" }
    private var position = 0

    override fun start() {
        calls += "start"
    }

    override fun read(buffer: ShortArray): Int {
        for (i in buffer.indices) buffer[i] = if (position < samples.size) samples[position++] else 0
        return buffer.size
    }

    override fun stop() {
        calls += "stop"
    }
}

private const val SAMPLES_PER_MS = 16

/** [ms] of a 440 Hz tone at amplitude 3000 (16 kHz): loud enough to count as speech. */
fun speech(ms: Int): ShortArray =
    ShortArray(ms * SAMPLES_PER_MS) { i -> (3000 * sin(2 * PI * 440 * i / 16_000)).roundToInt().toShort() }

/** [ms] of digital silence. */
fun silence(ms: Int): ShortArray = ShortArray(ms * SAMPLES_PER_MS)

/** Emits once after [ms] of virtual time, like a stop button pressed mid-recording. */
fun flowAfter(ms: Long): Flow<Unit> = flow {
    delay(ms)
    emit(Unit)
}

/** A recorder whose reads run on the test scheduler, so its pacing moves virtual time one frame at a time. */
fun TestScope.recorder(source: PcmSource): PushToTalkRecorder =
    PushToTalkRecorder(source, dispatcher = StandardTestDispatcher(testScheduler), timeSource = testScheduler.timeSource)

fun TestScope.recorder(samples: ShortArray): PushToTalkRecorder = recorder(ScriptedPcmSource(samples))
