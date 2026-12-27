package com.reader.app.data.importer

import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

enum class BookFormat(val label: String, val extensions: List<String>, vararg val mimes: String) {
    EPUB("EPUB", listOf("epub"), "application/epub+zip"),
    PDF("PDF", listOf("pdf"), "application/pdf"),
    TXT("TXT", listOf("txt"), "text/plain");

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
            error("Unsupported or damaged book archive")
        }
    }
    require(hint != BookFormat.PDF && hint != BookFormat.EPUB) { "The file does not match its extension" }
    require(header.isNotEmpty()) { "The selected file is empty" }
    val utf16 = prefix.startsWith("\u00ff\u00fe") || prefix.startsWith("\u00fe\u00ff")
    require(utf16 || header.none { it.toInt() in 0..8 || it.toInt() in 14..31 }) {
        "This file contains binary data instead of text"
    }
    if (hint != null) return hint
    val type = mime?.substringBefore(';')?.lowercase(Locale.ROOT)
    return BookFormat.entries.firstOrNull { type != null && type in it.mimes && it != BookFormat.PDF && it != BookFormat.EPUB }
        ?: if (!name.contains('.') && (type == null || type == "application/octet-stream")) BookFormat.TXT
        else error("Unsupported file format")
}

internal fun interface BookFormatImporter {
    fun convert(source: File, book: ConvertedBook)
}

fun interface ImportProgress {
    fun report(stage: String)
}
