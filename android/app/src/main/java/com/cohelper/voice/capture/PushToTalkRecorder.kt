package com.cohelper.voice.capture

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Records one push-to-talk utterance from [source], one [frameMs] frame at a time. A frame counts as
 * speech when its RMS reaches [silenceThreshold] (see [SilenceDetector]).
 *
 * The blocking reads run on [dispatcher]. Every limit is measured in audio time (samples read), and each
 * frame is paced against [timeSource]: the recorder waits only when the source runs ahead of real time.
 * A real microphone never does, because its reads block until the audio exists. A scripted source in a
 * test always does, which turns each frame into [frameMs] of virtual time.
 */
class PushToTalkRecorder(
    private val source: PcmSource,
    private val frameMs: Int = 100,
    private val silenceThreshold: Double = SilenceDetector.DEFAULT_THRESHOLD,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    init {
        require(frameMs > 0) { "frameMs must be positive, was $frameMs" }
    }

    /** One recording at a time: a listen cancelled mid-read still holds the source until that read returns. */
    private val turn = Mutex()

    /**
     * Records until the first of these:
     * - [trailingSilenceMs] of silence, once there has been at least [minSpeechMs] of speech in total;
     * - an emission of [stop] (the overlay's mic or stop button);
     * - [maxMs] of audio.
     *
     * Returns an empty array when no speech arrives within [noSpeechTimeoutMs], and also when the
     * recording ends before any speech, since there is nothing to transcribe. The source is stopped on
     * every path, cancellation included. Overlapping calls take turns. Throws [MicUnavailableException]
     * when the microphone fails.
     */
    suspend fun record(
        maxMs: Long = 30_000,
        minSpeechMs: Long = 600,
        trailingSilenceMs: Long = 2_500,
        noSpeechTimeoutMs: Long = 8_000,
        stop: Flow<Unit> = emptyFlow(),
    ): ShortArray = coroutineScope {
        val stopRequested = AtomicBoolean(false)
        val stopWatcher = launch { if (stop.firstOrNull() != null) stopRequested.set(true) }
        val limits = Limits(
            max = samplesIn(maxMs),
            minSpeech = samplesIn(minSpeechMs),
            trailingSilence = samplesIn(trailingSilenceMs),
            noSpeech = samplesIn(noSpeechTimeoutMs),
        )
        try {
            turn.withLock { withContext(dispatcher) { capture(limits, stopRequested) } }
        } finally {
            stopWatcher.cancel()
        }
    }

    /** The limits of one recording, in samples. */
    private class Limits(val max: Long, val minSpeech: Long, val trailingSilence: Long, val noSpeech: Long)

    private suspend fun capture(limits: Limits, stopRequested: AtomicBoolean): ShortArray {
        val frame = ShortArray(CAPTURE_SAMPLE_RATE / 1000 * frameMs)
        val frames = ArrayList<ShortArray>()
        var total = 0L
        var speech = 0L
        var silenceRun = 0L
        val startedAt = timeSource.markNow()
        source.start()
        try {
            while (!stopRequested.get()) {
                currentCoroutineContext().ensureActive()
                val read = source.read(frame)
                if (read < 0) throw MicUnavailableException("the microphone stopped delivering audio (error $read)")
                if (read == 0) break
                frames += frame.copyOf(read)
                total += read
                paceToRealTime(startedAt, total)
                if (SilenceDetector.rms(frame, read) < silenceThreshold) {
                    silenceRun += read
                } else {
                    speech += read
                    silenceRun = 0
                }
                if (total >= limits.max) break
                if (speech >= limits.minSpeech && silenceRun >= limits.trailingSilence) break
                if (speech == 0L && total >= limits.noSpeech) break
            }
        } finally {
            source.stop()
        }
        return if (speech == 0L) ShortArray(0) else join(frames, minOf(total, limits.max).toInt())
    }

    /** Waits until real time catches up with the audio read so far. */
    private suspend fun paceToRealTime(startedAt: TimeMark, samplesRead: Long) {
        val aheadMs = samplesRead * 1000 / CAPTURE_SAMPLE_RATE - startedAt.elapsedNow().inWholeMilliseconds
        if (aheadMs > 0) delay(aheadMs)
    }

    private fun samplesIn(ms: Long): Long =
        ms.coerceIn(0, Long.MAX_VALUE / CAPTURE_SAMPLE_RATE) * CAPTURE_SAMPLE_RATE / 1000

    /** The first [size] samples of [frames], in order. */
    private fun join(frames: List<ShortArray>, size: Int): ShortArray {
        val out = ShortArray(size)
        var at = 0
        for (f in frames) {
            val n = minOf(f.size, size - at)
            if (n <= 0) break
            f.copyInto(out, destinationOffset = at, startIndex = 0, endIndex = n)
            at += n
        }
        return out
    }
}
