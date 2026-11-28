package com.cohelper.conversation

import com.cohelper.AppGraph
import com.cohelper.core.noop.NoopTaskRouter
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskRouter

/**
 * The conversation controller and its router (CH-15). CH-15 adds `controller` here; CH-50 points
 * [router] at `MapTaskRouter(graph.flows.executors + reminder entries, graph.agent.agentLoop)`.
 */
class ConversationModule(private val graph: AppGraph) {
    val router: TaskRouter by lazy { NoopTaskRouter }

    val debugActions: List<DebugAction> = emptyList()
}
