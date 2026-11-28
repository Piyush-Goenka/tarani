package com.cohelper.flows.scam

import com.cohelper.AppGraph
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskExecutor

/**
 * The scam check (CH-21): the executor for the SCAM_CHECK intent, null until then. CH-21 also adds
 * `shareHandler` here for ShareReceiverActivity.
 */
class ScamModule(private val graph: AppGraph) {
    val executor: TaskExecutor? = null

    val debugActions: List<DebugAction> = emptyList()
}
