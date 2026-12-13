package com.example.epub.cfi

/**
 * A single step in an EPUB Canonical Fragment Identifier path.
 *
 * A step is the numeric child index used to walk the package/spine/document
 * tree, optionally followed by an id assertion in square brackets, e.g. `4[chap01]`.
 */
data class CfiPathStep(
    val index: Int,
    val idAssertion: String? = null
) {
    /** Renders this step as it appears in a CFI string, e.g. `/4[chap01]`. */
    fun toCfiString(): String = buildString {
        append('/')
        append(index)
        idAssertion
            ?.takeIf { it.isNotBlank() }
            ?.let { append('[').append(it).append(']') }
    }
}

/**
 * Character offset range inside a text node, used for CFI text locations.
 */
data class TextLocation(
    val start: Int,
    val end: Int = start
) {
    init {
        require(start >= 0) { "start must not be negative" }
        require(end >= start) { "end must not be before start" }
    }

    /** Renders this location as a CFI suffix, e.g. `:0` or `:0:5`. */
    fun toCfiString(): String = if (start == end) ":$start" else ":$start:$end"
}

/**
 * A parsed EPUB CFI. A CFI addresses a single position, or - when
 * [rangeEndString] is set - a range whose end is described by a second path.
 *
 * Instances are usually created through [CfiParser].
 */
data class Cfi(
    val cfiString: String,
    val spineIndex: Int? = null,
    val spineItemId: String? = null,
    val pathSteps: List<CfiPathStep> = emptyList(),
    val textLocation: TextLocation? = null,
    val rangeEndString: String? = null
) {
    /** True when this CFI addresses a range of text rather than a single point. */
    val isRange: Boolean
        get() = rangeEndString != null

    /** Start position of this CFI. For a single point this is the CFI itself. */
    val start: Cfi
        get() = if (rangeEndString == null) this else CfiParser().parse(startPathString)

    /** End position of this CFI. For a single point this is the CFI itself. */
    val end: Cfi
        get() = if (rangeEndString == null) this else CfiParser().parse(rangeEndString)

    /** The CFI path without the `epubcfi(...)` wrapper. */
    val path: String
        get() = CfiParser.unwrap(cfiString)

    /** Portion of [cfiString] that describes the start of the range. */
    internal val startPathString: String
        get() = CfiParser.unwrap(cfiString).substringBeforeRangeSeparator()

    override fun toString(): String = cfiString
}

/** Splits an unwrapped CFI path at its top level range separator (a comma). */
private fun String.substringBeforeRangeSeparator(): String {
    var depth = 0
    forEachIndexed { index, c ->
        when (c) {
            '[' -> depth++
            ']' -> if (depth > 0) depth--
            ',' -> if (depth == 0) return substring(0, index)
        }
    }
    return this
}

/**
 * A CFI range built from a start and an end [Cfi].
 */
data class CfiRange(
    val start: Cfi,
    val end: Cfi
) {
    override fun toString(): String =
        "epubcfi(${CfiParser.unwrap(start.cfiString)},${CfiParser.unwrap(end.cfiString)})"
}

/**
 * Convenience helpers for reading the spine position out of a [Cfi].
 */
object CfiUtils {

    /** Zero-based spine index addressed by [cfi], or null when it cannot be resolved. */
    fun getSpineIndex(cfi: Cfi): Int? = cfi.spineIndex

    /** Spine item id (id assertion) addressed by [cfi], or null when absent. */
    fun getSpineItemId(cfi: Cfi): String? = cfi.spineItemId
}
