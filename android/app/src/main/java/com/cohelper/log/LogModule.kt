package com.cohelper.log

import com.cohelper.AppGraph
import com.cohelper.core.noop.NoopEventLog
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.EventLog

/**
 * The queued event log (CH-24). CH-24 replaces [eventLog] with QueuedEventLog, adds `history`, and
 * starts the queue from this module's init block (AppGraph builds every module at app start).
 */
class LogModule(private val graph: AppGraph) {
    val eventLog: EventLog by lazy { NoopEventLog }

    val debugActions: List<DebugAction> = emptyList()
}
