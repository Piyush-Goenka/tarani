package com.cohelper.debug

import com.cohelper.a11y.screen.NodeView
import com.cohelper.a11y.screen.ScreenSerializer
import com.cohelper.a11y.screen.XmlNodeView
import com.cohelper.a11y.screen.walk
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UiautomatorXmlTest {

    @Test
    fun everySyntheticScreenRoundTripsToTheSameSnapshot() {
        val names = Fixtures.names("synthetic")
        assertTrue(names.size >= 12, "expected the 12 synthetic screens, found $names")
        for (name in names) {
            val original = XmlNodeView.parse(Fixtures.xml("synthetic/$name"))
            val again = XmlNodeView.parse(UiautomatorXml.write(original))
            val before = snapshotOf(original, capturedAt = "2026-11-28T10:00:00+05:30")
            val after = snapshotOf(again, capturedAt = "2026-11-28T11:30:00+05:30")
            assertEquals(before, after.copy(captured_at = before.captured_at), name)
            assertEquals(shape(original), shape(again), "$name: every node, not only the kept ones")
        }
    }

    @Test
    fun writesUiautomatorsAttributesInItsOrder() {
        val xml = UiautomatorXml.write(TestNode(text = "Hi", desc = "d", resId = "x:id/y"))
        val attributes = Regex("""\s([a-z-]+)="""").findAll(firstNodeTag(xml)).map { it.groupValues[1] }.toList()
        assertEquals(
            listOf(
                "index", "text", "resource-id", "class", "package", "content-desc", "checkable", "checked", "clickable",
                "enabled", "focusable", "focused", "scrollable", "long-clickable", "password", "selected", "bounds",
            ),
            attributes,
        )
    }

    @Test
    fun writesTheExactDumpFormat() {
        val root = TestNode(
            cls = "android.widget.FrameLayout",
            bounds = listOf(0, 0, 1080, 2400),
            children = listOf(
                TestNode(text = "Wi-Fi", cls = "android.widget.Switch", checked = true, clickable = true, bounds = listOf(1, 2, 3, 4)),
                TestNode(desc = "Back", selected = true, enabled = false, bounds = listOf(-5, 6, 7, 8)),
            ),
        )
        val expected = """
            <?xml version='1.0' encoding='UTF-8' standalone='yes' ?>
            <hierarchy rotation="1">
              <node index="0" text="" resource-id="" class="android.widget.FrameLayout" package="com.example" content-desc="" checkable="false" checked="false" clickable="false" enabled="true" focusable="false" focused="false" scrollable="false" long-clickable="false" password="false" selected="false" bounds="[0,0][1080,2400]">
                <node index="0" text="Wi-Fi" resource-id="" class="android.widget.Switch" package="com.example" content-desc="" checkable="true" checked="true" clickable="true" enabled="true" focusable="true" focused="false" scrollable="false" long-clickable="false" password="false" selected="false" bounds="[1,2][3,4]" />
                <node index="1" text="" resource-id="" class="android.view.View" package="com.example" content-desc="Back" checkable="false" checked="false" clickable="false" enabled="false" focusable="false" focused="false" scrollable="false" long-clickable="false" password="false" selected="true" bounds="[-5,6][7,8]" />
              </node>
            </hierarchy>
        """.trimIndent() + "\n"
        assertEquals(expected, UiautomatorXml.write(root, rotation = 1))
    }

    @Test
    fun passwordTextIsBlankedButTheFlagStays() {
        val xml = UiautomatorXml.write(XmlNodeView.parse(Fixtures.xml("synthetic/upi-pin")))
        val pin = xml.lines().single { "pin_input" in it }
        assertTrue("text=\"\"" in pin, pin)
        assertTrue("password=\"true\"" in pin, pin)
        assertFalse("••••" in xml, "the PIN dots must not reach the file")
    }

    @Test
    fun dataSensitiveTextIsBlankedToo() {
        val xml = UiautomatorXml.write(TestNode(text = "4321", dataSensitive = true))
        assertFalse("4321" in xml)
        assertTrue("text=\"\"" in firstNodeTag(xml))
    }

    @Test
    fun escapesAmpersandAnglesAndQuotes() {
        val raw = """Fish & chips <large> "fresh" 'today'"""
        val xml = UiautomatorXml.write(TestNode(text = raw, desc = raw))
        assertTrue("""text="Fish &amp; chips &lt;large&gt; &quot;fresh&quot; 'today'"""" in xml, xml)
        val back = XmlNodeView.parse(xml)
        assertEquals(raw, back.text)
        assertEquals(raw, back.desc)
    }

    @Test
    fun writesDevanagariAndEmojiAsTheyAre() {
        val raw = "उबर बुक करो, ₹240 तक 🙏"
        val xml = UiautomatorXml.write(TestNode(text = raw, desc = "नमस्ते"))
        assertTrue("text=\"$raw\"" in xml, xml)
        assertTrue("content-desc=\"नमस्ते\"" in xml, xml)
        assertEquals(raw, XmlNodeView.parse(xml).text)
    }

    @Test
    fun keepsLineBreaksAndTabs() {
        // A parser turns a raw newline inside an attribute into a space, so they are written as references.
        val raw = "Line 1\nLine 2\r\n\tindented"
        val xml = UiautomatorXml.write(TestNode(text = raw))
        assertFalse(firstNodeTag(xml).contains('\n'))
        assertEquals(raw, XmlNodeView.parse(xml).text)
    }

    @Test
    fun replacesCharactersXmlCannotHold() {
        val xml = UiautomatorXml.write(TestNode(text = "a\u0001b\uD800c￿d"))
        assertEquals("a.b.c.d", XmlNodeView.parse(xml).text)
    }

    @Test
    fun anInvisibleNodeStaysInvisible() {
        val root = TestNode(
            cls = "android.widget.FrameLayout",
            children = listOf(TestNode(text = "Shown"), TestNode(text = "Hidden", visible = false)),
        )
        val xml = UiautomatorXml.write(root)
        val hidden = xml.lines().single { "Hidden" in it }
        assertTrue(hidden.trimEnd().endsWith("""bounds="[0,0][100,100]" visible-to-user="false" />"""), hidden)
        assertFalse("visible-to-user" in xml.lines().single { "Shown" in it })
        assertEquals(snapshotOf(root, "t"), snapshotOf(XmlNodeView.parse(xml), "t"))
    }

    @Test
    fun severalWindowsStayTopLevel() {
        val dump = """
            <?xml version='1.0' encoding='UTF-8' standalone='yes' ?>
            <hierarchy rotation="0">
              <node index="0" text="App" class="android.widget.TextView" package="com.example" bounds="[0,0][1080,2000]" />
              <node index="1" text="Keyboard" class="android.widget.TextView" package="com.example.ime" bounds="[0,2000][1080,2400]" />
            </hierarchy>
        """.trimIndent()
        val original = XmlNodeView.parse(dump)
        val xml = UiautomatorXml.write(original)
        assertEquals(2, Regex("""(?m)^  <node index="[01]"""").findAll(xml).count(), xml)
        val again = XmlNodeView.parse(xml)
        assertEquals(2, again.children.size)
        assertEquals(shape(original), shape(again))
    }

    @Test
    fun anEmptyHierarchyStaysEmpty() {
        val xml = UiautomatorXml.write(XmlNodeView.parse("<hierarchy rotation=\"0\"></hierarchy>"))
        assertFalse("<node" in xml)
        assertTrue(XmlNodeView.parse(xml).walk().single().children.isEmpty())
    }

    /** The snapshot the way [Fixtures.snapshot] builds it, from a tree instead of a file. */
    private fun snapshotOf(root: NodeView, capturedAt: String): ScreenSnapshot {
        val all = root.walk()
        val pkg = all.firstNotNullOfOrNull { node -> node.packageName?.takeIf { it.isNotBlank() } }.orEmpty()
        val width = all.maxOf { it.bounds[2] }.coerceAtLeast(1)
        val height = all.maxOf { it.bounds[3] }.coerceAtLeast(1)
        return ScreenSerializer.serialize(root, pkg, width, height, capturedAt)
    }

    /** Every field of every node in walk order; a password node's text counts as "", as the file has it. */
    private fun shape(root: NodeView): List<List<Any?>> = root.walk().map {
        listOf(
            if (it.password) "" else it.text.orEmpty(), it.desc.orEmpty(), it.resId.orEmpty(), it.cls.orEmpty(),
            it.packageName.orEmpty(), it.bounds, it.clickable, it.editable, it.scrollable, it.checked, it.selected,
            it.enabled, it.password, it.visible, it.children.size,
        )
    }

    private fun firstNodeTag(xml: String): String = Regex("<node [^>]*>").find(xml)?.value ?: error("no <node> in $xml")
}

/** A hand-built node for the writer tests: a visible, enabled view of "com.example" unless told otherwise. */
internal class TestNode(
    override val text: String? = null,
    override val desc: String? = null,
    override val resId: String? = null,
    override val cls: String? = "android.view.View",
    override val packageName: String? = "com.example",
    override val bounds: List<Int> = listOf(0, 0, 100, 100),
    override val clickable: Boolean = false,
    override val editable: Boolean = false,
    override val scrollable: Boolean = false,
    override val checked: Boolean? = null,
    override val selected: Boolean = false,
    override val enabled: Boolean = true,
    override val password: Boolean = false,
    override val dataSensitive: Boolean = false,
    override val visible: Boolean = true,
    override val children: List<NodeView> = emptyList(),
) : NodeView
