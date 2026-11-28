package com.cohelper.voice.capture

import kotlin.math.roundToInt

/**
 * How loud a short raw recording was, for the debug "Test record 5 s" check (CH-13 step 7): it shows
 * whether the microphone still hears the parent while another app is in front. A frame is loud when its
 * RMS reaches [threshold], the same rule [PushToTalkRecorder] uses for speech.
 */
data class MicLevels(
    val frames: Int,
    val loudFrames: Int,
    val maxRms: Double,
    val meanRms: Double,
    val threshold: Double,
) {
    /** No frame reached the threshold, so a recording like this would count as silence. */
    val silent: Boolean get() = loudFrames == 0

    /** One line for the debug notification and the debug screen. */
    fun summary(): String =
        "${if (silent) "SILENT" else "not silent"}: RMS max ${maxRms.roundToInt()}, mean ${meanRms.roundToInt()}, " +
            "$loudFrames of $frames frames at or above ${threshold.roundToInt()}"

    companion object {
        /** Reads [durationMs] of raw audio from [source]. The reads block, so call this on Dispatchers.IO. */
        fun measure(
            source: PcmSource,
            durationMs: Long = 5_000,
            frameMs: Int = 100,
            threshold: Double = SilenceDetector.DEFAULT_THRESHOLD,
        ): MicLevels {
            val frame = ShortArray(CAPTURE_SAMPLE_RATE / 1000 * frameMs)
            val wanted = durationMs / frameMs
            var frames = 0
            var loud = 0
            var max = 0.0
            var sum = 0.0
            source.start()
            try {
                while (frames < wanted) {
                    val read = source.read(frame)
                    if (read < 0) throw MicUnavailableException("the microphone stopped delivering audio (error $read)")
                    if (read == 0) break
                    val rms = SilenceDetector.rms(frame, read)
                    frames++
                    sum += rms
                    if (rms > max) max = rms
                    if (rms >= threshold) loud++
                }
            } finally {
                source.stop()
            }
            return MicLevels(frames, loud, max, if (frames == 0) 0.0 else sum / frames, threshold)
        }
    }
}
