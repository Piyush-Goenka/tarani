package com.cohelper.rules

import com.cohelper.core.model.Category
import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.screen.clickableSelfOrAncestor

/**
 * Recognises a final button: the tap that requests a ride, places an order, books, submits a form,
 * sends or calls. Such a tap needs two "yes" answers first (plan > Global Constraints > Consent).
 */
object ConsequentialMatcher {

    private const val UBER = "com.ubercab"
    private const val BLINKIT = "com.grofers.customerapp"
    private const val ZEPTO = "com.zeptoconsumerapp"
    private const val PRACTO = "com.practo.fabric"
    private const val CHROME = "com.android.chrome"

    private val RIDE_APPS = setOf(UBER, "com.olacabs.customer", "com.rapido.passenger")
    private val ORDER_APPS = setOf(BLINKIT, ZEPTO, "in.swiggy.android")
    private val SUBMIT = Regex("(?i)^(submit|सबमिट)")
    private val WHITESPACE = Regex("\\s+")

    /** Final-button words for every app without its own list in [PACKAGE_FINAL_BUTTONS]. */
    val GENERIC = Regex(
        "(?i)^(request|confirm|book|place order|order now|pay|proceed to pay|submit|send|call|slide to)" +
            "|^(बुक|ऑर्डर|भेजें|कन्फर्म|सबमिट)",
    )

    /**
     * Apps with their own list. For these only the app's own pattern counts, never [GENERIC].
     * - Uber: every "Confirm ..." button except "Confirm pickup" on its own (not final until CH-04
     *   says otherwise), so each ride type stops, including CH-18's "Confirm Go Sedan" and
     *   "Confirm Premier"; plus "Request ..." and "Book ...".
     * - Blinkit and Zepto: checkout actions such as "Place order", "Pay now" or "Click to Pay".
     *   "Pay using ..." opens the method picker, and "Pay on delivery" selects cash.
     *
     * CH-50 aligns these with the real screens (docs/research/device-spike.md, CH-04).
     */
    val PACKAGE_FINAL_BUTTONS: Map<String, Regex> =
        Regex(
            "(?i)^(place order|order now|proceed to pay|click to pay|slide to)" +
                "|^pay\\b(?!\\s+(?:using(?:\\s+[^\\p{N}₹]+)?|on delivery)$)",
        ).let { grocery ->
            mapOf(
                UBER to Regex("(?i)^(confirm(?!\\s*pick-?up\\s*$)|request|book)|^(बुक|कन्फर्म)"),
                BLINKIT to grocery,
                ZEPTO to grocery,
            )
        }

    /** A final button: what it does, its label (for the read-back), and the node that carries the label. */
    data class FinalButton(val category: Category, val label: String, val node: ScreenNode)

    /** The category when [node]'s own text or desc is a final button in [pkg], otherwise null. */
    fun category(node: ScreenNode, pkg: String): Category? = ownFinalButton(node, pkg)?.category

    /**
     * The final button a tap on [target] presses, or null. Looks at [target]'s own text and desc, then
     * at its nearest clickable ancestor (the view the executor actually clicks) and everything inside
     * that ancestor, so a tap on the price inside a "Place order" bar counts as pressing the bar.
     */
    fun finalButton(snapshot: ScreenSnapshot, target: ScreenNode): FinalButton? {
        val clickable = snapshot.clickableSelfOrAncestor(target)
        val candidates = sequence {
            yield(target)
            if (clickable != null && clickable.id != target.id) yield(clickable)
            yieldAll(ScreenTree(snapshot).descendants(clickable ?: target))
        }
        return candidates.firstNotNullOfOrNull { ownFinalButton(it, snapshot.pkg) }
    }

    /** [node]'s own text, then its desc, as a final button in [pkg]. */
    internal fun ownFinalButton(node: ScreenNode, pkg: String): FinalButton? {
        for (raw in listOf(node.text, node.desc)) {
            val label = raw.trim().replace(WHITESPACE, " ")
            val category = categoryOf(label, pkg) ?: continue
            return FinalButton(category, label, node)
        }
        return null
    }

    private fun categoryOf(label: String, pkg: String): Category? {
        if (label.isEmpty()) return null
        val pattern = PACKAGE_FINAL_BUTTONS[pkg] ?: GENERIC
        if (!pattern.containsMatchIn(label)) return null
        return when (pkg) {
            in RIDE_APPS -> Category.RIDE_REQUEST
            in ORDER_APPS -> Category.ORDER
            PRACTO -> Category.BOOKING
            CHROME -> if (SUBMIT.containsMatchIn(label)) Category.FORM_SUBMIT else Category.BOOKING
            else -> Category.BOOKING
        }
    }
}
