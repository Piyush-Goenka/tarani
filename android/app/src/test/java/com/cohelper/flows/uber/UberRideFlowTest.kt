package com.cohelper.flows.uber

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Category
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.RideSlots
import com.cohelper.core.model.SavedPlace
import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.PhraseKey.CANCELLED_OK
import com.cohelper.core.ports.PhraseKey.CASH_UNAVAILABLE
import com.cohelper.core.ports.PhraseKey.NOT_ALLOWED_PAYMENT
import com.cohelper.core.ports.PhraseKey.PLACE_UNKNOWN
import com.cohelper.core.ports.PhraseKey.REHEARSAL_DONE
import com.cohelper.core.ports.PhraseKey.RIDE_BOOKED
import com.cohelper.core.ports.PhraseKey.RIDE_SUMMARY
import com.cohelper.core.ports.PhraseKey.SECOND_CONFIRM
import com.cohelper.core.ports.PhraseKey.SERVICE_OFF
import com.cohelper.core.ports.PhraseKey.TRY_AGAIN
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.StepResult
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.core.ports.YesNo
import com.cohelper.core.screen.nodeById
import com.cohelper.core.screen.textBelow
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeConfirmationUi
import com.cohelper.fakes.FakeConsent
import com.cohelper.fakes.FakeGuardedExecutor
import com.cohelper.fakes.FakeIdSource
import com.cohelper.fakes.FakeOverlayUi
import com.cohelper.fakes.FakeSettingsStore
import com.cohelper.fakes.RecordingEventLog
import com.cohelper.rules.ConsentGate
import com.cohelper.rules.DefaultGuardedExecutor
import com.cohelper.rules.DefaultRulesEngine
import com.cohelper.testing.FixturePhone
import com.cohelper.testing.Fixtures
import com.cohelper.testing.Transition
import com.cohelper.testing.openUrlStarting
import com.cohelper.testing.tapText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The scripted Uber flow on a [FixturePhone] over the Uber screens ([Fixtures.preferReal]: real dumps once
 * CH-04 adds them, synthetic until then). The guarded executor is CH-02's fake, which fails any tap the
 * phone has no transition for, except in the last section, which runs CH-16's real rules engine, consent
 * gate and guarded executor.
 */
@OptIn(ExperimentalCoroutinesApi::class) // currentTime and runCurrent, to drive virtual time
class UberRideFlowTest {

    private val phrases = DefaultPhrases
    private val settings = FakeSettingsStore(AppSettings(savedPlaces = listOf(MANDIR, ASHA)))
    private val consent = FakeConsent()
    private val overlay = FakeOverlayUi()

    private val afterDeeplink = Fixtures.preferReal("uber-after-deeplink")
    private val rideSelect = Fixtures.preferReal("uber-ride-select")
    private val rideSelectUpi = Fixtures.preferReal("uber-ride-select-upi")
    private val autoSelected = rideSelect.changing(UberSelectors.REQUEST_BUTTON) { it.copy(text = CONFIRM_AUTO, desc = "") }
    private val screens: Map<String, ScreenSnapshot> = mapOf(
        HOME to screenOf("com.cohelper.app", node(0, text = "Co-helper")),
        PICKUP to afterDeeplink,
        // The pickup button 120 px higher, as after Uber redraws its sheet.
        PICKUP_MOVED to afterDeeplink.changing(UberSelectors.PICKUP_CONFIRM) { n ->
            n.copy(bounds = listOf(n.bounds[0], n.bounds[1] - 120, n.bounds[2], n.bounds[3] - 120))
        },
        PICKUP_WITHOUT_PROMPT to afterDeeplink.changing(UberSelectors.PICKUP_STAGE) { it.copy(text = "Review your ride") },
        LIST to rideSelect,
        LIST_AUTO to autoSelected,
        LIST_UPI to rideSelectUpi,
        LIST_AUTO_UPI to rideSelectUpi.changing(UberSelectors.REQUEST_BUTTON) { it.copy(text = CONFIRM_AUTO, desc = "") },
        LIST_NO_AUTO to rideSelect.changing(UberSelectors.RIDE_AUTO) { it.copy(text = "Rickshaw", desc = "") },
        // The request button now names another ride, and still matches REQUEST_BUTTON.
        LIST_RELABELLED to autoSelected.changing(UberSelectors.REQUEST_BUTTON) { it.copy(text = RELABELLED, desc = "") },
        LIST_REPRICED to autoSelected.changing(Regex("^$AUTO_FARE$")) { it.copy(text = "₹180") },
        PICKER to Fixtures.preferReal("uber-payment-picker"),
        // The card's "payment picker without Cash": the UPI ride list stands in for it.
        NO_CASH_PICKER to Fixtures.preferReal("uber-ride-select-upi"),
        REQUESTING to Fixtures.preferReal("uber-requesting"),
        POPUP to screenOf(
            "com.ubercab",
            node(0, text = "Try Uber Moto: quick bike rides", bounds = listOf(64, 1500, 1016, 1600)),
            node(1, text = "Not now", cls = "android.widget.Button", bounds = listOf(40, 2110, 1040, 2240), clickable = true),
        ),
    )

    private val open = Transition(HOME, openUrlStarting("uber://"), PICKUP)
    private val confirmPickup = Transition(PICKUP, tapText(TAP_PICKUP), LIST)
    private val chooseAuto = Transition(LIST, tapText(TAP_AUTO), LIST_AUTO)
    private val chooseAutoUpi = Transition(LIST_UPI, tapText(TAP_AUTO), LIST_AUTO_UPI)
    private val request = Transition(LIST_AUTO, tapText(TAP_REQUEST), REQUESTING)

    private lateinit var phone: FixturePhone
    private lateinit var guarded: FakeGuardedExecutor

    /**
     * A phone on [start] with [transitions]. Every tap without a transition fails the step, and with
     * [rehearsalStop] the guarded executor answers the tap on the request button with REHEARSAL_STOP.
     */
    private fun given(start: String, vararg transitions: Transition, rehearsalStop: Boolean = true) {
        phone = FixturePhone(screens, start, transitions.toList())
        guarded = FakeGuardedExecutor(
            phone,
            script = { action, snapshot, _ -> if (rehearsalStop && tapsRequest(action, snapshot)) StepOutcome.REHEARSAL_STOP else null },
            propagateExecutorFailures = true,
        )
    }

    private fun flow(guarded: GuardedExecutor = this.guarded, consent: Consent = this.consent, waitTimeoutMs: Long = 12_000) =
        UberRideFlow(phone, guarded, consent, settings, phrases, overlay, waitTimeoutMs)

    private fun rideTask(
        placeLabel: String? = MANDIR.label,
        destination: String = "mandir",
        rideType: String = "auto",
        rehearsal: Boolean = true,
        lang: Lang = Lang.HI,
    ) = TaskContext(
        taskId = "task-1", intent = Intent.RIDE, slots = encodeSlots(RideSlots(placeLabel, destination, rideType)),
        lang = lang, rehearsal = rehearsal, spendingCapInr = 1500,
    )

    private fun hi(key: PhraseKey, vararg args: String) = phrases.get(key, Lang.HI, *args)

    // ------------------------------------------------------------------ the card's tests

    @Test
    fun happyPathRehearsal() = runTest {
        // after-deeplink -(tap Confirm pickup)-> ride-select; tapping REQUEST_BUTTON is scripted as REHEARSAL_STOP
        given(HOME, open, confirmPickup, chooseAuto)
        consent.answers += true
        assertEquals(TaskOutcome.RehearsalComplete(hi(REHEARSAL_DONE)), flow().run(rideTask(rideType = "auto")))
        assertEquals("uber://", (phone.performed.first() as AgentAction.OpenUrl).url.take(7))
        assertEquals(hi(RIDE_SUMMARY, AUTO, AUTO_FARE, AUTO_ETA), consent.lastSummary()) // RIDE_SUMMARY args: ride, fare, eta

        assertEquals(UberDeepLink.build(MANDIR), (phone.performed.first() as AgentAction.OpenUrl).url)
        assertEquals(listOf("open_url", "Confirm pickup", AUTO, CONFIRM_AUTO), pressed())
        assertEquals(3, phone.performed.size, "the request tap stayed behind the guard")
        val asked = consent.calls.single()
        assertEquals(Category.RIDE_REQUEST, asked.category)
        assertEquals(120, asked.amountInr)
        // CH-16: the final tap carries the parent's yes, so the real executor does not ask a third and fourth time.
        assertEquals(setOf(Category.RIDE_REQUEST), guarded.calls.last().task.confirmationsGranted)
        // Each step continues with the task the step before returned.
        assertEquals(listOf(0, 1, 2, 3), guarded.calls.map { it.task.stepCount })
        assertOverlayCleared()
    }

    @Test
    fun switchesToCash() = runTest {
        // start on ride-select-upi -(tap UPI row)-> payment-picker -(tap Cash)-> ride-select; then consent is asked
        given(
            HOME,
            Transition(HOME, openUrlStarting("uber://"), LIST_UPI),
            chooseAutoUpi,
            Transition(LIST_AUTO_UPI, tapText(TAP_UPI_ROW), PICKER),
            Transition(PICKER, tapText(TAP_CASH), LIST_AUTO),
        )
        consent.answers += true
        assertEquals(TaskOutcome.RehearsalComplete(hi(REHEARSAL_DONE)), flow().run(rideTask()))
        assertEquals(listOf("open_url", AUTO, "UPI", "Cash", CONFIRM_AUTO), pressed())
        assertEquals(4, consent.calls.single().task.stepCount, "consent was asked before Cash was chosen")
        assertEquals(hi(RIDE_SUMMARY, AUTO, AUTO_FARE, AUTO_ETA), consent.lastSummary())
        assertOverlayCleared()
    }

    @Test
    fun noCashFails() = runTest {
        // the payment picker has no Cash (ride-select-upi stands in for it)
        given(
            HOME,
            Transition(HOME, openUrlStarting("uber://"), LIST_UPI),
            chooseAutoUpi,
            Transition(LIST_AUTO_UPI, tapText(TAP_UPI_ROW), NO_CASH_PICKER),
        )
        consent.answers += true
        assertEquals(TaskOutcome.Failed("cash_unavailable", hi(CASH_UNAVAILABLE)), flow().run(rideTask()))
        assertTrue(consent.calls.isEmpty(), "consent was asked")
        assertEquals(listOf("open_url", AUTO, "UPI"), pressed())
        assertOverlayCleared()
    }

    @Test
    fun unknownPlaceFailsBeforeOpening() = runTest {
        given(HOME, open)
        assertEquals(
            TaskOutcome.Failed("place_unknown", hi(PLACE_UNKNOWN, "Dadi ka ghar")),
            flow().run(rideTask(placeLabel = "Dadi ka ghar", destination = "Dadi ka ghar")),
        )
        assertTrue(phone.performed.isEmpty())
        assertTrue(guarded.calls.isEmpty())
        // While a question is pending the query may be blank: the phrase names the label instead.
        assertEquals(
            TaskOutcome.Failed("place_unknown", hi(PLACE_UNKNOWN, "Dadi ka ghar")),
            flow().run(rideTask(placeLabel = "Dadi ka ghar", destination = "")),
        )
        assertTrue(phone.performed.isEmpty())
        assertOverlayCleared()
    }

    @Test
    fun deniedConsentEndsWithoutRequest() = runTest {
        given(HOME, open, confirmPickup, chooseAuto, request)
        consent.answers += false
        assertEquals(TaskOutcome.Failed("denied", hi(CANCELLED_OK)), flow().run(rideTask()))
        assertEquals(listOf("open_url", "Confirm pickup", AUTO), pressed())
        assertEquals(LIST_AUTO, phone.current)
        assertOverlayCleared()
    }

    @Test
    fun bookedWhenNotRehearsal() = runTest {
        // the guarded tap returns OK -> ride-select -(tap)-> requesting -> Done(RIDE_BOOKED(...))
        given(HOME, open, confirmPickup, chooseAuto, request, rehearsalStop = false)
        consent.answers += true
        assertEquals(
            TaskOutcome.Done(hi(RIDE_BOOKED, AUTO, AUTO_ETA), "Ride requested: $AUTO to Hanuman Mandir, $AUTO_FARE"),
            flow().run(rideTask(rehearsal = false)),
        )
        assertEquals(REQUESTING, phone.current)
        assertOverlayCleared()
    }

    // ------------------------------------------------------------------ the place

    @Test
    fun placeIsFoundInTheDestinationWhenThereIsNoLabel() = runTest {
        given(HOME, open, confirmPickup, chooseAuto)
        consent.answers += true
        flow().run(rideTask(placeLabel = null, destination = "asha ka ghar le chalo"))
        assertEquals(UberDeepLink.build(ASHA), (phone.performed.first() as AgentAction.OpenUrl).url)
    }

    @Test
    fun labelMatchIgnoresCaseAndWinsOverTheDestination() = runTest {
        given(HOME, open, confirmPickup, chooseAuto)
        consent.answers += true
        flow().run(rideTask(placeLabel = "HANUMAN mandir", destination = "asha ka ghar"))
        assertEquals(UberDeepLink.build(MANDIR), (phone.performed.first() as AgentAction.OpenUrl).url)
    }

    @Test
    fun slotsThatAreNotARideFailBeforeOpening() = runTest {
        given(HOME, open)
        assertEquals(TaskOutcome.Failed("bad_slots", hi(TRY_AGAIN)), flow().run(rideTask().copy(slots = JsonObject(emptyMap()))))
        assertTrue(phone.performed.isEmpty())
    }

    // ------------------------------------------------------------------ the ride list and the ride

    @Test
    fun carRideReadsTheCarRow() = runTest {
        given(HOME, open, confirmPickup, Transition(LIST, tapText(TAP_CAR), LIST))
        consent.answers += true
        flow().run(rideTask(rideType = "car"))
        assertEquals(hi(RIDE_SUMMARY, CAR, CAR_FARE, CAR_ETA), consent.lastSummary())
        assertEquals(240, consent.calls.single().amountInr)
        assertEquals(listOf("open_url", "Confirm pickup", CAR, "Confirm Uber Go"), pressed())
    }

    @Test
    fun anyRideTakesAnAutoFirst() = runTest {
        given(HOME, open, confirmPickup, chooseAuto)
        consent.answers += true
        flow().run(rideTask(rideType = "any"))
        assertEquals(hi(RIDE_SUMMARY, AUTO, AUTO_FARE, AUTO_ETA), consent.lastSummary())
    }

    @Test
    fun anyRideTakesACarWhenThereIsNoAuto() = runTest {
        given(HOME, Transition(HOME, openUrlStarting("uber://"), LIST_NO_AUTO), Transition(LIST_NO_AUTO, tapText(TAP_CAR), LIST_NO_AUTO))
        consent.answers += true
        flow().run(rideTask(rideType = "any"))
        assertEquals(hi(RIDE_SUMMARY, CAR, CAR_FARE, CAR_ETA), consent.lastSummary())
    }

    @Test
    fun mismatchedCheckoutButtonStopsBeforeConsent() = runTest {
        given(HOME, open, confirmPickup, Transition(LIST, tapText(TAP_AUTO), LIST))
        assertEquals(TaskOutcome.Failed("screen_not_found", hi(TRY_AGAIN)), flow().run(rideTask()))
        assertTrue(consent.calls.isEmpty())
        assertEquals(listOf("open_url", "Confirm pickup", AUTO), pressed())
    }

    @Test
    fun missingRideTypeTimesOut() = runTest {
        given(HOME, Transition(HOME, openUrlStarting("uber://"), LIST_NO_AUTO))
        assertEquals(TaskOutcome.Failed("screen_not_found", hi(TRY_AGAIN)), flow().run(rideTask(rideType = "auto")))
        assertTrue(consent.calls.isEmpty())
        assertEquals(listOf("open_url"), pressed())
    }

    @Test
    fun popupIsDismissedBeforeThePickupScreen() = runTest {
        given(HOME, Transition(HOME, openUrlStarting("uber://"), POPUP), Transition(POPUP, tapText("^Not now$"), PICKUP), confirmPickup, chooseAuto)
        consent.answers += true
        assertEquals(TaskOutcome.RehearsalComplete(hi(REHEARSAL_DONE)), flow().run(rideTask()))
        assertEquals(listOf("open_url", "Not now", "Confirm pickup", AUTO, CONFIRM_AUTO), pressed())
    }

    @Test
    fun popupIsTappedOnlyOnce() = runTest {
        // "Not now" leaves the popup in place: the flow does not tap it again, and gives up after the wait.
        given(HOME, Transition(HOME, openUrlStarting("uber://"), POPUP), Transition(POPUP, tapText("^Not now$"), POPUP))
        assertEquals(TaskOutcome.Failed("screen_not_found", hi(TRY_AGAIN)), flow().run(rideTask()))
        assertEquals(listOf("open_url", "Not now"), pressed())
    }

    @Test
    fun uberThatDoesNotOpenEndsTheRideAtOnce() = runTest {
        // No transition for the link: the phone answers Failed("no_transition"), as a refused launch would.
        given(HOME)
        assertEquals(TaskOutcome.Failed("no_transition", hi(TRY_AGAIN)), flow().run(rideTask()))
        assertEquals(listOf("open_url"), pressed())
        assertEquals(0, currentTime, "waited for a screen after the link failed")
    }

    @Test
    fun waitThatTimesOutIsScreenNotFound() = runTest {
        // Uber opens on a screen with neither the pickup button nor the ride list.
        given(HOME, Transition(HOME, openUrlStarting("uber://"), REQUESTING))
        assertEquals(TaskOutcome.Failed("screen_not_found", hi(TRY_AGAIN)), flow(waitTimeoutMs = 3_000).run(rideTask()))
        assertEquals(3_000, currentTime)
        assertOverlayCleared()
    }

    @Test
    fun confirmPickupIsOnlyPressedOnThePickupSelectionScreen() = runTest {
        given(HOME, Transition(HOME, openUrlStarting("uber://"), PICKUP_WITHOUT_PROMPT))
        assertEquals(TaskOutcome.Failed("screen_not_found", hi(TRY_AGAIN)), flow().run(rideTask()))
        assertEquals(listOf("open_url"), pressed())
    }

    @Test
    fun stillNotCashAfterPickingItFails() = runTest {
        given(
            HOME,
            Transition(HOME, openUrlStarting("uber://"), LIST_UPI),
            chooseAutoUpi,
            Transition(LIST_AUTO_UPI, tapText(TAP_UPI_ROW), PICKER),
            Transition(PICKER, tapText(TAP_CASH), LIST_AUTO_UPI),
        )
        consent.answers += true
        assertEquals(TaskOutcome.Failed("cash_unavailable", hi(CASH_UNAVAILABLE)), flow().run(rideTask()))
        assertTrue(consent.calls.isEmpty(), "consent was asked")
        assertEquals(listOf("open_url", AUTO, "UPI", "Cash"), pressed())
    }

    // ------------------------------------------------------------------ the final tap

    @Test
    fun blockedFinalTapSaysWhy() = runTest {
        val phraseFor = mapOf(
            BlockReason.PAYMENT_SCREEN to NOT_ALLOWED_PAYMENT,
            BlockReason.BLOCKED_APP to NOT_ALLOWED_PAYMENT,
            BlockReason.BLOCKED_URL to NOT_ALLOWED_PAYMENT,
            BlockReason.CASH_NOT_SELECTED to CASH_UNAVAILABLE,
            BlockReason.OVER_CAP to PhraseKey.OVER_CAP,
            BlockReason.SENSITIVE_FIELD to TRY_AGAIN,
            BlockReason.STEP_LIMIT to TRY_AGAIN,
        )
        for ((reason, phrase) in phraseFor) {
            given(HOME, open, confirmPickup, chooseAuto)
            consent.answers += true
            guarded.resultScript = { action, snapshot, task ->
                if (tapsRequest(action, snapshot)) StepResult(StepOutcome.BLOCKED, task, blockReason = reason) else null
            }
            assertEquals(TaskOutcome.Failed(reason.name.lowercase(), hi(phrase)), flow().run(rideTask()), "$reason")
            assertOverlayCleared()
        }
    }

    @Test
    fun stopAtTheFinalTapIsStopped() = runTest {
        given(HOME, open, confirmPickup, chooseAuto)
        consent.answers += true
        guarded.resultScript = { action, snapshot, task ->
            if (tapsRequest(action, snapshot)) StepResult(StepOutcome.STOPPED, task, blockReason = BlockReason.STOPPED) else null
        }
        assertEquals(TaskOutcome.Stopped, flow().run(rideTask()))
        assertOverlayCleared()
    }

    @Test
    fun requestWithoutTheSearchingScreenIsNotCalledBooked() = runTest {
        // The request tap went through, but Uber never shows that it is finding a ride. A ride may be on its way,
        // so the flow must not say it is booked, and the family log gets its own reason.
        given(HOME, open, confirmPickup, chooseAuto, Transition(LIST_AUTO, tapText(TAP_REQUEST), LIST_AUTO), rehearsalStop = false)
        consent.answers += true
        assertEquals(TaskOutcome.Failed("request_unconfirmed", hi(TRY_AGAIN)), flow().run(rideTask(rehearsal = false)))
        assertEquals(15_000, currentTime, "the searching screen gets 15 s")
    }

    // ------------------------------------------------------------------ taps the phone could not make (CH-11)

    @Test
    fun staleNodeIsRetriedOnceOnAFreshScreen() = runTest {
        given(HOME, open, Transition(PICKUP_MOVED, tapText(TAP_PICKUP), LIST), chooseAuto)
        consent.answers += true
        var moved = false
        guarded.resultScript = { action, snapshot, task ->
            if (!moved && tapText(TAP_PICKUP)(action, snapshot)) {
                moved = true
                phone.current = PICKUP_MOVED // the button moved before the tap landed, so nothing was pressed
                StepResult(StepOutcome.FAILED, task.copy(stepCount = task.stepCount + 1), note = "stale_node")
            } else {
                null
            }
        }
        assertEquals(TaskOutcome.RehearsalComplete(hi(REHEARSAL_DONE)), flow().run(rideTask()))
        assertEquals(listOf("open_url", "Confirm pickup", "Confirm pickup", AUTO, CONFIRM_AUTO), pressed())
        assertSame(screens.getValue(PICKUP_MOVED), guarded.calls[2].snapshot, "the retry used the old screen")
    }

    @Test
    fun relabelledButtonIsNeverPressedOnTheRetry() = runTest {
        // The request button turned into another ride between the snapshot and the tap. Pressing the new label
        // would book something the parent did not agree to, so the ride ends instead.
        given(HOME, open, confirmPickup, chooseAuto, Transition(LIST_RELABELLED, tapText("^$RELABELLED$"), REQUESTING), rehearsalStop = false)
        consent.answers += true
        guarded.resultScript = { action, snapshot, task ->
            if (phone.current == LIST_AUTO && tapsRequest(action, snapshot)) {
                phone.current = LIST_RELABELLED
                StepResult(StepOutcome.FAILED, task.copy(stepCount = task.stepCount + 1), note = "stale_node")
            } else {
                null
            }
        }
        assertEquals(TaskOutcome.Failed("stale_node", hi(TRY_AGAIN)), flow().run(rideTask(rehearsal = false)))
        assertEquals(listOf("open_url", "Confirm pickup", AUTO, CONFIRM_AUTO), pressed())
        assertEquals(LIST_RELABELLED, phone.current, "the relabelled button was pressed")
        assertOverlayCleared()
    }

    @Test
    fun changedFareAfterConsentStopsBeforeCheckout() = runTest {
        given(HOME, open, confirmPickup, chooseAuto, rehearsalStop = false)
        val repricing = object : Consent {
            override suspend fun obtain(task: TaskContext, category: Category, summary: String, amountInr: Int?): Boolean {
                phone.current = LIST_REPRICED
                return true
            }
        }
        assertEquals(TaskOutcome.Failed("ride_changed", hi(TRY_AGAIN)), flow(consent = repricing).run(rideTask(rehearsal = false)))
        assertEquals(listOf("open_url", "Confirm pickup", AUTO), pressed())
    }

    @Test
    fun secondStaleNodeEndsTheRide() = runTest {
        given(HOME, open, confirmPickup)
        guarded.resultScript = { action, snapshot, task ->
            if (tapText(TAP_PICKUP)(action, snapshot)) StepResult(StepOutcome.FAILED, task, note = "stale_node") else null
        }
        assertEquals(TaskOutcome.Failed("stale_node", hi(TRY_AGAIN)), flow().run(rideTask()))
        assertEquals(listOf("open_url", "Confirm pickup", "Confirm pickup"), pressed())
    }

    @Test
    fun failedClickIsNeverRetried() = runTest {
        given(HOME, open, confirmPickup)
        guarded.resultScript = { action, snapshot, task ->
            if (tapText(TAP_PICKUP)(action, snapshot)) StepResult(StepOutcome.FAILED, task, note = "click_failed") else null
        }
        assertEquals(TaskOutcome.Failed("click_failed", hi(TRY_AGAIN)), flow().run(rideTask()))
        assertEquals(listOf("open_url", "Confirm pickup"), pressed())
        assertTrue(consent.calls.isEmpty())
    }

    @Test
    fun unreadableScreenSpeaksTheServiceOffPhrase() = runTest {
        given(HOME, open)
        phone.current = "no window" // the screen reader returns null
        assertEquals(TaskOutcome.Failed("no_screen", hi(SERVICE_OFF)), flow().run(rideTask()))
        assertTrue(phone.performed.isEmpty())
        assertOverlayCleared()
    }

    // ------------------------------------------------------------------ language and overlay

    @Test
    fun speaksInTheTaskLanguage() = runTest {
        given(HOME, open, confirmPickup, chooseAuto)
        consent.answers += true
        assertEquals(TaskOutcome.RehearsalComplete(phrases.get(REHEARSAL_DONE, Lang.EN)), flow().run(rideTask(lang = Lang.EN)))
        assertEquals("Auto for ₹120, arriving in 3 min. Shall I book it?", consent.lastSummary())
    }

    @Test
    fun bannerShowsTheRideAndIsClearedAtTheEnd() = runTest {
        given(HOME, open, confirmPickup, chooseAuto)
        consent.answers += true
        flow().run(rideTask())
        val shown = overlay.banners.filterNotNull()
        assertTrue(shown.first().contains(MANDIR.label), "$shown")
        assertTrue(shown.last().let { it.contains(AUTO) && it.contains(AUTO_FARE) && it.contains(AUTO_ETA) }, "$shown")
        assertNull(overlay.banners.last())
        assertOverlayCleared()
    }

    @Test
    fun stopWhileAskingClearsTheOverlay() = runTest {
        given(HOME, open, confirmPickup, chooseAuto)
        val asking = object : Consent {
            override suspend fun obtain(task: TaskContext, category: Category, summary: String, amountInr: Int?): Boolean =
                awaitCancellation()
        }
        overlay.highlight(listOf(0, 0, 10, 10)) // as if the guarded executor had been cut off mid-tap
        val job = launch { flow(consent = asking).run(rideTask()) }
        runCurrent()
        assertNotNull(overlay.banner, "the banner shows while the parent is asked")
        job.cancelAndJoin()
        assertOverlayCleared()
    }

    // ------------------------------------------------------------------ with CH-16's rules engine, consent gate and guarded executor

    private val confirmUi = FakeConfirmationUi()
    private val log = RecordingEventLog()

    /** The flow over the real DefaultGuardedExecutor and ConsentGate; the parent answers through [confirmUi]. */
    private fun realFlow(): UberRideFlow {
        val events = EventFactory(FakeClock(), FakeIdSource())
        val gate = ConsentGate(confirmUi, log, events, phrases)
        val real = DefaultGuardedExecutor(DefaultRulesEngine(), gate, phone, log, events, overlay, phrases)
        return flow(guarded = real, consent = gate)
    }

    @Test
    fun realRulesAskTwiceAndStopOneTapShortInRehearsal() = runTest {
        given(HOME, open, confirmPickup, chooseAuto, request)
        confirmUi.answers += listOf(YesNo.YES, YesNo.YES)
        assertEquals(TaskOutcome.RehearsalComplete(hi(REHEARSAL_DONE)), realFlow().run(rideTask(rehearsal = true)))
        // Two questions in all: the read-back, then "are you sure?". The executor never asks its own.
        assertEquals(listOf(hi(RIDE_SUMMARY, AUTO, AUTO_FARE, AUTO_ETA), hi(SECOND_CONFIRM)), confirmUi.promptTexts)
        assertEquals(LIST_AUTO, phone.current, "the request button was left untouched")
        assertEquals(3, phone.performed.size)
        assertEquals(listOf("confirmation_asked", "confirmation_given", "action_blocked"), log.kinds())
        assertEquals("REHEARSAL_STOP", log.ofKind(EventKind.ACTION_BLOCKED).single().payload["reason"]?.jsonPrimitive?.content)
        assertOverlayCleared()
    }

    @Test
    fun realRulesBookWhenRehearsalIsOff() = runTest {
        given(HOME, open, confirmPickup, chooseAuto, request)
        confirmUi.answers += listOf(YesNo.YES, YesNo.YES)
        assertEquals(
            TaskOutcome.Done(hi(RIDE_BOOKED, AUTO, AUTO_ETA), "Ride requested: $AUTO to Hanuman Mandir, $AUTO_FARE"),
            realFlow().run(rideTask(rehearsal = false)),
        )
        assertEquals(2, confirmUi.prompts.size)
        assertEquals(REQUESTING, phone.current)
        assertTrue(log.ofKind(EventKind.ACTION_BLOCKED).isEmpty())
    }

    @Test
    fun realRulesSeeCashBeforeTheFinalTap() = runTest {
        given(
            HOME,
            Transition(HOME, openUrlStarting("uber://"), LIST_UPI),
            chooseAutoUpi,
            Transition(LIST_AUTO_UPI, tapText(TAP_UPI_ROW), PICKER),
            Transition(PICKER, tapText(TAP_CASH), LIST_AUTO),
            request,
        )
        confirmUi.answers += listOf(YesNo.YES, YesNo.YES)
        assertIs<TaskOutcome.Done>(realFlow().run(rideTask(rehearsal = false)))
        assertTrue(log.ofKind(EventKind.ACTION_BLOCKED).isEmpty(), "blocked: ${log.ofKind(EventKind.ACTION_BLOCKED)}")
        assertEquals(REQUESTING, phone.current)
    }

    // ------------------------------------------------------------------ helpers

    private fun tapsRequest(action: AgentAction, snapshot: ScreenSnapshot) = tapText(TAP_REQUEST)(action, snapshot)

    /** What each guarded step pressed: "open_url", or the tapped node's text (for a row, the first text inside it). */
    private fun pressed(): List<String> = guarded.calls.map { call ->
        when (val action = call.action) {
            is AgentAction.OpenUrl -> "open_url"
            is AgentAction.Tap -> call.snapshot.nodeById(action.node)
                ?.let { n -> n.text.ifBlank { call.snapshot.textBelow(n).firstOrNull() ?: n.desc } }
                ?: "missing node ${action.node}"
            else -> action.toString()
        }
    }

    private fun assertOverlayCleared() {
        assertNull(overlay.banner, "banner left on screen")
        assertNull(overlay.highlight, "highlight left on screen")
    }

    /** A copy of the screen in which every node [selector] finds is replaced by [change] of it. */
    private fun ScreenSnapshot.changing(selector: Regex, change: (ScreenNode) -> ScreenNode): ScreenSnapshot = copy(
        nodes = nodes.map { n -> if (selector.containsMatchIn(n.text) || selector.containsMatchIn(n.desc)) change(n) else n },
    )

    private fun screenOf(pkg: String, vararg nodes: ScreenNode) = ScreenSnapshot(
        pkg = pkg, captured_at = Fixtures.CAPTURED_AT, width = 1080, height = 2400, nodes = nodes.toList(), screenshot_b64 = null,
    )

    private fun node(
        id: Int,
        text: String = "",
        cls: String = "android.widget.TextView",
        bounds: List<Int> = listOf(0, 0, 1080, 200),
        clickable: Boolean = false,
    ) = ScreenNode(
        id = id, parent = null, text = text, desc = "", res_id = "", cls = cls, bounds = bounds, clickable = clickable,
        editable = false, scrollable = false, checked = null, selected = false, enabled = true, sensitive = false,
    )

    private companion object {
        val MANDIR = SavedPlace("Hanuman Mandir", "Hanuman Mandir, CP", 28.6315, 77.2167)
        val ASHA = SavedPlace("Asha ka ghar", "House 1, Example Colony", 28.5921, 77.0460)

        // FixturePhone screens.
        const val HOME = "co-helper home"
        const val PICKUP = "uber-after-deeplink"
        const val PICKUP_MOVED = "uber-after-deeplink, button moved"
        const val PICKUP_WITHOUT_PROMPT = "uber-after-deeplink, pickup button outside pickup selection"
        const val LIST = "uber-ride-select"
        const val LIST_AUTO = "uber-ride-select, auto selected"
        const val LIST_UPI = "uber-ride-select-upi"
        const val LIST_AUTO_UPI = "uber-ride-select-upi, auto selected"
        const val LIST_NO_AUTO = "uber-ride-select without auto"
        const val LIST_RELABELLED = "uber-ride-select, request button relabelled"
        const val LIST_REPRICED = "uber-ride-select, auto fare changed"
        const val RELABELLED = "Confirm Premier"
        const val PICKER = "uber-payment-picker"
        const val NO_CASH_PICKER = "payment picker without cash"
        const val REQUESTING = "uber-requesting"
        const val POPUP = "uber promo popup"

        // What the Uber screens show (synthetic values): a real-dump pass updates these with UberSelectors.
        const val AUTO = "Auto"
        const val AUTO_FARE = "₹120"
        const val AUTO_ETA = "3 min"
        const val CAR = "Uber Go"
        const val CAR_FARE = "₹240"
        const val CAR_ETA = "5 min"
        const val TAP_PICKUP = "^Confirm pickup$"
        const val TAP_AUTO = "^Auto$"
        const val TAP_CAR = "^Uber Go$"
        const val TAP_UPI_ROW = "^UPI$"
        const val TAP_CASH = "^Cash$"
        const val CONFIRM_AUTO = "Confirm Auto"
        const val TAP_REQUEST = "^Confirm (Auto|Uber Go)$"
    }
}
