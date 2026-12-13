package com.example.epub.cfi

/**
 * Parser / generator for EPUB Canonical Fragment Identifiers.
 *
 * The implementation follows the shape of the EPUB CFI specification closely
 * enough for the reader: it understands the `epubcfi(...)` wrapper, spine and
 * document path steps, id assertions and character offsets, and it can compare
 * two positions in reading order.
 *
 * Supported forms:
 *  - `epubcfi(/6/4[chap01]!/4/2/2:0)`            - a single position
 *  - `epubcfi(/6/4[chap01]!/4/2/2:0:5)`          - a text span in one document
 *  - `epubcfi(/6/4!/4/2,/1:0,/1:5)`              - a range (start, end)
 */
class CfiParser {

    companion object {
        private const val WRAPPER_PREFIX = "epubcfi("
        private const val WRAPPER_SUFFIX = ")"

        /** Removes the `epubcfi(...)` wrapper when present. */
        fun unwrap(cfi: String): String {
            val trimmed = cfi.trim()
            return when {
                trimmed.startsWith(WRAPPER_PREFIX) && trimmed.endsWith(WRAPPER_SUFFIX) ->
                    trimmed.substring(WRAPPER_PREFIX.length, trimmed.length - WRAPPER_SUFFIX.length)
                else -> trimmed
            }
        }

        private fun wrap(path: String): String = "$WRAPPER_PREFIX$path$WRAPPER_SUFFIX"
    }

    /**
     * Parses [cfi] into a [Cfi]. Malformed input never throws: the raw string is
     * kept and the parsed fields stay empty so callers can still compare it.
     */
    fun parse(cfi: String): Cfi {
        val raw = cfi.trim()
        val path = unwrap(raw)
        val rangeParts = splitRange(path)
        if (rangeParts != null) {
            val start = parseSingle(rangeParts.first)
            val end = parseSingle(resolveRelative(rangeParts.first, rangeParts.second))
            return start.copy(
                cfiString = raw,
                rangeEndString = end.cfiString
            )
        }
        return parseSingle(raw)
    }

    /** Parses a single position CFI (no range separator). */
    fun parseSingle(cfi: String): Cfi {
        val raw = cfi.trim()
        val path = unwrap(raw)
        if (path.isEmpty()) return Cfi(cfiString = raw)

        var body = path
        var textLocation: TextLocation? = null

        val colon = findTextLocationSeparator(body)
        if (colon >= 0) {
            textLocation = parseTextLocation(body.substring(colon + 1))
            body = body.substring(0, colon)
        }

        val spinePart = body.substringBefore('!')
        val documentPart = if (body.contains('!')) body.substringAfter('!') else ""

        val spineSteps = parseSteps(spinePart)
        val documentSteps = parseSteps(documentPart)
        val spineStep = spineSteps.firstOrNull()

        val spineIndex = spineStep?.let { (it.index / 2) - 1 }?.coerceAtLeast(0)
        val spineItemId = spineStep?.idAssertion

        return Cfi(
            cfiString = raw,
            spineIndex = spineIndex,
            spineItemId = spineItemId,
            pathSteps = spineSteps + documentSteps,
            textLocation = textLocation
        )
    }

    /** Rebuilds a canonical CFI string for [cfi]. */
    fun normalize(cfi: String): String {
        val parsed = if (cfi.contains(',') && isRange(cfi)) parse(cfi) else parseSingle(cfi)
        return if (parsed.isRange) {
            CfiRange(parsed.start, parsed.end).toString()
        } else {
            generate(parsed.pathSteps, parsed.textLocation).cfiString
        }
    }

    /** Compares two CFIs in reading order. Returns a negative value when [a] precedes [b]. */
    fun compare(a: String, b: String): Int {
        val left = parseSingle(a)
        val right = parseSingle(b)

        compareValues(left.spineIndex ?: 0, right.spineIndex ?: 0).let { if (it != 0) return it }

        val steps = minOf(left.pathSteps.size, right.pathSteps.size)
        for (i in 0 until steps) {
            compareValues(left.pathSteps[i].index, right.pathSteps[i].index).let { if (it != 0) return it }
            val leftId = left.pathSteps[i].idAssertion
            val rightId = right.pathSteps[i].idAssertion
            if (leftId != null && rightId != null) {
                leftId.compareTo(rightId).let { if (it != 0) return it }
            }
        }
        compareValues(left.pathSteps.size, right.pathSteps.size).let { if (it != 0) return it }

        val leftStart = left.textLocation?.start ?: 0
        val rightStart = right.textLocation?.start ?: 0
        compareValues(leftStart, rightStart).let { if (it != 0) return it }

        val leftEnd = left.textLocation?.end ?: Int.MAX_VALUE
        val rightEnd = right.textLocation?.end ?: Int.MAX_VALUE
        return compareValues(leftEnd, rightEnd).let { if (it != 0) it else left.cfiString.compareTo(right.cfiString) }
    }

    /**
     * Generates a CFI from path [steps]. The first step is treated as the spine
     * step; `!` is inserted before the remaining document steps.
     */
    fun generate(steps: List<CfiPathStep>, textLocation: TextLocation? = null): Cfi {
        require(steps.isNotEmpty()) { "At least one path step is required" }

        val builder = StringBuilder()
        builder.append(steps.first().toCfiString())
        val documentSteps = steps.drop(1)
        if (documentSteps.isNotEmpty()) {
            builder.append('!')
            documentSteps.forEach { builder.append(it.toCfiString()) }
        }
        textLocation?.let { builder.append(it.toCfiString()) }

        val path = builder.toString()
        return Cfi(
            cfiString = wrap(path),
            spineIndex = ((steps.first().index / 2) - 1).coerceAtLeast(0),
            spineItemId = steps.first().idAssertion,
            pathSteps = steps,
            textLocation = textLocation
        )
    }

    /** Generates a CFI for an element inside a spine item. */
    fun generateForElement(
        spineIndex: Int,
        spineItemId: String,
        elementPath: List<CfiPathStep>,
        textLocation: TextLocation? = null
    ): Cfi {
        val spineStep = CfiPathStep(index = (spineIndex + 1) * 2 + 4, idAssertion = spineItemId)
        return generate(listOf(spineStep) + elementPath, textLocation)
    }

    /** Generates a CFI range covering [startOffset]..[endOffset] of an element. */
    fun createTextRangeCfi(
        spineIndex: Int,
        spineItemId: String,
        elementPath: List<CfiPathStep>,
        startOffset: Int,
        endOffset: Int,
        textBefore: String = "",
        textAfter: String = ""
    ): CfiRange {
        val start = generateForElement(
            spineIndex = spineIndex,
            spineItemId = spineItemId,
            elementPath = elementPath,
            textLocation = TextLocation(start = startOffset, end = startOffset)
        )
        val end = generateForElement(
            spineIndex = spineIndex,
            spineItemId = spineItemId,
            elementPath = elementPath,
            textLocation = TextLocation(start = endOffset, end = endOffset)
        )
        return CfiRange(start, end)
    }

    // region parsing helpers

    private fun splitRange(path: String): Pair<String, String>? {
        var depth = 0
        path.forEachIndexed { index, c ->
            when (c) {
                '[' -> depth++
                ']' -> if (depth > 0) depth--
                ',' -> if (depth == 0) return path.substring(0, index) to path.substring(index + 1)
            }
        }
        return null
    }

    private fun isRange(cfi: String): Boolean = splitRange(unwrap(cfi)) != null

    /**
     * Range ends are often written relative to the start (e.g. `/1:5`). Resolve
     * them against the start path so both halves are addressable on their own.
     */
    private fun resolveRelative(startPath: String, endPath: String): String {
        val trimmedEnd = endPath.trim()
        if (trimmedEnd.isEmpty() || trimmedEnd.startsWith("/") || trimmedEnd.contains('!')) return trimmedEnd
        return startPath.substringBeforeLast('/', missingDelimiterValue = "") + trimmedEnd
    }

    private fun findTextLocationSeparator(path: String): Int {
        var depth = 0
        for (i in path.indices) {
            when (path[i]) {
                '[' -> depth++
                ']' -> if (depth > 0) depth--
                ':' -> if (depth == 0) return i
            }
        }
        return -1
    }

    private fun parseTextLocation(suffix: String): TextLocation? {
        val parts = suffix.split(':').filter { it.isNotBlank() }
        if (parts.isEmpty()) return null
        val start = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val end = parts.getOrNull(1)?.toIntOrNull() ?: start
        return TextLocation(start = start, end = end)
    }

    /** Parses a path such as `/6/4[chap01]/2` into its steps. */
    private fun parseSteps(path: String): List<CfiPathStep> {
        if (path.isBlank()) return emptyList()

        return path.trim().trimStart('/').split('/')
            .filter { it.isNotBlank() }
            .mapNotNull { segment ->
                val index = segment.takeWhile { it.isDigit() }.toIntOrNull() ?: return@mapNotNull null
                val id = segment.substringAfter('[', "").substringBefore(']').takeIf { it.isNotBlank() }
                CfiPathStep(index = index, idAssertion = id)
            }
    }

    // endregion
}
