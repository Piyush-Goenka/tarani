package com.cohelper.debug

import com.cohelper.a11y.screen.ScreenSerializer
import com.cohelper.a11y.screen.XmlNodeView
import com.cohelper.core.json.ContractJson
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.DebugAction
import com.cohelper.debug.DebugBridge.Companion.ACTION_DUMP
import com.cohelper.debug.DebugBridge.Companion.ACTION_LIST
import com.cohelper.debug.DebugBridge.Companion.ACTION_RUN
import com.cohelper.testing.Fixtures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class) // advanceUntilIdle, advanceTimeBy: virtual time
class DebugBridgeTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val dir: File get() = File(tmp.root, "dumps")
    private val logs = mutableListOf<String>()

    private val actions = listOf(
        "core" to DebugAction("Show settings") { "role: PARENT" },
        "a11y" to DebugAction("Overlay demo") { "shown" },
        "a11y" to DebugAction("Dump screen") { "a11y dump" },
        "log" to DebugAction("Dump screen") { "log dump" },
        "core" to DebugAction("Boom") { error("boom") },
    )

    private fun bridge(
        serviceOn: Boolean = true,
        capture: () -> ScreenCapture? = { null },
        actions: List<Pair<String, DebugAction>> = this.actions,
    ) = DebugBridge(dir, { actions }, { serviceOn }, capture, { logs += it }, io = Dispatchers.Unconfined)

    // Parsing the broadcast

    @Test
    fun parsesTheThreeActions() {
        assertEquals(BridgeCommand.Dump("uber-ride-select"), DebugBridge.parse(ACTION_DUMP, "uber-ride-select", null))
        assertEquals(BridgeCommand.Run("a11y: Overlay demo"), DebugBridge.parse(ACTION_RUN, null, "a11y: Overlay demo"))
        assertEquals(BridgeCommand.ListActions, DebugBridge.parse(ACTION_LIST, null, null))
    }

    @Test
    fun aDumpWithoutANameIsCalledScreen() {
        assertEquals(BridgeCommand.Dump("screen"), DebugBridge.parse(ACTION_DUMP, null, null))
        assertEquals(BridgeCommand.Dump("screen"), DebugBridge.parse(ACTION_DUMP, "  ", null))
    }

    @Test
    fun aDumpNameMustBeAPlainFileName() {
        for (bad in listOf("../x", "a/b", ".hidden", "a b", "x".repeat(81), "नाम")) {
            assertIs<BridgeCommand.Invalid>(DebugBridge.parse(ACTION_DUMP, bad, null), bad)
        }
        assertEquals(BridgeCommand.Dump("Uber_2.v-1"), DebugBridge.parse(ACTION_DUMP, "Uber_2.v-1", null))
    }

    @Test
    fun aRunNeedsALabel() {
        assertIs<BridgeCommand.Invalid>(DebugBridge.parse(ACTION_RUN, null, null))
        assertIs<BridgeCommand.Invalid>(DebugBridge.parse(ACTION_RUN, null, ""))
    }

    @Test
    fun anUnknownActionIsInvalid() {
        assertIs<BridgeCommand.Invalid>(DebugBridge.parse("com.cohelper.debug.NOPE", "x", "y"))
        assertIs<BridgeCommand.Invalid>(DebugBridge.parse(null, null, null))
    }

    // Choosing the action

    @Test
    fun findsAnActionByItsFullLabel() {
        val match = assertIs<ActionMatch.Found>(findAction(actions, "a11y: Dump screen"))
        assertEquals("a11y: Dump screen", match.label)
    }

    @Test
    fun findsAnActionByItsBareLabelWhenOnlyOneHasIt() {
        assertEquals("a11y: Overlay demo", assertIs<ActionMatch.Found>(findAction(actions, "Overlay demo")).label)
    }

    @Test
    fun aBareLabelSharedByTwoModulesIsAmbiguous() {
        val match = assertIs<ActionMatch.Ambiguous>(findAction(actions, "Dump screen"))
        assertEquals(listOf("a11y: Dump screen", "log: Dump screen"), match.labels)
    }

    @Test
    fun labelsMatchExactly() {
        assertEquals(ActionMatch.NotFound, findAction(actions, "a11y: overlay demo"))
        assertEquals(ActionMatch.NotFound, findAction(actions, "a11y:Overlay demo"))
    }

    // DUMP

    @Test
    fun dumpWritesTheXmlAndTheSnapshot() = runTest {
        val root = XmlNodeView.parse(Fixtures.xml("synthetic/uber-ride-select"))
        val screen = ScreenCapture(root, "com.ubercab", 1080, 2400, rotation = 0, capturedAt = Fixtures.CAPTURED_AT)

        val text = bridge(capture = { screen }).execute(BridgeCommand.Dump("uber-ride-select"))

        val xml = File(dir, "uber-ride-select.xml")
        val json = File(dir, "uber-ride-select.json")
        val expected = Fixtures.snapshot("synthetic/uber-ride-select")
        assertEquals(expected, ContractJson.decodeFromString(ScreenSnapshot.serializer(), json.readText()))
        val reparsed = XmlNodeView.parse(xml.readText())
        assertEquals(expected, ScreenSerializer.serialize(reparsed, "com.ubercab", 1080, 2400, Fixtures.CAPTURED_AT))
        assertEquals(listOf(text), logs)
        assertTrue(xml.path in text && json.path in text, text)
        assertTrue("com.ubercab" in text, text)
    }

    @Test
    fun dumpWritesTheRotation() = runTest {
        val screen = ScreenCapture(TestNode(text = "x"), "com.example", 2400, 1080, rotation = 1, capturedAt = Fixtures.CAPTURED_AT)
        bridge(capture = { screen }).execute(BridgeCommand.Dump("landscape"))
        assertTrue("<hierarchy rotation=\"1\">" in File(dir, "landscape.xml").readText())
    }

    @Test
    fun dumpWithTheServiceOffWritesNothing() = runTest {
        var asked = false
        val text = bridge(serviceOn = false, capture = { asked = true; null }).execute(BridgeCommand.Dump("x"))
        assertTrue("service off" in text, text)
        assertEquals(listOf(text), logs)
        assertFalse(asked)
        assertTrue(dir.listFiles().isNullOrEmpty())
    }

    @Test
    fun dumpWithNoActiveWindowWritesNothing() = runTest {
        val text = bridge(capture = { null }).execute(BridgeCommand.Dump("x"))
        assertTrue("no active window" in text, text)
        assertTrue(dir.listFiles().isNullOrEmpty())
    }

    @Test
    fun aReadThatFailsWritesNothing() = runTest {
        val text = bridge(capture = { throw IllegalStateException("service gone") }).execute(BridgeCommand.Dump("x"))
        assertTrue("failed" in text && "service gone" in text, text)
        assertTrue(dir.listFiles().isNullOrEmpty())
    }

    // RUN

    @Test
    fun runLogsAndSavesTheResult() = runTest {
        val text = bridge().execute(BridgeCommand.Run("a11y: Overlay demo"))
        assertEquals("RUN a11y: Overlay demo: shown", text)
        assertEquals(listOf(text), logs)
        assertEquals("$text\n", File(dir, "last-run.txt").readText())
    }

    @Test
    fun runByBareLabelReportsTheFullLabel() = runTest {
        assertEquals("RUN core: Show settings: role: PARENT", bridge().execute(BridgeCommand.Run("Show settings")))
    }

    @Test
    fun aFailingActionIsReportedNotThrown() = runTest {
        val text = bridge().execute(BridgeCommand.Run("core: Boom"))
        assertEquals("RUN core: Boom: failed: IllegalStateException: boom", text)
        assertEquals("$text\n", File(dir, "last-run.txt").readText())
    }

    @Test
    fun anUnknownLabelPointsToList() = runTest {
        val text = bridge().execute(BridgeCommand.Run("nope"))
        assertTrue(text.startsWith("RUN nope: no such action") && "LIST" in text, text)
        assertEquals("$text\n", File(dir, "last-run.txt").readText())
    }

    @Test
    fun anAmbiguousLabelNamesTheCandidates() = runTest {
        val text = bridge().execute(BridgeCommand.Run("Dump screen"))
        assertTrue("a11y: Dump screen" in text && "log: Dump screen" in text, text)
    }

    @Test
    fun lastRunSaysRunningWhileTheActionRuns() = runTest {
        var seen = ""
        val slow = listOf("agent" to DebugAction("Slow") { seen = File(dir, "last-run.txt").readText(); "ok" })
        bridge(actions = slow).execute(BridgeCommand.Run("agent: Slow"))
        assertEquals("RUN agent: Slow: running\n", seen)
        assertEquals("RUN agent: Slow: ok\n", File(dir, "last-run.txt").readText())
    }

    // LIST and invalid broadcasts

    @Test
    fun listWritesEveryLabel() = runTest {
        val text = bridge().execute(BridgeCommand.ListActions)
        assertEquals(
            "core: Show settings\na11y: Overlay demo\na11y: Dump screen\nlog: Dump screen\ncore: Boom\n",
            File(dir, "actions.txt").readText(),
        )
        assertTrue("5 actions" in text && File(dir, "actions.txt").path in text, text)
    }

    @Test
    fun anInvalidBroadcastIsLoggedAndWritesNothing() = runTest {
        val text = bridge().execute(BridgeCommand.Invalid("unknown action"))
        assertEquals("unknown action", text)
        assertEquals(listOf(text), logs)
        assertFalse(dir.exists())
    }

    // Finishing the broadcast

    @Test
    fun finishesWithTheResultWhenTheWorkIsQuick() = runTest {
        val finished = mutableListOf<String>()
        launchWithDeadline(8_000, late = "late", work = { delay(100); "done" }) { finished += it }
        advanceUntilIdle()
        assertEquals(listOf("done"), finished)
    }

    @Test
    fun finishesAtTheDeadlineAndLetsTheWorkGoOn() = runTest {
        val finished = mutableListOf<String>()
        var workDone = false
        launchWithDeadline(8_000, late = "late", work = { delay(20_000); workDone = true; "done" }) { finished += it }
        advanceTimeBy(8_001)
        assertEquals(listOf("late"), finished)
        assertFalse(workDone)
        advanceUntilIdle()
        assertTrue(workDone)
        assertEquals(listOf("late"), finished, "finish runs once")
    }

    @Test
    fun workThatThrowsStillFinishes() = runTest {
        val finished = mutableListOf<String>()
        launchWithDeadline(8_000, late = "late", work = { error("bad") }) { finished += it }
        advanceUntilIdle()
        assertEquals(listOf("failed: IllegalStateException: bad"), finished)
    }

    @Test
    fun stillRunningSaysWhereTheResultGoes() {
        val text = stillRunning(BridgeCommand.Run("a11y: Dump screen"), deadlineMs = 8_000)
        assertTrue(text.startsWith("RUN a11y: Dump screen: still running after 8 s"), text)
        assertTrue("CoHelperDebug" in text && "last-run.txt" in text, text)
    }

    @Test
    fun resultDataIsClipped() {
        assertEquals("short", clipForResult("short"))
        val clipped = clipForResult("x".repeat(5_000))
        assertTrue(clipped.length <= MAX_RESULT_DATA, "${clipped.length}")
        assertTrue(clipped.endsWith("(clipped; the full text is in logcat)"), clipped.takeLast(60))
    }
}
