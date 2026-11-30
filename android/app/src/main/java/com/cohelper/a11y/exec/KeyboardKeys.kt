package com.cohelper.a11y.exec

import com.cohelper.a11y.screen.NodeView
import java.util.Locale

/**
 * The submit fallback for phones below API 30, where ACTION_IME_ENTER does not exist: the on-screen
 * keyboard's own action key, read from the keyboard's window.
 */
object KeyboardKeys {

    /**
     * Key labels (text or desc, ignoring case and surrounding spaces) that submit what was typed. Next is
     * left out because it only moves to another field, and Send because it would send a message.
     */
    val SUBMIT_LABELS: Set<String> = setOf("search", "go", "done", "enter", "return")

    /**
     * The visible key with a submit label. When several match (a suggestion strip can show the word
     * "Search"), the bottom-most wins, then the right-most: the action key sits at the end of the last row.
     */
    fun submitKey(keyboard: List<NodeView>): NodeView? =
        keyboard.filter { it.visible && isSubmitKey(it) }
            .maxWithOrNull(compareBy<NodeView>({ centreOf(it.bounds).second }, { centreOf(it.bounds).first }))

    private fun isSubmitKey(node: NodeView): Boolean =
        listOf(node.text, node.desc).any { it != null && it.trim().lowercase(Locale.ROOT) in SUBMIT_LABELS }
}
