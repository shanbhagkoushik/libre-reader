package com.reader.app.data.importer

import java.io.File

/** Spool heading candidates so the best available heading level is known before splitting. */
internal class ChapterBlocks(private val book: ConvertedBook) {
    private data class Part(val level: Int, val title: String, val file: File)
    private val parts = mutableListOf<Part>()
    private val buffer = StringBuilder()
    private var title = ""
    private var level = 0
    private var bytes = 0L

    fun add(markup: String, heading: Int = 0, label: String = "") {
        book.check()
        if (heading > 0 || buffer.length + markup.length > 250_000) flush()
        if (heading > 0) {
            title = label.trim().take(500)
            level = heading
        }
        require(markup.length <= 4_000_000) { "Document block is too large" }
        buffer.append(markup).append('\n')
    }

    private fun flush() {
        if (buffer.isNotBlank()) {
            require(parts.size < 10000) { "Too many sections" }
            val file = File(book.work, "part-${parts.size}")
            file.writeText(buffer.toString())
            bytes += file.length()
            require(bytes <= 256L * 1024 * 1024) { "Document is too large" }
            parts.add(Part(level, title, file))
        }
        buffer.setLength(0)
        level = 0
        title = ""
    }

    fun finish() {
        flush()
        val selected = parts.filter { it.level > 0 }.minOfOrNull { it.level }
        for (part in parts) {
            book.check()
            if (part.level == selected || buffer.length + part.file.length() > 300_000) {
                book.chapter(title, buffer.toString())
                buffer.setLength(0)
                title = ""
            }
            if (part.level == selected) title = part.title
            buffer.append(part.file.readText())
        }
        book.chapter(title, buffer.toString())
    }
}
