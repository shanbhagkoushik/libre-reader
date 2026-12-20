package com.reader.app.data.pdf

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfTextCleanerTest {

    @Test
    fun joinsWordsBrokenByHyphenAtLineEnd() {
        val raw = " Position-sorted extrac-\ntion keeps the read-\r\n  ing order sensible. "
        assertEquals(
            "Position-sorted extraction keeps the reading order sensible.",
            PdfTextCleaner.clean(raw),
        )
    }

    @Test
    fun joinsMultiLineHyphenatedWordsAndStripsSoftHyphens() {
        val raw = "electro-\nmag-\nnetism and soft\u00AD\nhyphen plus in\u00ADline"
        assertEquals(
            "electromagnetism and softhyphen plus inline",
            PdfTextCleaner.clean(raw),
        )
    }

    @Test
    fun preservesNormalInlineHyphensAndSpacedDashes() {
        val raw = "A state-of-the-art parser - \nnot an OCR engine."
        assertEquals(
            "A state-of-the-art parser - not an OCR engine.",
            PdfTextCleaner.clean(raw),
        )
    }

    @Test
    fun collapsesRepeatedWhitespaceAndHandlesEmptyPages() {
        assertEquals("", PdfTextCleaner.clean(""))
        assertEquals("", PdfTextCleaner.clean("   \n\t\r\n   "))
        assertEquals(
            "First paragraph Second paragraph",
            PdfTextCleaner.clean("  First   paragraph \n\n\t  Second\t\tparagraph  "),
        )
    }
}
