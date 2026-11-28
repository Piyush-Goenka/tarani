package com.cohelper.flows.grocery

import com.cohelper.a11y.exec.A11yActionExecutor
import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Category
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.GroceryItem
import com.cohelper.core.model.GrocerySlots
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.model.decodeSlots
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.ActionOutcome
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.PhraseKey.CANCELLED_OK
import com.cohelper.core.ports.PhraseKey.CART_SUMMARY
import com.cohelper.core.ports.PhraseKey.CASH_UNAVAILABLE
import com.cohelper.core.ports.PhraseKey.DONE_GENERIC
import com.cohelper.core.ports.PhraseKey.NOT_ALLOWED_PAYMENT
import com.cohelper.core.ports.PhraseKey.ORDER_PLACED
import com.cohelper.core.ports.PhraseKey.OVER_CAP
import com.cohelper.core.ports.PhraseKey.REHEARSAL_DONE
import com.cohelper.core.ports.PhraseKey.SERVICE_OFF
import com.cohelper.core.ports.PhraseKey.TRY_AGAIN
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.StepResult
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeConsent
import com.cohelper.fakes.FakeGuardedExecutor
import com.cohelper.fakes.FakeIdSource
import com.cohelper.fakes.FakeOverlayUi
import com.cohelper.fakes.RecordingEventLog
import com.cohelper.flows.grocery.GroceryApp.BLINKIT
import com.cohelper.flows.grocery.GroceryApp.ZEPTO
import com.cohelper.rules.ConsequentialMatcher
import com.cohelper.rules.DefaultGuardedExecutor
import com.cohelper.rules.DefaultRulesEngine
import com.cohelper.testing.FixturePhone
import com.cohelper.testing.Fixtures
import com.cohelper.testing.Transition
import com.cohelper.testing.isBack
import com.cohelper.testing.openApp
import com.cohelper.testing.tapText
import com.cohelper.testing.typeInto
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The grocery flow on a FixturePhone that moves between the Blinkit screens (Fixtures.preferReal), with
 * FakeGuardedExecutor scripting Place order as REHEARSAL_STOP, or the real CH-16 DefaultGuardedExecutor
 * where the rules themselves are under test. Waits run on virtual time, so time-outs cost nothing.
 */
class GroceryFlowTest {

    private val phrases = DefaultPhrases
    private val consent = FakeConsent()
    private val overlay = FakeOverlayUi()
    private val notes = mutableListOf<String>()
    private val log = RecordingEventLog()

    private val launcher = screen("com.android.launcher3")
    private val results = Fixtures.preferReal("blinkit-search-results")
    private val cartCod = Fixtures.preferReal("blinkit-cart-cod")
    private val cartUpi = Fixtures.preferReal("blinkit-cart-upi-only")
    private val isPlaceOrder = tapText("^Place order$")

    private var phone = groceryPhone()
    private lateinit var guarded: FakeGuardedExecutor

    /**
     * launcher -(open Blinkit)-> results (it has the search field, so it stands in for Blinkit's home)
     * -(tap search, type, ADD)-> results -(View cart)-> "cart". [transitions] come first, so they win.
     * "cart-cod" is always there for a flow that switches to Cash on Delivery.
     */
    private fun groceryPhone(
        cart: ScreenSnapshot = cartCod,
        screens: Map<String, ScreenSnapshot> = emptyMap(),
        transitions: List<Transition> = emptyList(),
    ) = FixturePhone(
        screens = mapOf("launcher" to launcher, "results" to results, "cart" to cart, "cart-cod" to cartCod) + screens,
        start = "launcher",
        transitions = transitions + listOf(
            Transition("launcher", openApp(BLINKIT.pkg), "results"),
            Transition("results", tapText(SEARCH), "results"),
            Transition("results", typeInto(SEARCH), "results"),
            Transition("results", tapText("^ADD$"), "results"),
            Transition("results", tapText("(?i)^view cart$"), "cart"),
        ),
    )

    /**
     * The flow on [phone]; without [guardedExecutor], a strict FakeGuardedExecutor over [executor] (the phone
     * itself, or a wrapper that makes it fail like CH-11 does) that stops at Place order.
     */
    private fun flow(
        installed: List<String> = listOf(BLINKIT.pkg),
        guardedExecutor: GuardedExecutor? = null,
        consent: Consent = this.consent,
        executor: ActionExecutor = phone,
    ): GroceryFlow {
        guarded = FakeGuardedExecutor(
            executor,
            script = { action, snapshot, _ -> if (isPlaceOrder(action, snapshot)) StepOutcome.REHEARSAL_STOP else null },
            propagateExecutorFailures = true,
        )
        return GroceryFlow(
            reader = phone, guarded = guardedExecutor ?: guarded, consent = consent, phrases = phrases, overlay = overlay,
            installedApps = { installed }, logStep = { _, message -> notes += message },
        )
    }

    /** The CH-16 rules, consent gate stand-in and log around [phone]: what runs on the parent's phone. */
    private fun realGuarded() = DefaultGuardedExecutor(
        DefaultRulesEngine(), consent, phone, log, EventFactory(FakeClock(), FakeIdSource()), overlay, phrases,
    )

    private fun groceryTask(
        items: List<GroceryItem> = listOf(GroceryItem("capsicum", 1.0, "kg")),
        app: String = "any",
        rehearsal: Boolean = true,
        capInr: Int = 1500,
    ) = TaskContext(
        taskId = "task-1", intent = Intent.GROCERY, slots = encodeSlots(GrocerySlots(items, app)), lang = Lang.HI,
        rehearsal = rehearsal, spendingCapInr = capInr,
    )

    private fun failed(reason: String, key: com.cohelper.core.ports.PhraseKey) = TaskOutcome.Failed(reason, phrases.get(key, Lang.HI))
    private val rehearsalDone get() = TaskOutcome.RehearsalComplete(phrases.get(REHEARSAL_DONE, Lang.HI))
    private val capsicumSummary get() = phrases.get(CART_SUMMARY, Lang.HI, "Capsicum (Shimla Mirch)", "₹45")

    // ------------------------------------------------------------------ the card's tests

    @Test
    fun searchAddAndCartReadback() = runTest {
        consent.answers += true
        assertTrue(flow(installed = listOf(BLINKIT.pkg)).run(groceryTask(items = listOf(GroceryItem("capsicum", 1.0, "kg")))) is TaskOutcome.RehearsalComplete)
        assertTrue(phone.performed.any { it is AgentAction.Type && it.text == "capsicum" && it.submit })
        assertTrue(consent.lastSummary().contains("₹45"))

        assertEquals(capsicumSummary, consent.lastSummary(), "the cart's item name and its To pay total")
        assertEquals(Category.ORDER, consent.calls.single().category)
        assertEquals(45, consent.calls.single().amountInr)
        assertTrue(AgentAction.Tap(results.addIn("Capsicum (Shimla Mirch)").id) in phone.performed, "the named card's ADD, not the distractor")
        val placeOrder = guarded.calls.single { isPlaceOrder(it.action, it.snapshot) }
        assertTrue(Category.ORDER in placeOrder.task.confirmationsGranted, "the flow's own consent reaches the rules")
        assertNull(overlay.banner)
        assertNull(overlay.highlight)
    }

    @Test
    fun codSelectedBeforePlaceOrder() = runTest {
        // cart-upi-only -(tap UPI)-> picker -(tap Cash on Delivery)-> cart-cod; consent comes only after that.
        phone = groceryPhone(
            cart = cartUpi,
            screens = mapOf("picker" to blinkitPicker()),
            transitions = listOf(
                Transition("cart", tapText("^UPI$"), "picker"),
                Transition("picker", tapText("^Cash on Delivery$"), "cart-cod"),
            ),
        )
        consent.answers += true
        val screensWhenAsked = mutableListOf<String>()
        val watching = object : Consent {
            override suspend fun obtain(task: TaskContext, category: Category, summary: String, amountInr: Int?): Boolean {
                screensWhenAsked += phone.current
                return consent.obtain(task, category, summary, amountInr)
            }
        }

        assertEquals(rehearsalDone, flow(consent = watching).run(groceryTask()))
        assertEquals(listOf("cart-cod"), screensWhenAsked, "consent only once the cart shows Cash on Delivery")
        assertEquals(capsicumSummary, consent.lastSummary())
        val placeOrder = guarded.calls.single { isPlaceOrder(it.action, it.snapshot) }
        assertEquals(cartCod, placeOrder.snapshot, "Place order is tapped on the Cash on Delivery cart")
    }

    @Test
    fun noCodFailsBeforeOrder() = runTest {
        // The UPI-only cart doubles as a picker without Cash on Delivery: no cash anywhere.
        phone = groceryPhone(
            cart = cartUpi,
            screens = mapOf("picker" to cartUpi),
            transitions = listOf(Transition("cart", tapText("^UPI$"), "picker")),
        )
        consent.answers += true

        assertEquals(failed("cash_unavailable", CASH_UNAVAILABLE), flow().run(groceryTask()))
        assertTrue(consent.calls.isEmpty(), "consent is never asked")
        assertTrue(guarded.calls.none { isPlaceOrder(it.action, it.snapshot) })
        assertNull(overlay.banner)
    }

    @Test
    fun prefersRequestedApp() = runTest {
        flow(installed = listOf(BLINKIT.pkg, ZEPTO.pkg)).run(groceryTask(app = "zepto"))
        assertEquals(AgentAction.OpenApp(ZEPTO.pkg), phone.performed.first())
    }

    @Test
    fun fallsBackToInstalledApp() = runTest {
        flow(installed = listOf(BLINKIT.pkg)).run(groceryTask(app = "zepto"))
        assertEquals(AgentAction.OpenApp(BLINKIT.pkg), phone.performed.first())
    }

    @Test
    fun multipleItemsAddedInOrder() = runTest {
        consent.answers += true
        val items = listOf(GroceryItem("capsicum", 1.0, "kg"), GroceryItem("green chilli", 100.0, "g"))

        assertEquals(rehearsalDone, flow().run(groceryTask(items = items)))
        val typed = phone.performed.filterIsInstance<AgentAction.Type>()
        assertEquals(listOf("capsicum", "green chilli"), typed.map { it.text })
        assertTrue(typed.all { it.submit })
        val adds = guarded.calls.map { it.action }.filterIsInstance<AgentAction.Tap>().filter { results.nodes.getOrNull(it.node)?.text == "ADD" }
        assertEquals(listOf(results.addIn("Capsicum (Shimla Mirch)").id, results.addIn("Green Chilli").id), adds.map { it.node })
    }

    @Test
    fun noGroceryAppFails() = runTest {
        assertEquals(failed("no_grocery_app", TRY_AGAIN), flow(installed = emptyList()).run(groceryTask()))
        assertTrue(phone.performed.isEmpty(), "nothing performed")
    }

    // ------------------------------------------------------------------ consent and money

    @Test
    fun deniedConsentPlacesNothing() = runTest {
        consent.answers += false
        assertEquals(failed("denied", CANCELLED_OK), flow().run(groceryTask()))
        assertTrue(guarded.calls.none { isPlaceOrder(it.action, it.snapshot) })
    }

    @Test
    fun overCapFailsBeforeConsent() = runTest {
        // The rules would block Place order anyway (OVER_CAP); the flow says so before asking twice.
        assertEquals(failed("over_cap", OVER_CAP), flow().run(groceryTask(capInr = 40)))
        assertTrue(consent.calls.isEmpty())
    }

    @Test
    fun consentOnlyWhenTheRulesAgreeItIsCash() = runTest {
        // The row names Cash on Delivery, but UPI is the method selected in it: CashDetector (CH-16) says no
        // cash, so Place order would be blocked after two yeses. The flow stops before asking.
        val rowId = checkNotNull(cartCod.byText("Cash on Delivery").parent)
        val mixed = cartCod
            .editNodes({ it.text == "Cash on Delivery" }) { it.copy(selected = false) }
            .withChild(rowId) { id -> node(id, rowId, text = "UPI", selected = true, bounds = listOf(124, 2100, 520, 2150)) }
        phone = groceryPhone(cart = mixed)
        consent.answers += true

        assertEquals(failed("cash_unavailable", CASH_UNAVAILABLE), flow().run(groceryTask()))
        assertTrue(consent.calls.isEmpty())
        assertTrue(notes.single().contains("cash check"))
    }

    @Test
    fun cartChangedDuringConsentPlacesNothing() = runTest {
        val dearer = cartCod.editNodes({ it.text == "To pay ₹45" }) { it.copy(text = "To pay ₹60") }
        phone = groceryPhone(screens = mapOf("dearer" to dearer))
        val changing = object : Consent {
            override suspend fun obtain(task: TaskContext, category: Category, summary: String, amountInr: Int?): Boolean {
                phone.current = "dearer" // the total moves while the parent answers
                return true
            }
        }

        assertEquals(failed("cart_changed", TRY_AGAIN), flow(consent = changing).run(groceryTask()))
        assertTrue(guarded.calls.none { isPlaceOrder(it.action, it.snapshot) }, "the parent agreed to ₹45, not ₹60")
    }

    @Test
    fun blockedOrStoppedPlaceOrderSpeaksTheMatchingPhrase() = runTest {
        val cases = listOf(
            Pair(StepOutcome.BLOCKED, BlockReason.CASH_NOT_SELECTED) to failed("cash_not_selected", CASH_UNAVAILABLE),
            Pair(StepOutcome.BLOCKED, BlockReason.OVER_CAP) to failed("over_cap", OVER_CAP),
            Pair(StepOutcome.BLOCKED, BlockReason.PAYMENT_SCREEN) to failed("payment_screen", NOT_ALLOWED_PAYMENT),
            Pair(StepOutcome.STOPPED, BlockReason.STOPPED) to TaskOutcome.Stopped,
        )
        for ((step, expected) in cases) {
            phone = groceryPhone()
            consent.answers += true
            val flow = flow()
            guarded.resultScript = { action, snapshot, task ->
                if (isPlaceOrder(action, snapshot)) StepResult(step.first, task, blockReason = step.second) else null
            }
            assertEquals(expected, flow.run(groceryTask()), "${step.first} ${step.second}")
        }
    }

    // ------------------------------------------------------------------ the real rules (CH-16)

    @Test
    fun realRulesAskOnceAndStopOneTapBeforePlaceOrder() = runTest {
        phone = groceryPhone(
            cart = cartUpi,
            screens = mapOf("picker" to blinkitPicker()),
            transitions = listOf(
                Transition("cart", tapText("^UPI$"), "picker"),
                Transition("picker", tapText("^Cash on Delivery$"), "cart-cod"),
            ),
        )
        consent.answers += true // one yes-yes only: a second question would be refused, and the order denied

        assertEquals(rehearsalDone, flow(guardedExecutor = realGuarded()).run(groceryTask()))
        assertEquals(listOf(capsicumSummary), consent.calls.map { it.summary }, "asked once, never with CONFIRM_GENERIC")
        assertEquals(listOf("REHEARSAL_STOP"), log.ofKind(EventKind.ACTION_BLOCKED).map { it.payload["reason"]?.jsonPrimitive?.content })
        val picker = blinkitPicker()
        assertEquals(AgentAction.Tap(picker.byText("Cash on Delivery").id), phone.performed.last(), "Place order never reached the phone")
    }

    @Test
    fun payLookalikeRowSwitchesThroughANonFinalControl() = runTest {
        // A payment row labelled "Pay using UPI" counts as a final button for the grocery pattern ("pay ..."),
        // so the flow taps the row's own non-final control instead, and no CONFIRM_GENERIC question is asked.
        val rowId = checkNotNull(cartUpi.byText("UPI").parent)
        val lookalike = cartUpi
            .editNodes({ it.id == rowId }) { it.copy(desc = "Pay using UPI") }
            .withChild(rowId) { id -> node(id, rowId, desc = "Change payment method", cls = "android.widget.ImageView", clickable = true, bounds = listOf(452, 2074, 512, 2134)) }
        phone = groceryPhone(
            cart = lookalike,
            screens = mapOf("picker" to blinkitPicker()),
            transitions = listOf(
                Transition("cart", tapText("Pay using|Change payment"), "picker"),
                Transition("picker", tapText("^Cash on Delivery$"), "cart-cod"),
            ),
        )
        consent.answers += true

        assertEquals(rehearsalDone, flow(guardedExecutor = realGuarded()).run(groceryTask()))
        assertEquals(listOf(capsicumSummary), consent.calls.map { it.summary })
    }

    @Test
    fun payLookalikeRowWithOnlyAnUnlabelledControlIsNeverTapped() = runTest {
        // "Pay using UPI" makes the row a final button. Its only other control is a bare chevron: no
        // resource-id, text or desc, so CH-11 could never find it again by fingerprint. Neither is tapped.
        val rowId = checkNotNull(cartUpi.byText("UPI").parent)
        val lookalike = cartUpi
            .editNodes({ it.id == rowId }) { it.copy(desc = "Pay using UPI") }
            .withChild(rowId) { id -> node(id, rowId, cls = "android.widget.ImageView", clickable = true, bounds = listOf(452, 2074, 512, 2134)) }
        val chevron = lookalike.nodes.single { it.parent == rowId && it.clickable }
        assertNull(ConsequentialMatcher.finalButton(lookalike, chevron), "the chevron alone would pass the rules, so only findability keeps it untapped")
        // Holds while CH-16's grocery pattern counts any label starting with "pay"; once CH-50 narrows it,
        // the row is an ordinary tap and payLookalikeRowSwitchesThroughANonFinalControl covers the switch.
        assumeTrue(ConsequentialMatcher.finalButton(lookalike, lookalike.byText("UPI")) != null)
        phone = groceryPhone(cart = lookalike, screens = mapOf("picker" to blinkitPicker()), transitions = listOf(Transition("cart", tapText("Pay using|^UPI$"), "picker")))
        consent.answers += true

        assertEquals(failed("cash_unavailable", CASH_UNAVAILABLE), flow(guardedExecutor = realGuarded()).run(groceryTask()))
        assertTrue(consent.calls.isEmpty(), "no question about a payment row")
        assertEquals("cart", phone.current, "nothing was tapped on the cart")
        assertTrue(log.ofKind(EventKind.ACTION_BLOCKED).isEmpty())
        assertTrue(notes.single().contains("final button"))
    }

    // ------------------------------------------------------------------ the real executor's answers (CH-11)

    @Test
    fun submitUnsupportedTapsTheFirstSuggestion() = runTest {
        // Android 10 keyboards often have no key CH-11 can press: the text is typed, the search not sent.
        val suggestions = blinkitSuggestions("capsicum")
        phone = groceryPhone(
            screens = mapOf("suggestions" to suggestions),
            transitions = listOf(
                Transition("results", typeInto(SEARCH), "suggestions"),
                Transition("suggestions", tapText("^capsicum$"), "results"),
            ),
        )
        consent.answers += true

        assertEquals(rehearsalDone, flow(executor = NoSubmitKey(phone)).run(groceryTask()))
        val typed = guarded.calls.single { it.action is AgentAction.Type }
        assertEquals(A11yActionExecutor.SUBMIT_UNSUPPORTED, typed.result.note)
        assertTrue(guarded.calls.any { it.snapshot == suggestions && it.action == AgentAction.Tap(suggestions.firstSuggestion("capsicum").id) })
        assertEquals(capsicumSummary, consent.lastSummary())
    }

    @Test
    fun submitUnsupportedUsesTheResultsAlreadyShown() = runTest {
        // When the results show as the parent types, the flow goes straight to the named row's ADD.
        consent.answers += true

        assertEquals(rehearsalDone, flow(executor = NoSubmitKey(phone)).run(groceryTask()))
        val steps = guarded.calls.map { call ->
            when (val a = call.action) {
                is AgentAction.Tap -> call.snapshot.nodes.first { it.id == a.node }.let { if (it.editable) "search field" else it.text }
                is AgentAction.Type -> "type ${a.text}"
                is AgentAction.OpenApp -> "open"
                else -> a.toString()
            }
        }
        assertEquals(listOf("open", "search field", "type capsicum", "ADD", "View cart", "Place order"), steps)
    }

    @Test
    fun staleNodeIsFoundAgainOnce() = runTest {
        val add = results.addIn("Capsicum (Shimla Mirch)")
        consent.answers += true

        assertEquals(rehearsalDone, flow(executor = StaleFor(phone, AgentAction.Tap(add.id), times = 1)).run(groceryTask()))
        assertEquals(
            listOf(A11yActionExecutor.STALE_NODE, null),
            guarded.calls.filter { it.action == AgentAction.Tap(add.id) }.map { it.result.note },
            "a fresh snapshot, the same ADD found again, one more tap",
        )
    }

    @Test
    fun nodeStillStaleAfterOneRetryFails() = runTest {
        val add = results.addIn("Capsicum (Shimla Mirch)")
        consent.answers += true

        assertEquals(failed("action_failed", TRY_AGAIN), flow(executor = StaleFor(phone, AgentAction.Tap(add.id), times = 2)).run(groceryTask()))
        assertEquals(2, guarded.calls.count { it.action == AgentAction.Tap(add.id) }, "retried once, not more")
        assertTrue(consent.calls.isEmpty())
    }

    @Test
    fun noScreenIsServiceOff() = runTest {
        phone.current = "no-window" // the accessibility service reads nothing
        assertEquals(failed("no_screen", SERVICE_OFF), flow().run(groceryTask()))
        assertTrue(phone.performed.isEmpty())
    }

    // ------------------------------------------------------------------ quantities, results, screens

    @Test
    fun packsFollowTheQuantity() {
        assertEquals(1, packsFor(GroceryItem("capsicum", 1.0, "kg")))
        assertEquals(2, packsFor(GroceryItem("onion", 1.5, "kg")))
        assertEquals(1, packsFor(GroceryItem("potato", 0.5, "kg")))
        assertEquals(3, packsFor(GroceryItem("eggs", 3.0, null)))
        assertEquals(2, packsFor(GroceryItem("bread", 2.0, "packet")))
        assertEquals(1, packsFor(GroceryItem("paneer", 500.0, "g")), "500 g is half a kilo, not 500 packs")
        assertEquals(2, packsFor(GroceryItem("milk", 1500.0, "ml")))
    }

    @Test
    fun extraPacksTapThePlusInTheAddedRow() = runTest {
        // No synthetic search screen shows a stepper after ADD: replace the Shimla Mirch ADD with one.
        val addId = results.addIn("Capsicum (Shimla Mirch)").id
        val added = results.editNodes({ it.id == addId }) { it.copy(text = "+", desc = "Increase quantity") }
        phone = groceryPhone(
            screens = mapOf("added" to added),
            transitions = listOf(
                Transition("results", tapText("^ADD$"), "added"),
                Transition("added", tapText("^\\+$"), "added"),
                Transition("added", tapText("(?i)^view cart$"), "cart"),
            ),
        )
        consent.answers += true

        assertEquals(rehearsalDone, flow().run(groceryTask(items = listOf(GroceryItem("capsicum", 3.0, null)))))
        val taps = guarded.calls.filter { it.action == AgentAction.Tap(addId) }
        assertEquals(listOf("ADD", "+", "+"), taps.map { it.snapshot.nodes.first { n -> n.id == addId }.text })
    }

    @Test
    fun noMatchingResultAddsTheFirstAndLogsIt() = runTest {
        consent.answers += true
        assertEquals(rehearsalDone, flow().run(groceryTask(items = listOf(GroceryItem("tomato", 1.0, "kg")))))
        assertTrue(AgentAction.Tap(results.addIn("Capsicum (Shimla Mirch)").id) in phone.performed)
        assertTrue(notes.single().contains("tomato"))
    }

    @Test
    fun timedOutWaitIsScreenNotFound() = runTest {
        phone = groceryPhone(transitions = listOf(Transition("results", tapText("(?i)^view cart$"), "results"))) // the cart never opens
        assertEquals(failed("screen_not_found", TRY_AGAIN), flow().run(groceryTask()))
        assertTrue(consent.calls.isEmpty())
    }

    @Test
    fun backReturnsToTheCartWhenThePickerStaysOpen() = runTest {
        phone = groceryPhone(
            cart = cartUpi,
            screens = mapOf("picker" to blinkitPicker(), "picker-cod" to blinkitPicker(codSelected = true)),
            transitions = listOf(
                Transition("cart", tapText("^UPI$"), "picker"),
                Transition("picker", tapText("^Cash on Delivery$"), "picker-cod"),
                Transition("picker-cod", isBack(), "cart-cod"),
            ),
        )
        consent.answers += true

        assertEquals(rehearsalDone, flow().run(groceryTask()))
        assertTrue(AgentAction.Back in phone.performed)
    }

    @Test
    fun badSlotsFailBeforeAnything() = runTest {
        val task = groceryTask().copy(slots = JsonObject(emptyMap()))
        assertEquals(failed("bad_slots", TRY_AGAIN), flow().run(task))
        assertTrue(phone.performed.isEmpty())
    }

    // ------------------------------------------------------------------ a real order (rehearsal off)

    @Test
    fun orderPlacedWhenNotRehearsal() = runTest {
        phone = groceryPhone(screens = mapOf("placed" to blinkitOrderPlaced()), transitions = listOf(Transition("cart", isPlaceOrder, "placed")))
        consent.answers += true
        val outcome = flow(guardedExecutor = FakeGuardedExecutor(phone, propagateExecutorFailures = true)).run(groceryTask(rehearsal = false))
        assertEquals(
            TaskOutcome.Done(phrases.get(ORDER_PLACED, Lang.HI, "Blinkit"), "Order placed in Blinkit: Capsicum (Shimla Mirch), ₹45, cash on delivery"),
            outcome,
        )
    }

    @Test
    fun unconfirmedOrderIsNeverReportedAsAFailureToRetry() = runTest {
        // Place order went through but no confirmation screen is recognised: "try again" could order twice.
        phone = groceryPhone(transitions = listOf(Transition("cart", isPlaceOrder, "cart")))
        consent.answers += true
        val outcome = flow(guardedExecutor = FakeGuardedExecutor(phone, propagateExecutorFailures = true)).run(groceryTask(rehearsal = false))
        val done = assertIs<TaskOutcome.Done>(outcome)
        assertEquals(phrases.get(DONE_GENERIC, Lang.HI), done.sayParent)
        assertTrue(done.summaryEn.contains("no order confirmation was seen"), done.summaryEn)
    }

    // ------------------------------------------------------------------ the debug action (GroceryModule)

    @Test
    fun debugRehearsalAlwaysRehearses() {
        val task = groceryRehearsalTask(AppSettings(rehearsalMode = false, homeLanguage = Lang.BN, spendingCapInr = 900), "task-9")
        assertTrue(task.rehearsal, "the debug action never places a real order")
        assertEquals(Lang.BN, task.lang)
        assertEquals(900, task.spendingCapInr)
        assertEquals(Intent.GROCERY, task.intent)
        assertEquals("task-9", task.taskId)
        assertEquals(GrocerySlots(listOf(GroceryItem("capsicum", 1.0, "kg")), "any"), task.slots.decodeSlots<GrocerySlots>())
        assertEquals("Rehearsal complete: ok", describeOutcome(TaskOutcome.RehearsalComplete("ok")))
        assertEquals("Failed (cash_unavailable): no", describeOutcome(TaskOutcome.Failed("cash_unavailable", "no")))
    }

    private companion object {
        const val SEARCH = "(?i)search"
    }
}

/** CH-11 on the team's Android 10 phone: the text is typed, but no keyboard key could submit it. */
private class NoSubmitKey(private val phone: FixturePhone) : ActionExecutor {
    override suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot): ActionOutcome {
        val outcome = phone.execute(action, snapshot)
        val submitting = action is AgentAction.Type && action.submit
        return if (submitting && outcome == ActionOutcome.Ok) ActionOutcome.Failed(A11yActionExecutor.SUBMIT_UNSUPPORTED) else outcome
    }
}

/** CH-11 not finding [action]'s node on the live screen [times] times (the screen moved), then the phone acts. */
private class StaleFor(private val phone: FixturePhone, private val action: AgentAction, private var times: Int) : ActionExecutor {
    override suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot): ActionOutcome {
        if (action == this.action && times > 0) {
            times--
            return ActionOutcome.Failed(A11yActionExecutor.STALE_NODE)
        }
        return phone.execute(action, snapshot)
    }
}
