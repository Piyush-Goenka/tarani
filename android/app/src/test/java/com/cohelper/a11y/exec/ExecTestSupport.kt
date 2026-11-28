package com.cohelper.a11y.exec

import com.cohelper.a11y.screen.NodeView
import com.cohelper.a11y.screen.XmlNodeView
import com.cohelper.a11y.screen.walk
import com.cohelper.core.allowlist.Allowlist
import com.cohelper.testing.Fixtures

// Test doubles and live-screen helpers for the a11y.exec tests.

/**
 * A [NodeActions] over a fixed live tree. It performs nothing and records every action in [calls]:
 * "click:<label>", "setText:<label>=<text>", "pressEnter:<label>", "scroll:<label or screen>:<direction>",
 * "tapAt:<x>,<y>", "back" and "home". Reads (liveNodes, keyboardNodes) are not recorded.
 * <label> is the node's text, else its desc, else the last part of its res id, else its class.
 */
class RecordingNodeActions(
    private val live: NodeView,
    private val keyboard: NodeView? = null,
    private val imeEnterWorks: Boolean = true,
    private val clickWorks: Boolean = true,
    private val setTextWorks: Boolean = true,
) : NodeActions {

    val calls: MutableList<String> = mutableListOf()

    override fun liveNodes(): List<NodeView> = live.walk()
    override fun click(node: NodeView): Boolean = record("click:${label(node)}", clickWorks)
    override fun setText(node: NodeView, text: String): Boolean = record("setText:${label(node)}=$text", setTextWorks)
    override fun pressEnter(node: NodeView): Boolean = record("pressEnter:${label(node)}", imeEnterWorks)
    override fun keyboardNodes(): List<NodeView> = keyboard?.walk().orEmpty()
    override fun scroll(node: NodeView?, direction: String): Boolean =
        record("scroll:${node?.let(::label) ?: "screen"}:$direction", true)
    override fun tapAt(x: Int, y: Int): Boolean = record("tapAt:$x,$y", true)
    override fun back(): Boolean = record("back", true)
    override fun home(): Boolean = record("home", true)

    private fun record(call: String, result: Boolean): Boolean {
        calls += call
        return result
    }
}

/** The label [RecordingNodeActions] records a node by. */
fun label(node: NodeView): String = listOf(node.text, node.desc, node.resId?.substringAfterLast('/'), node.cls)
    .firstOrNull { !it.isNullOrBlank() }.orEmpty()

/** An [AppLauncher] that opens nothing: it allows exactly what [Allowlist] allows, and records every request in [calls]. */
class FakeLauncher : AppLauncher {
    val calls: MutableList<String> = mutableListOf()

    override fun openApp(pkg: String): Boolean {
        calls += "openApp:$pkg"
        return Allowlist.packageAllowed(pkg)
    }

    override fun openUrl(url: String): Boolean {
        calls += "openUrl:$url"
        return Allowlist.urlAllowed(url)
    }
}

/** The live tree of a fixture dump, such as "synthetic/uber-ride-select", after an optional edit of its XML text. */
fun liveScreen(path: String, edit: (String) -> String = { it }): NodeView = XmlNodeView.parse(edit(Fixtures.xml(path)))

/** Every node of a fixture dump, in walk order: the flat list NodeActions.liveNodes returns. */
fun live(path: String): List<NodeView> = liveScreen(path).walk()

private val BOUNDS_ATTR = Regex("""bounds="\[(-?\d+),(-?\d+)]\[(-?\d+),(-?\d+)]"""")

/** Dump [xml] with every node moved by (dx, dy) pixels, as when a sheet slides between the snapshot and the tap. */
fun moveAll(xml: String, dx: Int = 0, dy: Int = 0): String = BOUNDS_ATTR.replace(xml) { match ->
    val (l, t, r, b) = match.destructured.toList().map(String::toInt)
    "bounds=\"[${l + dx},${t + dy}][${r + dx},${b + dy}]\""
}

/**
 * Dump [xml] with [from] replaced by [to] on the node whose text is exactly [text]. The synthetic dumps
 * hold one node per line, so the edit stays on that node.
 */
fun editNode(xml: String, text: String, from: String, to: String): String {
    require(xml.lines().count { "text=\"$text\"" in it } == 1) { "no single node with text \"$text\"" }
    return xml.lines().joinToString("\n") { line -> if ("text=\"$text\"" in line) line.replace(from, to) else line }
}

/** [base] with some properties replaced. Its children stay the base's own, so use it in flat node lists only. */
class EditedNode(
    val base: NodeView,
    override val text: String? = base.text,
    override val cls: String? = base.cls,
    override val bounds: List<Int> = base.bounds,
    override val visible: Boolean = base.visible,
) : NodeView by base {
    override fun toString(): String = "EditedNode(text=$text, cls=$cls, bounds=$bounds, visible=$visible)"
}

/** Every node of [nodes] moved by (dx, dy) pixels. */
fun shifted(nodes: List<NodeView>, dx: Int = 0, dy: Int = 0): List<NodeView> = nodes.map { it.moved(dx, dy) }

fun NodeView.moved(dx: Int = 0, dy: Int = 0): NodeView {
    val (l, t, r, b) = bounds
    return EditedNode(this, bounds = listOf(l + dx, t + dy, r + dx, b + dy))
}

/**
 * A keyboard window as the service would read it: one key per (desc, bounds), with bounds written
 * "[left,top][right,bottom]", under a full-width keyboard root.
 */
fun keyboard(vararg keys: Pair<String, String>): NodeView {
    fun node(desc: String, bounds: String, clickable: Boolean, children: String = ""): String {
        val attrs = "index=\"0\" text=\"\" resource-id=\"\" class=\"android.view.View\" package=\"$KEYBOARD_PACKAGE\" " +
            "content-desc=\"$desc\" checkable=\"false\" checked=\"false\" clickable=\"$clickable\" enabled=\"true\" " +
            "focusable=\"false\" focused=\"false\" scrollable=\"false\" long-clickable=\"false\" password=\"false\" " +
            "selected=\"false\" bounds=\"$bounds\""
        return if (children.isEmpty()) "<node $attrs />" else "<node $attrs>$children</node>"
    }
    val keyNodes = keys.joinToString("") { (desc, bounds) -> node(desc, bounds, clickable = true) }
    return XmlNodeView.parse(
        "<hierarchy rotation=\"0\">${node("", "[0,1500][1080,2400]", clickable = false, children = keyNodes)}</hierarchy>",
    )
}

const val KEYBOARD_PACKAGE = "com.example.keyboard"
