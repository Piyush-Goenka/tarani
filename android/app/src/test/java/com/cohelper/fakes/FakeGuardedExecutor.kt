package com.cohelper.fakes

import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.ActionOutcome
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.StepResult
import com.cohelper.core.ports.TaskContext

/**
 * A guarded executor without the rules, for testing flows and the agent loop.
 *
 * - When [script] returns an outcome, that outcome is returned and nothing is executed. REHEARSAL_STOP
 *   and STOPPED carry the matching block reason; use [resultScript] for any other StepResult (such as
 *   BLOCKED with PAYMENT_SCREEN).
 * - Otherwise the action goes to [executor] (usually CH-10's FixturePhone) and the result is OK, with
 *   stepCount + 1. A failed execution still returns OK, because FixturePhone fails any tap that has no
 *   screen transition, such as choosing a ride row; pass [propagateExecutorFailures] = true to get
 *   FAILED with the executor's reason in `note` instead.
 *
 * Every call is recorded in [calls].
 */
class FakeGuardedExecutor(
    private val executor: ActionExecutor,
    private val script: (AgentAction, ScreenSnapshot, TaskContext) -> StepOutcome? = { _, _, _ -> null },
    private val propagateExecutorFailures: Boolean = false,
) : GuardedExecutor {

    /** [executed] is the executor's outcome, or null when a script answered. */
    data class Call(
        val action: AgentAction,
        val snapshot: ScreenSnapshot,
        val task: TaskContext,
        val result: StepResult,
        val executed: ActionOutcome?,
    )

    val calls = mutableListOf<Call>()
    val performed: List<AgentAction> get() = calls.map { it.action }

    /** Full control: return a StepResult to use as is, or null to fall through to [script]. */
    var resultScript: ((AgentAction, ScreenSnapshot, TaskContext) -> StepResult?)? = null

    override suspend fun perform(action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): StepResult {
        resultScript?.invoke(action, snapshot, task)?.let { return record(action, snapshot, task, it, null) }
        script(action, snapshot, task)?.let { outcome ->
            val reason = when (outcome) {
                StepOutcome.REHEARSAL_STOP -> BlockReason.REHEARSAL_STOP
                StepOutcome.STOPPED -> BlockReason.STOPPED
                else -> null
            }
            return record(action, snapshot, task, StepResult(outcome, task, blockReason = reason), null)
        }
        val executed = executor.execute(action, snapshot)
        val next = task.copy(stepCount = task.stepCount + 1)
        val result = if (executed is ActionOutcome.Failed && propagateExecutorFailures) {
            StepResult(StepOutcome.FAILED, next, note = executed.reason)
        } else {
            StepResult(StepOutcome.OK, next)
        }
        return record(action, snapshot, task, result, executed)
    }

    private fun record(
        action: AgentAction,
        snapshot: ScreenSnapshot,
        task: TaskContext,
        result: StepResult,
        executed: ActionOutcome?,
    ): StepResult {
        calls += Call(action, snapshot, task, result, executed)
        return result
    }
}
