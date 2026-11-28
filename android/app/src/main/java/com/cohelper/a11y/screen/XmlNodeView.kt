package com.cohelper.a11y.screen

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.ErrorHandler
import org.xml.sax.InputSource
import org.xml.sax.SAXParseException
import java.io.StringReader
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException

/**
 * Reads a `uiautomator dump` as a [NodeView] tree: the fixture screens in contracts/fixtures/screens/ and
 * any dump saved from a phone.
 *
 * - Only `<node>` elements count. Whitespace between them is skipped, so the indented synthetic dumps and
 *   adb's single-line output read the same.
 * - `bounds` comes from `[left,top][right,bottom]`; a missing or malformed value reads as `[0, 0, 0, 0]`.
 * - `checked` is null when `checkable="false"`. `editable` means the class ends with `EditText`.
 * - `visible` means the bounds are non-empty (a dump leaves out views the user cannot see), and also
 *   needs `visible-to-user` not to be "false" when a newer dumper writes that attribute.
 * - `dataSensitive` is always false: a dump does not record it.
 * - A missing string attribute is null. A missing boolean is false, except `enabled`, which is true.
 */
object XmlNodeView {

    private const val END_TAG = "</hierarchy>"
    private val BOUNDS = Regex("""\[(-?\d+),(-?\d+)]\[(-?\d+),(-?\d+)]""")
    private val NO_BOUNDS = listOf(0, 0, 0, 0)

    /**
     * The root of the dump. A `<hierarchy>` with several top-level nodes (one per window) returns an
     * invisible root that holds them, so the serializer keeps each as a top-level node. Text after the
     * closing `</hierarchy>`, such as the status line `uiautomator dump /dev/tty` prints, is ignored, and
     * so is a leading byte order mark. Throws on text that is not well-formed XML.
     */
    fun parse(xml: String): NodeView {
        var body = xml.removePrefix("\uFEFF")
        val end = body.lastIndexOf(END_TAG)
        if (end >= 0) body = body.substring(0, end + END_TAG.length)
        val top = newBuilder().parse(InputSource(StringReader(body))).documentElement
        val roots = if (top.tagName == "node") listOf(top) else top.nodeChildren()
        val nodes = roots.map(::read)
        return nodes.singleOrNull() ?: XmlNode.container(nodes)
    }

    private fun read(element: Element): XmlNode {
        fun attr(name: String): String? = if (element.hasAttribute(name)) element.getAttribute(name) else null
        fun flag(name: String): Boolean = attr(name) == "true"

        val cls = attr("class")
        val bounds = parseBounds(attr("bounds"))
        return XmlNode(
            text = attr("text"),
            desc = attr("content-desc"),
            resId = attr("resource-id"),
            cls = cls,
            packageName = attr("package"),
            bounds = bounds,
            clickable = flag("clickable"),
            editable = cls?.endsWith("EditText") == true,
            scrollable = flag("scrollable"),
            checked = if (flag("checkable")) flag("checked") else null,
            selected = flag("selected"),
            enabled = attr("enabled") != "false",
            password = flag("password"),
            dataSensitive = false,
            visible = bounds[2] > bounds[0] && bounds[3] > bounds[1] && attr("visible-to-user") != "false",
            children = element.nodeChildren().map(::read),
        )
    }

    private fun parseBounds(value: String?): List<Int> {
        val match = value?.trim()?.let(BOUNDS::matchEntire) ?: return NO_BOUNDS
        return match.groupValues.drop(1).map { it.toIntOrNull() ?: return NO_BOUNDS }
    }

    /** The element children named "node", in document order; text and whitespace nodes are skipped. */
    private fun Element.nodeChildren(): List<Element> {
        val list = childNodes
        return (0 until list.length).map(list::item)
            .filter { it.nodeType == Node.ELEMENT_NODE && it.nodeName == "node" }
            .map { it as Element }
    }

    /** A builder that refuses DOCTYPEs (no external entities) and throws instead of printing parse errors. */
    private fun newBuilder(): DocumentBuilder {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            isExpandEntityReferences = false
            isIgnoringComments = true
            try {
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            } catch (ignored: ParserConfigurationException) {
                // Android's parser does not know this feature, and it does not read external DTDs anyway.
            }
        }
        return factory.newDocumentBuilder().apply {
            setErrorHandler(object : ErrorHandler {
                override fun warning(e: SAXParseException) = Unit
                override fun error(e: SAXParseException) = throw e
                override fun fatalError(e: SAXParseException) = throw e
            })
        }
    }
}

/** One `<node>` of a dump. Identity equality, so two look-alike nodes stay distinct in maps and lists. */
private class XmlNode(
    override val text: String?,
    override val desc: String?,
    override val resId: String?,
    override val cls: String?,
    override val packageName: String?,
    override val bounds: List<Int>,
    override val clickable: Boolean,
    override val editable: Boolean,
    override val scrollable: Boolean,
    override val checked: Boolean?,
    override val selected: Boolean,
    override val enabled: Boolean,
    override val password: Boolean,
    override val dataSensitive: Boolean,
    override val visible: Boolean,
    override val children: List<NodeView>,
) : NodeView {

    override fun toString(): String =
        "XmlNode(text=$text, desc=$desc, resId=$resId, cls=$cls, bounds=$bounds, children=${children.size})"

    companion object {
        /** An invisible, empty root over several top-level nodes; the serializer never keeps it. */
        fun container(children: List<NodeView>) = XmlNode(
            text = null, desc = null, resId = null, cls = null, packageName = null, bounds = listOf(0, 0, 0, 0),
            clickable = false, editable = false, scrollable = false, checked = null, selected = false,
            enabled = true, password = false, dataSensitive = false, visible = false, children = children,
        )
    }
}
