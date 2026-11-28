package com.cohelper.core

import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Lang
import com.cohelper.core.model.Risk
import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.ScreenReader
import com.cohelper.core.screen.clickableSelfOrAncestor
import com.cohelper.core.screen.findAllText
import com.cohelper.core.screen.findText
import com.cohelper.core.screen.textBelow
import com.cohelper.core.screen.waitFor
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeIdSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class) // currentTime, to assert on virtual time
class ScreenHelpersTest {

    private fun node(
        id: Int, parent: Int?, text: String = "", desc: String = "", clickable: Boolean = false,
        bounds: List<Int> = listOf(0, 0, 100, 100),
    ) = ScreenNode(
        id = id, parent = parent, text = text, desc = desc, res_id = "", cls = "android.widget.TextView",
        bounds = bounds, clickable = clickable, editable = false, scrollable = false, checked = null,
        selected = false, enabled = true, sensitive = false,
    )

    /** A hand-built Uber ride list: a clickable row whose children carry the name, price and ETA. */
    private val snapshot = ScreenSnapshot(
        pkg = "com.ubercab", captured_at = "2026-11-28T10:00:00+05:30", width = 1080, height = 2400,
        nodes = listOf(
            node(0, null, text = "Choose a ride"),
            node(1, null, clickable = true, bounds = listOf(0, 900, 1080, 1100)),
            node(2, 1, text = "Uber Go"),
            node(3, 1, text = "₹240"),
            node(4, 1, desc = "5 min away"),
            node(5, null, text = "Confirm Uber Go", clickable = true, bounds = listOf(40, 2200, 1040, 2340)),
            node(6, null, text = "Cash", clickable = true),
        ),
        screenshot_b64 = null,
    )

    private val row get() = snapshot.nodes[1]
    private val priceNode get() = snapshot.nodes[3]

    @Test
    fun findTextReturnsTheButton() {
        assertEquals("Confirm Uber Go", snapshot.findText(Regex("Confirm"))?.text)
        assertEquals(4, snapshot.findText(Regex("min away"))?.id) // matches desc too
        assertNull(snapshot.findText(Regex("Place order")))
    }

    @Test
    fun findAllTextReturnsEveryMatchInOrder() =
        assertEquals(listOf(2, 5), snapshot.findAllText(Regex("Uber Go")).map { it.id })

    @Test
    fun clickableSelfOrAncestorReturnsTheRow() {
        assertSame(row, snapshot.clickableSelfOrAncestor(priceNode))
        assertSame(snapshot.nodes[5], snapshot.clickableSelfOrAncestor(snapshot.nodes[5]))
        assertNull(snapshot.clickableSelfOrAncestor(snapshot.nodes[0]))
    }

    @Test
    fun textBelowTheRowContainsThePrice() {
        val below = snapshot.textBelow(row)
        assertTrue("₹240" in below, "$below")
        assertEquals(listOf("Uber Go", "₹240", "5 min away"), below)
        assertTrue(snapshot.textBelow(snapshot.nodes[5]).isEmpty())
    }

    @Test
    fun waitForReturnsNullAfterTimeout() = runTest {
        val reader = object : ScreenReader {
            override suspend fun snapshot(includeScreenshot: Boolean) = this@ScreenHelpersTest.snapshot
        }
        assertNull(reader.waitFor(timeoutMs = 5_000) { it.findText(Regex("Finding your ride")) != null })
        assertEquals(5_000, currentTime)
    }

    @Test
    fun waitForReturnsTheFirstMatchingSnapshot() = runTest {
        var calls = 0
        val reader = object : ScreenReader {
            override suspend fun snapshot(includeScreenshot: Boolean): ScreenSnapshot? =
                if (++calls < 3) null else this@ScreenHelpersTest.snapshot
        }
        val found = reader.waitFor(timeoutMs = 5_000, pollMs = 400) { it.findText(Regex("Confirm")) != null }
        assertSame(snapshot, found)
        assertEquals(3, calls)
        assertEquals(800, currentTime)
    }

    @Test
    fun eventFactoryUsesIdsAndClock() {
        val clock = FakeClock()
        val e = EventFactory(clock, FakeIdSource()).event(
            taskId = "t1", kind = EventKind.TASK_STARTED, risk = Risk.NONE,
            summaryEn = "Started ride", summaryParent = null, lang = Lang.HI,
        )
        assertEquals("id-1", e.event_id)
        assertEquals(clock.nowIso(), e.client_ts)
        assertEquals(JsonObject(emptyMap()), e.payload)
        assertEquals(Lang.HI, e.parent_language)
    }

    @Test
    fun eventFactoryCutsSummaryTo200Characters() {
        val e = EventFactory(FakeClock(), FakeIdSource()).event(
            taskId = null, kind = EventKind.TASK_STEP, risk = Risk.NONE,
            summaryEn = "x".repeat(250), summaryParent = null, lang = Lang.EN,
        )
        assertEquals(200, e.summary_en.length)
    }

    @Test
    fun clockFormatKeepsSecondsAndOffset() {
        // 2026-11-28T10:00:00+05:30: OffsetDateTime.toString() would drop the ":00" seconds.
        assertEquals("2026-11-28T10:00:00+05:30", FakeClock().nowIso())
        assertEquals("2026-11-28T10:00:01.5+05:30", FakeClock().apply { advance(1_500) }.nowIso())
    }
}
