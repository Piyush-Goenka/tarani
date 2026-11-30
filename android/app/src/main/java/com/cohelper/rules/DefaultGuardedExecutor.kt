package com.cohelper.rules

import com.cohelper.core.json.ContractJson
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.ActionOutcome
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.RuleDecision
import com.cohelper.core.ports.RulesEngine
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.StepResult
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.screen.nodeById
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Every action from a flow or the agent loop passes through here: the rules first, then consent, then
 * the executor (plan > Android ports > Consent pattern).
 *
 * - NeedsConfirmation: asks [consent] with CONFIRM_GENERIC ("Shall I press '{0}'?"). A refusal returns
 *   DENIED; an approval adds the category to the task and evaluates the rules again, so the cash, cap
 *   and rehearsal rules still apply after the parent says yes.
 * - Block: logs `action_blocked` with [RiskPolicy.forBlock] and returns REHEARSAL_STOP, STOPPED or
 *   BLOCKED, carrying the reason. Nothing is executed.
 * - Allow: highlights the node (for tap, type and scroll on a node), executes, clears the highlight,
 *   and counts the step. The result is OK, or FAILED with the executor's reason in `note`.
 */
class DefaultGuardedExecutor(
    private val rules: RulesEngine,
    private val consent: Consent,
    private val executor: ActionExecutor,
    private val log: EventLog,
    private val events: EventFactory,
    private val overlay: OverlayUi,
    private val phrases: Phrases,
) : GuardedExecutor {

    override suspend fun perform(action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): StepResult {
        var current = task
        // Each pass returns, or adds a category not granted before, so the loop ends within six passes.
        while (true) {
            when (val decision = rules.evaluate(action, snapshot, current)) {
                RuleDecision.Allow -> return execute(action, snapshot, current)
                is RuleDecision.Block -> return block(decision.reason, action, snapshot, current)
                is RuleDecision.NeedsConfirmation -> {
                    // A rules engine that asks again for a category it was just given would ask forever.
                    if (decision.category in current.confirmationsGranted) {
                        return StepResult(StepOutcome.DENIED, current, note = "confirmation_repeated")
                    }
                    val prompt = phrases.get(PhraseKey.CONFIRM_GENERIC, current.lang, decision.summary)
                    if (!consent.obtain(current, decision.category, prompt, decision.amountInr)) {
                        return StepResult(StepOutcome.DENIED, current)
                    }
                    current = current.copy(confirmationsGranted = current.confirmationsGranted + decision.category)
                }
            }
        }
    }

    private suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): StepResult {
        val bounds = targetNodeId(action)?.let { snapshot.nodeById(it) }?.bounds
        if (bounds != null) overlay.highlight(bounds)
        val outcome = try {
            executor.execute(action, snapshot)
        } finally {
            if (bounds != null) overlay.highlight(null)
        }
        val next = task.copy(stepCount = task.stepCount + 1)
        return when (outcome) {
            ActionOutcome.Ok -> StepResult(StepOutcome.OK, next)
            is ActionOutcome.Failed -> StepResult(StepOutcome.FAILED, next, note = outcome.reason)
        }
    }

    private fun block(reason: BlockReason, action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): StepResult {
        val pkg = if (action is AgentAction.OpenApp) action.pkg else snapshot.pkg
        val payload = buildJsonObject {
            put("reason", reason.name)
            put("action_type", typeOf(action))
            put("package", pkg)
        }
        log.append(
            events.event(task.taskId, EventKind.ACTION_BLOCKED, RiskPolicy.forBlock(reason), englishFor(reason, pkg, task), null, task.lang, payload),
        )
        val outcome = when (reason) {
            BlockReason.REHEARSAL_STOP -> StepOutcome.REHEARSAL_STOP
            BlockReason.STOPPED -> StepOutcome.STOPPED
            else -> StepOutcome.BLOCKED
        }
        return StepResult(outcome, task, blockReason = reason)
    }

    private fun targetNodeId(action: AgentAction): Int? = when (action) {
        is AgentAction.Tap -> action.node
        is AgentAction.Type -> action.node
        is AgentAction.Scroll -> action.node
        else -> null
    }

    /** The action's wire name ("tap", "open_url"), straight from its @SerialName. */
    private fun typeOf(action: AgentAction): String =
        ContractJson.encodeToJsonElement(AgentAction.serializer(), action).jsonObject.getValue("type").jsonPrimitive.content

    private fun englishFor(reason: BlockReason, pkg: String, task: TaskContext): String = when (reason) {
        BlockReason.BLOCKED_APP -> "Blocked: $pkg is not an allowed app"
        BlockReason.BLOCKED_URL -> "Blocked: the link is not on the allowed list"
        BlockReason.PAYMENT_SCREEN -> "Stopped at a payment screen (PIN, OTP or card details)"
        BlockReason.SENSITIVE_FIELD -> "Blocked typing into a password or sensitive field"
        BlockReason.CASH_NOT_SELECTED -> "Stopped before the final button: cash is not selected"
        BlockReason.OVER_CAP -> "Stopped before the final button: the price is over the ₹${task.spendingCapInr} spending cap"
        BlockReason.STEP_LIMIT -> "Stopped after too many steps"
        BlockReason.REHEARSAL_STOP -> "Rehearsal: stopped one tap before the final button"
        BlockReason.STOPPED -> "Stopped on request"
    }
}
