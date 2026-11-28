package com.cohelper.rules

import com.cohelper.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Indian price formats and several prices on one screen (plan > Review Focus 5). */
class AmountParserTest {

    @Test
    fun lakhFormatParses() =
        assertEquals(listOf(124000, 241, 99), AmountParser.amounts("₹1,24,000 and Rs. 240.50 and ₹ 99"))

    @Test
    fun payableTotalPreferredOverMrp() = assertEquals(449, AmountParser.payableTotal(Fixtures.snapshot("synthetic/price-mrp")))

    @Test
    fun fareFollowsTheChosenRide() {
        val s = Fixtures.snapshot("synthetic/uber-ride-select")
        assertEquals(240, AmountParser.payableTotal(s, near = s.byText("Confirm Uber Go")))
        val auto = s.withText("Confirm Uber Go", "Confirm Auto")
        assertEquals(120, AmountParser.payableTotal(auto, near = auto.byText("Confirm Auto")))
    }

    @Test
    fun noAmountIsNull() = assertNull(AmountParser.payableTotal(Fixtures.snapshot("synthetic/upi-pin")))

    @Test
    fun cartTotalIsTheToPayLine() {
        val s = Fixtures.snapshot("synthetic/blinkit-cart-cod")
        assertEquals(45, AmountParser.payableTotal(s))
        assertEquals(45, AmountParser.payableTotal(s, near = s.byText("Place order")))
    }

    @Test
    fun otherSpellingsAndPaise() {
        assertEquals(listOf(240, 100, 99, 1500), AmountParser.amounts("Rs.240.00, INR 99.01, inr99 and RS 1,500"))
        assertEquals(emptyList<Int>(), AmountParser.amounts("Riders: none, 500 g, 3 min away"))
        // Too big for an Int: saturates, so the cap check still blocks it.
        assertEquals(listOf(Int.MAX_VALUE), AmountParser.amounts("₹99,99,99,99,99,999"))
    }

    @Test
    fun totalLabelInTheSameClickableRowCounts() {
        // One clickable bar holds "₹480" over "TOTAL" next to "Place order". The struck-out price
        // above it carries no MRP label, so without the row the largest amount (999) would win.
        val s = snapshotOf(
            "com.grofers.customerapp",
            node(0, null, "₹999"),
            node(1, null, clickable = true),
            node(2, 1, "₹480"),
            node(3, 1, "TOTAL"),
            node(4, 1, "Place order"),
        )
        assertEquals(480, AmountParser.payableTotal(s))
    }

    @Test
    fun aRowWithSeveralPricesDoesNotLendItsTotalLabel() {
        // A whole cart inside one clickable wrapper: the first item price must not become the total.
        val s = snapshotOf(
            "com.grofers.customerapp",
            node(0, null, clickable = true),
            node(1, 0, "Milk ₹30"),
            node(2, 0, "Rice ₹1,200"),
            node(3, 0, "Total"),
            node(4, 0, "₹1,230"),
        )
        assertEquals(1230, AmountParser.payableTotal(s))
    }

    @Test
    fun largestAmountSkipsMrpAndWasPrices() {
        val s = snapshotOf(
            "com.zeptoconsumerapp",
            node(0, null, "MRP ₹1,999"),
            node(1, null, "₹1,299"),
            node(2, null, "was ₹1,500"),
            node(3, null, "₹99 off"),
        )
        assertEquals(1299, AmountParser.payableTotal(s))
        // When an MRP is the only price on screen, it is used rather than nothing, so the cap still applies.
        assertEquals(999, AmountParser.payableTotal(snapshotOf("com.zeptoconsumerapp", node(0, null, "MRP ₹999"))))
    }
}
