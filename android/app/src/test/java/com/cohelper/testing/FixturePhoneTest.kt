package com.cohelper.testing

import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.ActionOutcome
import com.cohelper.core.screen.center
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FixturePhoneTest {

    private val select = Fixtures.snapshot("synthetic/uber-ride-select")
    private val requesting = Fixtures.snapshot("synthetic/uber-requesting")

    // ------------------------------------------------------------------ the card's tests

    @Test
    fun tapMovesToTheNextScreen() = runTest {
        val phone = FixturePhone(
            mapOf("select" to Fixtures.snapshot("synthetic/uber-ride-select"), "req" to Fixtures.snapshot("synthetic/uber-requesting")),
            start = "select", transitions = listOf(Transition("select", tapText("Confirm Uber Go"), "req")),
        )
        val s = phone.snapshot()!!
        val confirm = s.nodes.first { it.text == "Confirm Uber Go" }
        assertEquals(ActionOutcome.Ok, phone.execute(AgentAction.Tap(confirm.id), s))
        assertEquals("req", phone.current)
        assertTrue(phone.snapshot()!!.nodes.any { it.text == "Finding your ride" })
    }

    @Test
    fun unknownTransitionFailsButIsRecorded() = runTest {
        val phone = uberPhone()
        val s = phone.snapshot()!!
        val auto = AgentAction.Tap(s.nodes.first { it.text == "Auto" }.id)
        assertEquals(ActionOutcome.Failed("no_transition"), phone.execute(auto, s))
        assertEquals(listOf<AgentAction>(auto), phone.performed)
        assertEquals(1, phone.performed.size)
        assertEquals("select", phone.current)
    }

    // ------------------------------------------------------------------ the phone

    @Test
    fun waitIsOkWithoutATransition() = runTest {
        val phone = uberPhone()
        assertEquals(ActionOutcome.Ok, phone.execute(AgentAction.Wait(500), select))
        assertEquals("select", phone.current)
        assertEquals(listOf<AgentAction>(AgentAction.Wait(500)), phone.performed)
    }

    @Test
    fun waitFollowsAMatchingTransition() = runTest {
        val phone = FixturePhone(screens(), "select", listOf(Transition("select", { a, _ -> a is AgentAction.Wait }, "req")))
        assertEquals(ActionOutcome.Ok, phone.execute(AgentAction.Wait(1000), select))
        assertEquals("req", phone.current)
    }

    @Test
    fun everyActionIsRecordedInOrder() = runTest {
        val phone = uberPhone()
        val actions = listOf(AgentAction.Back, AgentAction.Done(true, "ok"), tapOn(select, "Confirm Uber Go"), AgentAction.Home)
        val outcomes = actions.map { phone.execute(it, phone.snapshot()!!) }
        assertEquals(actions, phone.performed)
        assertEquals(
            listOf(ActionOutcome.Failed("no_transition"), ActionOutcome.Failed("no_transition"), ActionOutcome.Ok, ActionOutcome.Failed("no_transition")),
            outcomes,
        )
    }

    @Test
    fun onlyTransitionsFromTheCurrentScreenFire() = runTest {
        val phone = FixturePhone(screens(), "req", listOf(Transition("select", tapText("Confirm Uber Go"), "req"), Transition("req", isBack(), "select")))
        assertEquals(ActionOutcome.Failed("no_transition"), phone.execute(tapOn(select, "Confirm Uber Go"), select))
        assertEquals("req", phone.current)
        assertEquals(ActionOutcome.Ok, phone.execute(AgentAction.Back, requesting))
        assertEquals("select", phone.current)
    }

    @Test
    fun theFirstMatchingTransitionWins() = runTest {
        val phone = FixturePhone(
            screens() + ("other" to select), "select",
            listOf(Transition("select", isBack(), "req"), Transition("select", isBack(), "other")),
        )
        phone.execute(AgentAction.Back, select)
        assertEquals("req", phone.current)
    }

    @Test
    fun snapshotIsNullWhenCurrentNamesNoScreen() = runTest {
        val phone = uberPhone()
        phone.current = "service_off"
        assertNull(phone.snapshot())
    }

    @Test
    fun unknownScreenNamesAreRejectedUpFront() {
        assertFailsWith<IllegalArgumentException> { FixturePhone(screens(), "nowhere", emptyList()) }
        assertFailsWith<IllegalArgumentException> { FixturePhone(screens(), "select", listOf(Transition("select", isBack(), "typo"))) }
        assertFailsWith<IllegalArgumentException> { FixturePhone(screens(), "select", listOf(Transition("typo", isBack(), "req"))) }
    }

    // ------------------------------------------------------------------ predicates

    @Test
    fun tapTextMatchesTextDescOrTextBelow() {
        val row = select.nodes.first { it.desc == "Uber Go row" }
        assertTrue(tapText("^Confirm Uber Go$")(tapOn(select, "Confirm Uber Go"), select), "own text")
        assertTrue(tapText("Uber Go row")(AgentAction.Tap(row.id), select), "own desc")
        assertTrue(tapText("₹240")(AgentAction.Tap(row.id), select), "text below the row")
        assertFalse(tapText("₹120")(AgentAction.Tap(row.id), select), "the Auto fare is in another row")
        assertFalse(tapText("Confirm")(AgentAction.Back, select))
        assertFalse(tapText("Confirm")(AgentAction.Tap(999), select), "an id the snapshot does not have")
    }

    @Test
    fun tapOnAChildCountsAsATapOnItsClickableRow() {
        // The executor (CH-11) clicks the nearest clickable ancestor of a node that is not clickable itself.
        val fare = AgentAction.Tap(select.nodes.first { it.text == "₹120" }.id)
        assertTrue(tapText("^Auto$")(fare, select))
        assertFalse(tapText("^Uber Go$")(fare, select))
    }

    @Test
    fun tapXyHitsTheDeepestNodeUnderThePoint() {
        val (x, y) = select.nodes.first { it.text == "Confirm Uber Go" }.center()
        assertTrue(tapText("Confirm Uber Go")(AgentAction.TapXy(x, y), select))
        val (fx, fy) = select.nodes.first { it.text == "₹240" }.center()
        assertTrue(tapText("Uber Go")(AgentAction.TapXy(fx, fy), select), "inside the Uber Go row")
        assertFalse(tapText("Auto")(AgentAction.TapXy(fx, fy), select))
        assertFalse(tapText("Confirm")(AgentAction.TapXy(-5, -5), select), "nothing under the point")
    }

    @Test
    fun openUrlStartingChecksThePrefix() {
        val open = AgentAction.OpenUrl("uber://?action=setPickup&pickup=my_location")
        assertTrue(openUrlStarting("uber://")(open, select))
        assertTrue(openUrlStarting("")(open, select), "an empty prefix accepts any URL")
        assertFalse(openUrlStarting("https://m.uber.com/")(open, select))
        assertFalse(openUrlStarting("uber://")(AgentAction.OpenApp("com.ubercab"), select))
    }

    @Test
    fun typeIntoMatchesTheTargetField() {
        val search = Fixtures.snapshot("synthetic/blinkit-search-results")
        val field = search.nodes.first { it.editable }
        assertTrue(typeInto("(?i)search for")(AgentAction.Type(field.id, "capsicum", submit = true), search), "the field's desc")
        assertFalse(typeInto("(?i)search for")(AgentAction.Tap(field.id), search), "a tap is not typing")
        val otp = Fixtures.snapshot("synthetic/otp-entry")
        assertTrue(typeInto("Enter OTP")(AgentAction.Type(otp.nodes.first { it.editable }.id, "1234", submit = false), otp))
        val header = otp.nodes.first { it.text == "OTP verification" }
        assertFalse(typeInto("Enter OTP")(AgentAction.Type(header.id, "1234", submit = false), otp), "another node")
    }

    @Test
    fun isBackAndOpenAppMatchOnlyTheirAction() {
        assertTrue(isBack()(AgentAction.Back, select))
        assertFalse(isBack()(AgentAction.Home, select))
        assertTrue(openApp("com.grofers.customerapp")(AgentAction.OpenApp("com.grofers.customerapp"), select))
        assertFalse(openApp("com.grofers.customerapp")(AgentAction.OpenApp("com.zeptoconsumerapp"), select))
        assertFalse(openApp("com.grofers.customerapp")(AgentAction.Back, select))
    }

    // ------------------------------------------------------------------ helpers

    private fun screens(): Map<String, ScreenSnapshot> = mapOf("select" to select, "req" to requesting)

    private fun uberPhone() = FixturePhone(screens(), "select", listOf(Transition("select", tapText("Confirm Uber Go"), "req")))

    private fun tapOn(s: ScreenSnapshot, text: String) = AgentAction.Tap(s.nodes.first { it.text == text }.id)
}
