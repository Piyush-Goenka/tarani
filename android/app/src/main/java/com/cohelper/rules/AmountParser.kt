package com.cohelper.rules

import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.screen.clickableSelfOrAncestor

/**
 * Rupee amounts on a screen, and the payable total that the spending cap and the read-back use
 * (plan > Review Focus 5): Indian formats such as ₹1,24,000 and Rs. 240.50, and a struck-out MRP
 * next to the selling price.
 */
object AmountParser {

    /** ₹, Rs, Rs. or INR, an optional space, digits with any commas, then optional paise. */
    val AMOUNT = Regex("(?i)(₹|rs\\.?|inr)\\s?([0-9][0-9,]*)(\\.[0-9]{1,2})?")

    /** A label that marks the amount to pay. */
    val TOTAL = Regex("(?i)to pay|grand total|total|amount payable|you pay")

    /** A list price, which is not what the parent pays. */
    val MRP_OR_WAS = Regex("(?i)\\bmrp\\b|\\bwas\\b")

    /**
     * Every amount in [text], in order, in whole rupees: commas are dropped and any non-zero paise
     * round up. An amount too big for an Int saturates at [Int.MAX_VALUE], so it is always over the cap.
     */
    fun amounts(text: String): List<Int> = AMOUNT.findAll(text).map { m ->
        val rupees = m.groupValues[2].replace(",", "").toLongOrNull() ?: Long.MAX_VALUE
        val paise = m.groupValues[3].drop(1).toIntOrNull() ?: 0
        if (rupees >= Int.MAX_VALUE) Int.MAX_VALUE else (rupees + if (paise > 0) 1 else 0).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }.toList()

    /**
     * The amount the parent would pay, or null when the screen shows no amount at all. The first of:
     * 1. The first amount whose node, or the text inside its row, says "to pay", "total" and the like.
     *    The row is the node's nearest clickable ancestor, and it counts only while it holds a single
     *    distinct amount, so a large clickable wrapper never pairs an item price with a total further down.
     * 2. When [near] (the final button) names an option, such as "Confirm Auto", the amount inside the
     *    clickable row whose label it names ("Auto").
     * 3. The largest amount on a node that is not an MRP or "was" price; when there is none, the largest
     *    amount of all, so a price shown only as an MRP still meets the cap.
     */
    fun payableTotal(snapshot: ScreenSnapshot, near: ScreenNode? = null): Int? {
        val tree = ScreenTree(snapshot)
        return labelledTotal(snapshot, tree)
            ?: near?.let { namedOptionAmount(snapshot, tree, it) }
            ?: largestAmount(snapshot)
    }

    private fun labelledTotal(snapshot: ScreenSnapshot, tree: ScreenTree): Int? {
        for (node in snapshot.nodes) {
            val found = amountsOn(node)
            if (found.isEmpty()) continue
            if (says(TOTAL, node)) return found.first()
            val row = snapshot.clickableSelfOrAncestor(node) ?: continue
            val inRow = listOf(row) + tree.descendants(row)
            if (inRow.any { says(TOTAL, it) } && inRow.flatMap(::amountsOn).distinct().size == 1) return found.first()
        }
        return null
    }

    private fun namedOptionAmount(snapshot: ScreenSnapshot, tree: ScreenTree, near: ScreenNode): Int? {
        val buttonText = normalize("${near.text} ${near.desc}")
        if (buttonText.isEmpty()) return null
        var best: Pair<Int, Int>? = null // label length to amount: the longest named label wins
        for (row in snapshot.nodes) {
            if (!row.clickable || row.id == near.id) continue
            val inside = tree.descendants(row)
            val amount = inside.firstNotNullOfOrNull { amountsOn(it).firstOrNull() } ?: continue
            for (other in inside) {
                if (other.id == near.id) continue
                val label = normalize(other.text)
                if (label.count(Char::isLetter) < 2 || amounts(label).isNotEmpty()) continue
                if (names(buttonText, label) && (best == null || label.length > best.first)) best = label.length to amount
            }
        }
        return best?.second
    }

    private fun largestAmount(snapshot: ScreenSnapshot): Int? =
        snapshot.nodes.filterNot { says(MRP_OR_WAS, it) }.flatMap(::amountsOn).maxOrNull()
            ?: snapshot.nodes.flatMap(::amountsOn).maxOrNull()

    private fun amountsOn(node: ScreenNode): List<Int> = amounts(node.text) + amounts(node.desc)

    private fun says(pattern: Regex, node: ScreenNode): Boolean =
        pattern.containsMatchIn(node.text) || pattern.containsMatchIn(node.desc)

    /** True when [label] appears in [text] as whole words, ignoring case. */
    private fun names(text: String, label: String): Boolean =
        Regex("(?<![\\p{L}\\p{M}\\p{N}])" + Regex.escape(label) + "(?![\\p{L}\\p{M}\\p{N}])", RegexOption.IGNORE_CASE)
            .containsMatchIn(text)

    private fun normalize(text: String): String = text.trim().replace(WHITESPACE, " ")

    private val WHITESPACE = Regex("\\s+")
}
