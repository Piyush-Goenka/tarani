package com.cohelper.core.screen

import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot

// Shared queries over a ScreenSnapshot, used by the flows, the rules engine and the agent loop.
// Regexes match anywhere in the text (containsMatchIn); anchor them with ^ and $ for an exact match.

/** The first node, in walk order, whose text or desc matches [regex]. */
fun ScreenSnapshot.findText(regex: Regex): ScreenNode? =
    nodes.firstOrNull { regex.containsMatchIn(it.text) || regex.containsMatchIn(it.desc) }

/** Every node, in walk order, whose text or desc matches [regex]. */
fun ScreenSnapshot.findAllText(regex: Regex): List<ScreenNode> =
    nodes.filter { regex.containsMatchIn(it.text) || regex.containsMatchIn(it.desc) }

/** The node with this snapshot id, or null. */
fun ScreenSnapshot.nodeById(id: Int): ScreenNode? = nodes.firstOrNull { it.id == id }

/** [node] itself when it is clickable, otherwise its nearest clickable ancestor, or null when there is none. */
fun ScreenSnapshot.clickableSelfOrAncestor(node: ScreenNode): ScreenNode? =
    ancestry(node).firstOrNull { it.clickable }

/**
 * The texts of the nodes whose parent chain includes [node] (its descendants), in walk order.
 * A node with blank text contributes its desc instead; nodes with neither are skipped.
 */
fun ScreenSnapshot.textBelow(node: ScreenNode): List<String> {
    val byId = nodes.associateBy { it.id }
    return nodes.filter { it.id != node.id && hasAncestor(it, node.id, byId) }
        .mapNotNull { it.text.ifBlank { it.desc }.ifBlank { null } }
}

/** The centre of the node's bounds, in screen pixels. */
fun ScreenNode.center(): Pair<Int, Int> = ((bounds[0] + bounds[2]) / 2) to ((bounds[1] + bounds[3]) / 2)

/** True when the point lies inside the node's bounds (left and top inclusive, right and bottom exclusive). */
fun ScreenNode.contains(x: Int, y: Int): Boolean = x >= bounds[0] && x < bounds[2] && y >= bounds[1] && y < bounds[3]

/** [node] followed by its kept ancestors, nearest first. Stops on a broken or cyclic parent chain. */
private fun ScreenSnapshot.ancestry(node: ScreenNode): Sequence<ScreenNode> {
    val byId = nodes.associateBy { it.id }
    return generateSequence(node) { it.parent?.let(byId::get) }.take(nodes.size + 1)
}

private fun hasAncestor(node: ScreenNode, ancestorId: Int, byId: Map<Int, ScreenNode>): Boolean {
    var parentId = node.parent
    var steps = 0
    while (parentId != null && steps++ <= byId.size) {
        if (parentId == ancestorId) return true
        parentId = byId[parentId]?.parent
    }
    return false
}
