package com.reader.app.data.importer

import java.io.File
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.ext.DefaultHandler2

internal fun Attributes.value(key: String): String =
    (0 until length).firstOrNull { getLocalName(it) == key }?.let { getValue(it) }.orEmpty()

/** The parser never resolves resources from the input, including external DTDs. */
internal fun parseBookXml(
    source: File,
    book: ConvertedBook,
    start: (String, Attributes) -> Unit = { _, _ -> },
    text: (String) -> Unit = {},
    end: (String) -> Unit = {},
) {
    val reader = SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser().xmlReader
    val handler = object : DefaultHandler2() {
        var depth = 0
        override fun resolveEntity(publicId: String?, systemId: String?): InputSource =
            error("External XML resources are not supported")

        override fun startDTD(name: String?, publicId: String?, systemId: String?) {
            error("XML document types are not supported")
        }

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            book.check()
            require(++depth <= 128 && attributes.length <= 256) { "Document is too complex" }
            start(localName, attributes)
        }

        override fun characters(ch: CharArray, offset: Int, length: Int) {
            book.check()
            text(String(ch, offset, length))
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            end(localName)
            depth--
        }
    }
    reader.entityResolver = handler
    reader.contentHandler = handler
    reader.errorHandler = handler
    reader.setProperty("http://xml.org/sax/properties/lexical-handler", handler)
    source.inputStream().buffered().use { reader.parse(InputSource(it)) }
}
