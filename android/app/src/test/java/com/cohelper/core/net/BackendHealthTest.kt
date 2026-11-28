package com.cohelper.core.net

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** WindowedBackendHealth (CH-27): a network failure counts for a window, and a later success clears it. */
class BackendHealthTest {

    private val health = WindowedBackendHealth(windowMs = 60_000)

    @Test
    fun failureCountsWithinWindow() {
        assertFalse(health.networkRecentlyFailed(1_000), "nothing has failed yet")
        health.recordNetworkFailure(1_000)
        assertTrue(health.networkRecentlyFailed(1_000))
        assertTrue(health.networkRecentlyFailed(31_000))
        assertTrue(health.networkRecentlyFailed(60_999), "the last millisecond of the window")
    }

    @Test
    fun windowExpires() {
        health.recordNetworkFailure(1_000)
        assertFalse(health.networkRecentlyFailed(61_000), "60 s after the failure")
        assertFalse(health.networkRecentlyFailed(3_600_000))
        // A new failure starts a new window.
        health.recordNetworkFailure(70_000)
        assertTrue(health.networkRecentlyFailed(70_001))
        assertFalse(health.networkRecentlyFailed(130_000))
        // The window is a parameter; the default is one minute.
        val short = WindowedBackendHealth(windowMs = 5_000)
        short.recordNetworkFailure(0)
        assertTrue(short.networkRecentlyFailed(4_999))
        assertFalse(short.networkRecentlyFailed(5_000))
        assertEquals(60_000, WindowedBackendHealth.DEFAULT_WINDOW_MS)
    }

    @Test
    fun successClearsFailure() {
        health.recordNetworkFailure(1_000)
        health.recordSuccess(2_000)
        assertFalse(health.networkRecentlyFailed(2_000), "cleared at once, not when the window ends")
        assertFalse(health.networkRecentlyFailed(2_001))
        // A failure after the success counts again.
        health.recordNetworkFailure(3_000)
        assertTrue(health.networkRecentlyFailed(3_001))
        // A success in the same millisecond, recorded after the failure, clears it too.
        health.recordSuccess(3_000)
        assertFalse(health.networkRecentlyFailed(3_001))
    }

    // Beyond the card.

    @Test
    fun aSuccessFromBeforeTheFailureDoesNotClearIt() {
        // Two calls end at about the same time on different threads, and the one that succeeded at
        // 4.0 s records after the one that failed at 5.0 s. The network failed last, so that stands.
        health.recordNetworkFailure(5_000)
        health.recordSuccess(4_000)
        assertTrue(health.networkRecentlyFailed(5_001))
    }

    @Test
    fun aClockSetBackDoesNotKeepAFailureForever() {
        // The default clock is the wall clock, which the phone can set back.
        health.recordNetworkFailure(10_000_000)
        assertFalse(health.networkRecentlyFailed(5_000_000), "a failure stamped after now does not count")
        health.recordNetworkFailure(5_000_000)
        assertTrue(health.networkRecentlyFailed(5_000_001), "a new failure counts on the new clock")
    }

    @Test
    fun theWindowMustBePositive() {
        assertFailsWith<IllegalArgumentException> { WindowedBackendHealth(windowMs = 0) }
        assertFailsWith<IllegalArgumentException> { WindowedBackendHealth(windowMs = -1) }
    }

    @Test
    fun concurrentCallsNeverLoseALaterFailure() {
        // Two threads record successes stamped 0 to 999 ms while two others record failures stamped
        // 1,000 to 1,999 ms. Every failure is later than every success, so once any failure is in,
        // every read must say failed. A read-then-write race would let a success wipe out a failure
        // that arrived in between.
        val start = CountDownLatch(1)
        val failureIn = AtomicBoolean(false)
        val wrongReads = AtomicInteger()
        val errors = ConcurrentLinkedQueue<Throwable>()
        val workers = List(4) { worker ->
            thread(name = "health-$worker") {
                try {
                    start.await()
                    repeat(ROUNDS) { round ->
                        val offset = (round % 1_000).toLong()
                        if (worker % 2 == 0) {
                            health.recordSuccess(offset)
                        } else {
                            health.recordNetworkFailure(1_000 + offset)
                            failureIn.set(true)
                        }
                        if (failureIn.get() && !health.networkRecentlyFailed(2_000)) wrongReads.incrementAndGet()
                    }
                } catch (t: Throwable) {
                    errors += t
                }
            }
        }
        start.countDown()
        workers.forEach { it.join() }

        assertTrue(errors.isEmpty(), errors.toString())
        assertEquals(0, wrongReads.get(), "reads that missed a recorded failure")
        assertTrue(health.networkRecentlyFailed(2_000))
        health.recordSuccess(2_000)
        assertFalse(health.networkRecentlyFailed(2_000))
    }

    private companion object {
        const val ROUNDS = 50_000
    }
}
