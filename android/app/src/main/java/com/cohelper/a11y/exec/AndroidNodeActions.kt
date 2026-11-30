package com.cohelper.a11y.exec

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.cohelper.a11y.screen.AccessibilityNodeView
import com.cohelper.a11y.screen.NodeView
import com.cohelper.a11y.screen.walk

/**
 * [NodeActions] on the phone, through the connected accessibility service ([service] returns null while
 * it is off, and then every action returns false and the screen reads as empty).
 *
 * - Nodes are [AccessibilityNodeView]s from the active window, the same window A11yScreenReader reads.
 * - click is ACTION_CLICK. setText focuses the field when it has no input focus yet, so a keyboard comes
 *   up for the submit key, then sends ACTION_SET_TEXT.
 * - pressEnter is ACTION_IME_ENTER on API 30 and later, and always false below it.
 * - keyboardNodes reads the input-method window, which the service sees through
 *   flagRetrieveInteractiveWindows.
 * - scroll sends ACTION_SCROLL_FORWARD, or ACTION_SCROLL_BACKWARD for up and left. With no node it swipes
 *   across the middle of the active window instead.
 * - tapAt dispatches a 50 ms stroke; back and home are global actions.
 */
class AndroidNodeActions(private val service: () -> AccessibilityService?) : NodeActions {

    override fun liveNodes(): List<NodeView> =
        service()?.rootInActiveWindow?.let { AccessibilityNodeView(it).walk() }.orEmpty()

    override fun click(node: NodeView): Boolean =
        node.info()?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true

    override fun setText(node: NodeView, text: String): Boolean {
        val info = node.info() ?: return false
        if (!info.isFocused) info.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return info.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
    }

    override fun pressEnter(node: NodeView): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return node.info()?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) == true
    }

    override fun keyboardNodes(): List<NodeView> {
        val windows = service()?.windows ?: return emptyList()
        return windows.filter { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
            .mapNotNull { it.root }
            .flatMap { AccessibilityNodeView(it).walk() }
    }

    override fun scroll(node: NodeView?, direction: String): Boolean {
        val backward = direction == "up" || direction == "left"
        if (node != null) {
            val action = if (backward) AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            return node.info()?.performAction(action) == true
        }
        return swipe(direction)
    }

    override fun tapAt(x: Int, y: Int): Boolean {
        if (x < 0 || y < 0) return false // a gesture path must not have negative coordinates
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        return dispatch(path, TAP_MS)
    }

    override fun back(): Boolean = service()?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) == true

    override fun home(): Boolean = service()?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) == true

    /**
     * A finger moving across the middle of the active window, so the content moves the asked way: to see
     * what is further down, the finger moves up.
     */
    private fun swipe(direction: String): Boolean {
        val root = service()?.rootInActiveWindow ?: return false
        val (left, top, right, bottom) = AccessibilityNodeView(root).bounds
        if (right <= left || bottom <= top || left < 0 || top < 0) return false
        val (cx, cy) = centreOf(listOf(left, top, right, bottom))
        val dx = (right - left) * 3 / 10
        val dy = (bottom - top) * 3 / 10
        val (from, to) = when (direction) {
            "down" -> (cx to cy + dy) to (cx to cy - dy)
            "up" -> (cx to cy - dy) to (cx to cy + dy)
            "right" -> (cx + dx to cy) to (cx - dx to cy)
            else -> (cx - dx to cy) to (cx + dx to cy)
        }
        val path = Path().apply {
            moveTo(from.first.toFloat(), from.second.toFloat())
            lineTo(to.first.toFloat(), to.second.toFloat())
        }
        return dispatch(path, SWIPE_MS)
    }

    private fun dispatch(path: Path, durationMs: Long): Boolean {
        val svc = service() ?: return false
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs))
            .build()
        return svc.dispatchGesture(gesture, null, null)
    }

    private fun NodeView.info(): AccessibilityNodeInfo? = (this as? AccessibilityNodeView)?.info

    private companion object {
        const val TAP_MS = 50L
        const val SWIPE_MS = 300L
    }
}
