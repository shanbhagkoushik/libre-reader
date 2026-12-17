package com.reader.app.features.reader.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPositionTest {

    @Test
    fun overallProgressCombinesChapterAndPageProgress() {
        assertEquals(0.375f, overallEpubProgress(1, 0.5f, 4), 0.0001f)
        assertEquals(1f, overallEpubProgress(3, 1f, 4), 0.0001f)
    }

    @Test
    fun overallProgressClampsInvalidPosition() {
        assertEquals(0f, overallEpubProgress(-2, -1f, 4), 0.0001f)
        assertEquals(1f, overallEpubProgress(9, 2f, 4), 0.0001f)
        assertEquals(0f, overallEpubProgress(0, 0.5f, 0), 0.0001f)
    }

    @Test
    fun restoredPageIndexClampsAndMapsChapterProgress() {
        assertEquals(0, restoredEpubPageIndex(0f, 8))
        assertEquals(3, restoredEpubPageIndex(0.5f, 8))
        assertEquals(7, restoredEpubPageIndex(1f, 8))
        assertEquals(0, restoredEpubPageIndex(-0.2f, 8))
        assertEquals(7, restoredEpubPageIndex(1.5f, 8))
        assertEquals(0, restoredEpubPageIndex(0.5f, 0))
    }

    @Test
    fun createsValidRangeFromTwoFullCfiPositions() {
        val start = "epubcfi(/6/6!/4/2/1:3)"
        val end = "epubcfi(/6/6!/4/2/1:9)"

        assertEquals(
            "epubcfi(/6/6!/4/2/1:3,/6/6!/4/2/1:9)",
            buildEpubCfiRange(start, end),
        )
    }

    @Test
    fun rejectsCfiRangesThatCrossSpineItems() {
        assertEquals(
            null,
            buildEpubCfiRange(
                "epubcfi(/6/6!/4/2/1:3)",
                "epubcfi(/6/8!/4/2/1:9)",
            ),
        )
    }

    @Test
    fun readerPreferencesRoundTripAndClampStoredValues() {
        assertEquals("Quiet", readerThemeFromStored(storedReaderTheme("Quiet")))
        assertEquals("Paper", readerThemeFromStored(storedReaderTheme("Paper")))
        assertEquals("Original", readerThemeFromStored(storedReaderTheme("Original")))
        assertEquals("Original", readerThemeFromStored(99))
        listOf("Parchment", "Midnight", "Sage", "Slate", "Sepia", "Chalk").forEach { libreTheme ->
            assertEquals(libreTheme, readerThemeFromStored(storedReaderTheme(libreTheme)))
        }
        assertEquals(12f, readerFontSizeFromScale(0f), 0.0001f)
        assertEquals(24f, readerFontSizeFromScale(3f), 0.0001f)
        assertEquals(1f, readerFontScaleFromSize(16f), 0.0001f)
    }

    @Test
    fun prepareEpubChapterHtmlInjectsResponsiveMobileViewportAndReplacesFixedViewport() {
        val raw = """
            <?xml version="1.0" encoding="utf-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml">
            <head>
              <meta name="viewport" content="width=1200, initial-scale=1.0"/>
              <title>Chapter 1</title>
            </head>
            <body><p>Chapter paragraph</p></body>
            </html>
        """.trimIndent()

        val prepared = prepareEpubChapterHtml(raw)
        assertFalse(prepared.contains("<?xml"))
        assertFalse(prepared.contains("width=1200"))
        assertTrue(prepared.contains("<!DOCTYPE html>"))
        assertTrue(prepared.contains("id=\"__libre_viewport\""))
        assertTrue(prepared.contains("width=device-width, initial-scale=1.0"))
        assertTrue(prepared.contains("<body><p>Chapter paragraph</p></body>"))
    }

    @Test
    fun prepareEpubChapterHtmlPreInjectsInitialPaginationCssAndValidFontStack() {
        val pagedCss = buildInitialEpubPaginationCss(
            ReaderTypographySettings(
                fontChoice = LibreFontChoice.LITERATA,
                pageTurnStyle = "Flip",
            ),
        )
        val scrollCss = buildInitialEpubPaginationCss(
            ReaderTypographySettings(
                fontChoice = LibreFontChoice.LITERATA,
                pageTurnStyle = "Scroll",
            ),
        )

        val prepared = prepareEpubChapterHtml(
            rawHtml = "<html><head><title>Ch 1</title></head><body><p>Text</p></body></html>",
            initialCss = pagedCss,
        )

        assertTrue(prepared.startsWith("<!DOCTYPE html>"))
        assertTrue(prepared.contains("<style id=\"__libre_reader_layout\">"))
        assertTrue(prepared.contains("overflow: hidden !important"))
        assertTrue(prepared.contains("touch-action: none !important"))
        assertTrue(prepared.contains("\"Noto Serif\""))
        assertFalse(prepared.contains("'Noto Serif'"))
        assertTrue(scrollCss.contains("overflow-y: auto !important"))
    }

    @Test
    fun paginatedPageCountSupportsLongChaptersWellBeyondFourPages() {
        assertEquals(1, computePaginatedPageCount(360f, 360f))
        assertEquals(19, computePaginatedPageCount(19f * 360f, 360f))
        assertEquals(84, computePaginatedPageCount(83.4f * 392f, 392f))
    }

    @Test
    fun zoomScaleClampsBothZoomOutAndZoomInRange() {
        assertEquals(0.75f, clampReaderZoomScale(0.3f), 0.0001f)
        assertEquals(0.85f, clampReaderZoomScale(0.85f), 0.0001f)
        assertEquals(1.0f, clampReaderZoomScale(1.0f), 0.0001f)
        assertEquals(2.5f, clampReaderZoomScale(2.5f), 0.0001f)
        assertEquals(4.0f, clampReaderZoomScale(6.0f), 0.0001f)
    }

    @Test
    fun pageCurlCylinderAxisSweepsFromFlatStartToFullyUncoveredEnd() {
        val radius = 0.115f
        val startAxis = computePageCurlCylinderAxis(0f, radius)
        val quarterAxis = computePageCurlCylinderAxis(0.25f, radius)
        val midAxis = computePageCurlCylinderAxis(0.5f, radius)
        val threeQuarterAxis = computePageCurlCylinderAxis(0.75f, radius)
        val endAxis = computePageCurlCylinderAxis(1f, radius)

        assertEquals(1.0f, startAxis, 0.0001f)
        assertTrue(startAxis > quarterAxis && quarterAxis > midAxis && midAxis > threeQuarterAxis && threeQuarterAxis > endAxis)
        assertTrue(midAxis in 0.1f..0.7f)
        assertTrue("End cylinder crest must clear left edge 0.0", endAxis + radius < 0f)
    }

    @Test
    fun pageCurlRightmostEdgeStaysAttachedFromInitialLiftThroughExit() {
        val radius = 0.115f
        val startCyl = computePageCurlCylinderAxis(0f, radius)
        assertEquals(1.0f, computePageCurlRightmostEdgeX(startCyl, radius), 0.0001f)

        val earlyCyl = computePageCurlCylinderAxis(0.05f, radius)
        val earlyEdge = computePageCurlRightmostEdgeX(earlyCyl, radius)
        assertTrue(
            "During early lift, cast shadow boundary must stay attached to cut paper edge (< cylX + R)",
            earlyEdge < earlyCyl + radius,
        )

        var prevEdge = 1.0f
        for (i in 1..100) {
            val p = i / 100f
            val cyl = computePageCurlCylinderAxis(p, radius)
            val edge = computePageCurlRightmostEdgeX(cyl, radius)
            assertTrue("Rightmost edge must decrease monotonically at step $i", edge < prevEdge)
            assertTrue(
                "Rightmost edge must transition continuously without jumping at step $i",
                prevEdge - edge < 0.03f,
            )
            prevEdge = edge
        }

        val endEdge = computePageCurlRightmostEdgeX(computePageCurlCylinderAxis(1f, radius), radius)
        assertTrue("Both curled paper and attached shadow must exit screen at p=1", endEdge < 0f)
    }
}
