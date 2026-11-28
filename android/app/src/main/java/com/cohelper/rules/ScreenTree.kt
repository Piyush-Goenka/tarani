package com.cohelper.rules

import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.screen.contains

/** The parent links of one snapshot, for the rules that look at a node's ancestors, contents and depth. */
internal class ScreenTree(private val snapshot: ScreenSnapshot) {

    private val byId: Map<Int, ScreenNode> = snapshot.nodes.associateBy { it.id }

    /** [node], then its kept ancestors, nearest first. Stops on a broken or cyclic parent chain. */
    fun selfAndAncestors(node: ScreenNode): Sequence<ScreenNode> =
        generateSequence(node) { it.parent?.let(byId::get) }.take(snapshot.nodes.size + 1)

    /** Every node whose parent chain includes [node], in walk order. */
    fun descendants(node: ScreenNode): List<ScreenNode> =
        snapshot.nodes.filter { other -> other.id != node.id && selfAndAncestors(other).drop(1).any { it.id == node.id } }

    /**
     * The nodes whose bounds contain the point, deepest first. Among nodes at the same depth, the later
     * one in walk order comes first, because Android draws later siblings on top.
     */
    fun at(x: Int, y: Int): List<ScreenNode> =
        snapshot.nodes.withIndex()
            .filter { it.value.bounds.size == 4 && it.value.contains(x, y) }
            .sortedWith(compareByDescending<IndexedValue<ScreenNode>> { depth(it.value) }.thenByDescending { it.index })
            .map { it.value }

    private fun depth(node: ScreenNode): Int = selfAndAncestors(node).count() - 1
}
