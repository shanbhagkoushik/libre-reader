package com.reader.app.features.reader.ui

import org.junit.Assert.*
import org.junit.Test

class PageStackEdgesTest {
    @Test fun enabledByDefault() {
        assertTrue(PaperSettings().edges)
    }

    @Test fun epubUsesTheWholeBookAndStacksGrowInOppositeDirections() {
        val position = overallEpubProgress(chapterIndex = 1, chapterProgress = .5f, chapterCount = 6)
        assertEquals(1f, stackWidth(position, 4f), .0001f)
        assertEquals(3f, stackWidth(1f - position, 4f), .0001f)
        assertEquals(0f, stackWidth(-.2f, 4f), 0f)
        assertEquals(4f, stackWidth(1.2f, 4f), 0f)
    }

    @Test fun pdfUsesDisplayedPageAndHandlesSinglePageBooks() {
        assertEquals(.4f, stackWidth(pdfReadingFraction(0, 10), 4f), .0001f)
        assertEquals(2f, stackWidth(pdfReadingFraction(4, 10), 4f), .0001f)
        assertEquals(0f, stackWidth(1f - pdfReadingFraction(9, 10), 4f), 0f)
        assertEquals(1f, pdfReadingFraction(0, 1), 0f)
        assertEquals(1f, pdfReadingFraction(0, 0), 0f)
    }
}
