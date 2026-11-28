package com.cohelper.agent

import com.cohelper.AppGraph
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskExecutor

/**
 * The Level 0 agent loop (CH-17). [agentLoop] is null until then; the router uses it as the fallback
 * for ride, grocery, route and form when it is set.
 */
class AgentModule(private val graph: AppGraph) {
    val agentLoop: TaskExecutor? by lazy { null }

    val debugActions: List<DebugAction> = emptyList()
}
