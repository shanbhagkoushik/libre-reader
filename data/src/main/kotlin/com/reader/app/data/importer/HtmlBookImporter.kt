package com.reader.app.data.importer

import java.io.File
import java.io.Reader
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import org.jsoup.parser.StreamParser

internal object HtmlBookImporter : BookFormatImporter {
    override fun convert(source: File, book: ConvertedBook) {
        val blocks = ChapterBlocks(book)
        TextDecoder(source, book.check).open().use { parse(it, book, blocks) }
        blocks.finish()
    }

    private val wrappers = setOf("body", "article", "main", "section", "div", "html")
    private val dataImage = Regex("(?i)data:image/(?:png|jpeg|gif);base64,")

    fun parse(reader: Reader, book: ConvertedBook, blocks: ChapterBlocks) {
        StreamParser(Parser.htmlParser()).use { parser ->
            parser.parse(reader, "")
            parser.document().outputSettings().prettyPrint(false)
            for (node in parser.iterator()) {
                book.check()
                val tag = node.normalName()
                if (tag == "title" && node.parent()?.normalName() == "head") {
                    node.text().takeIf { it.isNotBlank() }?.let { book.title = it.take(500) }
                }
                if (tag == "meta" && node.attr("name").equals("author", true)) {
                    book.author = node.attr("content").take(500)
                }
                if (tag == "body") {
                    if (node.hasText()) blocks.add(node.html())
                    continue
                }
                val parents = node.parents()
                if (parents.none { it.normalName() == "body" } || parents.any { it.normalName() !in wrappers }) continue
                // Drain earlier text before detaching a completed block, including nested sections.
                for (ancestor in parents.toList().asReversed() + listOf(node)) {
                    if (ancestor.normalName() == "html" || ancestor.normalName() == "body") continue
                    var previous = ancestor.previousSibling()
                    val pending = mutableListOf<String>()
                    while (previous is TextNode) {
                        val text = previous
                        previous = text.previousSibling()
                        pending.add(xml(text.wholeText))
                        text.remove()
                    }
                    if (pending.isNotEmpty()) blocks.add(pending.asReversed().joinToString(""))
                }
                for (img in node.select("img")) {
                    val src = img.attr("src")
                    val image = if (dataImage.containsMatchIn(src.take(32)) && src.startsWith("data:", true)) {
                        val blob = ImageData(book)
                        blob.append(src.substringAfter(','))
                        blob.finish()
                    } else null
                    if (image != null) img.attr("src", image) else img.removeAttr("src")
                }
                val level = when (tag) { "h1" -> 1; "h2" -> 2; else -> 0 }
                blocks.add(node.outerHtml(), level, if (level > 0) node.text() else "")
                node.remove()
            }
        }
    }
}
