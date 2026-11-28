package com.cohelper.a11y.exec

import com.cohelper.a11y.screen.NodeView
import com.cohelper.a11y.screen.ScreenSerializer

/**
 * Finds a snapshot node again on the live screen, so the executor acts on what the snapshot showed or not
 * at all (plan > Review Focus 2).
 *
 * Only visible live nodes count. A node's label is its text, or its desc when the text is blank. Live text
 * is compared the way the snapshot holds it ([ScreenSerializer.textOf]: cut to 120 characters, "" for a
 * sensitive field), so a long promo and a masked PIN field still match.
 *
 * 1. The same non-blank resId, label and class, wherever the node is now.
 * 2. Otherwise the same non-blank label and class, with the bounds centre at most [MAX_SHIFT_PX] away in a
 *    straight line. A live node whose own resId differs from the fingerprint's is a different view and
 *    never matches here.
 * 3. Otherwise null.
 *
 * When a rule finds several nodes, the one closest to the original centre wins. A node with no resId and a
 * blank label, such as a bare clickable card, can never be found again: tap a labelled node inside it, and
 * the executor clicks the card.
 */
object NodeMatcher {

    const val MAX_SHIFT_PX = 48

    fun find(fp: NodeFingerprint, live: List<NodeView>): NodeView? {
        val label = fp.text.ifBlank { fp.desc }
        val lookAlikes = live.filter { it.visible && it.cls.orEmpty() == fp.cls && liveLabel(it) == label }
        if (fp.resId.isNotBlank()) {
            closest(lookAlikes.filter { it.resId == fp.resId }, fp)?.let { return it }
        }
        if (label.isBlank()) return null
        val nearby = lookAlikes.filter { node ->
            val resId = node.resId.orEmpty()
            (fp.resId.isBlank() || resId.isBlank() || resId == fp.resId) &&
                distanceSquared(node.bounds, fp.bounds) <= MAX_SHIFT_PX.toLong() * MAX_SHIFT_PX
        }
        return closest(nearby, fp)
    }

    private fun liveLabel(node: NodeView): String = ScreenSerializer.textOf(node).ifBlank { node.desc.orEmpty() }

    /** The candidate whose centre is closest to the fingerprint's; the first in walk order on a tie. */
    private fun closest(candidates: List<NodeView>, fp: NodeFingerprint): NodeView? =
        candidates.minByOrNull { distanceSquared(it.bounds, fp.bounds) }

    private fun distanceSquared(a: List<Int>, b: List<Int>): Long {
        val (ax, ay) = centreOf(a)
        val (bx, by) = centreOf(b)
        val dx = (ax - bx).toLong()
        val dy = (ay - by).toLong()
        return dx * dx + dy * dy
    }
}

/** The centre of [left, top, right, bottom] bounds, rounded down like ScreenNode.center(); (0, 0) for malformed bounds. */
internal fun centreOf(bounds: List<Int>): Pair<Int, Int> =
    if (bounds.size < 4) 0 to 0 else (bounds[0] + bounds[2]) / 2 to (bounds[1] + bounds[3]) / 2
