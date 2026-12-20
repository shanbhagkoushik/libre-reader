package com.reader.app.data.pdf

/**
 * Pure page-sampling helper used to detect scanned PDFs without a text layer.
 * Samples up to ~10 pages spread across the document (opening pages plus pages
 * near 25%, 50%, and 75% of the document).
 */
object PdfPageSampler {

    fun samplePageIndices(pageCount: Int): List<Int> {
        if (pageCount <= 0) return emptyList()
        if (pageCount <= 10) return (0 until pageCount).toList()

        val q25 = (pageCount * 0.25).toInt()
        val q50 = (pageCount * 0.50).toInt()
        val q75 = (pageCount * 0.75).toInt()

        return listOf(
            0,
            1,
            2,
            3,
            q25,
            q25 + 1,
            q50,
            q50 + 1,
            q75,
            q75 + 1,
        )
            .map { it.coerceIn(0, pageCount - 1) }
            .distinct()
            .sorted()
    }
}
