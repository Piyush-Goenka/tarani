package com.cohelper.a11y.exec

import com.cohelper.a11y.screen.NodeView
import com.cohelper.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NodeMatcherTest {

    private val rideSelect = Fixtures.snapshot("synthetic/uber-ride-select")

    // ------------------------------------------------------------------ the card's tests

    @Test
    fun findsByResIdAndText() {
        assertEquals("Confirm Uber Go", NodeMatcher.find(fp("Confirm Uber Go"), live("synthetic/uber-ride-select"))?.text)
    }

    @Test
    fun fallsBackToTextAndNearbyBounds() {
        assertNotNull(NodeMatcher.find(fp("Confirm Uber Go").copy(resId = ""), shifted(live("synthetic/uber-ride-select"), dy = 30)))
    }

    @Test
    fun farAwaySameTextIsNotAMatch() {
        assertNull(NodeMatcher.find(fp("Confirm Uber Go").copy(resId = ""), shifted(live("synthetic/uber-ride-select"), dy = 300)))
    }

    // ------------------------------------------------------------------ rule 1: the resource id

    @Test
    fun resIdMatchHoldsWhereverTheNodeMoved() {
        val found = NodeMatcher.find(fp("Confirm Uber Go"), shifted(live("synthetic/uber-ride-select"), dy = -700))
        assertEquals("Confirm Uber Go", found?.text)
        assertEquals(2110 - 700, found?.bounds?.get(1))
    }

    @Test
    fun rowsSharingAResIdAreToldApartByTheirLabel() {
        // The three ride rows share com.ubercab:id/product_cell and differ only in their desc.
        val uberGo = rideSelect.nodes.first { it.desc == "Uber Go row" }.fingerprint()
        val nodes = live("synthetic/uber-ride-select")
        assertEquals("Uber Go row", NodeMatcher.find(uberGo, nodes)?.desc)
        assertNull(NodeMatcher.find(uberGo, nodes.filterNot { it.desc == "Uber Go row" }), "the Auto row is not the Uber Go row")
    }

    @Test
    fun relabelledButtonIsNotAMatch() {
        // Uber relabels its confirm button when the ride type changes: never press one the parent did not hear.
        val nodes = live("synthetic/uber-ride-select").map { if (it.text == "Confirm Uber Go") EditedNode(it, text = "Confirm Auto") else it }
        assertNull(NodeMatcher.find(fp("Confirm Uber Go"), nodes))
        assertNull(NodeMatcher.find(fp("Confirm Uber Go").copy(resId = ""), nodes))
    }

    @Test
    fun otherClassIsNotAMatch() {
        val nodes = live("synthetic/uber-ride-select")
            .map { if (it.text == "Confirm Uber Go") EditedNode(it, cls = "android.widget.TextView") else it }
        assertNull(NodeMatcher.find(fp("Confirm Uber Go"), nodes))
        assertNull(NodeMatcher.find(fp("Confirm Uber Go").copy(resId = ""), nodes))
    }

    @Test
    fun unlabelledNodeMatchesByResIdAlone() {
        // The payment row is clickable but has no text or desc of its own.
        val row = rideSelect.nodes.first { it.res_id == "com.ubercab:id/payment_row" }
        assertEquals("", row.text + row.desc)
        assertEquals("com.ubercab:id/payment_row", NodeMatcher.find(row.fingerprint(), live("synthetic/uber-ride-select"))?.resId)
    }

    // ------------------------------------------------------------------ snapshot text against live text

    @Test
    fun cutTextMatchesItsFullLiveText() {
        // The promo is 300 characters live; the snapshot holds its first 117 plus "...".
        val promo = rideSelect.nodes.first { it.res_id == "com.ubercab:id/promo_text" }
        assertTrue(promo.text.endsWith("..."), promo.text)
        for (print in listOf(promo.fingerprint(), promo.fingerprint().copy(resId = ""))) {
            assertEquals(300, NodeMatcher.find(print, live("synthetic/uber-ride-select"))?.text?.length, "resId=${print.resId}")
        }
    }

    @Test
    fun blankedPinFieldMatchesItsMaskedLiveText() {
        // A sensitive field reads "" in the snapshot and "••••" live.
        val pin = Fixtures.snapshot("synthetic/upi-pin").nodes.first { it.editable }
        assertEquals("", pin.text)
        assertEquals("••••", NodeMatcher.find(pin.fingerprint(), live("synthetic/upi-pin"))?.text)
    }

    // ------------------------------------------------------------------ rule 2 and ties

    @Test
    fun sameLabelElsewhereNeedsAResIdToMatch() {
        // Four "ADD" buttons without res ids: each fingerprint finds only the button under its own position.
        val adds = Fixtures.snapshot("synthetic/blinkit-search-results").nodes.filter { it.text == "ADD" }
        assertEquals(4, adds.size)
        val nodes = live("synthetic/blinkit-search-results")
        for (add in adds) assertEquals(add.bounds, NodeMatcher.find(add.fingerprint(), nodes)?.bounds)
    }

    @Test
    fun centreMayMoveAtMost48Px() {
        val confirm = fp("Confirm Uber Go").copy(resId = "")
        val nodes = live("synthetic/uber-ride-select")
        assertNotNull(NodeMatcher.find(confirm, shifted(nodes, dy = 48)))
        assertNull(NodeMatcher.find(confirm, shifted(nodes, dy = 49)))
        assertNotNull(NodeMatcher.find(confirm, shifted(nodes, dx = -33, dy = 33)), "46.7 px away")
        assertNull(NodeMatcher.find(confirm, shifted(nodes, dx = 34, dy = -34)), "48.1 px away: the distance is a straight line")
    }

    @Test
    fun tiesGoToTheNodeClosestToTheOriginalCentre() {
        val nodes = live("synthetic/uber-ride-select")
        val confirm = nodes.first { it.text == "Confirm Uber Go" }
        val far = confirm.moved(dy = -400)
        val near = confirm.moved(dy = 40)
        val withoutOriginal = nodes - confirm + far + near
        assertSame(near, NodeMatcher.find(fp("Confirm Uber Go"), withoutOriginal), "rule 1")
        assertSame(near, NodeMatcher.find(fp("Confirm Uber Go").copy(resId = ""), withoutOriginal), "rule 2")
        assertSame(confirm, NodeMatcher.find(fp("Confirm Uber Go"), nodes + far + near))
    }

    @Test
    fun invisibleNodeIsNotAMatch() {
        val nodes = live("synthetic/uber-ride-select").map { if (it.text == "Confirm Uber Go") EditedNode(it, visible = false) else it }
        assertNull(NodeMatcher.find(fp("Confirm Uber Go"), nodes))
    }

    @Test
    fun nodeWithoutResIdOrLabelIsNeverFoundAgain() {
        // A Blinkit product card is clickable but carries nothing to find it by; flows tap its name instead.
        val card = Fixtures.snapshot("synthetic/blinkit-search-results").nodes
            .first { it.clickable && it.res_id.isEmpty() && it.text.isEmpty() && it.desc.isEmpty() }
        assertNull(NodeMatcher.find(card.fingerprint(), live("synthetic/blinkit-search-results")))
    }

    @Test
    fun nothingLiveMatchesNothing() {
        assertNull(NodeMatcher.find(fp("Confirm Uber Go"), emptyList<NodeView>()))
    }

    @Test
    fun fingerprintCopiesTheSnapshotNode() {
        assertEquals(
            NodeFingerprint("com.ubercab:id/confirm_button", "Confirm Uber Go", "", "android.widget.Button", listOf(40, 2110, 1040, 2240)),
            fp("Confirm Uber Go"),
        )
    }

    // ------------------------------------------------------------------ helpers

    /** The fingerprint of the uber-ride-select node with this text. */
    private fun fp(text: String): NodeFingerprint = rideSelect.nodes.first { it.text == text }.fingerprint()
}
