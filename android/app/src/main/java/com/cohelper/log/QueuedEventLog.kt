package com.cohelper.log

import com.cohelper.core.model.LogEvent
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.EventLog
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The app's [EventLog] (CH-24): every event reaches /log-action in order and is stored once, even on a
 * flaky network and across app restarts (Review Focus 3).
 *
 * - [append] never blocks and never throws. It adds the event to [history] and to the in-memory queue,
 *   then wakes two workers on [scope]: the saver, which writes the whole queue to [store] (after a burst
 *   of appends only the newest state is written), and the flusher.
 * - The flusher sends one event at a time, oldest first, until the queue is empty. A reply removes the
 *   event, including `duplicate: true`: the server already holds that event_id, because an earlier send
 *   arrived but its reply was lost. A failure waits `backoffMs[min(attempt, last)]` and retries the same
 *   event, so later events wait behind it and nothing is reordered.
 * - Permanent 400 policy: BackendError("bad_request") means the server's schema check refused the event.
 *   A retry can never pass and would hold up every later event, so the event is parked: reported through
 *   [warn], copied to [parkedStore] (the newest [PARKED_CAPACITY]), and removed from the queue. It stays
 *   in [history], so the parent still sees it. Every other failure is retried forever: no network,
 *   timeouts, 5xx, 429, a reply that does not decode, and "unauthorized" or "not_configured" before the
 *   phone is paired or the backend is set up.
 * - [start] loads the saved queue and puts it before anything appended earlier in this process. An event
 *   delivered just before the app died is sent again and answered as a duplicate.
 */
class QueuedEventLog(
    private val scope: CoroutineScope,
    private val backend: BackendClient,
    private val store: EventQueueStore,
    private val history: LocalHistory,
    private val backoffMs: List<Long> = DEFAULT_BACKOFF_MS,
    private val parkedStore: EventQueueStore? = null,
    private val warn: (String) -> Unit = {},
) : EventLog {

    init {
        require(backoffMs.isNotEmpty() && backoffMs.all { it >= 0 }) { "backoffMs needs at least one wait and no negative ones" }
    }

    private val lock = Any()
    private val queue = ArrayList<LogEvent>() // guarded by lock
    private val pendingCount = MutableStateFlow(0)
    private val started = AtomicBoolean(false)

    // Wake-ups for the workers. CONFLATED: a burst of signals wakes a worker once, and trySend never blocks.
    private val queueChanged = Channel<Unit>(Channel.CONFLATED) // to the saver
    private val eventAdded = Channel<Unit>(Channel.CONFLATED) // to the flusher, when it is idle
    private val retryNow = Channel<Unit>(Channel.CONFLATED) // to the flusher, during a backoff wait

    /** Events the server does not hold yet, including the one being sent. */
    val pending: StateFlow<Int> = pendingCount.asStateFlow()

    /** Loads the saved queue and starts sending. Later calls return at once. Never throws (except cancellation). */
    suspend fun start() {
        if (!started.compareAndSet(false, true)) return
        val saved = try {
            store.load()
        } catch (e: CancellationException) {
            started.set(false)
            throw e
        } catch (e: Exception) {
            report("the saved queue could not be read, so it starts empty", e)
            emptyList()
        }
        history.restore(saved)
        synchronized(lock) {
            val savedIds = saved.mapTo(HashSet()) { it.event_id }
            val appendedEarlier = queue.filter { it.event_id !in savedIds }
            queue.clear()
            queue.addAll(saved.distinctBy { it.event_id })
            queue.addAll(appendedEarlier)
            pendingCount.value = queue.size
        }
        scope.launch { saveLoop() }
        scope.launch { flushLoop() }
    }

    override fun append(event: LogEvent) {
        try {
            history.add(event)
            synchronized(lock) {
                if (queue.none { it.event_id == event.event_id }) queue.add(event)
                pendingCount.value = queue.size
            }
            queueChanged.trySend(Unit)
            eventAdded.trySend(Unit)
        } catch (e: Exception) {
            report("append failed for event ${event.event_id}", e)
        }
    }

    /** Ends a backoff wait and retries at once, for example when the phone is back online. */
    fun flushNow() {
        retryNow.trySend(Unit)
    }

    private suspend fun saveLoop() {
        while (true) {
            queueChanged.receive()
            val snapshot = synchronized(lock) { queue.toList() }
            try {
                store.save(snapshot)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report("the queue (${snapshot.size} events) could not be saved and is kept in memory", e)
            }
        }
    }

    private suspend fun flushLoop() {
        var step = 0 // index into backoffMs for the next failure
        while (true) {
            val head = synchronized(lock) { queue.firstOrNull() }
            if (head == null) {
                eventAdded.receive()
                continue
            }
            retryNow.tryReceive() // a retry request from before this send is answered by the send itself
            val failure = send(head)
            when {
                failure == null -> {
                    remove(head)
                    step = 0
                }
                failure.isPermanent() -> {
                    park(head, failure)
                    step = 0
                }
                else -> {
                    val waitMs = backoffMs[step]
                    step = minOf(step + 1, backoffMs.lastIndex)
                    report("event ${head.event_id} not sent yet, retrying in $waitMs ms", failure)
                    withTimeoutOrNull(waitMs) { retryNow.receive() }
                }
            }
        }
    }

    /** Null when the server holds the event now (stored, or a duplicate); otherwise why it failed. */
    private suspend fun send(event: LogEvent): Throwable? =
        try {
            backend.log(event).exceptionOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e
        }

    private fun Throwable.isPermanent(): Boolean = this is BackendError && code == BAD_REQUEST

    private suspend fun park(event: LogEvent, failure: Throwable) {
        report("event ${event.event_id} (${event.kind.code}) was refused as malformed; parked, not retried", failure)
        parkedStore?.let { parked ->
            try {
                parked.save((parked.load().filter { it.event_id != event.event_id } + event).takeLast(PARKED_CAPACITY))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report("event ${event.event_id} could not be parked", e)
            }
        }
        remove(event)
    }

    private fun remove(event: LogEvent) {
        synchronized(lock) {
            val index = queue.indexOfFirst { it.event_id == event.event_id }
            if (index >= 0) queue.removeAt(index)
            pendingCount.value = queue.size
        }
        queueChanged.trySend(Unit)
    }

    /** Reporting must never break logging. */
    private fun report(message: String, error: Throwable? = null) {
        try {
            warn(if (error == null) message else "$message: $error")
        } catch (e: Exception) {
            // Nothing more to do: the event itself is safe in the queue.
        }
    }

    companion object {
        /** The waits between retries of one event: 2 s doubling to 32 s, then once a minute. */
        val DEFAULT_BACKOFF_MS: List<Long> = listOf(2_000, 4_000, 8_000, 16_000, 32_000, 60_000)

        /** How many refused events [parkedStore] keeps, newest last. */
        const val PARKED_CAPACITY = 100

        /** The ErrorBody code for a request that breaks the contract schema (HTTP 400): permanent. */
        const val BAD_REQUEST = "bad_request"
    }
}
