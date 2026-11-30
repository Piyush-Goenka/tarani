package com.cohelper.conversation

import com.cohelper.core.model.Intent
import com.cohelper.core.ports.SettingsStore
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskRouter

/** Read the ride preference on each lookup so a saved change takes effect on the next request. */
class SwitchingTaskRouter(
    private val settings: SettingsStore,
    private val defaultRouter: TaskRouter,
    private val agent: TaskExecutor?,
) : TaskRouter {
    override fun executorFor(intent: Intent): TaskExecutor? {
        if (intent == Intent.RIDE && settings.settings.value.useAgentForRides && agent != null) return agent
        return defaultRouter.executorFor(intent)
    }
}
