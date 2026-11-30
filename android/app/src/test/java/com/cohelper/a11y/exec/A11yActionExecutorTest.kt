package com.cohelper.a11y.exec

import com.cohelper.a11y.screen.XmlNodeView
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Category
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.ActionOutcome
import com.cohelper.testing.Fixtures
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class A11yActionExecutorTest {

    private val anySnapshot = Fixtures.snapshot("synthetic/uber-ride-select")
    private val rideSelect = Fixtures.snapshot("synthetic/uber-ride-select")
    private val search = Fixtures.snapshot("synthetic/blinkit-search-results")
    private val sleeps = mutableListOf<Long>()

    // ------------------------------------------------------------------ the card's tests

    @Test
    fun staleNodeIsRefusedNotTapped() = runTest {
        val before = Fixtures.snapshot("synthetic/uber-ride-select")
        val actions = RecordingNodeActions(live = XmlNodeView.parse(Fixtures.xml("synthetic/uber-requesting")))
        val exec = A11yActionExecutor(actions, FakeLauncher(), sleeper = {})
        val confirm = before.nodes.first { it.text == "Confirm Uber Go" }
        assertEquals(ActionOutcome.Failed("stale_node"), exec.execute(AgentAction.Tap(confirm.id), before))
        assertTrue(actions.calls.isEmpty())
    }

    @Test
    fun tapOnPriceClicksTheRow() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select"))
        assertEquals(ActionOutcome.Ok, exec(actions).execute(tap(rideSelect, "₹240"), rideSelect))
        assertEquals(listOf("click:Uber Go row"), actions.calls)
    }

    @Test
    fun typeWithSubmitPressesEnter() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/blinkit-search-results"))
        val field = search.nodes.first { it.editable }
        assertEquals(ActionOutcome.Ok, exec(actions).execute(AgentAction.Type(field.id, "capsicum", submit = true), search))
        assertEquals(listOf("setText:capsicum=capsicum", "pressEnter:capsicum"), actions.calls)
    }

    @Test
    fun openUrlOutsideAllowlistIsRefused() = runTest {
        assertEquals(ActionOutcome.Failed("launcher_refused"), exec().execute(AgentAction.OpenUrl("https://paytm.com/pay"), anySnapshot))
    }

    @Test
    fun nonUiActionsAreRejected() = runTest {
        assertEquals(ActionOutcome.Failed("not_an_ui_action"), exec().execute(AgentAction.Done(true, "ok"), anySnapshot))
    }

    // ------------------------------------------------------------------ tap

    @Test
    fun tapOnAClickableNodeClicksIt() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select"))
        assertEquals(ActionOutcome.Ok, exec(actions).execute(tap(rideSelect, "Confirm Uber Go"), rideSelect))
        assertEquals(listOf("click:Confirm Uber Go"), actions.calls)
    }

    @Test
    fun movedTargetIsFoundAgainAndTapped() = runTest {
        // The sheet slid up 200 px between the snapshot and the tap.
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select") { moveAll(it, dy = -200) })
        assertEquals(ActionOutcome.Ok, exec(actions).execute(tap(rideSelect, "₹240"), rideSelect))
        assertEquals(listOf("click:Uber Go row"), actions.calls)
    }

    @Test
    fun withoutAClickableAncestorItTapsTheLiveCentre() = runTest {
        // "Choose a ride" sits in no clickable view. The tap goes to where it is now: 30 px lower.
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select") { moveAll(it, dy = 30) })
        assertEquals(ActionOutcome.Ok, exec(actions).execute(tap(rideSelect, "Choose a ride"), rideSelect))
        assertEquals(listOf("tapAt:540,1084"), actions.calls)
    }

    @Test
    fun failedClickIsNotRetriedAsATap() = runTest {
        // A blind second tap could land on whatever replaced the button, such as Uber's "Cancel ride".
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select"), clickWorks = false)
        assertEquals(ActionOutcome.Failed("click_failed"), exec(actions).execute(tap(rideSelect, "Confirm Uber Go"), rideSelect))
        assertEquals(listOf("click:Confirm Uber Go"), actions.calls)
    }

    @Test
    fun disabledTargetIsNotClicked() = runTest {
        val actions = RecordingNodeActions(
            liveScreen("synthetic/uber-ride-select") { editNode(it, "Confirm Uber Go", "enabled=\"true\"", "enabled=\"false\"") },
        )
        assertEquals(ActionOutcome.Failed("node_disabled"), exec(actions).execute(tap(rideSelect, "Confirm Uber Go"), rideSelect))
        assertTrue(actions.calls.isEmpty())
    }

    @Test
    fun lookAlikeNodeInAnotherAppIsStale() = runTest {
        val actions = RecordingNodeActions(
            liveScreen("synthetic/uber-ride-select") { it.replace("package=\"com.ubercab\"", "package=\"com.example.other\"") },
        )
        assertEquals(ActionOutcome.Failed("stale_node"), exec(actions).execute(tap(rideSelect, "Confirm Uber Go"), rideSelect))
        assertTrue(actions.calls.isEmpty())
    }

    @Test
    fun nodeIdMissingFromTheSnapshotIsRefused() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select"))
        assertEquals(ActionOutcome.Failed("unknown_node"), exec(actions).execute(AgentAction.Tap(999), rideSelect))
        assertEquals(ActionOutcome.Failed("unknown_node"), exec(actions).execute(AgentAction.Type(999, "x", submit = true), rideSelect))
        assertEquals(ActionOutcome.Failed("unknown_node"), exec(actions).execute(AgentAction.Scroll("down", 999), rideSelect))
        assertTrue(actions.calls.isEmpty())
    }

    // ------------------------------------------------------------------ type

    @Test
    fun typeWithoutSubmitOnlySetsText() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/blinkit-search-results"))
        val field = search.nodes.first { it.editable }
        assertEquals(ActionOutcome.Ok, exec(actions).execute(AgentAction.Type(field.id, "atta", submit = false), search))
        assertEquals(listOf("setText:capsicum=atta"), actions.calls)
    }

    @Test
    fun typeIntoAFieldThatIsGoneIsRefused() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select"))
        val field = search.nodes.first { it.editable }
        assertEquals(ActionOutcome.Failed("stale_node"), exec(actions).execute(AgentAction.Type(field.id, "atta", submit = true), search))
        assertTrue(actions.calls.isEmpty())
    }

    @Test
    fun failedSetTextIsNotSubmitted() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/blinkit-search-results"), setTextWorks = false)
        val field = search.nodes.first { it.editable }
        assertEquals(ActionOutcome.Failed("set_text_failed"), exec(actions).execute(AgentAction.Type(field.id, "atta", submit = true), search))
        assertEquals(listOf("setText:capsicum=atta"), actions.calls)
    }

    @Test
    fun withoutImeEnterSubmitPressesTheKeyboardsSearchKey() = runTest {
        // Below API 30 there is no ACTION_IME_ENTER, so pressEnter fails and the keyboard's own key is clicked.
        val actions = RecordingNodeActions(
            liveScreen("synthetic/blinkit-search-results"),
            keyboard = keyboard("Next" to "[660,2250][860,2400]", "Search" to "[880,2250][1080,2400]"),
            imeEnterWorks = false,
        )
        val field = search.nodes.first { it.editable }
        assertEquals(ActionOutcome.Ok, exec(actions).execute(AgentAction.Type(field.id, "capsicum", submit = true), search))
        assertEquals(listOf("setText:capsicum=capsicum", "pressEnter:capsicum", "click:Search"), actions.calls)
    }

    @Test
    fun withoutImeEnterOrAKeyboardKeySubmitIsUnsupported() = runTest {
        // The text stays typed, so a flow can tap the first suggestion instead.
        val field = search.nodes.first { it.editable }
        for (keys in listOf(null, keyboard("Next" to "[660,2250][860,2400]", "Send" to "[880,2250][1080,2400]"))) {
            val actions = RecordingNodeActions(liveScreen("synthetic/blinkit-search-results"), keyboard = keys, imeEnterWorks = false)
            assertEquals(
                ActionOutcome.Failed("submit_unsupported"),
                exec(actions).execute(AgentAction.Type(field.id, "capsicum", submit = true), search),
            )
            assertEquals(listOf("setText:capsicum=capsicum", "pressEnter:capsicum"), actions.calls)
        }
    }

    @Test
    fun keyboardKeyThatWillNotClickIsUnsupported() = runTest {
        val actions = RecordingNodeActions(
            liveScreen("synthetic/blinkit-search-results"),
            keyboard = keyboard("Search" to "[880,2250][1080,2400]"),
            imeEnterWorks = false,
            clickWorks = false,
        )
        val field = search.nodes.first { it.editable }
        assertEquals(
            ActionOutcome.Failed("submit_unsupported"),
            exec(actions).execute(AgentAction.Type(field.id, "capsicum", submit = true), search),
        )
        assertEquals(listOf("setText:capsicum=capsicum", "pressEnter:capsicum", "click:Search"), actions.calls)
    }

    // ------------------------------------------------------------------ scroll

    @Test
    fun scrollWithoutANodeScrollsTheLargestList() = runTest {
        // Maps has a small horizontal mode bar and the big route list.
        val maps = Fixtures.snapshot("synthetic/maps-transit")
        val actions = RecordingNodeActions(liveScreen("synthetic/maps-transit"))
        assertEquals(ActionOutcome.Ok, exec(actions).execute(AgentAction.Scroll("down", null), maps))
        assertEquals(listOf("scroll:recycler_view:down"), actions.calls)
    }

    @Test
    fun scrollOnANodeScrollsTheListHoldingIt() = runTest {
        // The Transit tab is not scrollable itself; the mode bar around it is. The route list scrolls itself.
        val maps = Fixtures.snapshot("synthetic/maps-transit")
        val actions = RecordingNodeActions(liveScreen("synthetic/maps-transit"))
        val transit = maps.nodes.first { it.desc == "Transit mode" }
        val routes = maps.nodes.first { it.res_id.endsWith("/recycler_view") }
        assertEquals(ActionOutcome.Ok, exec(actions).execute(AgentAction.Scroll("right", transit.id), maps))
        assertEquals(ActionOutcome.Ok, exec(actions).execute(AgentAction.Scroll("up", routes.id), maps))
        assertEquals(listOf("scroll:travel_mode_tabs:right", "scroll:recycler_view:up"), actions.calls)
    }

    @Test
    fun scrollWithNoScrollableNodeSwipesTheScreen() = runTest {
        val requesting = Fixtures.snapshot("synthetic/uber-requesting")
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-requesting"))
        assertEquals(ActionOutcome.Ok, exec(actions).execute(AgentAction.Scroll("down", null), requesting))
        assertEquals(listOf("scroll:screen:down"), actions.calls)
    }

    @Test
    fun scrollInAnUnknownDirectionIsRefused() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select"))
        assertEquals(ActionOutcome.Failed("bad_direction"), exec(actions).execute(AgentAction.Scroll("sideways", null), rideSelect))
        assertTrue(actions.calls.isEmpty())
    }

    // ------------------------------------------------------------------ tap_xy

    @Test
    fun tapXyTapsThePoint() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select"))
        assertEquals(ActionOutcome.Ok, exec(actions).execute(AgentAction.TapXy(540, 2175), rideSelect))
        assertEquals(listOf("tapAt:540,2175"), actions.calls)
    }

    @Test
    fun tapXyOffTheScreenIsRefused() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select"))
        for (point in listOf(AgentAction.TapXy(-1, 100), AgentAction.TapXy(1080, 100), AgentAction.TapXy(100, 2400))) {
            assertEquals(ActionOutcome.Failed("off_screen"), exec(actions).execute(point, rideSelect), "$point")
        }
        assertTrue(actions.calls.isEmpty())
    }

    @Test
    fun tapXyAfterTheAppChangedIsRefused() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/blinkit-search-results"))
        assertEquals(ActionOutcome.Failed("stale_screen"), exec(actions).execute(AgentAction.TapXy(540, 2175), rideSelect))
        assertTrue(actions.calls.isEmpty())
    }

    // ------------------------------------------------------------------ global actions, launcher, wait

    @Test
    fun backAndHomeAreGlobalActions() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select"))
        assertEquals(ActionOutcome.Ok, exec(actions).execute(AgentAction.Back, rideSelect))
        assertEquals(ActionOutcome.Ok, exec(actions).execute(AgentAction.Home, rideSelect))
        assertEquals(listOf("back", "home"), actions.calls)
    }

    @Test
    fun openAppAndUrlGoThroughTheLauncher() = runTest {
        val launcher = FakeLauncher()
        val exec = exec(launcher = launcher)
        assertEquals(ActionOutcome.Ok, exec.execute(AgentAction.OpenApp("com.ubercab"), anySnapshot))
        assertEquals(ActionOutcome.Failed("launcher_refused"), exec.execute(AgentAction.OpenApp("com.whatsapp"), anySnapshot))
        assertEquals(ActionOutcome.Ok, exec.execute(AgentAction.OpenUrl("uber://?action=setPickup&pickup=my_location"), anySnapshot))
        assertEquals(
            listOf("openApp:com.ubercab", "openApp:com.whatsapp", "openUrl:uber://?action=setPickup&pickup=my_location"),
            launcher.calls,
        )
    }

    @Test
    fun waitSleepsForItsMsUpTo5s() = runTest {
        val exec = exec()
        assertEquals(ActionOutcome.Ok, exec.execute(AgentAction.Wait(1500), anySnapshot))
        assertEquals(ActionOutcome.Ok, exec.execute(AgentAction.Wait(60_000), anySnapshot))
        assertEquals(listOf(1500L, 5000L), sleeps)
    }

    @Test
    fun askUserAndConfirmAreNotUiActionsEither() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select"))
        val exec = exec(actions)
        assertEquals(ActionOutcome.Failed("not_an_ui_action"), exec.execute(AgentAction.AskUser("Kahan jaana hai?"), anySnapshot))
        assertEquals(
            ActionOutcome.Failed("not_an_ui_action"),
            exec.execute(AgentAction.ConfirmConsequential(Category.RIDE_REQUEST, "Uber Go, ₹240", 240), anySnapshot),
        )
        assertTrue(actions.calls.isEmpty())
        assertTrue(sleeps.isEmpty())
    }

    // ------------------------------------------------------------------ settling

    @Test
    fun everyUiActionSettles() = runTest {
        val actions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select"), clickWorks = false)
        val exec = A11yActionExecutor(actions, FakeLauncher(), settleMs = 250, sleeper = { sleeps += it })
        exec.execute(tap(rideSelect, "Confirm Uber Go"), rideSelect) // fails, but the click was sent
        exec.execute(AgentAction.Back, rideSelect)
        exec.execute(AgentAction.OpenApp("com.ubercab"), rideSelect)
        assertEquals(listOf(250L, 250L, 250L), sleeps)
    }

    @Test
    fun nothingDoneNothingSettled() = runTest {
        val exec = exec(RecordingNodeActions(liveScreen("synthetic/uber-requesting")))
        exec.execute(tap(rideSelect, "Confirm Uber Go"), rideSelect) // stale_node
        exec.execute(AgentAction.OpenUrl("https://paytm.com/pay"), rideSelect) // launcher_refused
        exec.execute(AgentAction.TapXy(-5, 10), rideSelect) // off_screen
        exec.execute(AgentAction.Done(true, ""), rideSelect) // not_an_ui_action
        assertTrue(sleeps.isEmpty(), "$sleeps")
    }

    @Test
    fun theDefaultSettleIs600Ms() = runTest {
        val exec = A11yActionExecutor(RecordingNodeActions(liveScreen("synthetic/uber-ride-select")), FakeLauncher(), sleeper = { sleeps += it })
        exec.execute(AgentAction.Back, rideSelect)
        assertEquals(listOf(600L), sleeps)
    }

    // ------------------------------------------------------------------ helpers

    private fun exec(
        actions: NodeActions = RecordingNodeActions(liveScreen("synthetic/uber-ride-select")),
        launcher: AppLauncher = FakeLauncher(),
    ) = A11yActionExecutor(actions, launcher, sleeper = { sleeps += it })

    private fun tap(snapshot: ScreenSnapshot, text: String) = AgentAction.Tap(snapshot.nodes.first { it.text == text }.id)
}
