package com.cohelper.flows.grocery

import com.cohelper.core.allowlist.Allowlist
import com.cohelper.core.model.Category
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.screen.findAllText
import com.cohelper.core.screen.findText
import com.cohelper.flows.grocery.GrocerySelectors.Total
import com.cohelper.rules.ConsequentialMatcher
import com.cohelper.testing.Fixtures
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Every grocery selector against the Blinkit screens from Fixtures.preferReal (the real dumps once
 * CH-04 adds them, the synthetic CH-01 screens until then), and against Zepto's real dumps when they exist.
 * The screens no fixture shows (an order-placed screen, a total split over two nodes) are hand-built.
 */
class GrocerySelectorsTest {

    private val blinkit = GrocerySelectors(GroceryApp.BLINKIT)
    private val results = Fixtures.preferReal("blinkit-search-results")
    private val cartCod = Fixtures.preferReal("blinkit-cart-cod")
    private val cartUpi = Fixtures.preferReal("blinkit-cart-upi-only")

    // ------------------------------------------------------------------ search and add

    @Test
    fun searchEntryIsTheSearchField() {
        val field = assertNotNull(blinkit.searchField(results))
        assertTrue(field.editable)
        assertTrue(blinkit.SEARCH_ENTRY.containsMatchIn(field.desc) || blinkit.SEARCH_ENTRY.containsMatchIn(field.text))
        assertEquals(field, blinkit.searchEntry(results), "the field itself is what a search starts from")
    }

    @Test
    fun addButtonsMatchEveryResultCard() {
        val adds = results.findAllText(blinkit.ADD_BUTTON)
        assertEquals(4, adds.size)
        assertTrue(adds.all { it.clickable })
    }

    @Test
    fun productForTakesTheFirstRowNamingTheItem() {
        val capsicum = assertNotNull(blinkit.productFor(results, "capsicum"))
        assertEquals("Capsicum (Shimla Mirch)", capsicum.name)
        assertEquals(results.addIn("Capsicum (Shimla Mirch)"), capsicum.add, "not the Capsicum Red distractor")
        assertEquals(results.addIn("Green Chilli"), blinkit.productFor(results, "Green Chilli")?.add)
        assertEquals(results.addIn("Capsicum Red"), blinkit.productFor(results, "red capsicum")?.add, "every word, in any order")
        assertNull(blinkit.productFor(results, "tomato"))
    }

    @Test
    fun firstProductIsTheFirstAdd() {
        val first = assertNotNull(blinkit.firstProduct(results))
        assertEquals(results.addIn("Capsicum (Shimla Mirch)"), first.add)
        assertEquals("Capsicum (Shimla Mirch)", first.name)
    }

    @Test
    fun suggestionForIsTheFirstTappableSuggestionNamingTheItem() {
        val suggestions = blinkitSuggestions("capsicum")
        assertEquals(suggestions.firstSuggestion("capsicum"), blinkit.suggestionFor(suggestions, "capsicum"), "not the search field holding the same text")
        assertNull(blinkit.suggestionFor(suggestions, "tomato"))
        // On the results screen the names sit in product rows (their ADD is the way in), and the
        // "Showing results for" line has nothing to tap: neither is a suggestion.
        assertNull(blinkit.suggestionFor(results, "capsicum"))
    }

    @Test
    fun cartButtonOnTheResultsOnly() {
        assertEquals("View cart", blinkit.cartButton(results)?.text)
        assertNull(blinkit.cartButton(cartCod))
    }

    // ------------------------------------------------------------------ the cart

    @Test
    fun cartMarkerOnTheCartOnly() {
        assertNotNull(cartCod.findText(blinkit.CART_MARKER))
        assertNull(results.findText(blinkit.CART_MARKER), "the cart wait must not stop on the search results")
        assertTrue(blinkit.cartReady(cartCod))
        assertFalse(blinkit.cartReady(results))
    }

    @Test
    fun qtyPlusIsTheCartStepper() {
        val plus = assertNotNull(cartCod.findText(blinkit.QTY_PLUS))
        assertEquals("+", plus.text)
        assertEquals(plus, blinkit.plusFor(cartCod, "Capsicum (Shimla Mirch)"))
        assertEquals(plus, blinkit.plusFor(cartCod, null), "the only stepper on screen")
        assertNull(blinkit.plusFor(cartCod, "Green Chilli"), "never another product's stepper")
        assertNull(results.findText(blinkit.QTY_PLUS), "no synthetic search screen shows a stepper")
    }

    @Test
    fun cartItemNamesComeFromTheStepperRows() {
        assertEquals(listOf("Capsicum (Shimla Mirch)"), blinkit.cartItemNames(cartCod))
        assertEquals(listOf("Capsicum (Shimla Mirch)", "Green Chilli"), blinkit.cartItemNames(blinkitTwoItemCart()))
    }

    @Test
    fun totalIsTheToPayAmount() {
        assertNotNull(cartCod.findText(blinkit.TOTAL))
        assertEquals(Total("₹45", 45), blinkit.total(cartCod))
        assertEquals(Total("₹57", 57), blinkit.total(blinkitTwoItemCart()))
        assertNull(blinkit.total(results), "the cart bar's item price is not a total")
    }

    @Test
    fun totalSplitOverTwoNodesIsReadOnTheLabelsLine() {
        // The serializer drops the plain row around a label and its amount, so the two are matched by line.
        val split = screen(
            BLINKIT_PKG,
            node(0, null, text = "Capsicum (Shimla Mirch)", bounds = listOf(240, 424, 700, 500)),
            node(1, null, text = "₹45", bounds = listOf(240, 556, 400, 600)),
            node(2, null, text = "Grand total", bounds = listOf(56, 1028, 600, 1100)),
            node(3, null, text = "₹1,240.50", bounds = listOf(800, 1028, 1024, 1100)),
        )
        assertEquals(Total("₹1,240.50", 1241), blinkit.total(split), "paise round up, as in the rules' AmountParser")
    }

    @Test
    fun paymentRowSaysCashOnDeliveryOrNot() {
        assertEquals("Cash on Delivery", blinkit.paymentRow(cartCod)?.text)
        assertTrue(blinkit.paymentSaysCod(cartCod))
        assertEquals(listOf("Cash on Delivery"), blinkit.codOptions(cartCod).map { it.text })

        assertEquals("UPI", blinkit.paymentRow(cartUpi)?.text)
        assertFalse(blinkit.paymentSaysCod(cartUpi))
        assertTrue(blinkit.codOptions(cartUpi).isEmpty(), "no cash anywhere on the UPI-only cart")
    }

    @Test
    fun codOptionOnAPicker() {
        assertEquals(listOf("Cash on Delivery"), blinkit.codOptions(blinkitPicker()).map { it.text })
        assertTrue(blinkit.codOptions(blinkitPicker(withCod = false)).isEmpty())
    }

    @Test
    fun placeOrderOnTheCartOnly() {
        assertEquals("Place order", blinkit.placeOrderButton(cartCod)?.text)
        assertNull(blinkit.placeOrderButton(results))
    }

    @Test
    fun orderPlacedMarkerOnlyAfterAnOrder() {
        // No synthetic screen shows a placed order, so the marker is checked on a hand-built one.
        assertTrue(blinkit.orderPlaced(blinkitOrderPlaced()))
        assertTrue(blinkit.orderPlaced(screen(BLINKIT_PKG, node(0, null, text = "Order confirmed"))))
        for (s in listOf(results, cartCod, cartUpi)) assertFalse(blinkit.orderPlaced(s), "a cart or result screen is no confirmation")
    }

    // ------------------------------------------------------------------ the rules agree (CH-16)

    @Test
    fun paymentTapsAreNotFinalButtonsButPlaceOrderIs() {
        assertNull(ConsequentialMatcher.finalButton(cartUpi, cartUpi.byText("UPI")), "switching away from UPI asks no consent")
        assertNull(ConsequentialMatcher.finalButton(cartCod, cartCod.byText("Cash on Delivery")))
        val picker = blinkitPicker()
        assertNull(ConsequentialMatcher.finalButton(picker, picker.byText("Cash on Delivery")))
        assertEquals(Category.ORDER, ConsequentialMatcher.finalButton(cartCod, cartCod.byText("Place order"))?.category)
    }

    // ------------------------------------------------------------------ apps

    @Test
    fun groceryAppsAreAllowlistedAndNamedBySlot() {
        for (app in GroceryApp.entries) assertTrue(Allowlist.packageAllowed(app.pkg), "${app.pkg} must be allowlisted")
        assertEquals(GroceryApp.BLINKIT, GroceryApp.fromSlot("blinkit"))
        assertEquals(GroceryApp.ZEPTO, GroceryApp.fromSlot("Zepto"))
        assertNull(GroceryApp.fromSlot("any"))
    }

    @Test
    fun zeptoSearchResultsWhenTheRealDumpExists() {
        val s = realDump("zepto-search-results")
        val zepto = GrocerySelectors(GroceryApp.ZEPTO)
        assertNotNull(zepto.searchField(s), "search field")
        assertNotNull(zepto.firstProduct(s), "ADD button")
    }

    @Test
    fun zeptoCartWhenTheRealDumpExists() {
        val s = realDump("zepto-cart-cod")
        val zepto = GrocerySelectors(GroceryApp.ZEPTO)
        assertTrue(zepto.cartReady(s), "cart marker and total")
        assertTrue(zepto.paymentSaysCod(s), "payment row shows Cash on Delivery")
        assertNotNull(zepto.placeOrderButton(s), "Place order")
        assertTrue(zepto.cartItemNames(s).isNotEmpty(), "stepper rows")
    }

    /** contracts/fixtures/screens/real/<name>.xml; the test is skipped until CH-04 adds it. */
    private fun realDump(name: String): ScreenSnapshot {
        assumeTrue("real/$name.xml is not captured yet (CH-04)", name in Fixtures.names("real"))
        return Fixtures.snapshot("real/$name")
    }
}
