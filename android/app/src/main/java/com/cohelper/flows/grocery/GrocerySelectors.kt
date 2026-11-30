package com.cohelper.flows.grocery

import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.screen.center
import com.cohelper.core.screen.clickableSelfOrAncestor
import com.cohelper.core.screen.textBelow
import kotlin.math.abs

/**
 * What the grocery flow (CH-19) looks for on one grocery app's screens, and how it reads them.
 *
 * Each regex is matched against a node's text and its desc, both trimmed, anywhere in the string unless
 * anchored. The starting values match the synthetic Blinkit screens (contracts/fixtures/screens/synthetic/,
 * CH-01). When CH-04's real dumps land, correct them here, giving Zepto its own value through [byApp] where
 * the apps differ, and note each change in the CH-19 card's Log. GrocerySelectorsTest checks every selector
 * against Fixtures.preferReal, and Zepto's real dumps once they exist.
 *
 * A product row is the nearest ancestor of an ADD button (or of a "+" stepper) that shows a product name,
 * never one that also holds another product's button. A product name is a text with at least three letters
 * that none of [NOT_A_NAME], [ADD_BUTTON] and [QTY_PLUS] matches.
 */
class GrocerySelectors(val app: GroceryApp) {

    /** The search bar on the home screen, and the search field above the results (its hint, desc or label). */
    val SEARCH_ENTRY = byApp(Regex("(?i)search"))

    /** A result's ADD button. */
    val ADD_BUTTON = byApp(Regex("(?i)^add$"))

    /** The "+" of the quantity stepper that takes the place of ADD once the item is in the cart. */
    val QTY_PLUS = byApp(Regex("(?i)^\\+$|increase"))

    /** The bar that opens the cart from the results. */
    val CART_BUTTON = byApp(Regex("(?i)view cart|go to cart|^cart$"))

    /** Shows that the cart (checkout) is on screen. */
    val CART_MARKER = byApp(Regex("(?i)to pay|bill details"))

    /** The cart's payment method row: its label, or the method it shows. */
    val PAYMENT_ROW = byApp(Regex("(?i)payment|pay using|cash on delivery|^(upi|pay on delivery)$"))

    /** Cash on Delivery, as the payment row or a payment picker names it. */
    val COD_OPTION = byApp(Regex("(?i)^(cash on delivery|pay on delivery|cash)$"))

    /** The final button. Tapped only through the guarded executor, after the parent's two yeses. */
    val PLACE_ORDER = byApp(Regex("(?i)^(place order|order now)"))

    /** The confirmation after a real order. No synthetic screen shows one, so this stays a guess until CH-04. */
    val ORDER_PLACED_MARKER = byApp(Regex("(?i)order (placed|confirmed)|arriving in"))

    /** The amount to pay, label and amount in one text ("To pay ₹45"). */
    val TOTAL = byApp(Regex("(?i)to pay\\s*₹\\s?[0-9][0-9,]*"))

    /** The amount's label when the amount sits in a separate node of the same row ("Grand total", "₹47"). */
    val TOTAL_LABEL = byApp(Regex("(?i)^(to pay|grand total)$"))

    /** Texts in a product row that are not its name: prices, sizes and counts, delivery times, offers, stepper keys. */
    val NOT_A_NAME = byApp(Regex("(?i)₹|^[0-9]|\\bmins?\\b|\\b(off|mrp)\\b|decrease|remove|^[-−+]$"))

    /** An ADD button and the name of the product in its row; [name] is null when the row shows none. */
    data class Product(val add: ScreenNode, val name: String?)

    /** The amount to pay as the screen shows it ("₹45") and in whole rupees, with any paise rounded up. */
    data class Total(val text: String, val inr: Int)

    // ------------------------------------------------------------------ search and add

    /** The field to type the item into: an editable node that says "search", else the first editable node. */
    fun searchField(s: ScreenSnapshot): ScreenNode? =
        s.nodes.firstOrNull { it.editable && !it.sensitive && says(SEARCH_ENTRY, it) }
            ?: s.nodes.firstOrNull { it.editable && !it.sensitive }

    /** What to tap to start a search: the search field when it is already there, else the first node that says "search". */
    fun searchEntry(s: ScreenSnapshot): ScreenNode? =
        s.nodes.firstOrNull { it.editable && !it.sensitive && says(SEARCH_ENTRY, it) }
            ?: s.nodes.firstOrNull { says(SEARCH_ENTRY, it) }

    /**
     * The ADD in the first result row that names [item], ignoring case: first a row holding the whole name,
     * else a row holding every word of it ("toned milk" in "Amul Taaza Toned Fresh Milk"). [Product.name] is
     * the row text that matched. Null when no row names it.
     */
    fun productFor(s: ScreenSnapshot, item: String): Product? {
        val rows = rows(s, ADD_BUTTON)
        val whole: (String) -> Boolean = { it.contains(item.trim(), ignoreCase = true) }
        val words: (String) -> Boolean = { allWords(it, item) }
        for (match in listOf(whole, words)) {
            for (row in rows) row.names.firstOrNull(match)?.let { return Product(row.button, it) }
        }
        return null
    }

    /** The first ADD on the screen, with the first product name in its row. */
    fun firstProduct(s: ScreenSnapshot): Product? =
        rows(s, ADD_BUTTON).firstOrNull()?.let { Product(it.button, it.names.firstOrNull()) }

    /**
     * The "+" in the row whose product name is [productName]. With no name, the only "+" on screen; never a
     * "+" in another product's row.
     */
    fun plusFor(s: ScreenSnapshot, productName: String?): ScreenNode? {
        val rows = rows(s, QTY_PLUS)
        if (productName == null) return rows.singleOrNull()?.button
        return rows.firstOrNull { row -> row.names.any { it.equals(productName.trim(), ignoreCase = true) } }?.button
    }

    /**
     * After typing [item] that the keyboard could not submit (CH-11's submit_unsupported): the first suggestion
     * naming it. That is a node with something to tap, not an editable field (the search field holds the same
     * text), and not inside a product row (a product is added with its ADD, never by tapping its card).
     */
    fun suggestionFor(s: ScreenSnapshot, item: String): ScreenNode? {
        val tree = Tree(s)
        val productRows = rows(s, ADD_BUTTON).mapNotNull { it.row } + rows(s, QTY_PLUS).mapNotNull { it.row }
        return s.nodes.firstOrNull { node ->
            !node.editable && names(label(node), item) && s.clickableSelfOrAncestor(node) != null &&
                productRows.none { row -> row.id == node.id || tree.isAncestor(row, node) }
        }
    }

    // ------------------------------------------------------------------ the cart

    /** The bar that opens the cart. */
    fun cartButton(s: ScreenSnapshot): ScreenNode? = s.nodes.firstOrNull { says(CART_BUTTON, it) }

    /** The cart is on screen and its total can be read. */
    fun cartReady(s: ScreenSnapshot): Boolean = s.nodes.any { says(CART_MARKER, it) } && total(s) != null

    /**
     * The names of the products in the cart, one per "+" stepper row, in screen order. A row text that names
     * one of [expected] (the items asked for, the products added) wins over the row's first product name.
     */
    fun cartItemNames(s: ScreenSnapshot, expected: List<String> = emptyList()): List<String> =
        rows(s, QTY_PLUS).mapNotNull { row ->
            row.names.firstOrNull { name -> expected.any { names(name, it) } } ?: row.names.firstOrNull()
        }.distinct()

    /**
     * The amount to pay: the first [TOTAL] text, else the amount on the same screen line as a [TOTAL_LABEL]
     * (the nearest one across). The line, not a parent node, because the serializer drops the plain row
     * that holds a label and its amount.
     */
    fun total(s: ScreenSnapshot): Total? {
        for (node in s.nodes) {
            for (text in listOf(node.text, node.desc)) {
                val match = TOTAL.find(text) ?: continue
                amountIn(text.substring(match.range.first))?.let { return it }
            }
        }
        val label = s.nodes.firstOrNull { says(TOTAL_LABEL, it) } ?: return null
        val (labelX, labelY) = label.center()
        return s.nodes
            .filter { it.id != label.id && it.bounds.size == 4 && labelY >= it.bounds[1] && labelY < it.bounds[3] }
            .sortedBy { abs(it.center().first - labelX) }
            .firstNotNullOfOrNull { amountIn(it.text) ?: amountIn(it.desc) }
    }

    /** The payment row: the first node that names a payment label or method. */
    fun paymentRow(s: ScreenSnapshot): ScreenNode? = s.nodes.firstOrNull { says(PAYMENT_ROW, it) }

    /** True when the payment row, or anything in its clickable row, names Cash on Delivery. */
    fun paymentSaysCod(s: ScreenSnapshot): Boolean {
        val node = paymentRow(s) ?: return false
        val row = s.clickableSelfOrAncestor(node) ?: node
        return (listOf(node, row) + Tree(s).descendants(row)).any { says(COD_OPTION, it) }
    }

    /** Every node that names Cash on Delivery: on a payment picker, the options to choose. */
    fun codOptions(s: ScreenSnapshot): List<ScreenNode> = s.nodes.filter { says(COD_OPTION, it) }

    /** The final button. */
    fun placeOrderButton(s: ScreenSnapshot): ScreenNode? = s.nodes.firstOrNull { says(PLACE_ORDER, it) }

    /** True when the screen confirms a placed order. */
    fun orderPlaced(s: ScreenSnapshot): Boolean = s.nodes.any { says(ORDER_PLACED_MARKER, it) }

    // ------------------------------------------------------------------ rows and names

    /** One button (an ADD or a "+"), its product row (null when none shows a name), and the product names in that row. */
    private class Row(val button: ScreenNode, val row: ScreenNode?, val names: List<String>)

    /** A [Row] for every node [button] matches, in walk order. */
    private fun rows(s: ScreenSnapshot, button: Regex): List<Row> {
        val tree = Tree(s)
        val buttons = s.nodes.filter { says(button, it) }
        return buttons.map { b ->
            val others = buttons.filter { it.id != b.id && !tree.isAncestor(it, b) && !tree.isAncestor(b, it) }
            val row = tree.ancestors(b)
                .takeWhile { ancestor -> others.none { tree.isAncestor(ancestor, it) } }
                .firstOrNull { ancestor -> tree.texts(ancestor).any(::isName) }
            Row(b, row, row?.let { tree.texts(it).filter(::isName) }.orEmpty())
        }
    }

    private fun isName(text: String): Boolean =
        text.count(Char::isLetter) >= 3 && listOf(NOT_A_NAME, ADD_BUTTON, QTY_PLUS).none { it.containsMatchIn(text) }

    /** True when [text] holds [item] whole, or every word of it, ignoring case. */
    private fun names(text: String, item: String): Boolean = text.contains(item.trim(), ignoreCase = true) || allWords(text, item)

    private fun allWords(text: String, item: String): Boolean {
        val words = item.split(NON_WORD).filter { it.length >= 2 }
        return words.isNotEmpty() && words.all { text.contains(it, ignoreCase = true) }
    }

    /** The first rupee amount in [text]. */
    private fun amountIn(text: String): Total? {
        val match = RUPEES.find(text) ?: return null
        val digits = match.groupValues[1].trimEnd(',')
        val rupees = digits.replace(",", "").toLongOrNull() ?: return null
        val paise = match.groupValues[2]
        val roundUp = if (paise.trim('.', '0').isNotEmpty()) 1 else 0
        return Total("₹$digits$paise", (rupees + roundUp).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }

    private fun says(pattern: Regex, node: ScreenNode): Boolean =
        pattern.containsMatchIn(node.text.trim()) || pattern.containsMatchIn(node.desc.trim())

    /** [blinkit], or [zepto] for Zepto: give Zepto its own value when its real dumps differ. */
    private fun byApp(blinkit: Regex, zepto: Regex = blinkit): Regex = if (app == GroceryApp.ZEPTO) zepto else blinkit

    private companion object {
        val RUPEES = Regex("₹\\s?([0-9][0-9,]*)(\\.[0-9]{1,2})?")
        val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
    }
}

/** A node's label as CH-11 matches it: its text, or its desc when the text is blank. */
internal fun label(node: ScreenNode): String = node.text.ifBlank { node.desc }.trim()

/**
 * True when CH-11 can find the node again on the live screen: it has a resource-id or a label. A bare
 * container, such as a Blinkit product card, has neither and is never a tap target.
 */
internal fun ScreenNode.findable(): Boolean = res_id.isNotBlank() || text.isNotBlank() || desc.isNotBlank()

/** The parent links of one snapshot. */
internal class Tree(private val snapshot: ScreenSnapshot) {

    private val byId: Map<Int, ScreenNode> = snapshot.nodes.associateBy { it.id }

    /** [node]'s kept ancestors, nearest first. Stops on a broken or cyclic parent chain. */
    fun ancestors(node: ScreenNode): Sequence<ScreenNode> =
        generateSequence(node.parent?.let(byId::get)) { it.parent?.let(byId::get) }.take(snapshot.nodes.size)

    /** True when [ancestor] is on [node]'s parent chain. */
    fun isAncestor(ancestor: ScreenNode, node: ScreenNode): Boolean = ancestors(node).any { it.id == ancestor.id }

    /** Every node whose parent chain includes [node], in walk order. */
    fun descendants(node: ScreenNode): List<ScreenNode> = snapshot.nodes.filter { isAncestor(node, it) }

    /** [node]'s own label, then the texts below it (core/screen textBelow), trimmed, blanks left out. */
    fun texts(node: ScreenNode): List<String> =
        (listOf(label(node)) + snapshot.textBelow(node)).map { it.trim() }.filter { it.isNotEmpty() }
}
