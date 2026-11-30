package com.cohelper.core.net

import java.util.concurrent.CopyOnWriteArrayList

/**
 * A [BackendHealth] for tests that records the time of each report and never says the network failed,
 * so a CloudSpeechOutput built with it always tries the cloud. HttpBackendClient reports from
 * Dispatchers.IO threads, so the lists are thread-safe.
 */
class RecordingBackendHealth : BackendHealth {
    private val failureTimes = CopyOnWriteArrayList<Long>()
    private val successTimes = CopyOnWriteArrayList<Long>()

    /** The atMillis of each recordNetworkFailure, in order. */
    val failures: List<Long> get() = failureTimes.toList()

    /** The atMillis of each recordSuccess, in order. */
    val successes: List<Long> get() = successTimes.toList()

    override fun recordNetworkFailure(atMillis: Long) {
        failureTimes += atMillis
    }

    override fun recordSuccess(atMillis: Long) {
        successTimes += atMillis
    }

    override fun networkRecentlyFailed(nowMillis: Long): Boolean = false
}
