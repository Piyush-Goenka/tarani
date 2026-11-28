package com.cohelper.a11y.screen

import com.cohelper.core.model.AgentStepRequest
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.screen.center
import com.cohelper.fakes.fixture
import com.cohelper.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScreenSerializerTest {

    // ------------------------------------------------------------------ the card's tests

    @Test
    fun keepsInteractiveAndTextNodes() {
        val s = Fixtures.snapshot("synthetic/uber-ride-select")
        listOf("Uber Go", "Auto", "Cash", "Confirm Uber Go", "₹240").forEach { t -> assertTrue(s.nodes.any { it.text == t }, t) }
        assertTrue(s.nodes.all { it.text.isNotBlank() || it.desc.isNotBlank() || it.clickable || it.editable || it.scrollable })
    }

    @Test
    fun parentIsNearestKeptAncestor() {
        val s = Fixtures.snapshot("synthetic/uber-ride-select")
        val price = s.nodes.first { it.text == "₹240" }
        val name = s.nodes.first { it.text == "Uber Go" }
        assertEquals(name.parent, price.parent)
        assertTrue(s.nodes.first { it.id == price.parent }.clickable)
    }

    @Test
    fun passwordNodesAreSensitiveAndBlank() {
        val pin = Fixtures.snapshot("synthetic/upi-pin").nodes.first { it.editable }
        assertTrue(pin.sensitive)
        assertEquals("", pin.text)
    }

    @Test
    fun truncatesLongText() {
        val longest = Fixtures.snapshot("synthetic/uber-ride-select").nodes.maxBy { it.text.length }
        assertEquals(120, longest.text.length)
        assertTrue(longest.text.endsWith("..."))
    }

    @Test
    fun capsPreferringInteractive() {
        val s = ScreenSerializer.serialize(
            XmlNodeView.parse(Fixtures.xml("synthetic/uber-ride-select")), "com.ubercab", 1080, 2400,
            "2026-11-28T10:00:00+05:30", maxNodes = 3,
        )
        assertEquals(3, s.nodes.size)
        assertTrue(s.nodes.all { it.clickable || it.editable || it.scrollable })
        assertEquals(listOf(0, 1, 2), s.nodes.map { it.id })
    }

    // ------------------------------------------------------------------ the contract

    @Test
    fun uberRideSelectMatchesTheContractSnapshotNodeForNode() {
        // contracts/fixtures/agent-step.request.uber-confirm.json carries CH-01's kept-node table for this screen.
        val expected = fixture<AgentStepRequest>("agent-step.request.uber-confirm").snapshot
        val actual = Fixtures.snapshot("synthetic/uber-ride-select")
        assertEquals(expected.nodes.size, actual.nodes.size)
        expected.nodes.zip(actual.nodes).forEach { (e, a) -> assertEquals(e, a, "node ${e.id}") }
        assertEquals(expected.copy(captured_at = actual.captured_at), actual)

        val confirm = actual.nodes.single { it.text == "Confirm Uber Go" }
        assertEquals(24, confirm.id)
        assertEquals(540 to 2175, confirm.center())
    }

    @Test
    fun everySyntheticScreenFollowsTheSnapshotRules() {
        val names = Fixtures.names("synthetic")
        assertTrue(names.size >= 12, "$names")
        for (name in names) {
            val s = Fixtures.snapshot("synthetic/$name")
            assertTrue(s.nodes.isNotEmpty(), name)
            assertTrue(s.nodes.size <= 200, name)
            s.nodes.forEachIndexed { index, n ->
                assertEquals(index, n.id, "$name: ids run 0 to n-1 in walk order")
                assertTrue((n.parent ?: -1) < n.id, "$name: node ${n.id} comes after its parent")
                assertTrue(n.text.length <= ScreenSerializer.MAX_TEXT, "$name: node ${n.id} text is cut")
                assertTrue(!n.sensitive || n.text.isEmpty(), "$name: node ${n.id} is sensitive but has text")
                assertEquals(4, n.bounds.size)
            }
        }
    }

    @Test
    fun snapshotCarriesTheScreenFields() {
        val s = ScreenSerializer.serialize(FakeNode(text = "Hello"), "com.example", 720, 1600, "2026-11-28T10:00:00+05:30")
        assertEquals("com.example", s.pkg)
        assertEquals(720, s.width)
        assertEquals(1600, s.height)
        assertEquals("2026-11-28T10:00:00+05:30", s.captured_at)
        assertNull(s.screenshot_b64)
        assertEquals(listOf("Hello"), s.nodes.map { it.text })
        assertNull(s.nodes.single().parent)
    }

    // ------------------------------------------------------------------ the cap

    @Test
    fun capRenumbersParents() {
        // uber-ride-select has seven interactive nodes: Back, the ride list, three ride rows, the payment row and
        // Confirm. With a cap of seven only they survive, and each row's parent becomes the list's new id.
        val s = uberCapped(maxNodes = 7)
        assertEquals(listOf("Back", "", "Uber Go row", "Auto row", "Moto row", "", ""), s.nodes.map { it.desc })
        assertEquals(listOf(null, null, 1, 1, 1, null, null), s.nodes.map { it.parent })
        assertEquals("Confirm Uber Go", s.nodes.last().text)
    }

    @Test
    fun capFillsWithTextNodesInWalkOrder() {
        // Seven interactive nodes, then the first two text nodes in walk order (the map and its pickup pin).
        val s = uberCapped(maxNodes = 9)
        assertEquals(9, s.nodes.size)
        assertEquals((0 until 9).toList(), s.nodes.map { it.id })
        assertEquals(listOf("Google Map", "Pickup location", "Back"), s.nodes.take(3).map { it.desc })
        assertEquals(0, s.nodes[1].parent)
        assertTrue(s.nodes.none { it.text == "Uber Go" }, "texts later in the walk are dropped")
    }

    @Test
    fun capClimbsToTheNearestSurvivingAncestor() {
        // list (scrollable) > header (text only) > button. The header is dropped, so the button's parent is the list.
        val root = FakeNode(
            desc = "list", scrollable = true,
            children = listOf(FakeNode(text = "Header", children = listOf(FakeNode(text = "Go", clickable = true)))),
        )
        assertEquals(listOf(null, 0, 1), ScreenSerializer.serialize(root, "com.example", 1080, 2400, NOW).nodes.map { it.parent })
        val capped = ScreenSerializer.serialize(root, "com.example", 1080, 2400, NOW, maxNodes = 2)
        assertEquals(listOf("list", "Go"), capped.nodes.map { it.desc.ifEmpty { it.text } })
        assertEquals(listOf(null, 0), capped.nodes.map { it.parent })
    }

    @Test
    fun capKeepsOnlyTheFirstInteractiveNodesWhenTheyFillIt() {
        val root = FakeNode(children = (1..5).map { FakeNode(text = "b$it", clickable = true) } + FakeNode(text = "label"))
        val s = ScreenSerializer.serialize(root, "com.example", 1080, 2400, NOW, maxNodes = 4)
        assertEquals(listOf("b1", "b2", "b3", "b4"), s.nodes.map { it.text })
    }

    // ------------------------------------------------------------------ keep rule, sensitivity, truncation

    @Test
    fun dataSensitiveNodesAreBlankToo() {
        val root = FakeNode(
            children = listOf(
                FakeNode(text = "4111 1111 1111 1111", dataSensitive = true),
                FakeNode(text = "1234", password = true, editable = true),
                FakeNode(text = "Card ending 1111"),
            ),
        )
        val nodes = ScreenSerializer.serialize(root, "com.example", 1080, 2400, NOW).nodes
        assertEquals(listOf("", "", "Card ending 1111"), nodes.map { it.text })
        assertEquals(listOf(true, true, false), nodes.map { it.sensitive })
    }

    @Test
    fun invisibleNodesAreDroppedButTheirChildrenAreNot() {
        val root = FakeNode(
            text = "Title", visible = true,
            children = listOf(FakeNode(text = "hidden", clickable = true, visible = false, children = listOf(FakeNode(text = "Shown")))),
        )
        val nodes = ScreenSerializer.serialize(root, "com.example", 1080, 2400, NOW).nodes
        assertEquals(listOf("Title", "Shown"), nodes.map { it.text })
        assertEquals(listOf(null, 0), nodes.map { it.parent })
    }

    @Test
    fun blankLabelsAloneDoNotKeepANode() {
        val root = FakeNode(children = listOf(FakeNode(text = "   ", desc = "\n"), FakeNode(desc = "Close")))
        assertEquals(listOf("Close"), ScreenSerializer.serialize(root, "com.example", 1080, 2400, NOW).nodes.map { it.desc })
    }

    @Test
    fun truncationKeepsSurrogatePairsWhole() {
        val face = "\uD83D\uDE00" // one emoji, two UTF-16 units
        assertEquals("a".repeat(116) + "...", ScreenSerializer.textOf(FakeNode(text = "a".repeat(116) + face + "b".repeat(20))))
        assertEquals("a".repeat(115) + face + "...", ScreenSerializer.textOf(FakeNode(text = "a".repeat(115) + face + "b".repeat(20))))
        val exact = "c".repeat(ScreenSerializer.MAX_TEXT)
        assertEquals(exact, ScreenSerializer.textOf(FakeNode(text = exact)), "120 characters are not cut")
    }

    @Test
    fun textOfMatchesWhatTheSnapshotSays() {
        // CH-11 compares live nodes with snapshot nodes through textOf, so the two must never disagree:
        // a cut promo, a plain button and a masked PIN field.
        val cases = listOf(
            "uber-ride-select" to "com.ubercab:id/promo_text",
            "uber-ride-select" to "com.ubercab:id/confirm_button",
            "upi-pin" to "com.phonepe.app:id/pin_input",
        )
        for ((name, resId) in cases) {
            val raw = XmlNodeView.parse(Fixtures.xml("synthetic/$name")).walk().single { it.resId == resId }
            val kept = Fixtures.snapshot("synthetic/$name").nodes.single { it.res_id == resId }
            assertEquals(kept.text, ScreenSerializer.textOf(raw), "$name $resId")
        }
        assertEquals("", ScreenSerializer.textOf(FakeNode(text = "••••", password = true)))
    }

    // ------------------------------------------------------------------ helpers

    private fun uberCapped(maxNodes: Int): ScreenSnapshot = ScreenSerializer.serialize(
        XmlNodeView.parse(Fixtures.xml("synthetic/uber-ride-select")), "com.ubercab", 1080, 2400, NOW, maxNodes = maxNodes,
    )

    private class FakeNode(
        override val text: String? = null,
        override val desc: String? = null,
        override val clickable: Boolean = false,
        override val editable: Boolean = false,
        override val scrollable: Boolean = false,
        override val password: Boolean = false,
        override val dataSensitive: Boolean = false,
        override val visible: Boolean = true,
        override val children: List<NodeView> = emptyList(),
    ) : NodeView {
        override val resId: String? = null
        override val cls: String? = "android.view.View"
        override val packageName: String? = "com.example"
        override val bounds: List<Int> = listOf(0, 0, 100, 100)
        override val checked: Boolean? = null
        override val selected: Boolean = false
        override val enabled: Boolean = true
    }

    private companion object {
        const val NOW = "2026-11-28T10:00:00+05:30"
    }
}
