package com.cohelper.flows

import com.cohelper.AppGraph
import com.cohelper.core.model.Intent
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.flows.grocery.GroceryModule
import com.cohelper.flows.scam.ScamModule
import com.cohelper.flows.transit.TransitModule
import com.cohelper.flows.uber.UberModule

/**
 * Aggregates the scripted flow modules. Each flow card edits only its own module; [executors] picks up
 * every flow whose `executor` is set, so the router (ConversationModule) needs no change per flow.
 */
class FlowsModule(private val graph: AppGraph) {
    val uber = UberModule(graph)
    val grocery = GroceryModule(graph)
    val transit = TransitModule(graph)
    val scam = ScamModule(graph)

    /** The flow registry: intent to scripted executor, for each flow that has one. */
    val executors: Map<Intent, TaskExecutor> by lazy {
        buildMap {
            uber.executor?.let { put(Intent.RIDE, it) }
            grocery.executor?.let { put(Intent.GROCERY, it) }
            transit.executor?.let { put(Intent.ROUTE, it) }
            scam.executor?.let { put(Intent.SCAM_CHECK, it) }
        }
    }

    /** The flow modules list their own debug actions; AppGraph shows them under each flow's name. */
    val debugActions: List<DebugAction> = emptyList()
}
