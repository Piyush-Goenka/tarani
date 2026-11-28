package com.cohelper.a11y.screen

import com.cohelper.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class XmlNodeViewTest {

    @Test
    fun parsesBoundsAndFlags() {
        val confirm = XmlNodeView.parse(Fixtures.xml("synthetic/uber-ride-select")).walk().first { it.text == "Confirm Uber Go" }
        assertTrue(confirm.clickable)
        assertEquals(4, confirm.bounds.size)
        assertEquals(listOf(40, 2110, 1040, 2240), confirm.bounds)
        assertEquals("com.ubercab:id/confirm_button", confirm.resId)
        assertEquals("android.widget.Button", confirm.cls)
        assertEquals("com.ubercab", confirm.packageName)
        assertEquals("", confirm.desc)
        assertTrue(confirm.enabled)
        assertTrue(confirm.visible)
        assertFalse(confirm.editable || confirm.scrollable || confirm.selected || confirm.password || confirm.dataSensitive)
        assertNull(confirm.checked, "checkable=\"false\" reads as null")
        assertTrue(confirm.children.isEmpty())
    }

    @Test
    fun readsPasswordFlag() = assertTrue(XmlNodeView.parse(Fixtures.xml("synthetic/upi-pin")).walk().any { it.password })

    @Test
    fun walksElementChildrenOnly() {
        // The synthetic dumps are indented, so whitespace text nodes sit between the elements.
        val xml = Fixtures.xml("synthetic/uber-ride-select")
        val all = XmlNodeView.parse(xml).walk()
        assertEquals(Regex("<node\\b").findAll(xml).count(), all.size)
        assertEquals("android.widget.FrameLayout", all.first().cls)
        assertEquals(listOf(0, 0, 1080, 2400), all.first().bounds)
    }

    @Test
    fun singleLineDumpParsesLikeTheIndentedOne() {
        // adb's uiautomator dump writes the whole tree on one line.
        val indented = Fixtures.xml("synthetic/blinkit-search-results")
        val oneLine = indented.replace(Regex(">\\s+<"), "><").trim()
        assertFalse(oneLine.contains('\n'))
        assertEquals(shape(XmlNodeView.parse(indented)), shape(XmlNodeView.parse(oneLine)))
    }

    @Test
    fun walkIsDepthFirstPreOrder() {
        val root = XmlNodeView.parse(
            hierarchy(node(text = "a", children = node(text = "b", children = node(text = "c")) + node(text = "d"))),
        )
        assertEquals(listOf("a", "b", "c", "d"), root.walk().map { it.text })
    }

    @Test
    fun checkedIsNullUnlessCheckable() {
        val root = XmlNodeView.parse(
            hierarchy(
                node(
                    text = "root",
                    children = node(text = "on", checkable = true, checked = true) +
                        node(text = "off", checkable = true, checked = false) +
                        node(text = "plain", checkable = false, checked = true),
                ),
            ),
        )
        val byText = root.walk().associateBy { it.text }
        assertEquals(true, byText.getValue("on").checked)
        assertEquals(false, byText.getValue("off").checked)
        assertNull(byText.getValue("plain").checked)
    }

    @Test
    fun editableVisibleAndSensitiveRules() {
        val root = XmlNodeView.parse(
            hierarchy(
                node(
                    text = "root",
                    children = node(text = "field", cls = "androidx.appcompat.widget.AppCompatEditText") +
                        node(text = "gone", bounds = "[200,300][200,400]") +
                        node(text = "secret", cls = "android.widget.EditText", password = true),
                ),
            ),
        )
        val byText = root.walk().associateBy { it.text }
        assertTrue(byText.getValue("field").editable, "the class ends with EditText")
        assertFalse(byText.getValue("root").editable)
        assertFalse(byText.getValue("gone").visible, "empty bounds are invisible")
        assertTrue(byText.getValue("field").visible)
        assertTrue(byText.getValue("secret").password)
        assertTrue(root.walk().none { it.dataSensitive }, "a dump never marks data-sensitive views")
    }

    @Test
    fun missingAttributesAreNull() {
        val root = XmlNodeView.parse("<hierarchy rotation=\"0\"><node bounds=\"[0,0][10,10]\" /></hierarchy>")
        assertNull(root.text)
        assertNull(root.desc)
        assertNull(root.resId)
        assertNull(root.cls)
        assertNull(root.packageName)
        assertNull(root.checked)
        assertFalse(root.clickable)
        assertTrue(root.enabled, "a node without the attribute counts as enabled")
        assertEquals(listOf(0, 0, 10, 10), root.bounds)
    }

    @Test
    fun negativeAndMissingBounds() {
        val root = XmlNodeView.parse(
            hierarchy(node(text = "root", children = node(text = "off", bounds = "[-40,-10][20,30]") + node(text = "none", bounds = ""))),
        )
        val byText = root.walk().associateBy { it.text }
        assertEquals(listOf(-40, -10, 20, 30), byText.getValue("off").bounds)
        assertEquals(listOf(0, 0, 0, 0), byText.getValue("none").bounds)
        assertFalse(byText.getValue("none").visible)
    }

    @Test
    fun severalTopLevelNodesShareAnInvisibleRoot() {
        val root = XmlNodeView.parse(hierarchy(node(text = "app") + node(text = "keyboard")))
        assertFalse(root.visible)
        assertEquals(listOf("app", "keyboard"), root.children.map { it.text })
    }

    @Test
    fun leadingByteOrderMarkIsIgnored() {
        val root = XmlNodeView.parse(Char(0xFEFF) + hierarchy(node(text = "only")))
        assertEquals("only", root.text)
    }

    @Test
    fun textAfterTheHierarchyIsIgnored() {
        // `adb exec-out uiautomator dump /dev/tty` appends a status line after the XML.
        val root = XmlNodeView.parse(hierarchy(node(text = "only")) + "UI hierchary dumped to: /dev/tty\n")
        assertEquals("only", root.text)
    }

    // ------------------------------------------------------------------ helpers

    /** Everything the serializer reads, per node in walk order, so two parses can be compared. */
    private fun shape(root: NodeView): List<String> = root.walk().map {
        listOf(
            it.text, it.desc, it.resId, it.cls, it.packageName, it.bounds, it.clickable, it.editable, it.scrollable,
            it.checked, it.selected, it.enabled, it.password, it.dataSensitive, it.visible, it.children.size,
        ).joinToString("|")
    }

    private fun hierarchy(nodes: String) =
        "<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>\n<hierarchy rotation=\"0\">$nodes</hierarchy>"

    private fun node(
        text: String,
        cls: String = "android.widget.TextView",
        bounds: String = "[0,0][100,100]",
        checkable: Boolean = false,
        checked: Boolean = false,
        password: Boolean = false,
        children: String = "",
    ): String {
        val attrs = "index=\"0\" text=\"$text\" resource-id=\"\" class=\"$cls\" package=\"com.example\" content-desc=\"\" " +
            "checkable=\"$checkable\" checked=\"$checked\" clickable=\"false\" enabled=\"true\" focusable=\"false\" " +
            "focused=\"false\" scrollable=\"false\" long-clickable=\"false\" password=\"$password\" selected=\"false\" " +
            "bounds=\"$bounds\""
        return if (children.isEmpty()) "<node $attrs />" else "<node $attrs>\n  $children\n</node>"
    }
}
