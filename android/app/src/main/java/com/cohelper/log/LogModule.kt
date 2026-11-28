package com.cohelper.log

import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import com.cohelper.AppGraph
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.EventLog
import java.io.File
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The queued event log (CH-24). Every module logs through [eventLog]: a [QueuedEventLog] that saves its
 * queue to filesDir/event-queue.jsonl, sends each event to /log-action through `graph.net.backend`, and
 * keeps the events in [history] for the parent's log screen. Events the server refuses as malformed (a
 * permanent 400) are parked in filesDir/event-parked.jsonl instead of being retried.
 *
 * The init block starts the queue on [AppGraph.appScope] once the graph is built (CoHelperApp.onCreate
 * builds it), then retries at once whenever the phone gets a network back.
 */
class LogModule(private val graph: AppGraph) {

    /** A worker that fails is logged, never allowed to crash the parent's app. */
    private val workerFailure = CoroutineExceptionHandler { _, e -> Log.e(TAG, "event log worker stopped", e) }

    /** This phone's recent events, oldest first, for the log screen. */
    val history: LocalHistory by lazy { LocalHistory() }

    private val parked: EventQueueStore by lazy {
        FileEventQueueStore(File(graph.context.filesDir, PARKED_FILE), warn = ::warn)
    }

    /** The queue behind [eventLog], for its pending count and flushNow. */
    val queue: QueuedEventLog by lazy {
        QueuedEventLog(
            scope = CoroutineScope(graph.appScope.coroutineContext + Dispatchers.IO + workerFailure),
            backend = graph.net.backend,
            store = FileEventQueueStore(File(graph.context.filesDir, QUEUE_FILE), warn = ::warn),
            history = history,
            parkedStore = parked,
            warn = ::warn,
        )
    }

    /** Never blocks and never throws; events reach the family log in order, once each. */
    val eventLog: EventLog get() = queue

    val debugActions: List<DebugAction> = listOf(
        DebugAction("Show queue size") {
            val parkedEvents = parked.load()
            buildString {
                appendLine("waiting to send: ${queue.pending.value}")
                appendLine("parked (refused as malformed, not retried): ${parkedEvents.size}")
                parkedEvents.lastOrNull()?.let { appendLine("last parked: ${it.kind.code} at ${it.client_ts}") }
                appendLine("events held for the log screen: ${history.events.value.size}")
            }.trim()
        },
        DebugAction("Send queued events now") {
            queue.flushNow()
            "Retrying now. Waiting to send: ${queue.pending.value}"
        },
    )

    init {
        graph.appScope.launch {
            queue.start()
            retryWhenOnline()
        }
    }

    /** Ends any backoff wait when the phone gets a network again, so queued events go out at once. */
    private fun retryWhenOnline() {
        try {
            val connectivity = graph.context.getSystemService(ConnectivityManager::class.java) ?: return
            connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = queue.flushNow()
            })
        } catch (e: RuntimeException) {
            warn("no network callback, so retries wait out their backoff: $e")
        }
    }

    private fun warn(message: String) {
        Log.w(TAG, message)
    }

    private companion object {
        const val TAG = "CoHelperLog"
        const val QUEUE_FILE = "event-queue.jsonl"
        const val PARKED_FILE = "event-parked.jsonl"
    }
}
