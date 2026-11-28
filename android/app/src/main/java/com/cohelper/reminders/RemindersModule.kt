package com.cohelper.reminders

import com.cohelper.AppGraph
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskExecutor

/**
 * Medicine reminders (CH-22). CH-22 adds `scheduler`; [ackExecutor] handles the REMINDER_ACK intent.
 */
class RemindersModule(private val graph: AppGraph) {
    /** The REMINDER_ACK executor, null until CH-22. */
    val ackExecutor: TaskExecutor? = null

    /** Registers the next alarm of every enabled reminder. Setup calls it after editing reminders; a no-op until CH-22. */
    fun rescheduleAll() = Unit

    val debugActions: List<DebugAction> = emptyList()
}
