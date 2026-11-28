package com.cohelper.flows.transit

import com.cohelper.AppGraph
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskExecutor

/** The Google Maps transit flow (CH-20): the executor for the ROUTE intent, null until then. */
class TransitModule(private val graph: AppGraph) {
    val executor: TaskExecutor? = null

    val debugActions: List<DebugAction> = emptyList()
}
