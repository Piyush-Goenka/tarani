package com.cohelper.a11y.exec

import com.cohelper.a11y.screen.NodeView

/**
 * The device side of [A11yActionExecutor]: reads the live screen and performs one node action or gesture.
 * [AndroidNodeActions] is the real one; tests use a recording fake. Every action returns false, never
 * throws, when it could not be done.
 */
interface NodeActions {

    /** Every node of the active window, depth-first and pre-order (NodeView.walk); empty when there is none. */
    fun liveNodes(): List<NodeView>

    fun click(node: NodeView): Boolean

    /** Replaces the field's text. */
    fun setText(node: NodeView, text: String): Boolean

    /** The keyboard's action key through ACTION_IME_ENTER, which exists from API 30; always false below it. */
    fun pressEnter(node: NodeView): Boolean

    /**
     * Every node of the on-screen keyboard's window (the service sees it through
     * flagRetrieveInteractiveWindows); empty when no keyboard is showing. The executor looks here for a
     * Search, Go, Done or Enter key when [pressEnter] fails, which it always does below API 30.
     */
    fun keyboardNodes(): List<NodeView>

    /** Scrolls [node], or swipes across the whole screen when it is null. [direction] is up, down, left or right. */
    fun scroll(node: NodeView?, direction: String): Boolean

    /** A 50 ms tap gesture at (x, y) in screen pixels. */
    fun tapAt(x: Int, y: Int): Boolean

    fun back(): Boolean

    fun home(): Boolean
}
