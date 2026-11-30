package com.cohelper.a11y.screen

/**
 * One node of a screen's view tree, as [ScreenSerializer] reads it. Two sources implement it: the live
 * accessibility tree ([AccessibilityNodeView]) and uiautomator XML dumps ([XmlNodeView]), which tests use
 * as fixture screens. Strings are null when the view has none.
 */
interface NodeView {
    val text: String?

    /** The content description. */
    val desc: String?

    /** The view's resource id, such as "com.ubercab:id/confirm_button". */
    val resId: String?

    /** The class name, such as "android.widget.Button". */
    val cls: String?
    val packageName: String?

    /** [left, top, right, bottom] in screen pixels: always four values, which may be negative. */
    val bounds: List<Int>
    val clickable: Boolean
    val editable: Boolean
    val scrollable: Boolean

    /** null when the view is not checkable. */
    val checked: Boolean?
    val selected: Boolean
    val enabled: Boolean

    /** A password field. The serializer never sends its text. */
    val password: Boolean

    /** A view marked accessibility-data-sensitive (API 34 and later). The serializer never sends its text. */
    val dataSensitive: Boolean
    val visible: Boolean

    /** The direct children, in child-index order. */
    val children: List<NodeView>
}

/**
 * Upper bound on the nodes one walk visits. Real screens have a few hundred; the bound only stops a
 * runaway walk over a broken (cyclic) accessibility tree in another app.
 */
internal const val MAX_WALK = 10_000

/**
 * This node followed by all its descendants, depth-first and pre-order: the order [ScreenSerializer]
 * numbers nodes in. Iterative, so a deep tree cannot overflow the stack, and it stops after [MAX_WALK] nodes.
 */
fun NodeView.walk(): List<NodeView> {
    val out = ArrayList<NodeView>()
    val stack = ArrayDeque<NodeView>()
    stack.addLast(this)
    while (stack.isNotEmpty() && out.size < MAX_WALK) {
        val node = stack.removeLast()
        out += node
        val children = node.children
        for (i in children.indices.reversed()) stack.addLast(children[i])
    }
    return out
}
