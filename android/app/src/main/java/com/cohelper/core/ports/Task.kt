package com.cohelper.core.ports

import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Category
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.ScreenSnapshot
import kotlinx.serialization.json.JsonObject

/** Never blocks and never throws: events queue on the phone and reach /log-action later (CH-24). */
interface EventLog {
    fun append(event: LogEvent)
}

/** Everything an executor needs about the running task. Copy it to change it; never mutate. */
data class TaskContext(
    val taskId: String,
    val intent: Intent,
    val slots: JsonObject,
    /** The reply language, locked for the whole task. */
    val lang: Lang,
    val confirmationsGranted: Set<Category> = emptySet(),
    val stepCount: Int = 0,
    val rehearsal: Boolean,
    val spendingCapInr: Int,
    val stopRequested: Boolean = false,
)

enum class BlockReason {
    BLOCKED_APP, BLOCKED_URL, PAYMENT_SCREEN, SENSITIVE_FIELD, CASH_NOT_SELECTED,
    OVER_CAP, STEP_LIMIT, REHEARSAL_STOP, STOPPED,
}

sealed interface RuleDecision {
    data object Allow : RuleDecision
    data class NeedsConfirmation(val category: Category, val summary: String, val amountInr: Int?) : RuleDecision
    data class Block(val reason: BlockReason) : RuleDecision
}

/** The money and consent rules, in code and outside the model (CH-16). */
interface RulesEngine {
    fun evaluate(action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): RuleDecision
}

enum class StepOutcome { OK, FAILED, BLOCKED, DENIED, REHEARSAL_STOP, STOPPED }

/** [task] is the updated context (step count, granted confirmations) to use for the next step. */
data class StepResult(
    val outcome: StepOutcome,
    val task: TaskContext,
    val blockReason: BlockReason? = null,
    val note: String? = null,
)

/** Every action from a flow or the agent loop goes through here: rules, consent, then the executor. */
interface GuardedExecutor {
    suspend fun perform(action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): StepResult
}

sealed interface TaskOutcome {
    /** [sayParent] is spoken unless blank; [summaryEn] goes to the log. */
    data class Done(val sayParent: String, val summaryEn: String) : TaskOutcome
    data class Failed(val reason: String, val sayParent: String) : TaskOutcome
    data object Stopped : TaskOutcome
    data class RehearsalComplete(val sayParent: String) : TaskOutcome
}

/** One way of carrying out a task: a scripted flow or the agent loop. */
interface TaskExecutor {
    suspend fun run(task: TaskContext): TaskOutcome
}

interface TaskRouter {
    fun executorFor(intent: Intent): TaskExecutor?
}

/** A labelled action on the debug screen; [run] returns the text to show. */
data class DebugAction(val label: String, val run: suspend () -> String)

