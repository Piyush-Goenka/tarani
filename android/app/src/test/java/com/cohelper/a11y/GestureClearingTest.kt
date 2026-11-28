package com.cohelper.a11y

import com.cohelper.a11y.exec.A11yActionExecutor
import com.cohelper.a11y.exec.FakeLauncher
import com.cohelper.a11y.exec.NodeActions
import com.cohelper.a11y.exec.RecordingNodeActions
import com.cohelper.a11y.exec.liveScreen
import com.cohelper.a11y.screen.NodeView
import com.cohelper.a11y.screen.walk
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.ActionOutcome
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.YesNo
import com.cohelper.fakes.FakeOverlayUi
import com.cohelper.testing.Fixtures
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CH-50: the overlay's mic, stop pill and Yes / No buttons take touches, so every gesture the executor makes
 * (the tapAt fallback, tap_xy, a swipe) must find them off the screen, and they must come back afterwards.
 */
class GestureClearingTest {

    /** What the overlay draws: AccessibilityOverlay's place. */
    private val drawn = FakeOverlayUi()
    private val overlay = GestureSafeOverlay(drawn)
    private val sleeps = mutableListOf<Long>()
    private val uberScreen = liveScreen("synthetic/uber-ride-select")
    private val someNode: NodeView = uberScreen.walk().first { it.text == "Confirm Uber Go" }

    private val choices = listOf(YesNo.YES, YesNo.NO, YesNo.MISHEARD)

    /**
     * Records each action with what the overlay showed when it ran: "tapAt mic=HIDDEN choices=false".
     * [duringGesture] runs inside tapAt, before the overlay is read.
     */
    private inner class Spy(
        private val real: NodeActions = RecordingNodeActions(uberScreen),
        private val tapResult: Boolean? = null,
        private val duringGesture: () -> Unit = {},
    ) : NodeActions by real {
        val seen = mutableListOf<String>()

        override fun click(node: NodeView) = see("click") { real.click(node) }
        override fun setText(node: NodeView, text: String) = see("setText") { real.setText(node, text) }
        override fun pressEnter(node: NodeView) = see("pressEnter") { real.pressEnter(node) }
        override fun scroll(node: NodeView?, direction: String) =
            see(if (node == null) "swipe" else "scroll") { real.scroll(node, direction) }
        override fun tapAt(x: Int, y: Int) = see("tapAt") {
            duringGesture()
            tapResult ?: real.tapAt(x, y)
        }
        override fun back() = see("back") { real.back() }
        override fun home() = see("home") { real.home() }

        private inline fun see(name: String, act: () -> Boolean): Boolean {
            val result = act()
            seen += "$name mic=${drawn.micState} choices=${drawn.choices != null}"
            return result
        }
    }

    private fun clearing(spy: Spy) = GestureClearingNodeActions(spy, overlay, sleep = { sleeps += it })

    @Test
    fun aGestureTapFindsTheMicStopAndChoicesGoneAndTheyComeBackAfter() {
        overlay.showMic(MicState.THINKING, Lang.HI)
        overlay.showChoices("Uber Go ₹240, बुक कर दूँ?", choices, Lang.HI)
        val spy = Spy()

        assertTrue(clearing(spy).tapAt(540, 2175))

        assertEquals(listOf("tapAt mic=HIDDEN choices=false"), spy.seen)
        assertEquals(MicState.THINKING to Lang.HI, drawn.micStates.last())
        assertEquals(FakeOverlayUi.Choices("Uber Go ₹240, बुक कर दूँ?", choices, Lang.HI), drawn.choices)
        val hide = GestureClearingNodeActions.HIDE_SETTLE_MS
        val tap = GestureClearingNodeActions.TAP_GESTURE_MS + GestureClearingNodeActions.GESTURE_MARGIN_MS
        assertEquals(listOf(hide, tap), sleeps)
    }

    @Test
    fun anIdleMicIsClearedToo() {
        overlay.showMic(MicState.IDLE, Lang.HI)
        val spy = Spy()
        clearing(spy).tapAt(100, 2000)
        assertEquals(listOf("tapAt mic=HIDDEN choices=false"), spy.seen)
        assertEquals(MicState.IDLE, drawn.micState)
    }

    @Test
    fun aSwipeClearsTheOverlayButANodeScrollDoesNot() {
        overlay.showMic(MicState.THINKING, Lang.HI)
        val spy = Spy()
        val actions = clearing(spy)

        actions.scroll(null, "down")
        actions.scroll(someNode, "down")

        assertEquals(listOf("swipe mic=HIDDEN choices=false", "scroll mic=THINKING choices=false"), spy.seen)
        val swipe = GestureClearingNodeActions.SWIPE_GESTURE_MS + GestureClearingNodeActions.GESTURE_MARGIN_MS
        assertEquals(listOf(GestureClearingNodeActions.HIDE_SETTLE_MS, swipe), sleeps)
        assertEquals(MicState.THINKING, drawn.micState)
    }

    @Test
    fun nodeActionsAndGlobalKeysPassStraightThrough() {
        overlay.showMic(MicState.THINKING, Lang.HI)
        val spy = Spy()
        val actions = clearing(spy)

        actions.click(someNode)
        actions.setText(someNode, "Hanuman Mandir")
        actions.pressEnter(someNode)
        actions.back()
        actions.home()

        assertTrue(spy.seen.all { it.endsWith("mic=THINKING choices=false") }, spy.seen.toString())
        assertEquals(5, spy.seen.size)
        assertEquals(listOf(MicState.THINKING to Lang.HI), drawn.micStates)
        assertTrue(sleeps.isEmpty())
    }

    @Test
    fun withNothingTouchableOnScreenNothingWaits() {
        val spy = Spy()
        assertTrue(clearing(spy).tapAt(540, 1084))
        overlay.showMic(MicState.HIDDEN, Lang.HI)
        overlay.showBanner("Uber खुल रहा है")
        assertTrue(clearing(spy).tapAt(540, 1084))

        assertTrue(sleeps.isEmpty())
        assertEquals(listOf(MicState.HIDDEN to Lang.HI), drawn.micStates)
        assertEquals(0, drawn.hideChoicesCalls)
    }

    @Test
    fun theBannerAndHighlightStay() {
        overlay.showMic(MicState.THINKING, Lang.HI)
        overlay.showBanner("Uber खुल रहा है")
        overlay.highlight(listOf(100, 800, 980, 1000))
        clearing(Spy()).tapAt(540, 900)
        assertEquals(listOf<String?>("Uber खुल रहा है"), drawn.banners)
        assertEquals(listOf<List<Int>?>(listOf(100, 800, 980, 1000)), drawn.highlights)
    }

    @Test
    fun whatIsAskedDuringTheGestureIsShownWhenItEnds() {
        overlay.showMic(MicState.THINKING, Lang.HI)
        val spy = Spy(duringGesture = {
            overlay.showMic(MicState.IDLE, Lang.TA)
            overlay.showChoices("சரியா?", choices, Lang.TA)
        })

        clearing(spy).tapAt(540, 900)

        // Held while the gesture ran, shown once it ended.
        assertEquals(listOf("tapAt mic=HIDDEN choices=false"), spy.seen)
        assertEquals(MicState.IDLE to Lang.TA, drawn.micStates.last())
        assertEquals(FakeOverlayUi.Choices("சரியா?", choices, Lang.TA), drawn.choices)
    }

    @Test
    fun hidingDuringTheGestureKeepsThingsHidden() {
        overlay.showMic(MicState.THINKING, Lang.HI)
        overlay.showChoices("बुक कर दूँ?", choices, Lang.HI)
        clearing(Spy(duringGesture = { overlay.hideChoices() })).tapAt(540, 900)
        assertNull(drawn.choices)
        assertEquals(MicState.THINKING, drawn.micState)

        clearing(Spy(duringGesture = { overlay.hideAll() })).tapAt(540, 900)
        assertEquals(MicState.HIDDEN, drawn.micState)
        assertEquals(1, drawn.hideAllCalls)
    }

    @Test
    fun theOverlayComesBackWhenTheGestureFailsOrThrows() {
        overlay.showMic(MicState.THINKING, Lang.HI)

        assertFalse(clearing(Spy(tapResult = false)).tapAt(540, 900))
        assertEquals(listOf(GestureClearingNodeActions.HIDE_SETTLE_MS), sleeps) // no gesture to wait out
        assertEquals(MicState.THINKING, drawn.micState)

        assertFailsWith<IllegalStateException> {
            clearing(Spy(duringGesture = { throw IllegalStateException("service went away") })).tapAt(540, 900)
        }
        assertEquals(MicState.THINKING, drawn.micState)
    }

    @Test
    fun pausesNestAndAnUnmatchedResumeDoesNothing() {
        overlay.showMic(MicState.LISTENING, Lang.HI)
        assertTrue(overlay.pauseTouches())
        assertTrue(overlay.pauseTouches())
        overlay.resumeTouches()
        assertEquals(MicState.HIDDEN, drawn.micState)
        overlay.resumeTouches()
        assertEquals(MicState.LISTENING, drawn.micState)

        val calls = drawn.micStates.size
        overlay.resumeTouches()
        assertEquals(calls, drawn.micStates.size)
    }

    @Test
    fun theExecutorsTapFallbackAndTapXyGoUnderAClearedOverlay() = runTest {
        val rideSelect = Fixtures.snapshot("synthetic/uber-ride-select")
        overlay.showMic(MicState.THINKING, Lang.HI)
        val spy = Spy()
        val executor = A11yActionExecutor(clearing(spy), FakeLauncher(), sleeper = {})

        // "Choose a ride" has no clickable self or ancestor, so the executor taps its centre.
        val chooseRide = rideSelect.nodes.first { it.text == "Choose a ride" }.id
        assertEquals(ActionOutcome.Ok, executor.execute(AgentAction.Tap(chooseRide), rideSelect))
        assertEquals(ActionOutcome.Ok, executor.execute(AgentAction.TapXy(540, 2175), rideSelect))
        // "Confirm Uber Go" is clickable: an accessibility click, with the overlay left in place.
        val confirm = rideSelect.nodes.first { it.text == "Confirm Uber Go" }.id
        assertEquals(ActionOutcome.Ok, executor.execute(AgentAction.Tap(confirm), rideSelect))

        assertEquals(
            listOf("tapAt mic=HIDDEN choices=false", "tapAt mic=HIDDEN choices=false", "click mic=THINKING choices=false"),
            spy.seen,
        )
        assertEquals(MicState.THINKING, drawn.micState)
    }
}
