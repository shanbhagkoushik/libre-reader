package com.reader.app.data.pdf

import java.io.File

/**
 * Abstraction over page-by-page PDF text extraction so the underlying engine
 * (PdfBox-Android by default) can be swapped or faked in unit tests cleanly.
 */
interface PdfDocumentSession : AutoCloseable {
    val pageCount: Int

    /** Extracts raw text for a single 0-based [pageIndex]. */
    fun extractPage(pageIndex: Int): String
}

sealed interface OpenPdfResult {
    data class Opened(val session: PdfDocumentSession) : OpenPdfResult
    data class Failed(val reason: String, val cause: Throwable? = null) : OpenPdfResult
}

interface PdfTextExtractor {
    fun open(pdfFile: File, tempDir: File): OpenPdfResult
}
