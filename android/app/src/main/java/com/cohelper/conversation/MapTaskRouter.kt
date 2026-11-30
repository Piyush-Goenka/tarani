package com.cohelper.conversation

import com.cohelper.core.model.Intent
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskRouter

/**
 * The tasks carried out inside the parent's own apps through the accessibility service. Only these need the
 * service to be on, are always read back before they start, and may fall back to the agent loop.
 */
internal val APP_TASK_INTENTS: Set<Intent> = setOf(Intent.RIDE, Intent.GROCERY, Intent.ROUTE, Intent.FORM)

/**
 * The task router: the executor registered for an intent (a scripted flow, or the reminder handler), else
 * [fallback], the Level 0 agent loop, but only for ride, grocery, route and form. A scam check, a reminder,
 * smalltalk and the rest never go to the agent loop.
 */
class MapTaskRouter(
    private val executors: Map<Intent, TaskExecutor>,
    private val fallback: TaskExecutor?,
) : TaskRouter {
    override fun executorFor(intent: Intent): TaskExecutor? =
        executors[intent] ?: fallback?.takeIf { intent in APP_TASK_INTENTS }
}
