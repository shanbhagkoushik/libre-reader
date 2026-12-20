package com.reader.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfExtractionStateTest {

    @Test
    fun shouldScheduleOnlyWhenNotStartedOrInProgress() {
        assertTrue(PdfExtractionState.shouldSchedule(PdfExtractionState.NOT_STARTED))
        assertTrue(PdfExtractionState.shouldSchedule(PdfExtractionState.IN_PROGRESS))
        assertFalse(PdfExtractionState.shouldSchedule(PdfExtractionState.COMPLETE))
        assertFalse(PdfExtractionState.shouldSchedule(PdfExtractionState.NO_TEXT))
        assertFalse(PdfExtractionState.shouldSchedule(PdfExtractionState.FAILED))
    }

    @Test
    fun isTerminalMatchesCompletedNoTextAndFailedStates() {
        assertFalse(PdfExtractionState.isTerminal(PdfExtractionState.NOT_STARTED))
        assertFalse(PdfExtractionState.isTerminal(PdfExtractionState.IN_PROGRESS))
        assertTrue(PdfExtractionState.isTerminal(PdfExtractionState.COMPLETE))
        assertTrue(PdfExtractionState.isTerminal(PdfExtractionState.NO_TEXT))
        assertTrue(PdfExtractionState.isTerminal(PdfExtractionState.FAILED))
    }

    @Test
    fun nextStatusAfterBatchTransitionsToCompleteAtFinalPage() {
        assertEquals(PdfExtractionState.IN_PROGRESS, PdfExtractionState.nextStatusAfterBatch(10, 42))
        assertEquals(PdfExtractionState.IN_PROGRESS, PdfExtractionState.nextStatusAfterBatch(41, 42))
        assertEquals(PdfExtractionState.COMPLETE, PdfExtractionState.nextStatusAfterBatch(42, 42))
        assertEquals(PdfExtractionState.COMPLETE, PdfExtractionState.nextStatusAfterBatch(45, 42))
        assertEquals(PdfExtractionState.IN_PROGRESS, PdfExtractionState.nextStatusAfterBatch(0, 0))
    }

    @Test
    fun resolveResumeStartPageUsesFurthestPersistedProgress() {
        assertEquals(0, PdfExtractionState.resolveResumeStartPage(null, 0))
        assertEquals(10, PdfExtractionState.resolveResumeStartPage(9, 10))
        assertEquals(12, PdfExtractionState.resolveResumeStartPage(11, 10))
        assertEquals(15, PdfExtractionState.resolveResumeStartPage(9, 15))
        assertEquals(0, PdfExtractionState.resolveResumeStartPage(null, -3))
    }
}
