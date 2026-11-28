package com.cohelper.a11y.screen

import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot

/**
 * Turns a view tree, live or from a dump, into the contract [ScreenSnapshot]
 * (contracts/schemas/screen-snapshot.schema.json).
 *
 * - The tree is walked depth-first, pre-order. A node is kept when it is visible and has non-blank text
 *   or desc, or is clickable, editable or scrollable. Children of a dropped node are still walked.
 * - Kept nodes get ids 0 to n-1 in walk order, and `parent` is the nearest kept ancestor.
 * - Text longer than [MAX_TEXT] characters becomes its first 117 characters plus "...".
 * - `sensitive = password || dataSensitive`, and a sensitive node's text is always "", so a PIN can
 *   never leave the phone.
 * - Over `maxNodes`, the interactive nodes (clickable, editable or scrollable) are kept first, in walk
 *   order, then text nodes in walk order up to the cap. The survivors stay in walk order and are
 *   renumbered, and each parent becomes the nearest surviving ancestor.
 */
object ScreenSerializer {
    const val MAX_TEXT = 120
    private const val ELLIPSIS = "..."

    fun serialize(
        root: NodeView,
        packageName: String,
        width: Int,
        height: Int,
        capturedAt: String,
        maxNodes: Int = 200,
    ): ScreenSnapshot {
        require(maxNodes >= 1) { "maxNodes must be at least 1, was $maxNodes" }
        val kept = keptNodes(root)
        return ScreenSnapshot(
            pkg = packageName,
            captured_at = capturedAt,
            width = width,
            height = height,
            nodes = if (kept.size <= maxNodes) kept else cap(kept, maxNodes),
            screenshot_b64 = null,
        )
    }

    /**
     * The text [node] gets in a snapshot: "" for a sensitive node, otherwise its text cut to [MAX_TEXT].
     * Compare a live node with a snapshot node through this, never through the raw text.
     */
    fun textOf(node: NodeView): String = if (isSensitive(node)) "" else clip(node.text.orEmpty())

    private fun isSensitive(node: NodeView): Boolean = node.password || node.dataSensitive

    private fun keeps(node: NodeView): Boolean =
        node.visible &&
            (!node.text.isNullOrBlank() || !node.desc.isNullOrBlank() || node.clickable || node.editable || node.scrollable)

    /** Cuts to [MAX_TEXT] UTF-16 units including the ellipsis, without splitting a surrogate pair (an emoji). */
    private fun clip(text: String): String {
        if (text.length <= MAX_TEXT) return text
        var end = MAX_TEXT - ELLIPSIS.length
        if (Character.isHighSurrogate(text[end - 1])) end--
        return text.substring(0, end) + ELLIPSIS
    }

    /** Kept nodes in walk order, numbered 0 to n-1, each with its nearest kept ancestor as parent. */
    private fun keptNodes(root: NodeView): List<ScreenNode> {
        val out = ArrayList<ScreenNode>()
        // A node still to visit, with the id of its nearest kept ancestor. Iterative, so depth cannot overflow.
        val stack = ArrayDeque<Pair<NodeView, Int?>>()
        stack.addLast(root to null)
        var visited = 0
        while (stack.isNotEmpty() && visited < MAX_WALK) {
            visited++
            val (node, keptAncestor) = stack.removeLast()
            val ancestorForChildren = if (keeps(node)) {
                out += screenNode(node, id = out.size, parent = keptAncestor)
                out.size - 1
            } else {
                keptAncestor
            }
            val children = node.children
            for (i in children.indices.reversed()) stack.addLast(children[i] to ancestorForChildren)
        }
        return out
    }

    private fun screenNode(node: NodeView, id: Int, parent: Int?) = ScreenNode(
        id = id,
        parent = parent,
        text = textOf(node),
        desc = node.desc.orEmpty(),
        res_id = node.resId.orEmpty(),
        cls = node.cls.orEmpty(),
        bounds = node.bounds.toList(),
        clickable = node.clickable,
        editable = node.editable,
        scrollable = node.scrollable,
        checked = node.checked,
        selected = node.selected,
        enabled = node.enabled,
        sensitive = isSensitive(node),
    )

    /** [kept] has ids equal to list indexes and more than [maxNodes] entries. */
    private fun cap(kept: List<ScreenNode>, maxNodes: Int): List<ScreenNode> {
        val (interactive, text) = kept.partition { it.clickable || it.editable || it.scrollable }
        val survivors = HashSet<Int>()
        interactive.take(maxNodes).mapTo(survivors) { it.id }
        text.take(maxNodes - survivors.size).mapTo(survivors) { it.id }

        val newIds = HashMap<Int, Int>()
        val out = ArrayList<ScreenNode>(survivors.size)
        for (node in kept) { // walk order, so every parent is renumbered before its children
            if (node.id !in survivors) continue
            var parent = node.parent
            while (parent != null && parent !in survivors) parent = kept[parent].parent
            newIds[node.id] = out.size
            out += node.copy(id = out.size, parent = parent?.let(newIds::getValue))
        }
        return out
    }
}
