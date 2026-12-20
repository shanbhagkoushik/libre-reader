package com.reader.app.core.model

/**
 * Extraction status codes persisted on [BookEntity.textExtractionStatus] and
 * pure state-transition helpers for PDF background text extraction.
 */
object PdfExtractionState {
    const val NOT_STARTED = 0
    const val IN_PROGRESS = 1
    const val COMPLETE = 2
    const val NO_TEXT = 3
    const val FAILED = 4

    fun shouldSchedule(status: Int): Boolean =
        status == NOT_STARTED || status == IN_PROGRESS

    fun isTerminal(status: Int): Boolean =
        status == COMPLETE || status == NO_TEXT || status == FAILED

    fun nextStatusAfterBatch(extractedCount: Int, totalPages: Int): Int =
        if (totalPages > 0 && extractedCount >= totalPages) COMPLETE else IN_PROGRESS

    fun resolveResumeStartPage(maxStoredPageIndex: Int?, extractedPageCount: Int): Int =
        maxOf((maxStoredPageIndex ?: -1) + 1, extractedPageCount).coerceAtLeast(0)

    fun statusLabel(status: Int): String = when (status) {
        NOT_STARTED -> "NOT_STARTED"
        IN_PROGRESS -> "IN_PROGRESS"
        COMPLETE -> "COMPLETE"
        NO_TEXT -> "NO_TEXT"
        FAILED -> "FAILED"
        else -> "UNKNOWN($status)"
    }
}
