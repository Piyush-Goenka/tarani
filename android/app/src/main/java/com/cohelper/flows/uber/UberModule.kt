package com.cohelper.flows.uber

import com.cohelper.AppGraph
import com.cohelper.core.model.Intent
import com.cohelper.core.model.RideSlots
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.IdSource
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome

/**
 * The scripted Uber ride flow (CH-18): the executor for the RIDE intent, which FlowsModule registers.
 *
 * It reads and acts through the accessibility lane, behind the rules lane's guarded executor and consent
 * gate. Until CH-50 wires the voice into that gate, every question times out, so a ride always ends at the
 * read-back and is never requested.
 */
class UberModule(private val graph: AppGraph) {
    val executor: TaskExecutor? by lazy {
        UberRideFlow(
            reader = graph.a11y.screenReader,
            guarded = graph.rules.guardedExecutor(graph.a11y.executor),
            consent = graph.rules.consent,
            settings = graph.settings,
            phrases = graph.phrases,
            overlay = graph.a11y.overlay,
        )
    }

    val debugActions: List<DebugAction> = listOf(
        DebugAction("Uber rehearsal to first saved place") {
            val flow = executor ?: return@DebugAction "The Uber flow is not set up."
            rehearseRide(flow, graph.settings.settings.value, graph.ids)
        },
    )
}

/**
 * The debug action's run: a rehearsal ride (any type, so an auto when there is one) to the first saved place,
 * in the home language, and what came of it. Rehearsal is on whatever the setting says, so the debug screen
 * never requests a ride.
 */
internal suspend fun rehearseRide(flow: TaskExecutor, settings: AppSettings, ids: IdSource): String {
    val place = settings.savedPlaces.firstOrNull() ?: return "No saved places yet. Add one in setup, then try again."
    val task = TaskContext(
        taskId = ids.next(),
        intent = Intent.RIDE,
        slots = encodeSlots(RideSlots(place_label = place.label, destination_query = place.label, ride_type = "any")),
        lang = settings.homeLanguage,
        rehearsal = true,
        spendingCapInr = settings.spendingCapInr,
    )
    val result = when (val outcome = flow.run(task)) {
        is TaskOutcome.RehearsalComplete -> "rehearsal complete, stopped one tap before the request. ${outcome.sayParent}"
        is TaskOutcome.Done -> "done: ${outcome.summaryEn}"
        is TaskOutcome.Failed -> "failed (${outcome.reason}): ${outcome.sayParent}"
        TaskOutcome.Stopped -> "stopped"
    }
    return "Uber to ${place.label}: $result"
}
