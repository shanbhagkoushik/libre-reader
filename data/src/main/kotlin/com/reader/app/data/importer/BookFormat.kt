package com.reader.app.data.importer

import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

enum class BookFormat(val label: String, val extensions: List<String>, vararg val mimes: String) {
    EPUB("EPUB", listOf("epub"), "application/epub+zip"),
    PDF("PDF", listOf("pdf"), "application/pdf"),
    TXT("TXT", listOf("txt"), "text/plain"),
    MARKDOWN("Markdown", listOf("md", "markdown", "mdown", "mkd"), "text/markdown", "text/x-markdown", "application/markdown"),
    HTML("HTML", listOf("html", "htm", "xhtml"), "text/html", "application/xhtml+xml"),
    FB2("FB2", listOf("fb2"), "application/x-fictionbook+xml", "application/fb2+xml", "application/x-fb2"),
    FBZ("FBZ", listOf("fbz", "fb2.zip"), "application/x-zip-compressed-fb2", "application/x-fictionbook+zip", "application/zip"),
    DOCX("DOCX", listOf("docx"), "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    ODT("ODT", listOf("odt"), "application/vnd.oasis.opendocument.text"),
    RTF("RTF", listOf("rtf"), "application/rtf", "text/rtf", "application/x-rtf");

    val readingName get() = "converted-${name.lowercase(Locale.ROOT)}.epub"

    companion object {
        fun fromName(name: String) = entries.firstOrNull { f ->
            f.extensions.any { name.endsWith(".$it", ignoreCase = true) }
        }

        fun ebookAt(path: String): BookFormat {
            val filename = path.substringAfterLast('/')
            return entries.firstOrNull { it.readingName == filename } ?: EPUB
        }

        val pickerTypes get() = (entries.flatMap { it.mimes.asList() } + "application/octet-stream").distinct().toTypedArray()
    }
}

internal fun detectFormat(name: String, header: ByteArray, file: File, mime: String?): BookFormat {
    val hint = BookFormat.fromName(name)
    val prefix = header.toString(Charsets.ISO_8859_1)
    if (prefix.startsWith("%PDF-")) {
        require(hint == null || hint == BookFormat.PDF) { "This is a PDF with the wrong file extension" }
        return BookFormat.PDF
    }
    if (prefix.startsWith("PK\u0003\u0004")) {
        ZipFile(file).use { zip ->
            if (zip.getEntry("META-INF/container.xml") != null) {
                require(hint == null || hint == BookFormat.EPUB) { "This is an EPUB with the wrong file extension" }
                return BookFormat.EPUB
            }
            require(zip.size() <= 10_000) { "Too many archive entries" }
            if (zip.entries().asSequence().any { it.name.endsWith(".fb2", true) }) {
                require(hint == null || hint == BookFormat.FBZ) { "This is a zipped FictionBook with the wrong extension" }
                return BookFormat.FBZ
            }
            if (zip.getEntry("word/document.xml") != null) {
                require(hint == null || hint == BookFormat.DOCX) { "This is a Word document with the wrong extension" }
                return BookFormat.DOCX
            }
            if (zip.getEntry("content.xml") != null) {
                require(hint == null || hint == BookFormat.ODT) { "This is an OpenDocument with the wrong extension" }
                return BookFormat.ODT
            }
            error("Unsupported or damaged book archive")
        }
    }
    if (prefix.startsWith("{\\rtf")) {
        require(hint == null || hint == BookFormat.RTF) { "This is an RTF with the wrong extension" }
        return BookFormat.RTF
    }
    require(header.isNotEmpty()) { "The selected file is empty" }
    val textFormats = listOf(BookFormat.TXT, BookFormat.HTML, BookFormat.MARKDOWN, BookFormat.FB2)
    require(hint == null || hint in textFormats) { "The file does not match its extension" }
    val utf16 = prefix.startsWith("\u00ff\u00fe") || prefix.startsWith("\u00fe\u00ff")
    require(utf16 || header.none { it.toInt() in 0..8 || it.toInt() in 14..31 }) {
        "This file contains binary data instead of text"
    }
    val sample = (if (utf16) header.toString(Charsets.UTF_16) else header.toString(Charsets.UTF_8))
        .trimStart('\uFEFF', ' ', '\n', '\r', '\t')
    if (hint != null) return hint
    if (Regex("""(?is)^(?:<\?xml.*?\?>\s*)?<(?:[\w.-]+:)?FictionBook\b""").containsMatchIn(sample)) return BookFormat.FB2
    if (Regex("""(?is)^(?:<\?xml.*?\?>\s*)?<(?:!doctype\s+html|html|head|body|h1|article)\b""").containsMatchIn(sample)) return BookFormat.HTML
    if (Regex("""(?m)^#{1,2}\s+\S""").containsMatchIn(sample)) return BookFormat.MARKDOWN
    val type = mime?.substringBefore(';')?.lowercase(Locale.ROOT)
    return textFormats.firstOrNull { type != null && type in it.mimes }
        ?: if (!name.contains('.') && (type == null || type == "application/octet-stream")) BookFormat.TXT
        else error("Unsupported file format")
}

internal fun interface BookFormatImporter {
    fun convert(source: File, book: ConvertedBook)
}

fun interface ImportProgress {
    fun report(stage: String)
}
