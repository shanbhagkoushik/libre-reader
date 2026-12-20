package com.reader.app.data.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPageSamplerTest {

    @Test
    fun returnsEmptyForNonPositivePageCounts() {
        assertEquals(emptyList<Int>(), PdfPageSampler.samplePageIndices(0))
        assertEquals(emptyList<Int>(), PdfPageSampler.samplePageIndices(-5))
    }

    @Test
    fun samplesAllPagesWhenDocumentHasTenOrFewerPages() {
        assertEquals(listOf(0), PdfPageSampler.samplePageIndices(1))
        assertEquals(listOf(0, 1, 2, 3, 4), PdfPageSampler.samplePageIndices(5))
        assertEquals((0..9).toList(), PdfPageSampler.samplePageIndices(10))
    }

    @Test
    fun samplesAboutTenSpreadPagesAcrossFrontQuarterHalfAndThreeQuarters() {
        val sampled = PdfPageSampler.samplePageIndices(200)

        assertEquals(10, sampled.size)
        assertEquals(sampled.distinct().sorted(), sampled)
        assertTrue(sampled.all { it in 0 until 200 })

        // Front pages
        assertTrue(sampled.containsAll(listOf(0, 1, 2, 3)))
        // Near 25% (50), 50% (100), and 75% (150)
        assertTrue(sampled.contains(50))
        assertTrue(sampled.contains(100))
        assertTrue(sampled.contains(150))
    }
}
