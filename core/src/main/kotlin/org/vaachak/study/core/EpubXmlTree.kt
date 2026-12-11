package org.vaachak.study.core

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler

internal fun utf8(bytes: ByteArray): String = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
internal fun parse(bytes: ByteArray, xhtml: Boolean, checkpoint: () -> Unit): Node {
    need(bytes.size <= MAX_XML, "xml-limit")
    val text = PassiveXmlSyntax.prepare(utf8(bytes), xhtml, checkpoint)
    val stack = mutableListOf<Node>(); var root: Node? = null; var nodes = 0
    val parser = SAXParserFactory.newInstance().apply { isNamespaceAware = true; isValidating = false }.newSAXParser()
    val handler = object : DefaultHandler() {
        override fun processingInstruction(target: String, data: String?) {
            throw Rejected("xml-processing-instruction") }
        override fun resolveEntity(publicId: String?, systemId: String?): InputSource =
            throw SAXException("External entity forbidden")
        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            checkpoint(); nodes++; need(stack.size < MAX_DEPTH && nodes <= MAX_NODES &&
                attributes.length <= MAX_XML_ATTRIBUTES, "xml-complexity")
            val attrs = linkedMapOf<String, String>()
            for (i in 0 until attributes.length) {
                val prefix = when (attributes.getURI(i)) { "" -> ""; XML -> "xml:"; EPUB -> "epub:"; XLINK ->
                    "xlink:"; else -> throw Rejected("attribute-namespace") }
                val key = prefix + attributes.getLocalName(i); val value = attributes.getValue(i)
                need(value.length <= MAX_XML_VALUE_LENGTH && attrs.put(key, value) == null, "attribute-limit")
            }
            val node = Node(uri, localName, attrs)
            if (stack.isEmpty()) { need(root == null, "structure"); root = node } else stack.last().content.add(node)
            stack.add(node)
        }
        override fun endElement(uri: String, localName: String, qName: String) { stack.removeAt(stack.lastIndex) }
        override fun characters(ch: CharArray, start: Int, length: Int) { if (stack.isNotEmpty()) stack.last().content
            .add(String(ch, start, length)) }
        override fun error(e: org.xml.sax.SAXParseException) { throw e }
        override fun fatalError(e: org.xml.sax.SAXParseException) { throw e }
    }
    parser.parse(InputSource(text.reader()), handler)
    return root ?: throw Rejected("structure")
}
internal fun attributes(n: Node, vararg allowed: String) { need(n.attrs.keys.all { it in allowed },
    "attribute-policy") }
internal fun structure(n: Node, ns: String, name: String, vararg children: String) {
    need(n.ns == ns && n.name == name && n.text().isBlank() && n.children.map { it.name } == children.toList() &&
        n.children.all { it.ns == ns }, "structure")
}
internal fun leaf(n: Node, ns: String, name: String) { need(n.ns == ns && n.name == name && n.children.isEmpty(),
    "structure") }
private fun escape(value: String): String = value.replace("&", "&amp;").replace("<", "&lt;").replace(">",
    "&gt;").replace("\"", "&quot;").replace("'", "&apos;")
private fun appendNamespaces(out: StringBuilder, node: Node, parent: String?) {
    if (parent == null) out.append(" xmlns=\"").append(node.ns).append("\" xmlns:dc=\"").append(DC)
        .append("\" xmlns:epub=\"").append(EPUB).append("\" xmlns:xlink=\"").append(XLINK).append('"')
    else if (node.ns != parent && node.ns != DC) out.append(" xmlns=\"").append(node.ns).append('"')
}

internal fun canonical(n: Node): ByteArray {
    val out = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    fun emit(node: Node, parent: String?) {
        val tag = if (node.ns == DC) "dc:${node.name}" else node.name
        out.append('<').append(tag)
        appendNamespaces(out, node, parent)
        for ((k, v) in node.attrs) out.append(' ').append(k).append("=\"").append(escape(v)).append('"')
        if (node.ns == XHTML && node.name in voids) { out.append(" />"); return }
        out.append('>')
        for (child in node.content) if (child is Node) emit(child, node.ns) else out.append(escape(child as String))
        out.append("</").append(tag).append('>')
    }
    emit(n, null); val bytes = out.toString().toByteArray(); need(bytes.size <= MAX_ENTRY, "canonical-limit");
        return bytes
}
