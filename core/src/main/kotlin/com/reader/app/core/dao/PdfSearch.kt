package com.reader.app.core.dao

private val separators = Regex("[\\s\\p{Z}]+")
private val punctuation = Regex("[^\\p{L}\\p{Nd}]")

// FTS4 recognizes the prefix wildcard inside a quoted phrase.
fun pdfSearchQuery(input: String): String? {
    val words = input.split(separators).map { it.replace(punctuation, "") }.filter { it.isNotEmpty() }
    if (words.sumOf { it.codePointCount(0, it.length) } < 2) return null
    return words.mapIndexed { index, word ->
        if (index == words.lastIndex) "\"$word*\"" else "\"$word\""
    }.joinToString(" ")
}
