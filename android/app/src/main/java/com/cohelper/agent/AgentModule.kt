package com.cohelper.agent

import com.cohelper.AppGraph
import com.cohelper.core.model.Intent
import com.cohelper.core.model.RideSlots
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor

/**
 * The Level 0 agent loop (CH-17), built from the graph's ports. The router uses [agentLoop] as the
 * fallback for ride, grocery, route and form (CH-50), and for every ride when the "Use AI agent for
 * rides" setting is on (CH-54).
 *
 * - Every model action goes through the rules module's guarded executor over the accessibility
 *   executor, so the money and consent rules apply in code (CH-16).
 * - A confirm_consequential step asks the rules module's consent gate, the same double confirmation
 *   the scripted flows use.
 * - An ask_user question is shown and spoken, then heard once through voice capture ([AgentLoop.spokenAsk]).
 * - The saved places are read from the settings when each task starts.
 */
class AgentModule(private val graph: AppGraph) {

    val agentLoop: TaskExecutor? by lazy {
        AgentLoop(
            reader = graph.a11y.screenReader,
            backend = graph.net.backend,
            guarded = graph.rules.guardedExecutor(graph.a11y.executor),
            consent = graph.rules.consent,
            ask = AgentLoop.spokenAsk(graph.voiceCapture.speechInput, graph.voiceOutput.speechOutput, graph.a11y.overlay),
            overlay = graph.a11y.overlay,
            speech = graph.voiceOutput.speechOutput,
            log = graph.log.eventLog,
            events = graph.events,
            phrases = graph.phrases,
            savedPlaces = { graph.settings.settings.value.savedPlaces },
        )
    }

    val debugActions: List<DebugAction> = listOf(
        DebugAction("Agent practice ride to first saved place") { practiceRide() },
    )

    /**
     * An auto ride to the first saved place, driven by the agent alone, without the conversation, and
     * always in rehearsal mode, so it stops one tap before the request. For checking the loop on a phone.
     */
    private suspend fun practiceRide(): String {
        val settings = graph.settings.settings.value
        val place = settings.savedPlaces.firstOrNull() ?: return "No saved place yet. Add one in setup first."
        val loop = agentLoop ?: return "The agent loop is not available."
        val task = TaskContext(
            taskId = graph.ids.next(),
            intent = Intent.RIDE,
            slots = encodeSlots(RideSlots(place_label = place.label, destination_query = place.label, ride_type = "auto")),
            lang = settings.homeLanguage,
            rehearsal = true,
            spendingCapInr = settings.spendingCapInr,
        )
        val outcome = loop.run(task)
        return "Goal: ${GoalWriter.goal(task, settings.savedPlaces)}\nOutcome: $outcome"
    }
}
