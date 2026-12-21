package com.reader.app.features.reader.ui

import androidx.compose.ui.text.font.FontWeight
import com.reader.app.core.model.PdfPageSearchMatch
import org.junit.Assert.assertEquals
import org.junit.Test

class PdfSearchTest {
    @Test
    fun pageLabelsAreOneBasedButNavigationUsesStoredIndex() {
        for (index in listOf(0, 1, 42)) {
            val result = PdfPageSearchMatch(5L, "book", index, "", "").toSearchResult()
            assertEquals(index + 1, result.pageNumber)
            assertEquals(index, result.targetIndex)
        }
    }

    @Test
    fun collapsesWhitespaceAndHighlightsOnlyMarkedWords() {
        val text = formatPdfSnippet(" … …\n\uE000Red\uE001  \t and\n\uE000blue\uE001… ")
        assertEquals("… Red and blue …", text.text)
        assertEquals(listOf("Red", "blue"), text.spanStyles.map {
            assertEquals(FontWeight.Bold, it.item.fontWeight)
            text.text.substring(it.start, it.end)
        })
    }

    @Test
    fun literalMarkupRemainsPlainText() {
        val text = formatPdfSnippet("  <b>literal</b>   text\n")
        assertEquals("<b>literal</b> text", text.text)
        assertEquals(0, text.spanStyles.size)
    }
}
