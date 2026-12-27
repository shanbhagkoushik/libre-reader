package com.reader.app.data.importer

import java.io.File
import java.io.InputStreamReader
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

internal class TextDecoder(private val source: File, private val check: () -> Unit) {
    private var skip = 0
    private val charset: Charset

    init {
        val bom = ByteArray(3)
        source.inputStream().use { it.read(bom) }
        charset = when {
            bom.take(2) == listOf<Byte>(-1, -2) -> { skip = 2; Charsets.UTF_16LE }
            bom.take(2) == listOf<Byte>(-2, -1) -> { skip = 2; Charsets.UTF_16BE }
            bom.contentEquals(byteArrayOf(-17, -69, -65)) -> { skip = 3; Charsets.UTF_8 }
            else -> try {
                InputStreamReader(source.inputStream(), Charsets.UTF_8.newDecoder()).use {
                    val block = CharArray(16384)
                    while (it.read(block) >= 0) check()
                }
                Charsets.UTF_8
            } catch (_: CharacterCodingException) {
                Charset.forName("windows-1252")
            }
        }
    }

    fun open() = source.inputStream().let { input ->
        input.skip(skip.toLong())
        InputStreamReader(input, charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT)).buffered()
    }

    fun lines(consume: (String) -> Unit) {
        open().use { reader ->
            val chunk = CharArray(8192)
            val line = StringBuilder()
            var cr = false
            while (true) {
                check()
                val n = reader.read(chunk)
                if (n < 0) break
                for (i in 0 until n) {
                    val c = chunk[i]
                    if (c == '\n' || c == '\r') {
                        if (!(cr && c == '\n')) consume(line.toString())
                        line.setLength(0)
                    } else {
                        require(!c.isISOControl() || c == '\t' || c == '\u000c') { "Unexpected binary data in text" }
                        line.append(c)
                        require(line.length <= 2_000_000) { "Text line is too long" }
                    }
                    cr = c == '\r'
                }
            }
            if (line.isNotEmpty()) consume(line.toString())
        }
    }
}

internal object TextBookImporter : BookFormatImporter {
    private val numbered = Regex("""(?i)^(chapter|part|book)\s+(\d+|[ivxlcdm]+|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)\b.*""")
    fun heading(line: String) = line.length <= 100 && (numbered.matches(line) ||
        (line.length in 2..60 && line.any(Char::isUpperCase) && line.none(Char::isLowerCase)))

    fun paragraph(lines: List<String>): String {
        val wrapped = lines.size > 1 && lines.dropLast(1).count { it.length in 48..120 } * 4 >= (lines.size - 1) * 3
        return lines.joinToString(if (wrapped) " " else "<br/>") { xml(it) }
    }

    override fun convert(source: File, book: ConvertedBook) {
        val decoder = TextDecoder(source, book.check)
        val lines = mutableListOf<String>()
        val body = StringBuilder()
        var heading = ""
        var paragraphSize = 0
        var chars = 0
        var first = true
        fun flush() {
            book.chapter(heading, body.toString())
            body.setLength(0)
            heading = ""
            chars = 0
        }
        fun emit() {
            if (lines.isEmpty()) return
            val single = lines.singleOrNull()
            if (single != null && TextBookImporter.heading(single)) {
                flush()
                heading = single
                body.append("<h1>${xml(single)}</h1>")
            } else {
                if (chars >= 30000 && heading.isBlank() || chars >= 300000) flush()
                body.append("<p>${paragraph(lines)}</p>")
            }
            chars += paragraphSize
            lines.clear()
            paragraphSize = 0
        }
        decoder.lines { raw ->
            val line = raw.trim()
            if (line.isBlank()) emit() else {
                if (first && book.title == "Untitled" && line.length < 150) book.title = line
                if (chars < 500 && line.startsWith("By ", true) && line.length in 4..100 &&
                    book.author.isBlank() && !line.endsWith('.')) book.author = line.drop(3).trim()
                first = false
                lines.add(line)
                paragraphSize += line.length
                if (paragraphSize > 300000) emit()
            }
        }
        emit()
        flush()
    }
}
