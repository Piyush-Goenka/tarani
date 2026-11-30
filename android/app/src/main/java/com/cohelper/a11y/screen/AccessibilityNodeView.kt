package com.cohelper.a11y.screen

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/**
 * A live accessibility node read as a [NodeView].
 *
 * Children and bounds are read once, on first use, so walking the tree twice does not query the app
 * again. [info] stays public so the executor (CH-11) can act on the node it matched.
 */
class AccessibilityNodeView(val info: AccessibilityNodeInfo) : NodeView {

    override val text: String? get() = info.text?.toString()
    override val desc: String? get() = info.contentDescription?.toString()
    override val resId: String? get() = info.viewIdResourceName
    override val cls: String? get() = info.className?.toString()
    override val packageName: String? get() = info.packageName?.toString()

    override val bounds: List<Int> by lazy {
        val rect = Rect()
        info.getBoundsInScreen(rect)
        listOf(rect.left, rect.top, rect.right, rect.bottom)
    }

    override val clickable: Boolean get() = info.isClickable
    override val editable: Boolean get() = info.isEditable
    override val scrollable: Boolean get() = info.isScrollable

    override val checked: Boolean?
        @Suppress("DEPRECATION") // isChecked() is deprecated from API 36, where getChecked() replaces it.
        get() = when {
            !info.isCheckable -> null
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA -> info.checked == AccessibilityNodeInfo.CHECKED_STATE_TRUE
            else -> info.isChecked
        }

    override val selected: Boolean get() = info.isSelected
    override val enabled: Boolean get() = info.isEnabled
    override val password: Boolean get() = info.isPassword

    /** isAccessibilityDataSensitive exists from API 34; before that no view can be marked, so false. */
    override val dataSensitive: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && info.isAccessibilityDataSensitive

    override val visible: Boolean get() = info.isVisibleToUser

    /** A child the app no longer reports (null from getChild) is left out. */
    override val children: List<NodeView> by lazy {
        (0 until info.childCount).mapNotNull { index -> info.getChild(index)?.let(::AccessibilityNodeView) }
    }

    override fun toString(): String = "AccessibilityNodeView(text=$text, desc=$desc, resId=$resId, cls=$cls)"
}
