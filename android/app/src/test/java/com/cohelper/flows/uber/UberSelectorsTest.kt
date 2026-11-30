package com.cohelper.flows.uber

import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.screen.clickableSelfOrAncestor
import com.cohelper.core.screen.findAllText
import com.cohelper.core.screen.findText
import com.cohelper.core.screen.textBelow
import com.cohelper.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Every selector against the screens it applies to, loaded with [Fixtures.preferReal]: the team's real
 * dumps once CH-04 adds them to contracts/fixtures/screens/real/, the synthetic screens until then. So
 * these tests are the check for a real-dump pass: they assert what the flow relies on, not exact texts.
 */
class UberSelectorsTest {

    private val afterDeeplink = Fixtures.preferReal("uber-after-deeplink")
    private val rideSelect = Fixtures.preferReal("uber-ride-select")
    private val rideSelectUpi = Fixtures.preferReal("uber-ride-select-upi")
    private val picker = Fixtures.preferReal("uber-payment-picker")
    private val requesting = Fixtures.preferReal("uber-requesting")
    private val uberScreens = mapOf(
        "uber-after-deeplink" to afterDeeplink,
        "uber-ride-select" to rideSelect,
        "uber-ride-select-upi" to rideSelectUpi,
        "uber-payment-picker" to picker,
        "uber-requesting" to requesting,
    )

    // ------------------------------------------------------------------ the card's tests

    @Test
    fun pickupConfirmMatchesOnAfterDeeplink() {
        tappable(afterDeeplink, UberSelectors.PICKUP_CONFIRM)
    }

    @Test
    fun rideSelectSelectorsMatchOnRideSelect() {
        assertNotNull(rideSelect.findText(UberSelectors.RIDE_LIST_MARKER), "RIDE_LIST_MARKER")
        tappable(rideSelect, UberSelectors.RIDE_AUTO)
        tappable(rideSelect, UberSelectors.RIDE_CAR)
        tappable(rideSelect, UberSelectors.PAYMENT_ROW)
        tappable(rideSelect, UberSelectors.REQUEST_BUTTON)
        assertNotNull(rideSelect.findText(UberSelectors.FARE), "FARE")
        assertNotNull(rideSelect.findText(UberSelectors.ETA), "ETA")
    }

    @Test
    fun cashOptionMatchesOnPaymentPicker() {
        tappable(picker, UberSelectors.CASH_OPTION)
    }

    @Test
    fun searchingMarkerMatchesOnRequesting() {
        assertNotNull(requesting.findText(UberSelectors.SEARCHING_MARKER), "SEARCHING_MARKER")
    }

    // ------------------------------------------------------------------ what the flow relies on

    @Test
    fun eachRideRowHoldsItsOwnFareAndArrivalTime() {
        for (selector in listOf(UberSelectors.RIDE_AUTO, UberSelectors.RIDE_CAR)) {
            val label = rideSelect.findText(selector) ?: fail("no row for $selector")
            val row = rideSelect.clickableSelfOrAncestor(label) ?: fail("$selector has no clickable row")
            val inside = rideSelect.textBelow(row)
            assertTrue(inside.any { UberSelectors.FARE.containsMatchIn(it) }, "no fare inside the row of $selector: $inside")
            assertTrue(inside.any { UberSelectors.ETA.containsMatchIn(it) }, "no arrival time inside the row of $selector: $inside")
        }
    }

    @Test
    fun paymentRowSaysCashOnlyWhenCashIsChosen() {
        val cash = paymentLabel(rideSelect)
        assertTrue(UberSelectors.CASH_OPTION.containsMatchIn(cash), "payment row reads \"$cash\"")
        val upi = paymentLabel(rideSelectUpi)
        assertTrue(!UberSelectors.CASH_OPTION.containsMatchIn(upi), "UPI payment row reads as cash: \"$upi\"")
        assertNull(rideSelectUpi.findText(UberSelectors.CASH_OPTION), "the UPI ride list offers a Cash node")
    }

    @Test
    fun rideListMarkerIsNotOnThePickupScreen() {
        // Otherwise the flow would skip "Confirm pickup" and wait for rides that are not there.
        assertNull(afterDeeplink.findText(UberSelectors.RIDE_LIST_MARKER))
    }

    @Test
    fun pickupButtonIsNeverTheRequestButton() {
        for ((name, screen) in uberScreens) {
            val hits = screen.findAllText(UberSelectors.REQUEST_BUTTON).filter { UberSelectors.PICKUP_CONFIRM.containsMatchIn(it.text) }
            assertTrue(hits.isEmpty(), "$name: REQUEST_BUTTON matches the pickup button")
        }
        assertNull(afterDeeplink.findText(UberSelectors.REQUEST_BUTTON), "a request button on the pickup screen")
    }

    @Test
    fun searchingMarkerIsNotOnTheRideList() {
        // Otherwise the flow would report a booking that never happened.
        for (screen in listOf(rideSelect, rideSelectUpi, afterDeeplink)) assertNull(screen.findText(UberSelectors.SEARCHING_MARKER))
    }

    @Test
    fun popupDismissMatchesNothingOnTheUberScreens() {
        for ((name, screen) in uberScreens) {
            assertNull(screen.findText(UberSelectors.POPUP_DISMISS), "$name: would be tapped as a popup")
        }
    }

    /** The payment row's label: whichever of its text and desc PAYMENT_ROW matched, trimmed. */
    private fun paymentLabel(screen: ScreenSnapshot): String {
        val node = screen.findText(UberSelectors.PAYMENT_ROW) ?: fail("no payment row")
        return listOf(node.text, node.desc).first { UberSelectors.PAYMENT_ROW.containsMatchIn(it) }.trim()
    }

    /** The node [selector] finds on [screen], which a tap can reach: it is clickable or inside a clickable row. */
    private fun tappable(screen: ScreenSnapshot, selector: Regex): ScreenNode {
        val node = screen.findText(selector) ?: fail("$selector matches nothing")
        assertNotNull(screen.clickableSelfOrAncestor(node), "$selector matches \"${node.text}\", which nothing clickable holds")
        return node
    }
}
