package com.zenkit.reader.domain.epub

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.ErrorHandler
import org.xml.sax.InputSource
import org.xml.sax.SAXParseException
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

/** XML 解析与 DOM 遍历工具，禁用外部实体 / DTD 联网，避免解析 EPUB 时访问网络。 */
internal object EpubXml {
    fun parse(xml: String): Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.isExpandEntityReferences = false
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        runCatching { factory.isXIncludeAware = false }
        val builder = factory.newDocumentBuilder()
        builder.setEntityResolver { _, _ -> InputSource(StringReader("")) }
        builder.setErrorHandler(object : ErrorHandler {
            override fun warning(exception: SAXParseException) = Unit

            override fun error(exception: SAXParseException) = Unit

            override fun fatalError(exception: SAXParseException) = throw exception
        })
        return builder.parse(InputSource(StringReader(xml)))
    }
}

internal fun Element.tagName(): String = (localName ?: nodeName).substringAfter(':').lowercase()

internal fun Element.attrValue(name: String): String? {
    val direct = getAttribute(name)
    if (direct.isNotBlank()) return direct
    val attributes = attributes ?: return null
    for (i in 0 until attributes.length) {
        val attribute = attributes.item(i)
        val local = attribute.localName ?: attribute.nodeName
        val qualified = attribute.nodeName
        if (local.equals(name, ignoreCase = true) || qualified.equals(name, ignoreCase = true) ||
            qualified.substringAfter(':').equals(name.substringAfter(':'), ignoreCase = true)
        ) {
            val value = attribute.nodeValue
            if (!value.isNullOrBlank()) return value
        }
    }
    return null
}

internal fun Element.childElements(): List<Element> {
    val result = ArrayList<Element>()
    val nodes = childNodes
    for (i in 0 until nodes.length) {
        val node = nodes.item(i)
        if (node is Element) result.add(node)
    }
    return result
}

internal fun Document.allElements(): List<Element> {
    val result = ArrayList<Element>()
    collectElements(documentElement, result)
    return result
}

internal fun Element.descendants(tag: String): List<Element> {
    val wanted = tag.substringAfter(':').lowercase()
    val result = ArrayList<Element>()
    fun walk(node: Node) {
        val children = node.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child is Element) {
                if (child.tagName() == wanted) result.add(child)
                walk(child)
            }
        }
    }
    walk(this)
    return result
}

private fun collectElements(node: Node, out: MutableList<Element>) {
    val children = node.childNodes
    for (i in 0 until children.length) {
        val child = children.item(i)
        if (child is Element) {
            out.add(child)
            collectElements(child, out)
        }
    }
}

internal fun String.collapseWhitespace(): String = trim().replace(WHITESPACE, " ")

private val WHITESPACE = Regex("\\s+")
