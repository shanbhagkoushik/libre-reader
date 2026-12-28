package com.reader.app.data.importer

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PushbackInputStream
import java.nio.charset.Charset

internal object RtfBookImporter : BookFormatImporter {
    override fun convert(source: File, book: ConvertedBook) {
        PushbackInputStream(source.inputStream().buffered()).use { RtfParser(it, book).read() }
    }
}

private class RtfParser(val input: PushbackInputStream, val book: ConvertedBook) {
    private data class Group(
        var charset: Charset = Charset.forName("windows-1252"),
        var uc: Int = 1,
        var bold: Boolean = false,
        var italic: Boolean = false,
        var underline: Boolean = false,
        var target: String = "body",
    )

    private val skip = setOf("fonttbl", "colortbl", "stylesheet", "pict", "object", "objdata",
        "header", "footer", "headerl", "headerr", "footerl", "footerr", "fldinst", "filetbl",
        "listtable", "listoverridetable", "generator", "annotation", "datastore", "xmlnstbl")
    private val parents = ArrayDeque<Group>()
    private var state = Group()
    private var fallback = 0
    private var header = false
    private val raw = ByteArrayOutputStream()
    private val run = StringBuilder()
    private val paragraph = StringBuilder()
    private val blocks = ChapterBlocks(book)
    private var count = 0

    private fun next(): Int {
        if (++count % 8192 == 0) book.check()
        return input.read()
    }

    private fun byte(b: Int) {
        if (fallback > 0) fallback--
        else if (state.target != "skip") {
            raw.write(b)
            require(raw.size() <= 2_000_000) { "RTF run too large" }
        }
    }

    private fun decode() {
        if (raw.size() != 0) {
            run.append(raw.toString(state.charset.name()))
            raw.reset()
        }
    }

    private fun flush() {
        decode()
        if (run.isEmpty()) return
        when (state.target) {
            "title" -> book.title = (book.title + run).take(500)
            "author" -> book.author = (book.author + run).take(500)
            "body" -> {
                var value = xml(run.toString())
                if (state.underline) value = "<u>$value</u>"
                if (state.italic) value = "<i>$value</i>"
                if (state.bold) value = "<b>$value</b>"
                paragraph.append(value)
                require(paragraph.length <= 3_000_000) { "RTF paragraph too large" }
            }
        }
        run.setLength(0)
    }

    private fun endParagraph() {
        flush()
        if (paragraph.isNotBlank()) blocks.add("<p>$paragraph</p>")
        paragraph.setLength(0)
    }

    private fun control() {
        var c = next()
        require(c >= 0) { "Truncated RTF control" }
        when (c.toChar()) {
            '\\', '{', '}' -> return byte(c)
            '\'' -> {
                val hi = next().toChar().digitToIntOrNull(16) ?: error("Invalid RTF hex escape")
                val lo = next().toChar().digitToIntOrNull(16) ?: error("Invalid RTF hex escape")
                return byte(hi * 16 + lo)
            }
            '*' -> { flush(); state.target = "skip"; return }
            '~', '-', '_' -> return byte(32)
        }
        if (!c.toChar().isLetter()) return
        val name = StringBuilder()
        while (c >= 0 && c.toChar().isLetter()) {
            require(name.length < 64) { "Invalid RTF command" }
            name.append(c.toChar())
            c = next()
        }
        val negative = c == 45
        if (negative) c = next()
        var number: Int? = null
        while (c in 48..57) {
            val value = number ?: 0
            require(value <= 100_000_000) { "Invalid RTF number" }
            number = value * 10 + c - 48
            c = next()
        }
        if (c != -1 && c != 32) input.unread(c)
        val arg = number?.let { if (negative) -it else it }
        val word = name.toString()
        if (word == "bin") {
            val size = arg ?: error("Missing RTF binary size")
            require(size >= 0) { "Invalid RTF binary size" }
            repeat(size) { require(next() != -1) { "Truncated RTF picture" } }
            return
        }
        if (state.target == "skip") return
        if (word == "u") {
            decode()
            run.append((arg ?: error("Missing RTF Unicode value")).toChar())
            require(run.length <= 2_000_000) { "RTF run too large" }
            fallback = state.uc
            return
        }
        flush()
        when (word) {
            "rtf" -> header = true
            in skip -> state.target = "skip"
            "info" -> state.target = "info"
            "title", "author" -> if (state.target == "info") {
                state.target = word
                if (word == "title") book.title = ""
            }
            "ansicpg" -> state.charset = Charset.forName(when (arg) {
                65001 -> "UTF-8"
                932 -> "Shift_JIS"
                936 -> "GBK"
                949 -> "EUC-KR"
                950 -> "Big5"
                else -> "windows-$arg"
            })
            "uc" -> state.uc = (arg ?: 1).coerceIn(0, 32)
            "par" -> if (state.target == "body") endParagraph()
            "line" -> if (state.target == "body") {
                require(paragraph.length <= 3_000_000) { "RTF paragraph too large" }
                paragraph.append("<br/>")
            }
            "b" -> state.bold = arg != 0
            "i" -> state.italic = arg != 0
            "ul" -> state.underline = arg != 0
            "ulnone" -> state.underline = false
            "plain" -> { state.bold = false; state.italic = false; state.underline = false }
            "tab" -> run.append(' ')
            "emdash" -> run.append('—')
            "endash" -> run.append('–')
            "bullet" -> run.append('•')
        }
    }

    fun read() {
        var closed = false
        while (true) {
            val b = next()
            if (b == -1) break
            if (parents.isEmpty() && b.toChar().isWhitespace()) continue
            require(!closed && (parents.isNotEmpty() || b == 123)) { "Invalid RTF document" }
            when (b.toChar()) {
                '{' -> {
                    flush()
                    require(parents.size < 128) { "RTF groups too deep" }
                    parents.addLast(state)
                    state = state.copy()
                }
                '}' -> {
                    flush()
                    state = parents.removeLast()
                    closed = parents.isEmpty()
                }
                '\\' -> control()
                '\n', '\r' -> Unit
                else -> byte(b)
            }
        }
        require(closed && header) { "Truncated or invalid RTF document" }
        endParagraph()
        blocks.finish()
    }
}
