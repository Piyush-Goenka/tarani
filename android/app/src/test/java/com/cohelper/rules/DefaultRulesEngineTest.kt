package com.cohelper.rules

import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Category.BOOKING
import com.cohelper.core.model.Category.FORM_SUBMIT
import com.cohelper.core.model.Category.ORDER
import com.cohelper.core.model.Category.RIDE_REQUEST
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.BlockReason.BLOCKED_APP
import com.cohelper.core.ports.BlockReason.BLOCKED_URL
import com.cohelper.core.ports.BlockReason.CASH_NOT_SELECTED
import com.cohelper.core.ports.BlockReason.OVER_CAP
import com.cohelper.core.ports.BlockReason.PAYMENT_SCREEN
import com.cohelper.core.ports.BlockReason.REHEARSAL_STOP
import com.cohelper.core.ports.BlockReason.SENSITIVE_FIELD
import com.cohelper.core.ports.BlockReason.STEP_LIMIT
import com.cohelper.core.ports.BlockReason.STOPPED
import com.cohelper.core.ports.RuleDecision
import com.cohelper.core.ports.RuleDecision.Allow
import com.cohelper.core.ports.RuleDecision.Block
import com.cohelper.core.ports.RuleDecision.NeedsConfirmation
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.screen.center
import com.cohelper.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DefaultRulesEngineTest {

    private val engine = DefaultRulesEngine()

    private fun eval(action: AgentAction, path: String, task: TaskContext): RuleDecision =
        engine.evaluate(action, Fixtures.snapshot(path), task)

    /** Builds the action from the screen's own nodes, then evaluates it on that screen. */
    private fun eval(build: (ScreenSnapshot) -> AgentAction, path: String, task: TaskContext): RuleDecision {
        val s = Fixtures.snapshot(path)
        return engine.evaluate(build(s), s, task)
    }

    private fun tapText(text: String): (ScreenSnapshot) -> AgentAction = { s -> AgentAction.Tap(s.byText(text).id) }

    private fun tapAny(): (ScreenSnapshot) -> AgentAction = { s -> AgentAction.Tap(s.nodes.first { it.clickable }.id) }

    private fun typeInto(text: String, value: String): (ScreenSnapshot) -> AgentAction =
        { s -> AgentAction.Type(s.byText(text).id, value, submit = false) }

    private fun category(text: String, pkg: String) = ConsequentialMatcher.category(node(text = text, clickable = true), pkg)

    @Test
    fun stopWins() =
        assertEquals(Block(STOPPED), eval(tapText("Confirm Uber Go"), "synthetic/uber-ride-select", task(stopRequested = true)))

    @Test
    fun stepLimit() = assertEquals(Block(STEP_LIMIT), eval(tapText("Auto"), "synthetic/uber-ride-select", task(stepCount = 30)))

    @Test
    fun backAllowedOnBlockedApp() = assertEquals(Allow, eval(AgentAction.Back, "synthetic/upi-pin", task()))

    @Test
    fun blockedAppScreen() = assertEquals(Block(BLOCKED_APP), eval(tapAny(), "synthetic/upi-pin", task()))

    @Test
    fun openAppOutsideAllowlistBlocked() =
        assertEquals(Block(BLOCKED_APP), eval(AgentAction.OpenApp("com.whatsapp"), "synthetic/uber-ride-select", task()))

    @Test
    fun openUrlRules() {
        assertEquals(Block(BLOCKED_URL), eval(AgentAction.OpenUrl("https://paytm.com/x"), "synthetic/uber-ride-select", task()))
        // Decided before the screen's own app is checked, so an allowed link can leave a blocked app.
        assertEquals(Allow, eval(AgentAction.OpenUrl("uber://?action=setPickup"), "synthetic/upi-pin", task()))
    }

    @Test
    fun paymentScreenBlocks() =
        assertEquals(Block(PAYMENT_SCREEN), eval(typeInto("Enter OTP", "1234"), "synthetic/otp-entry", task()))

    @Test
    fun sensitiveFieldBlocks() {
        val s = snapshotOf(
            "com.ubercab",
            node(0, null, desc = "Account password", cls = "android.widget.EditText", clickable = true, editable = true, sensitive = true),
            node(1, null, desc = "Promo code", cls = "android.widget.EditText", clickable = true, editable = true),
        )
        assertEquals(Block(SENSITIVE_FIELD), engine.evaluate(AgentAction.Type(0, "secret", submit = false), s, task()))
        assertEquals(Allow, engine.evaluate(AgentAction.Type(1, "SAVE10", submit = false), s, task()))
    }

    @Test
    fun consequentialNeedsConfirmation() {
        val d = eval(tapText("Confirm Uber Go"), "synthetic/uber-ride-select", task()) as NeedsConfirmation
        assertEquals(RIDE_REQUEST, d.category)
        assertEquals(240, d.amountInr)
        assertTrue(d.summary.contains("Confirm Uber Go"))
        assertEquals("Confirm Uber Go, ₹240", d.summary)
    }

    @Test
    fun confirmedTapAllowed() = assertEquals(
        Allow,
        eval(tapText("Confirm Uber Go"), "synthetic/uber-ride-select", task(granted = setOf(RIDE_REQUEST), rehearsal = false)),
    )

    @Test
    fun rehearsalStopsAfterConfirmation() = assertEquals(
        Block(REHEARSAL_STOP),
        eval(tapText("Confirm Uber Go"), "synthetic/uber-ride-select", task(granted = setOf(RIDE_REQUEST), rehearsal = true)),
    )

    @Test
    fun cashRequiredForRides() =
        assertEquals(Block(CASH_NOT_SELECTED), eval(tapText("Confirm Uber Go"), "synthetic/uber-ride-select-upi", task()))

    @Test
    fun cashRequiredForOrders() {
        assertEquals(Block(CASH_NOT_SELECTED), eval(tapText("Place order"), "synthetic/blinkit-cart-upi-only", task()))
        assertTrue(eval(tapText("Place order"), "synthetic/blinkit-cart-cod", task()) is NeedsConfirmation)
    }

    @Test
    fun groceryPaymentControlsAndCheckoutHaveDifferentRules() {
        for (pkg in listOf("com.grofers.customerapp", "com.zeptoconsumerapp")) {
            for (label in listOf("PAY USING", "Pay using UPI", "Payment method", "Pay on delivery")) {
                assertNull(category(label, pkg), label)
            }
            for (label in listOf("Place order", "Order now", "Pay", "Pay ₹45", "Pay now", "Pay using UPI ₹45", "Proceed to pay", "Click to Pay")) {
                assertEquals(ORDER, category(label, pkg), label)
            }
        }
    }

    @Test
    fun overCapBlocks() = assertEquals(Block(OVER_CAP), eval(tapText("Place order"), "synthetic/blinkit-cart-cod", task(capInr = 40)))

    @Test
    fun hindiButtonDetected() =
        assertEquals(RIDE_REQUEST, ConsequentialMatcher.category(node(text = "बुक करें", clickable = true), "com.ubercab"))

    @Test
    fun confirmPickupIsNotFinal() =
        assertNull(ConsequentialMatcher.category(node(text = "Confirm pickup", clickable = true), "com.ubercab"))

    @Test
    fun tapXyResolvesToNodeUnderPoint() {
        val s = Fixtures.snapshot("synthetic/uber-ride-select")
        val (x, y) = s.byText("Confirm Uber Go").center()
        val d = engine.evaluate(AgentAction.TapXy(x, y), s, task()) as NeedsConfirmation
        assertEquals(RIDE_REQUEST, d.category)
        assertEquals(240, d.amountInr)
    }

    @Test
    fun ordinaryStepsAreAllowed() {
        val s = Fixtures.snapshot("synthetic/uber-ride-select")
        assertEquals(Allow, engine.evaluate(AgentAction.Tap(s.byText("Auto").id), s, task())) // a ride row
        assertEquals(Allow, engine.evaluate(AgentAction.Tap(s.byText("Cash").id), s, task())) // the payment row
        val (x, y) = s.byText("Auto").center()
        assertEquals(Allow, engine.evaluate(AgentAction.TapXy(x, y), s, task()))
        assertEquals(Allow, engine.evaluate(AgentAction.Scroll("down", 5), s, task()))
        assertEquals(Allow, engine.evaluate(AgentAction.Wait(500), s, task()))
    }

    @Test
    fun everyUberRideButtonIsFinalExceptConfirmPickup() {
        // CH-18's REQUEST_BUTTON also presses "Confirm Go Sedan" and "Confirm Premier", so they must stop too.
        for (text in listOf("Confirm Uber Go", "Confirm Auto", "Confirm Go Sedan", "Confirm Premier", "Confirm Moto", "Request Uber XL", "Book now")) {
            assertEquals(RIDE_REQUEST, category(text, "com.ubercab"), text)
        }
        for (text in listOf("Confirm pickup", "Choose a ride", "Payment options", "Cash")) {
            assertNull(category(text, "com.ubercab"), text)
        }
    }

    @Test
    fun categoryComesFromThePackage() {
        assertEquals(RIDE_REQUEST, category("Confirm pickup", "com.olacabs.customer")) // generic words: any "confirm"
        assertEquals(ORDER, category("Place order", "in.swiggy.android"))
        assertEquals(ORDER, category("Pay ₹45", "com.zeptoconsumerapp"))
        assertEquals(BOOKING, category("Book appointment", "com.practo.fabric"))
        assertEquals(FORM_SUBMIT, category("Submit", "com.android.chrome"))
        assertEquals(FORM_SUBMIT, category("सबमिट करें", "com.android.chrome"))
        assertEquals(BOOKING, category("Send", "com.android.chrome")) // a final button, but not a submit
        assertEquals(BOOKING, category("Call", "com.google.android.apps.maps"))
        assertNull(category("Next", "com.android.chrome"))
        assertNull(category("Directions", "com.google.android.apps.maps"))
        // A grocery app has its own list, so the generic "confirm" does not count there.
        assertNull(category("Confirm location", "com.grofers.customerapp"))
    }

    @Test
    fun tapInsideAFinalButtonStillNeedsConfirmation() {
        // The bar is one clickable button: tapping its price text, or the bar itself, presses "Place order".
        val s = snapshotOf(
            "com.grofers.customerapp",
            node(0, null, "Cash on Delivery", selected = true, bounds = listOf(0, 1800, 1080, 1900)),
            node(1, null, cls = "android.view.ViewGroup", clickable = true, bounds = listOf(0, 2000, 1080, 2200)),
            node(2, 1, "₹45", bounds = listOf(40, 2040, 300, 2160)),
            node(3, 1, "Place order", bounds = listOf(500, 2040, 1040, 2160)),
        )
        assertEquals(NeedsConfirmation(ORDER, "Place order, ₹45", 45), engine.evaluate(AgentAction.Tap(2), s, task()))
        assertEquals(NeedsConfirmation(ORDER, "Place order, ₹45", 45), engine.evaluate(AgentAction.Tap(1), s, task()))
    }

    @Test
    fun gestureTapsCountEveryButtonUnderThePoint() {
        // A label drawn over the button: the deepest node at the point is the label, but a tap there
        // presses the button. A tap on the label by id lands there too, because nothing clickable holds it.
        val s = snapshotOf(
            "com.grofers.customerapp",
            node(0, null, "Cash on Delivery", selected = true, bounds = listOf(0, 1800, 1080, 1900)),
            node(1, null, "Place order", cls = "android.widget.Button", clickable = true, bounds = listOf(0, 2000, 1080, 2200)),
            node(2, null, "Free delivery", bounds = listOf(0, 2000, 1080, 2200)),
        )
        assertTrue(engine.evaluate(AgentAction.TapXy(540, 2100), s, task()) is NeedsConfirmation)
        assertTrue(engine.evaluate(AgentAction.Tap(2), s, task()) is NeedsConfirmation)
    }

    @Test
    fun summaryLeavesOutAnUnknownAmount() {
        val s = snapshotOf("com.android.chrome", node(0, null, "Submit", cls = "android.widget.Button", clickable = true))
        assertEquals(NeedsConfirmation(FORM_SUBMIT, "Submit", null), engine.evaluate(AgentAction.Tap(0), s, task()))
    }
}
