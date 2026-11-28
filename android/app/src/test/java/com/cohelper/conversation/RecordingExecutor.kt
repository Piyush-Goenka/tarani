package com.cohelper.conversation

import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome
import kotlinx.coroutines.awaitCancellation

/**
 * Records every task it is asked to run and returns [outcome]. With a null [outcome] it suspends until
 * it is cancelled, like a flow that is still working, and then sets [cancelled].
 */
internal class RecordingExecutor(private val outcome: TaskOutcome? = null) : TaskExecutor {
    val runs = mutableListOf<TaskContext>()
    var cancelled = false
        private set

    override suspend fun run(task: TaskContext): TaskOutcome {
        runs += task
        if (outcome != null) return outcome
        try {
            awaitCancellation()
        } finally {
            cancelled = true
        }
    }
}
