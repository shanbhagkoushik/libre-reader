package com.reader.app.data.pdf

/**
 * Pure text normalization for extracted PDF page text:
 * - normalizes CRLF/CR line endings
 * - joins words split across line breaks by trailing hyphens or soft hyphens
 * - strips inline soft hyphens
 * - collapses repeated whitespace into single spaces
 */
object PdfTextCleaner {

    private val HYPHENATED_LINE_BREAK_REGEX =
        Regex("([\\p{L}\\p{N}])[-\u00AD\u2010\u2011][ \\t]*\\n[ \\t]*([\\p{L}\\p{N}])")

    private val REPEATED_WHITESPACE_REGEX = Regex("\\s+")

    fun clean(raw: String): String {
        if (raw.isEmpty()) return ""
        var current = raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        while (true) {
            val next = HYPHENATED_LINE_BREAK_REGEX.replace(current, "$1$2")
            if (next == current) break
            current = next
        }

        return current
            .replace("\u00AD", "")
            .replace(REPEATED_WHITESPACE_REGEX, " ")
            .trim()
    }
}
