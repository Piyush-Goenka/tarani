package com.cohelper.core.net

import java.util.concurrent.atomic.AtomicLong

/**
 * Whether the network to the backend failed a moment ago (CH-27, plan > Review Focus 3).
 *
 * HttpBackendClient reports how each call ended, and CloudSpeechOutput asks before it calls /tts.
 * Right after a network failure the cloud voice would most likely stall as well, so the phone's own
 * voice speaks at once, and the parent hears the network phrase within 20 s.
 *
 * Times are milliseconds on the reporter's clock (System.currentTimeMillis by default).
 */
interface BackendHealth {
    /** A call ended in BackendError("network"): an I/O failure, or no answer within its time limit. */
    fun recordNetworkFailure(atMillis: Long)

    /** A call got a 2xx answer, so the network works. */
    fun recordSuccess(atMillis: Long)

    /** True while a network failure is recent and no success has come since. */
    fun networkRecentlyFailed(nowMillis: Long): Boolean
}

/**
 * [BackendHealth] with a time window: a network failure counts for [windowMs] after it happened, and a
 * success from the same moment or later clears it at once. Safe to call from any thread.
 *
 * - The failure reported last is the one that counts.
 * - A success clears only a failure from its own moment or before. When two calls end together on
 *   different threads, a success stamped before a failure does not hide that failure.
 * - A failure stamped after `nowMillis` does not count, so a wall clock that was set back cannot keep
 *   the signal on for hours; the next failure counts on the new clock.
 */
class WindowedBackendHealth(private val windowMs: Long = DEFAULT_WINDOW_MS) : BackendHealth {

    init {
        require(windowMs > 0) { "windowMs must be positive, got $windowMs" }
    }

    /** When the network last failed, or [NONE] when no failure counts. */
    private val failedAt = AtomicLong(NONE)

    override fun recordNetworkFailure(atMillis: Long) {
        failedAt.set(atMillis)
    }

    override fun recordSuccess(atMillis: Long) {
        // Atomic, so a failure reported while this runs is never wiped out unseen.
        failedAt.updateAndGet { failure -> if (failure <= atMillis) NONE else failure }
    }

    override fun networkRecentlyFailed(nowMillis: Long): Boolean {
        val failure = failedAt.get()
        if (failure == NONE) return false
        val age = nowMillis - failure
        return age >= 0 && age < windowMs
    }

    companion object {
        /** One minute: the rest of a failed task stays on the phone's voice, and the cloud is tried again soon after. */
        const val DEFAULT_WINDOW_MS = 60_000L

        private const val NONE = Long.MIN_VALUE
    }
}

/**
 * The app-wide [BackendHealth]. HttpBackendClient and CloudSpeechOutput use it by default, so NetModule
 * and VoiceOutputModule share one signal without any wiring in AppGraph.
 */
object NetworkHealth : BackendHealth by WindowedBackendHealth()
