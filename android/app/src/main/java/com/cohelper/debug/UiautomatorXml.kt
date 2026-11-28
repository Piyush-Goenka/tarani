package com.cohelper.debug

import com.cohelper.a11y.screen.MAX_WALK
import com.cohelper.a11y.screen.NodeView

/**
 * Writes a [NodeView] tree in the `uiautomator dump` format, so a dump the app takes through its own
 * accessibility service reads like one taken over adb, and XmlNodeView parses it back into the same
 * ScreenSnapshot as the tree it came from.
 *
 * - uiautomator's XML header, `<hierarchy rotation="...">`, then one `<node>` per view with uiautomator's 17
 *   attributes in its order. Two spaces of indentation per level; a leaf closes with " />".
 * - NodeView lacks some of those attributes, so: `checkable` is `checked != null`; `focusable` follows
 *   `clickable || editable` (a view that takes taps or typing is focusable in practice); `focused` and
 *   `long-clickable` are always "false".
 * - The format has no `editable` attribute: XmlNodeView infers it from a class ending in "EditText", so a live
 *   editable view of another class reads back as not editable. The .json snapshot written next to it has the truth.
 * - A password or data-sensitive node keeps `password` as it is, and its text is written as "".
 * - uiautomator leaves out views the user cannot see. This keeps them, and gives an invisible node with
 *   non-empty bounds one extra attribute after bounds, `visible-to-user="false"`, which XmlNodeView reads.
 * - Values escape & < > ", and write line breaks and tabs as &#10; &#13; &#9; (a parser turns raw ones
 *   inside an attribute into spaces). A character XML 1.0 cannot hold (a control character, an unpaired
 *   surrogate, U+FFFE, U+FFFF) becomes '.'. Everything else, Devanagari and emoji included, is written as is.
 * - XmlNodeView's invisible root over several windows (no class, no package) is not written: its children
 *   become the top-level nodes, as in the dump it came from.
 * - Iterative, and it stops after [MAX_WALK] nodes like NodeView.walk, so a broken (cyclic) tree cannot hang it.
 */
object UiautomatorXml {

    private const val HEADER = "<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>"
    private const val INDENT = "  "

    /** One node still to write, or (with [close]) the end tag of one already opened. */
    private class Frame(val node: NodeView, val index: Int, val depth: Int, val close: Boolean = false)

    fun write(root: NodeView, rotation: Int = 0): String {
        val out = StringBuilder()
        out.append(HEADER).append('\n')
        out.append("<hierarchy rotation=\"").append(rotation).append("\">\n")
        val tops = if (isWindowsContainer(root)) root.children else listOf(root)
        val stack = ArrayDeque<Frame>()
        for (i in tops.indices.reversed()) stack.addLast(Frame(tops[i], i, depth = 1))
        var written = 0
        while (stack.isNotEmpty()) {
            val frame = stack.removeLast()
            val indent = INDENT.repeat(frame.depth)
            if (frame.close) {
                out.append(indent).append("</node>\n")
                continue
            }
            if (written >= MAX_WALK) continue
            written++
            out.append(indent).append("<node")
            appendAttributes(out, frame.node, frame.index)
            val children = frame.node.children
            if (children.isEmpty()) {
                out.append(" />\n")
            } else {
                out.append(">\n")
                stack.addLast(Frame(frame.node, frame.index, frame.depth, close = true))
                for (i in children.indices.reversed()) stack.addLast(Frame(children[i], i, frame.depth + 1))
            }
        }
        out.append("</hierarchy>\n")
        return out.toString()
    }

    private fun isWindowsContainer(root: NodeView): Boolean = root.cls == null && root.packageName == null && !root.visible

    private fun appendAttributes(out: StringBuilder, node: NodeView, index: Int) {
        val b = node.bounds
        out.attr("index", index.toString())
        out.attr("text", if (node.password || node.dataSensitive) "" else node.text.orEmpty())
        out.attr("resource-id", node.resId.orEmpty())
        out.attr("class", node.cls.orEmpty())
        out.attr("package", node.packageName.orEmpty())
        out.attr("content-desc", node.desc.orEmpty())
        out.attr("checkable", node.checked != null)
        out.attr("checked", node.checked == true)
        out.attr("clickable", node.clickable)
        out.attr("enabled", node.enabled)
        out.attr("focusable", node.clickable || node.editable)
        out.attr("focused", false)
        out.attr("scrollable", node.scrollable)
        out.attr("long-clickable", false)
        out.attr("password", node.password)
        out.attr("selected", node.selected)
        val (left, top, right, bottom) = List(4) { b.getOrElse(it) { 0 } }
        out.attr("bounds", "[$left,$top][$right,$bottom]")
        if (!node.visible && right > left && bottom > top) out.attr("visible-to-user", "false")
    }

    private fun StringBuilder.attr(name: String, value: Boolean) = attr(name, value.toString())

    private fun StringBuilder.attr(name: String, value: String) {
        append(' ').append(name).append("=\"")
        appendEscaped(value)
        append('"')
    }

    private fun StringBuilder.appendEscaped(value: String) {
        var i = 0
        while (i < value.length) {
            val c = value[i]
            when {
                c == '&' -> append("&amp;")
                c == '<' -> append("&lt;")
                c == '>' -> append("&gt;")
                c == '"' -> append("&quot;")
                c == '\n' -> append("&#10;")
                c == '\r' -> append("&#13;")
                c == '\t' -> append("&#9;")
                c.isHighSurrogate() && i + 1 < value.length && value[i + 1].isLowSurrogate() -> {
                    append(c).append(value[i + 1])
                    i++
                }
                c.isSurrogate() || c < ' ' || c == '￾' || c == '￿' -> append('.')
                else -> append(c)
            }
            i++
        }
    }
}
