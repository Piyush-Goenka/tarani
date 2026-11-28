package com.cohelper.flows.transit

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.RouteSlots
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.PhraseKey.NOT_ALLOWED_PAYMENT
import com.cohelper.core.ports.PhraseKey.ROUTE_OPENED
import com.cohelper.core.ports.PhraseKey.SERVICE_OFF
import com.cohelper.core.ports.PhraseKey.TRY_AGAIN
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.StepResult
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.fakes.FakeGuardedExecutor
import com.cohelper.fakes.FakeOverlayUi
import com.cohelper.testing.FixturePhone
import com.cohelper.testing.Fixtures
import com.cohelper.testing.Transition
import com.cohelper.testing.openUrlStarting
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class) // currentTime, to assert on virtual time
class TransitRouteFlowTest {

    private val phrases = DefaultPhrases
    private val overlay = FakeOverlayUi()

    /** The parent is on Co-helper's own screen when the task starts. */
    private val home = ScreenSnapshot("com.cohelper.app", Fixtures.CAPTURED_AT, 1080, 2400, emptyList(), null)

    /** Transit directions to Rajiv Chowk; the first trip time on it is "32 min". */
    private val maps = Fixtures.snapshot("synthetic/maps-transit")

    /** The same Maps screen before its trip list has loaded: no trip times yet. */
    private val mapsLoading = maps.copy(nodes = maps.nodes.filterNot { Regex("\\d+\\s*min").containsMatchIn(it.text) })

    // ------------------------------------------------------------------ the card's tests

    @Test
    fun opensAndReadsMinutes() = runTest {
        val phone = phone()
        val guarded = FakeGuardedExecutor(phone)
        assertEquals(done("32 min"), runFlow(phone, guarded))
        assertEquals(
            listOf<AgentAction>(
                AgentAction.OpenUrl(
                    "https://www.google.com/maps/dir/?api=1&origin=New%20Delhi%20Railway%20Station" +
                        "&destination=Rajiv%20Chowk&travelmode=transit",
                ),
            ),
            guarded.performed,
        )
    }

    @Test
    fun timeoutFails() = runTest {
        // The URL leads nowhere, so Co-helper's own screen stays up.
        assertEquals(TaskOutcome.Failed("screen_not_found", phrases.get(TRY_AGAIN, Lang.HI)), runFlow(phone(opensTo = null)))
        assertEquals(10_000, currentTime)
    }

    // ------------------------------------------------------------------ waiting for the trip list

    @Test
    fun waitsForTheTripListToLoad() = runTest {
        // Maps opens its directions screen first; the trip list arrives 1.5 s later.
        val phone = phone(opensTo = "maps-loading")
        launch {
            delay(1_500)
            phone.current = "maps"
        }
        assertEquals(done("32 min"), runFlow(phone))
        assertTrue(currentTime < 2_000, "the flow should read the time once it shows, not wait out the deadline")
    }

    @Test
    fun mapsWithoutATripTimeIsStillDone() = runTest {
        // No trip time ever shows (no transit route there, or a Maps layout the selector misses).
        assertEquals(done(""), runFlow(phone(opensTo = "maps-loading")))
        assertEquals(10_000, currentTime)
    }

    // ------------------------------------------------------------------ reading the trip time

    @Test
    fun readsTheHoursOfALongTrip() = runTest {
        val longTrip = maps.copy(nodes = maps.nodes.map { if (it.text == "32 min") it.copy(text = "1 hr 5 min") else it })
        assertEquals(done("1 hr 5 min"), runFlow(phone(opensTo = "long trip", "long trip" to longTrip)))
    }

    @Test
    fun readsOnlyTheTimeFromALongDescription() = runTest {
        // The first trip's row describes itself in one sentence, and the row comes before its "32 min" child.
        val row = maps.nodes.first { it.text == "32 min" }.parent
        val described = maps.copy(
            nodes = maps.nodes.map { if (it.id == row) it.copy(desc = "Trip 1 of 3, 32 minutes, Blue Line") else it },
        )
        assertEquals(done("32 min"), runFlow(phone(opensTo = "described", "described" to described)))
    }

    // ------------------------------------------------------------------ the request

    @Test
    fun followsTheRequestedModeFromHere() = runTest {
        val phone = phone()
        val guarded = FakeGuardedExecutor(phone)
        val out = runFlow(phone, guarded, routeTask(from = null, to = "India Gate", mode = "walking"))
        assertEquals(done("32 min", to = "India Gate", mode = "walking"), out)
        assertEquals(
            listOf<AgentAction>(AgentAction.OpenUrl("https://www.google.com/maps/dir/?api=1&destination=India%20Gate&travelmode=walking")),
            guarded.performed,
        )
    }

    @Test
    fun missingDestinationOpensNothing() = runTest {
        val phone = phone()
        val guarded = FakeGuardedExecutor(phone)
        val blank = routeTask(to = " ")
        val malformed = routeTask().copy(slots = JsonObject(emptyMap()))
        for (task in listOf(blank, malformed)) {
            assertEquals(TaskOutcome.Failed("no_destination", phrases.get(TRY_AGAIN, Lang.HI)), runFlow(phone, guarded, task))
        }
        assertEquals(emptyList<AgentAction>(), guarded.performed)
    }

    // ------------------------------------------------------------------ the guarded open

    @Test
    fun blockedUrlFailsWithoutWaiting() = runTest {
        val phone = phone()
        val guarded = FakeGuardedExecutor(phone).apply {
            resultScript = { _, _, task -> StepResult(StepOutcome.BLOCKED, task, blockReason = BlockReason.BLOCKED_URL) }
        }
        assertEquals(TaskOutcome.Failed("blocked_url", phrases.get(NOT_ALLOWED_PAYMENT, Lang.HI)), runFlow(phone, guarded))
        assertEquals(emptyList<AgentAction>(), phone.performed)
        assertEquals(0, currentTime)
    }

    @Test
    fun stopEndsTheFlowAtOnce() = runTest {
        val phone = phone()
        val guarded = FakeGuardedExecutor(phone, script = { _, _, _ -> StepOutcome.STOPPED })
        assertEquals(TaskOutcome.Stopped, runFlow(phone, guarded))
        assertEquals(0, currentTime)
    }

    @Test
    fun urlThatWillNotOpenFailsAtOnce() = runTest {
        // The launcher refused the URL (CH-11 returns launcher_refused), so Maps is not coming.
        val phone = phone(opensTo = null)
        val guarded = FakeGuardedExecutor(phone, propagateExecutorFailures = true)
        assertEquals(TaskOutcome.Failed("open_failed", phrases.get(TRY_AGAIN, Lang.HI)), runFlow(phone, guarded))
        assertEquals(0, currentTime)
    }

    @Test
    fun noScreenMeansTheServiceIsOff() = runTest {
        val phone = phone()
        phone.current = "no window" // FixturePhone reads a name with no screen as null
        val guarded = FakeGuardedExecutor(phone)
        assertEquals(TaskOutcome.Failed("no_screen", phrases.get(SERVICE_OFF, Lang.HI)), runFlow(phone, guarded))
        assertEquals(emptyList<AgentAction>(), guarded.performed)
    }

    // ------------------------------------------------------------------ helpers

    /**
     * A phone on Co-helper's [home] screen where any open_url brings up the screen named [opensTo]
     * ("maps", "maps-loading" or one of [extra]); null means the URL leads nowhere.
     */
    private fun phone(opensTo: String? = "maps", vararg extra: Pair<String, ScreenSnapshot>) = FixturePhone(
        screens = mapOf("home" to home, "maps" to maps, "maps-loading" to mapsLoading) + extra,
        start = "home",
        transitions = listOfNotNull(opensTo?.let { Transition("home", openUrlStarting(""), it) }),
    )

    private fun routeTask(from: String? = "New Delhi Railway Station", to: String = "Rajiv Chowk", mode: String = "transit") =
        TaskContext(
            taskId = "t-route", intent = Intent.ROUTE, slots = encodeSlots(RouteSlots(from, to, mode)), lang = Lang.HI,
            rehearsal = true, spendingCapInr = 1500,
        )

    /** What the flow returns once Maps shows the route: ROUTE_OPENED in Hindi, and the English log line. */
    private fun done(minutes: String, to: String = "Rajiv Chowk", mode: String = "transit") =
        TaskOutcome.Done(phrases.get(ROUTE_OPENED, Lang.HI, to, minutes), "Opened $mode directions to $to")

    /**
     * Runs the flow on [phone] with a banner and a highlight left on screen by an earlier step, and checks
     * the rule for every exit: neither is left behind.
     */
    private suspend fun runFlow(
        phone: FixturePhone,
        guarded: GuardedExecutor = FakeGuardedExecutor(phone),
        task: TaskContext = routeTask(),
    ): TaskOutcome {
        overlay.showBanner("an earlier step")
        overlay.highlight(listOf(0, 0, 100, 100))
        val outcome = TransitRouteFlow(phone, guarded, phrases, overlay).run(task)
        assertNull(overlay.banner, "every exit clears the banner")
        assertNull(overlay.highlight, "every exit clears the highlight")
        return outcome
    }
}
