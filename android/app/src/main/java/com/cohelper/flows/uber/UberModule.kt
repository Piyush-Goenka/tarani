package com.cohelper.flows.uber

import com.cohelper.AppGraph
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskExecutor

/** The scripted Uber ride flow (CH-18): the executor for the RIDE intent, null until then. */
class UberModule(private val graph: AppGraph) {
    val executor: TaskExecutor? = null

    val debugActions: List<DebugAction> = emptyList()
}
