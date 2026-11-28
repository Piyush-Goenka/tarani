package com.cohelper.flows.grocery

import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.testing.Fixtures

// Builders for the grocery tests. The synthetic screens (CH-01) cover search results and the two carts;
// the screens they lack (a stepper after ADD, a payment picker, suggestions, an order-placed screen) are
// built here the way CH-10's ScreenSerializer emits them: only nodes with text or desc, or that are
// clickable, editable or scrollable, are kept; ids run 0 to n-1 in walk order; a node's parent is its
// nearest kept ancestor (null at the top).

internal const val BLINKIT_PKG = "com.grofers.customerapp"

/** One node as CH-10's ScreenSerializer emits it. */
internal fun node(
    id: Int,
    parent: Int?,
    text: String = "",
    desc: String = "",
    cls: String = "android.widget.TextView",
    bounds: List<Int> = listOf(0, 0, 1080, 200),
    clickable: Boolean = false,
    editable: Boolean = false,
    scrollable: Boolean = false,
    selected: Boolean = false,
) = ScreenNode(
    id = id, parent = parent, text = text, desc = desc, res_id = "", cls = cls, bounds = bounds,
    clickable = clickable, editable = editable, scrollable = scrollable, checked = null,
    selected = selected, enabled = true, sensitive = false,
)

internal fun screen(pkg: String, vararg nodes: ScreenNode) = ScreenSnapshot(
    pkg = pkg, captured_at = Fixtures.CAPTURED_AT, width = 1080, height = 2400,
    nodes = nodes.toList(), screenshot_b64 = null,
)

/** A copy in which every node [which] selects is replaced by [change] of it. */
internal fun ScreenSnapshot.editNodes(which: (ScreenNode) -> Boolean, change: (ScreenNode) -> ScreenNode): ScreenSnapshot =
    copy(nodes = nodes.map { if (which(it)) change(it) else it })

/**
 * A copy with one more node, built by [child] from its id, as the last child of [parentId]: it goes in walk
 * order right after the parent's last descendant, and the ids after it move up by one, as the serializer
 * would number them. Assumes ids equal list positions, as in every serialized snapshot.
 */
internal fun ScreenSnapshot.withChild(parentId: Int, child: (id: Int) -> ScreenNode): ScreenSnapshot {
    val byId = nodes.associateBy { it.id }
    fun inside(n: ScreenNode): Boolean = generateSequence(n.parent?.let(byId::get)) { it.parent?.let(byId::get) }.any { it.id == parentId }
    val at = (nodes.indexOfLast { inside(it) }.takeIf { it >= 0 } ?: parentId) + 1
    val shift: (Int) -> Int = { if (it >= at) it + 1 else it }
    val moved = nodes.map { it.copy(id = shift(it.id), parent = it.parent?.let(shift)) }
    return copy(nodes = moved.take(at) + child(at).copy(parent = parentId) + moved.drop(at))
}

/** The one node whose text is exactly [text]. */
internal fun ScreenSnapshot.byText(text: String): ScreenNode = nodes.single { it.text == text }

/** True when [ancestor] is on [node]'s parent chain. */
internal fun ScreenSnapshot.isInside(node: ScreenNode, ancestor: ScreenNode): Boolean {
    val byId = nodes.associateBy { it.id }
    return generateSequence(node.parent?.let(byId::get)) { it.parent?.let(byId::get) }
        .take(nodes.size).any { it.id == ancestor.id }
}

/** The search results card that shows [name]: on the synthetic screen, the clickable parent of the name. */
internal fun ScreenSnapshot.cardOf(name: String): ScreenNode = nodes.single { it.id == byText(name).parent }

/** The ADD button inside the card that shows [name]. */
internal fun ScreenSnapshot.addIn(name: String): ScreenNode {
    val card = cardOf(name)
    return nodes.single { it.text == "ADD" && isInside(it, card) }
}

/** A Blinkit payment picker: UPI selected, with or without a Cash on Delivery option. */
internal fun blinkitPicker(withCod: Boolean = true, codSelected: Boolean = false): ScreenSnapshot {
    val nodes = mutableListOf(
        node(0, null, text = "Select payment method", bounds = listOf(32, 96, 1048, 176)),
        node(1, null, text = "UPI", clickable = true, selected = !codSelected, bounds = listOf(0, 240, 1080, 380)),
    )
    if (withCod) nodes += node(2, null, text = "Cash on Delivery", clickable = true, selected = codSelected, bounds = listOf(0, 380, 1080, 520))
    return screen(BLINKIT_PKG, *nodes.toTypedArray())
}

/**
 * Blinkit's search screen after typing [typed] without submitting (CH-11's submit_unsupported on Android 10):
 * the text in the field and a list of suggestions, the first being the typed word itself.
 */
internal fun blinkitSuggestions(typed: String): ScreenSnapshot = screen(
    BLINKIT_PKG,
    node(0, null, text = typed, desc = "Search for atta, dal and more", cls = "android.widget.EditText", clickable = true, editable = true, bounds = listOf(216, 104, 880, 200)),
    node(1, null, text = "Recent searches", bounds = listOf(32, 232, 1048, 296)),
    node(2, null, cls = "android.widget.ListView", scrollable = true, bounds = listOf(0, 312, 1080, 760)),
    node(3, 2, text = typed, clickable = true, bounds = listOf(0, 312, 1080, 452)),
    node(4, 2, text = "$typed red", clickable = true, bounds = listOf(0, 452, 1080, 592)),
    node(5, 2, text = "$typed green", clickable = true, bounds = listOf(0, 592, 1080, 732)),
)

/** The first suggestion on [blinkitSuggestions]: the typed word, outside the search field. */
internal fun ScreenSnapshot.firstSuggestion(typed: String): ScreenNode = nodes.single { it.text == typed && !it.editable }

/** The screen after a real order: what ORDER_PLACED_MARKER looks for. No synthetic screen shows it. */
internal fun blinkitOrderPlaced(): ScreenSnapshot = screen(
    BLINKIT_PKG,
    node(0, null, text = "Order placed", bounds = listOf(32, 400, 1048, 480)),
    node(1, null, text = "Arriving in 10 minutes", bounds = listOf(32, 500, 1048, 560)),
)

/**
 * A two-item cart in the synthetic cart's shape: each item row holds the name, size, price and a
 * "-" "1" "+" stepper, then the bill, the payment row and Place order.
 */
internal fun blinkitTwoItemCart(): ScreenSnapshot = screen(
    BLINKIT_PKG,
    node(0, null, text = "Checkout", bounds = listOf(136, 120, 900, 184)),
    node(1, null, text = "Delivery in 10 minutes", bounds = listOf(144, 280, 1024, 332)),
    node(2, null, cls = "android.view.ViewGroup", clickable = true, bounds = listOf(56, 408, 1024, 728)),
    node(3, 2, text = "Capsicum (Shimla Mirch)", bounds = listOf(240, 424, 700, 500)),
    node(4, 2, text = "500 g", bounds = listOf(240, 508, 700, 548)),
    node(5, 2, text = "₹45", bounds = listOf(240, 556, 400, 600)),
    node(6, 2, text = "-", desc = "Decrease quantity", clickable = true, bounds = listOf(740, 470, 820, 550)),
    node(7, 2, text = "1", bounds = listOf(820, 470, 928, 550)),
    node(8, 2, text = "+", desc = "Increase quantity", clickable = true, bounds = listOf(928, 470, 1008, 550)),
    node(9, null, cls = "android.view.ViewGroup", clickable = true, bounds = listOf(56, 744, 1024, 1064)),
    node(10, 9, text = "Green Chilli", bounds = listOf(240, 760, 700, 836)),
    node(11, 9, text = "100 g", bounds = listOf(240, 844, 700, 884)),
    node(12, 9, text = "₹12", bounds = listOf(240, 892, 400, 936)),
    node(13, 9, text = "-", desc = "Decrease quantity", clickable = true, bounds = listOf(740, 806, 820, 886)),
    node(14, 9, text = "1", bounds = listOf(820, 806, 928, 886)),
    node(15, 9, text = "+", desc = "Increase quantity", clickable = true, bounds = listOf(928, 806, 1008, 886)),
    node(16, null, text = "Bill details", bounds = listOf(56, 1100, 1024, 1160)),
    node(17, null, text = "To pay ₹57", bounds = listOf(56, 1180, 1024, 1250)),
    node(18, null, cls = "android.view.ViewGroup", clickable = true, bounds = listOf(24, 2040, 540, 2168)),
    node(19, 18, text = "Cash on Delivery", selected = true, bounds = listOf(124, 2058, 520, 2150)),
    node(20, null, text = "Place order", cls = "android.widget.Button", clickable = true, bounds = listOf(556, 2040, 1056, 2168)),
)
