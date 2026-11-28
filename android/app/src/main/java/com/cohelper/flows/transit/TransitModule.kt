package com.cohelper.flows.transit

import com.cohelper.AppGraph
import com.cohelper.core.model.Intent
import com.cohelper.core.model.RouteSlots
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor

/**
 * The Google Maps transit flow (CH-20): [executor] runs the ROUTE intent. It reads the screen, opens the
 * Maps link and clears the overlay through the accessibility lane, with the link passing through the
 * rules (CH-16), so it works once those are wired. Until then the screen reads as null and the flow ends
 * with SERVICE_OFF.
 */
class TransitModule(private val graph: AppGraph) {

    private val flow: TransitRouteFlow by lazy {
        TransitRouteFlow(
            reader = graph.a11y.screenReader,
            guarded = graph.rules.guardedExecutor(graph.a11y.executor),
            phrases = graph.phrases,
            overlay = graph.a11y.overlay,
        )
    }

    val executor: TaskExecutor? get() = flow

    val debugActions: List<DebugAction> = listOf(
        // A fixed origin keeps Delhi metro routes on screen wherever the phone is.
        DebugAction("Open metro route to Rajiv Chowk in Maps") {
            val settings = graph.settings.settings.value
            val task = TaskContext(
                taskId = graph.ids.next(),
                intent = Intent.ROUTE,
                slots = encodeSlots(RouteSlots("New Delhi Railway Station", "Rajiv Chowk", "transit")),
                lang = settings.homeLanguage,
                rehearsal = settings.rehearsalMode,
                spendingCapInr = settings.spendingCapInr,
            )
            flow.run(task).toString()
        },
    )
}
