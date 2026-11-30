package com.cohelper.a11y.exec

import com.cohelper.a11y.screen.NodeView
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.ActionOutcome
import com.cohelper.core.screen.nodeById
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.IdentityHashMap

/**
 * Performs one [AgentAction] on the phone through [NodeActions] and [AppLauncher]. The safety rules
 * (consent, money, allowlist) live in the GuardedExecutor; this class makes sure it acts on the screen the
 * action was planned against, or not at all (plan > Review Focus 2). Failure reasons are the constants below.
 *
 * - **Finding the node.** tap, type and scroll with a node id look the node up in the given snapshot
 *   ([UNKNOWN_NODE] when it has no such id), then find it again on the live screen with [NodeMatcher],
 *   among the nodes of the snapshot's app. When it is gone they return [STALE_NODE] and do nothing.
 * - **tap** clicks the node, or its nearest clickable live ancestor when it is not clickable, or taps the
 *   centre of its live bounds when neither exists. A disabled target is refused ([NODE_DISABLED]). A failed
 *   click is reported ([CLICK_FAILED]) and never retried as a tap, because a second tap could land on
 *   whatever replaced the button (Uber puts "Cancel ride" where "Confirm" was).
 * - **type** sets the text. With submit it then presses the keyboard's action key: ACTION_IME_ENTER, or,
 *   where that fails (always below API 30), the keyboard's own Search, Go, Done, Enter or Return key
 *   ([KeyboardKeys]). When neither works it returns [SUBMIT_UNSUPPORTED] with the text left in the field,
 *   so a flow can tap the first suggestion instead.
 * - **scroll** scrolls the node, else its nearest scrollable ancestor. Without a node it scrolls the largest
 *   visible scrollable node, else swipes across the screen. Directions other than up, down, left and right
 *   are refused ([BAD_DIRECTION]).
 * - **tap_xy** is refused outside the snapshot's screen ([OFF_SCREEN]), and, like a scroll without a node,
 *   when another app is on screen now ([STALE_SCREEN]).
 * - **open_app, open_url** go through the launcher; a refusal is [LAUNCHER_REFUSED].
 * - **wait** sleeps for its ms, at most [MAX_WAIT_MS]. ask_user, confirm_consequential and done are
 *   [NOT_AN_UI_ACTION].
 * - **Settling.** After every action it performed, whether it worked or not, it sleeps [settleMs] so the app
 *   can redraw. Nothing is slept when it refused before acting.
 *
 * Every call runs on [dispatcher] (IO by default), off the main thread, because each node query is a
 * blocking call into another app.
 */
class A11yActionExecutor(
    private val actions: NodeActions,
    private val launcher: AppLauncher,
    private val settleMs: Long = 600,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ActionExecutor {

    override suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot): ActionOutcome = withContext(dispatcher) {
        val step = try {
            step(action, snapshot)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            // A node that vanished mid-call or a service that is going away: report it, never crash the task.
            Step(ActionOutcome.Failed(ACTION_ERROR), settle = true)
        }
        if (step.settle) sleeper(settleMs)
        step.outcome
    }

    private suspend fun step(action: AgentAction, snapshot: ScreenSnapshot): Step = when (action) {
        is AgentAction.Tap -> tap(action.node, snapshot)
        is AgentAction.TapXy -> tapXy(action.x, action.y, snapshot)
        is AgentAction.Type -> type(action, snapshot)
        is AgentAction.Scroll -> scroll(action, snapshot)
        AgentAction.Back -> performed(actions.back(), BACK_FAILED)
        AgentAction.Home -> performed(actions.home(), HOME_FAILED)
        is AgentAction.OpenApp -> launched(launcher.openApp(action.pkg))
        is AgentAction.OpenUrl -> launched(launcher.openUrl(action.url))
        is AgentAction.Wait -> {
            sleeper(action.ms.toLong().coerceIn(0L, MAX_WAIT_MS))
            Step(ActionOutcome.Ok, settle = false)
        }
        is AgentAction.AskUser, is AgentAction.ConfirmConsequential, is AgentAction.Done -> refused(NOT_AN_UI_ACTION)
    }

    private fun tap(nodeId: Int, snapshot: ScreenSnapshot): Step {
        val (node, tree) = when (val found = locate(nodeId, snapshot)) {
            is Located.Missing -> return refused(found.reason)
            is Located.Found -> found
        }
        val clickTarget = if (node.clickable) node else tree.nearestAncestor(node) { it.clickable }
        if (!(clickTarget ?: node).enabled) return refused(NODE_DISABLED)
        if (clickTarget != null) return performed(actions.click(clickTarget), CLICK_FAILED)
        val (x, y) = centreOf(node.bounds)
        return performed(actions.tapAt(x, y), TAP_FAILED)
    }

    private fun tapXy(x: Int, y: Int, snapshot: ScreenSnapshot): Step {
        val offScreen = x < 0 || y < 0 || (snapshot.width > 0 && x >= snapshot.width) || (snapshot.height > 0 && y >= snapshot.height)
        if (offScreen) return refused(OFF_SCREEN)
        if (LiveTree(actions.liveNodes()).showsOtherAppThan(snapshot)) return refused(STALE_SCREEN)
        return performed(actions.tapAt(x, y), TAP_FAILED)
    }

    private fun type(action: AgentAction.Type, snapshot: ScreenSnapshot): Step {
        val field = when (val found = locate(action.node, snapshot)) {
            is Located.Missing -> return refused(found.reason)
            is Located.Found -> found.node
        }
        if (!field.enabled) return refused(NODE_DISABLED)
        if (!actions.setText(field, action.text)) return performed(false, SET_TEXT_FAILED)
        if (!action.submit || actions.pressEnter(field)) return Step(ActionOutcome.Ok, settle = true)
        val key = KeyboardKeys.submitKey(actions.keyboardNodes())
        return performed(key != null && actions.click(key), SUBMIT_UNSUPPORTED)
    }

    private fun scroll(action: AgentAction.Scroll, snapshot: ScreenSnapshot): Step {
        if (action.direction !in DIRECTIONS) return refused(BAD_DIRECTION)
        val nodeId = action.node
        val target = if (nodeId == null) {
            val tree = LiveTree(actions.liveNodes())
            if (tree.showsOtherAppThan(snapshot)) return refused(STALE_SCREEN)
            tree.nodes.filter { it.visible && it.scrollable }.maxByOrNull { area(it.bounds) }
        } else {
            val (node, tree) = when (val found = locate(nodeId, snapshot)) {
                is Located.Missing -> return refused(found.reason)
                is Located.Found -> found
            }
            if (node.scrollable) node else tree.nearestAncestor(node) { it.scrollable } ?: node
        }
        return performed(actions.scroll(target, action.direction), SCROLL_FAILED)
    }

    /** The snapshot node [nodeId] found again on the live screen, among the nodes of the snapshot's app. */
    private fun locate(nodeId: Int, snapshot: ScreenSnapshot): Located {
        val original = snapshot.nodeById(nodeId) ?: return Located.Missing(UNKNOWN_NODE)
        val tree = LiveTree(actions.liveNodes())
        val sameApp = tree.nodes.filter { node ->
            val pkg = node.packageName
            snapshot.pkg.isBlank() || pkg.isNullOrBlank() || pkg == snapshot.pkg
        }
        val node = NodeMatcher.find(original.fingerprint(), sameApp) ?: return Located.Missing(STALE_NODE)
        return Located.Found(node, tree)
    }

    private sealed interface Located {
        data class Found(val node: NodeView, val tree: LiveTree) : Located
        data class Missing(val reason: String) : Located
    }

    /** What one action came to, and whether the app may be redrawing because of it. */
    private class Step(val outcome: ActionOutcome, val settle: Boolean)

    private fun refused(reason: String) = Step(ActionOutcome.Failed(reason), settle = false)

    private fun performed(ok: Boolean, failure: String) = Step(if (ok) ActionOutcome.Ok else ActionOutcome.Failed(failure), settle = true)

    private fun launched(ok: Boolean) = if (ok) Step(ActionOutcome.Ok, settle = true) else refused(LAUNCHER_REFUSED)

    private fun area(bounds: List<Int>): Long =
        if (bounds.size < 4) 0L else (bounds[2] - bounds[0]).coerceAtLeast(0).toLong() * (bounds[3] - bounds[1]).coerceAtLeast(0)

    companion object {
        const val STALE_NODE = "stale_node"
        const val UNKNOWN_NODE = "unknown_node"
        const val STALE_SCREEN = "stale_screen"
        const val NODE_DISABLED = "node_disabled"
        const val OFF_SCREEN = "off_screen"
        const val BAD_DIRECTION = "bad_direction"
        const val SUBMIT_UNSUPPORTED = "submit_unsupported"
        const val LAUNCHER_REFUSED = "launcher_refused"
        const val NOT_AN_UI_ACTION = "not_an_ui_action"
        const val CLICK_FAILED = "click_failed"
        const val TAP_FAILED = "tap_failed"
        const val SET_TEXT_FAILED = "set_text_failed"
        const val SCROLL_FAILED = "scroll_failed"
        const val BACK_FAILED = "back_failed"
        const val HOME_FAILED = "home_failed"
        const val ACTION_ERROR = "action_error"

        const val MAX_WAIT_MS = 5_000L
        val DIRECTIONS: Set<String> = setOf("up", "down", "left", "right")
    }
}

/** The live nodes, with a child-to-parent map built from their children lists (NodeView has no parent pointer). */
internal class LiveTree(val nodes: List<NodeView>) {

    private val parents = IdentityHashMap<NodeView, NodeView>().apply {
        for (node in nodes) for (child in node.children) put(child, node)
    }

    /** The nearest ancestor of [node] for which [predicate] holds; stops on a broken (cyclic) tree. */
    fun nearestAncestor(node: NodeView, predicate: (NodeView) -> Boolean): NodeView? {
        var current = parents[node]
        var steps = 0
        while (current != null && steps++ < nodes.size) {
            if (predicate(current)) return current
            current = parents[current]
        }
        return null
    }

    /** True when the app on screen now is known and is not the snapshot's. */
    fun showsOtherAppThan(snapshot: ScreenSnapshot): Boolean {
        val now = nodes.firstNotNullOfOrNull { node -> node.packageName?.takeIf { it.isNotBlank() } } ?: return false
        return snapshot.pkg.isNotBlank() && now != snapshot.pkg
    }
}
