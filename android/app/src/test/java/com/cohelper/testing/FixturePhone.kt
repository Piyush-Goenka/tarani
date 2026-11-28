package com.cohelper.testing

import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.ActionOutcome
import com.cohelper.core.ports.ScreenReader
import com.cohelper.core.screen.clickableSelfOrAncestor
import com.cohelper.core.screen.contains
import com.cohelper.core.screen.nodeById
import com.cohelper.core.screen.textBelow

/**
 * A screen change on a [FixturePhone]: on screen [from], an action for which [on] returns true moves the
 * phone to screen [to]. [on] gets the action and the snapshot it was made against (the one passed to
 * `execute`), so node ids resolve in that snapshot.
 */
data class Transition(val from: String, val on: (AgentAction, ScreenSnapshot) -> Boolean, val to: String)

/**
 * A scripted phone for flow and agent-loop tests: named fixture screens, the [current] one, and the
 * [Transition]s between them.
 *
 * - [snapshot] returns the current screen. It is null when [current] names no screen, so a test can set
 *   `current` to such a name to simulate a phone with no active window.
 * - [execute] records every action in [performed]. The first transition from the current screen whose
 *   predicate matches moves the phone and returns Ok. Without one the phone stays put and returns
 *   `Failed("no_transition")`, except `wait`, which returns Ok.
 * - Like the real executor, it applies no safety rules: wrap it in FakeGuardedExecutor (CH-02) or the
 *   real GuardedExecutor for that.
 *
 * Screen names in `start` and in every transition must be keys of [screens]; a typo fails at construction.
 */
class FixturePhone(
    private val screens: Map<String, ScreenSnapshot>,
    start: String,
    private val transitions: List<Transition>,
) : ScreenReader, ActionExecutor {

    val performed: MutableList<AgentAction> = mutableListOf()
    var current: String = start

    init {
        require(start in screens) { "start screen \"$start\" is not one of ${screens.keys}" }
        for (t in transitions) {
            require(t.from in screens) { "transition from unknown screen \"${t.from}\"; screens are ${screens.keys}" }
            require(t.to in screens) { "transition to unknown screen \"${t.to}\"; screens are ${screens.keys}" }
        }
    }

    override suspend fun snapshot(includeScreenshot: Boolean): ScreenSnapshot? = screens[current]

    override suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot): ActionOutcome {
        performed += action
        val next = transitions.firstOrNull { it.from == current && it.on(action, snapshot) }
        return when {
            next != null -> {
                current = next.to
                ActionOutcome.Ok
            }
            action is AgentAction.Wait -> ActionOutcome.Ok
            else -> ActionOutcome.Failed("no_transition")
        }
    }
}

/**
 * A tap on a node whose text, desc or textBelow matches [regex] (anywhere in the string, as in
 * core/screen; anchor with ^ and $ for an exact match).
 * - `tap` targets its node id; `tap_xy` targets the deepest node under the point.
 * - A target that is not clickable also matches through its nearest clickable ancestor, because the
 *   executor (CH-11) clicks that ancestor: tapping a ride's fare counts as tapping the ride's row.
 */
fun tapText(regex: String): (AgentAction, ScreenSnapshot) -> Boolean {
    val pattern = Regex(regex)
    return { action, snapshot ->
        val target = when (action) {
            is AgentAction.Tap -> snapshot.nodeById(action.node)
            is AgentAction.TapXy -> snapshot.deepestNodeAt(action.x, action.y)
            else -> null
        }
        target != null &&
            listOfNotNull(target, snapshot.clickableSelfOrAncestor(target)).any { snapshot.labelMatches(it, pattern) }
    }
}

/** An `open_url` whose URL starts with [prefix]; "" accepts any URL. */
fun openUrlStarting(prefix: String): (AgentAction, ScreenSnapshot) -> Boolean =
    { action, _ -> action is AgentAction.OpenUrl && action.url.startsWith(prefix) }

/**
 * A `type` into a node whose text, desc or textBelow matches [regex]: a field's hint or typed text usually
 * sits in its text, its label sometimes in desc. Check the typed text in your own predicate if it matters.
 */
fun typeInto(regex: String): (AgentAction, ScreenSnapshot) -> Boolean {
    val pattern = Regex(regex)
    return { action, snapshot ->
        action is AgentAction.Type && snapshot.nodeById(action.node)?.let { snapshot.labelMatches(it, pattern) } == true
    }
}

/** The `back` action. */
fun isBack(): (AgentAction, ScreenSnapshot) -> Boolean = { action, _ -> action == AgentAction.Back }

/** An `open_app` for exactly [pkg]. */
fun openApp(pkg: String): (AgentAction, ScreenSnapshot) -> Boolean =
    { action, _ -> action is AgentAction.OpenApp && action.pkg == pkg }

private fun ScreenSnapshot.labelMatches(node: ScreenNode, pattern: Regex): Boolean =
    pattern.containsMatchIn(node.text) || pattern.containsMatchIn(node.desc) ||
        textBelow(node).any { pattern.containsMatchIn(it) }

/** The node under (x, y) with the most kept ancestors; on a tie, the later one in walk order (drawn on top). */
private fun ScreenSnapshot.deepestNodeAt(x: Int, y: Int): ScreenNode? {
    val byId = nodes.associateBy { it.id }
    fun depth(node: ScreenNode): Int = generateSequence(node.parent) { byId[it]?.parent }.take(nodes.size).count()
    return nodes.filter { it.contains(x, y) }.maxWithOrNull(compareBy<ScreenNode>({ depth(it) }, { it.id }))
}
