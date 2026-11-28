package com.cohelper.core.ports

import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.ScreenSnapshot

/** Reads the current screen. Null when the accessibility service is off or no window is active. */
interface ScreenReader {
    suspend fun snapshot(includeScreenshot: Boolean = false): ScreenSnapshot?
}

sealed interface ActionOutcome {
    data object Ok : ActionOutcome
    /** [reason] is a short code such as "stale_node", "launcher_refused" or "not_an_ui_action". */
    data class Failed(val reason: String) : ActionOutcome
}

/** Performs one UI action on the phone. Safety rules live in [GuardedExecutor], never here. */
interface ActionExecutor {
    suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot): ActionOutcome
}
