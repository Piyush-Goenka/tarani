package com.cohelper.voice.capture

import kotlin.math.sqrt

/** Speech or silence, from a frame's loudness (root mean square of its 16-bit samples). */
object SilenceDetector {

    /**
     * The card's starting point. Tune it from real numbers: the debug "Test record 5 s" action shows the
     * RMS the phone's microphone produces for speech and for a quiet room.
     */
    const val DEFAULT_THRESHOLD = 500.0

    /** Root mean square of [frame]; 0 for an empty frame. */
    fun rms(frame: ShortArray): Double = rms(frame, frame.size)

    /** Root mean square of the first [length] samples of [frame]: a source may fill only part of a frame. */
    fun rms(frame: ShortArray, length: Int): Double {
        if (length <= 0) return 0.0
        var sumOfSquares = 0.0
        for (i in 0 until length) {
            val sample = frame[i].toDouble()
            sumOfSquares += sample * sample
        }
        return sqrt(sumOfSquares / length)
    }

    fun isSilent(frame: ShortArray, threshold: Double = DEFAULT_THRESHOLD): Boolean = rms(frame) < threshold
}
