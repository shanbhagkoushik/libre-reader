package com.reader.app.data.importer

import java.io.File
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer

internal object MarkdownBookImporter : BookFormatImporter {
    override fun convert(source: File, book: ConvertedBook) {
        val extensions = listOf(TablesExtension.create())
        val parser = Parser.builder().extensions(extensions).build()
        val renderer = HtmlRenderer.builder().extensions(extensions).build()
        val blocks = ChapterBlocks(book)
        val chunk = StringBuilder()
        var fence = ""
        var first = true
        var frontMatter = false

        fun flush() {
            if (chunk.isBlank()) return
            val html = renderer.render(parser.parse(chunk.toString()))
            HtmlBookImporter.parse(html.reader(), book, blocks)
            chunk.setLength(0)
        }

        TextDecoder(source, book.check).lines { line ->
            if (first) {
                first = false
                frontMatter = line.trim() == "---"
            } else if (frontMatter && (line.trim() == "---" || line.trim() == "...")) {
                chunk.lineSequence().forEach { field ->
                    val value = field.substringAfter(':', "").trim().trim('"', '\'').take(500)
                    if (value.isNotBlank()) when (field.substringBefore(':').trim().lowercase()) {
                        "title" -> book.title = value
                        "author" -> book.author = value
                    }
                }
                frontMatter = false
                chunk.setLength(0)
                return@lines
            }
            chunk.appendLine(line)
            if (frontMatter && chunk.length <= 16384) return@lines
            frontMatter = false
            val trimmed = line.trimStart()
            if (fence.isNotEmpty()) {
                if (trimmed.startsWith(fence) && trimmed.drop(fence.length).isBlank()) fence = ""
            } else if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                fence = trimmed.takeWhile { it == trimmed.first() }
            }
            if (chunk.length > 128000 && line.isBlank() && fence.isEmpty()) flush()
            require(chunk.length <= 2_000_000) { "Markdown block is too large" }
        }
        flush()
        blocks.finish()
    }
}
