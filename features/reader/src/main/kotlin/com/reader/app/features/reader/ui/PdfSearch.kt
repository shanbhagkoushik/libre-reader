package com.reader.app.features.reader.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.reader.app.core.model.PdfPageSearchMatch
import com.reader.app.core.dao.PdfIndexProgress

internal const val PDF_SEARCH_LIMIT = 100

internal data class PdfSearchState(
    val progress: PdfIndexProgress,
    val hasQuery: Boolean,
    val hits: List<PdfSearchResult>,
)

// Stored page_index and PdfPageView.turnTo are zero-based. Only labels are one-based.
internal data class PdfSearchResult(val targetIndex: Int, val snippet: AnnotatedString) {
    val pageNumber get() = targetIndex + 1
}

internal fun PdfPageSearchMatch.toSearchResult() =
    PdfSearchResult(pageIndex, formatPdfSnippet(snippet))

private val whitespace = Regex("[\\s\\p{Z}]+")
private val ellipses = Regex("(?:…\\s*)+")

internal fun formatPdfSnippet(raw: String): AnnotatedString = buildAnnotatedString {
    val clean = raw.replace(whitespace, " ").replace(ellipses, " … ").replace(whitespace, " ").trim()
    var start = -1
    for (ch in clean) {
        when (ch) {
            '\uE000' -> start = length
            '\uE001' -> {
                if (start in 0 until length) addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
                start = -1
            }
            else -> append(ch)
        }
    }
}
