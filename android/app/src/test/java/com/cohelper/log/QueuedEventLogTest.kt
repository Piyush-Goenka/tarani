package com.cohelper.log

import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogActionResponse
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.Risk
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError
import com.cohelper.fakes.FakeBackendClient
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeIdSource
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * QueuedEventLog under virtual time. Every log runs its workers on runTest's backgroundScope, which
 * is cancelled when the test ends (the workers wait for new events forever).
 *
 * Time is driven with runCurrent() and advanceTimeBy(), never advanceUntilIdle(): advanceUntilIdle()
 * stops as soon as only backgroundScope work is left, so it would not run the workers at all. And
 * advanceTimeBy(n) stops just before tasks due at exactly n, so runCurrent() follows it to run a
 * retry that is due at that moment.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QueuedEventLogTest {

    private val factory = EventFactory(FakeClock(), FakeIdSource())
    private val e1 = step("Uber opened")
    private val e2 = step("Drop set to Hanuman Mandir")
    private val e3 = step("Cash selected")

    private val backend = FakeBackendClient()
    private val store = MemoryStore()
    private val history = LocalHistory()
    private val warnings = mutableListOf<String>()

    private fun step(summary: String): LogEvent =
        factory.event("task-1", EventKind.TASK_STEP, Risk.NONE, summary, null, Lang.HI)

    private fun failure(): Result<LogActionResponse> =
        Result.failure(BackendError(BackendError.NETWORK, "offline"))

    private fun success(seq: Int, duplicate: Boolean = false): Result<LogActionResponse> =
        Result.success(LogActionResponse(seq, seq.toString(16).padStart(64, '0'), alerted = false, duplicate = duplicate))

    private suspend fun TestScope.startedLog(
        backend: BackendClient = this@QueuedEventLogTest.backend,
        backoffMs: List<Long> = QueuedEventLog.DEFAULT_BACKOFF_MS,
        parked: EventQueueStore? = null,
    ): QueuedEventLog =
        QueuedEventLog(backgroundScope, backend, store, history, backoffMs, parkedStore = parked, warn = { warnings += it })
            .also { it.start() }

    @Test
    fun flushesInOrder() = runTest {
        val log = startedLog()
        log.append(e1)
        log.append(e2)
        runCurrent()
        assertEquals(listOf(e1, e2), backend.loggedEvents)
        assertEquals(0, log.pending.value)
        assertEquals(emptyList(), store.events) // the emptied queue is saved too
        assertEquals(listOf(e1, e2), history.events.value)
    }

    @Test
    fun retriesWithBackoffOnFailure() = runTest {
        backend.logReplies += listOf(failure(), failure(), success(seq = 1))
        val log = startedLog()
        log.append(e1)
        advanceTimeBy(1_999)
        assertEquals(1, backend.logCalls)
        assertEquals(1, log.pending.value)
        advanceTimeBy(1); runCurrent() // 2 s after the first failure
        assertEquals(2, backend.logCalls)
        advanceTimeBy(3_999); runCurrent()
        assertEquals(2, backend.logCalls) // the second wait is 4 s
        advanceTimeBy(1); runCurrent()
        assertEquals(3, backend.logCalls)
        assertEquals(0, log.pending.value)
        assertEquals(listOf<Any>(e1, e1, e1), backend.requests) // the same event every time
    }

    @Test
    fun queueSurvivesRestartAndFlushesInOrder() = runTest {
        // First run: the network is down, so both events wait in the saved queue.
        val firstRun = Job(backgroundScope.coroutineContext.job)
        val downBackend = FakeBackendClient().apply { down = true }
        val first = QueuedEventLog(backgroundScope + firstRun, downBackend, store, LocalHistory())
        first.start()
        first.append(e1)
        first.append(e2)
        runCurrent()
        firstRun.cancel() // the app process dies
        assertEquals(listOf(e1, e2), store.events)

        // Second run: a new log over the same store, with the network back.
        val upBackend = FakeBackendClient()
        val secondHistory = LocalHistory()
        val second = QueuedEventLog(backgroundScope, upBackend, store, secondHistory)
        second.start()
        runCurrent()
        assertEquals(listOf(e1.event_id, e2.event_id), upBackend.loggedEvents.map { it.event_id })
        assertEquals(0, second.pending.value)
        assertEquals(emptyList(), store.events)
        assertEquals(listOf(e1, e2), secondHistory.events.value) // the parent still sees them
    }

    @Test
    fun duplicateResponseCountsAsDelivered() = runTest {
        // The server already holds this event_id: an earlier send arrived but its reply was lost.
        backend.logReplies += success(seq = 7, duplicate = true)
        val log = startedLog()
        log.append(e1)
        advanceTimeBy(120_000); runCurrent()
        assertEquals(1, backend.logCalls) // no retry
        assertEquals(0, log.pending.value)
        assertEquals(emptyList(), store.events)
    }

    @Test
    fun appendNeverThrowsWhenStoreFails() = runTest {
        store.failSaves = true
        backend.down = true
        val log = startedLog()
        log.append(e1) // returns normally
        runCurrent() // the save throws inside the log
        assertTrue(store.saveAttempts > 0)
        assertEquals(1, log.pending.value)
        assertEquals(listOf(e1), history.events.value)

        backend.down = false // still in memory, so it is still delivered
        advanceTimeBy(2_000); runCurrent()
        assertEquals(listOf(e1), backend.loggedEvents)
        assertEquals(0, log.pending.value)
    }

    @Test
    fun laterEventsWaitBehindAFailingOne() = runTest {
        backend.logReplies += listOf(failure(), failure())
        val log = startedLog()
        log.append(e1)
        runCurrent()
        log.append(e2)
        log.append(e3)
        advanceTimeBy(6_000); runCurrent() // the 2 s and 4 s waits
        assertEquals(listOf<Any>(e1, e1, e1, e2, e3), backend.requests)
        assertEquals(listOf(e1, e2, e3), backend.loggedEvents)
    }

    @Test
    fun backoffStaysAtTheLastStep() = runTest {
        backend.logReplies += List(4) { failure() }
        val log = startedLog(backoffMs = listOf(100, 300))
        log.append(e1)
        runCurrent() // call 1 at 0 ms
        advanceTimeBy(100); runCurrent() // call 2 at 100 ms
        advanceTimeBy(300); runCurrent() // call 3 at 400 ms
        advanceTimeBy(299); runCurrent()
        assertEquals(3, backend.logCalls) // the wait stays at 300 ms
        advanceTimeBy(1); runCurrent() // call 4 at 700 ms
        assertEquals(4, backend.logCalls)
        advanceTimeBy(300); runCurrent() // call 5 at 1000 ms succeeds
        assertEquals(listOf(e1), backend.loggedEvents)
    }

    @Test
    fun badRequestIsParkedAndTheQueueMovesOn() = runTest {
        // A permanent 400: the server's schema check refuses the event, so a retry can never succeed.
        val parked = MemoryStore()
        backend.logReplies += Result.failure(BackendError("bad_request", "/summary_en must NOT have more than 200 characters"))
        val log = startedLog(parked = parked)
        log.append(e1)
        log.append(e2)
        runCurrent()
        assertEquals(listOf<Any>(e1, e2), backend.requests) // e1 is sent once and never retried
        assertEquals(listOf(e2), backend.loggedEvents)
        assertEquals(listOf(e1), parked.events)
        assertEquals(emptyList(), store.events)
        assertEquals(0, log.pending.value)
        assertEquals(listOf(e1, e2), history.events.value) // the parent still sees it
        assertTrue(warnings.any { e1.event_id in it }, "warnings: $warnings")
    }

    @Test
    fun eventsAppendedBeforeStartGoAfterTheSavedQueue() = runTest {
        store.events = listOf(e1) // saved by the previous run
        val log = QueuedEventLog(backgroundScope, backend, store, history)
        log.append(e2) // logged while the saved queue is still loading
        log.start()
        runCurrent()
        assertEquals(listOf(e1, e2), backend.loggedEvents)
        assertEquals(listOf(e1, e2), history.events.value)
    }

    @Test
    fun aThrowingBackendIsRetriedLikeAFailure() = runTest {
        val throwsOnce = object : BackendClient by backend {
            var threw = false
            override suspend fun log(event: LogEvent): Result<LogActionResponse> {
                if (!threw) {
                    threw = true
                    throw IllegalStateException("bug in the client")
                }
                return backend.log(event)
            }
        }
        val log = startedLog(backend = throwsOnce)
        log.append(e1)
        advanceTimeBy(2_000); runCurrent()
        assertEquals(listOf(e1), backend.loggedEvents)
        assertEquals(0, log.pending.value)
    }

    @Test
    fun flushNowEndsTheBackoffWait() = runTest {
        backend.logReplies += failure()
        val log = startedLog()
        log.append(e1)
        runCurrent() // the first send fails and the log waits 2 s
        log.flushNow() // for example, the phone is back online
        runCurrent()
        assertEquals(listOf(e1), backend.loggedEvents)
        assertEquals(0L, currentTime)
    }

    @Test
    fun startCarriesOnWhenTheSavedQueueCannotBeRead() = runTest {
        store.failLoads = true
        val log = startedLog() // must not throw
        log.append(e1)
        runCurrent()
        assertEquals(listOf(e1), backend.loggedEvents)
        assertTrue(warnings.isNotEmpty())
    }
}

/** An in-memory [EventQueueStore]. [failSaves] and [failLoads] make it throw like a full or broken disk. */
private class MemoryStore : EventQueueStore {
    var events: List<LogEvent> = emptyList()
    var failSaves = false
    var failLoads = false
    var saveAttempts = 0

    override suspend fun load(): List<LogEvent> {
        if (failLoads) throw IOException("unreadable")
        return events
    }

    override suspend fun save(events: List<LogEvent>) {
        saveAttempts++
        if (failSaves) throw IOException("disk full")
        this.events = events.toList()
    }
}
