package com.cohelper.rules

import com.cohelper.core.allowlist.Allowlist
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Category
import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.RuleDecision
import com.cohelper.core.ports.RuleDecision.Allow
import com.cohelper.core.ports.RuleDecision.Block
import com.cohelper.core.ports.RuleDecision.NeedsConfirmation
import com.cohelper.core.ports.RulesEngine
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.screen.center
import com.cohelper.core.screen.clickableSelfOrAncestor
import com.cohelper.core.screen.nodeById

/**
 * The money and consent rules, in plain code outside the model. The first rule that matches decides:
 *
 * 1. A stop request blocks everything (STOPPED).
 * 2. [maxSteps] executed steps block everything (STEP_LIMIT).
 * 3. back, home, wait, done, ask_user and confirm_consequential are allowed.
 * 4. open_app and open_url are allowed only inside [allowlist] (BLOCKED_APP, BLOCKED_URL).
 * 5. Nothing is done on a screen from an app outside [allowlist] (BLOCKED_APP).
 * 6. Nothing is done on a payment screen: PIN, OTP, CVV, card number (PAYMENT_SCREEN).
 * 7. Nothing is typed into a password or sensitive field (SENSITIVE_FIELD).
 * 8. A tap that presses no final button is allowed ([ConsequentialMatcher]).
 * 9. A ride or an order must be paid by cash (CASH_NOT_SELECTED).
 * 10. The payable total must be within the task's spending cap (OVER_CAP).
 * 11. A final button whose category the parent has not confirmed needs two "yes" answers.
 * 12. In rehearsal mode the confirmed final button is not pressed (REHEARSAL_STOP).
 * 13. Otherwise the action is allowed.
 */
class DefaultRulesEngine(
    private val allowlist: Allowlist = Allowlist,
    private val maxSteps: Int = 30,
) : RulesEngine {

    override fun evaluate(action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): RuleDecision {
        if (task.stopRequested) return Block(BlockReason.STOPPED)
        if (task.stepCount >= maxSteps) return Block(BlockReason.STEP_LIMIT)

        val early: RuleDecision? = when (action) {
            AgentAction.Back, AgentAction.Home, is AgentAction.Wait, is AgentAction.Done,
            is AgentAction.AskUser, is AgentAction.ConfirmConsequential,
            -> Allow
            is AgentAction.OpenApp -> if (allowlist.packageAllowed(action.pkg)) Allow else Block(BlockReason.BLOCKED_APP)
            is AgentAction.OpenUrl -> if (allowlist.urlAllowed(action.url)) Allow else Block(BlockReason.BLOCKED_URL)
            is AgentAction.Tap, is AgentAction.TapXy, is AgentAction.Type, is AgentAction.Scroll -> null
        }
        if (early != null) return early

        if (!allowlist.packageAllowed(snapshot.pkg)) return Block(BlockReason.BLOCKED_APP)
        if (PaymentScreenDetector.isPaymentScreen(snapshot)) return Block(BlockReason.PAYMENT_SCREEN)
        if (action is AgentAction.Type && snapshot.nodeById(action.node)?.sensitive == true) {
            return Block(BlockReason.SENSITIVE_FIELD)
        }

        val button = finalButtonFor(action, snapshot) ?: return Allow
        if (button.category in CASH_ONLY && !CashDetector.cashSelected(snapshot)) return Block(BlockReason.CASH_NOT_SELECTED)
        val total = AmountParser.payableTotal(snapshot, near = button.node)
        if (total != null && total > task.spendingCapInr) return Block(BlockReason.OVER_CAP)
        if (button.category !in task.confirmationsGranted) {
            val summary = if (total != null) "${button.label}, ₹$total" else button.label
            return NeedsConfirmation(button.category, summary, total)
        }
        if (task.rehearsal) return Block(BlockReason.REHEARSAL_STOP)
        return Allow
    }

    /**
     * Rule 8: the final button a tap would press, or null. The target of `tap` is its node; the target of
     * `tap_xy` is the deepest node under the point. A tap that lands as a gesture (any `tap_xy`, and a
     * `tap` on a node with nothing clickable above it, which the executor taps at its centre) can press
     * whatever is drawn at that point, so every node under the point counts as well.
     */
    private fun finalButtonFor(action: AgentAction, snapshot: ScreenSnapshot): ConsequentialMatcher.FinalButton? {
        val tree = ScreenTree(snapshot)
        val target: ScreenNode?
        val point: Pair<Int, Int>?
        when (action) {
            is AgentAction.Tap -> {
                target = snapshot.nodeById(action.node) ?: return null
                point = if (snapshot.clickableSelfOrAncestor(target) == null) target.center() else null
            }
            is AgentAction.TapXy -> {
                target = tree.at(action.x, action.y).firstOrNull()
                point = action.x to action.y
            }
            else -> return null
        }
        target?.let { ConsequentialMatcher.finalButton(snapshot, it) }?.let { return it }
        val (x, y) = point ?: return null
        return tree.at(x, y).firstNotNullOfOrNull { ConsequentialMatcher.ownFinalButton(it, snapshot.pkg) }
    }

    private companion object {
        /** Categories that move money, so they must be paid by cash. */
        val CASH_ONLY = setOf(Category.RIDE_REQUEST, Category.ORDER)
    }
}
