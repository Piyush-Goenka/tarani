package com.cohelper.flows.grocery

import com.cohelper.AppGraph
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskExecutor

/** The grocery flow with Cash on Delivery (CH-19): the executor for the GROCERY intent, null until then. */
class GroceryModule(private val graph: AppGraph) {
    val executor: TaskExecutor? = null

    val debugActions: List<DebugAction> = emptyList()
}
