package com.reader.app.data.pdf

import android.content.Context
import android.util.Log
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PdfBox-Android implementation of [PdfTextExtractor].
 *
 * Uses temp-file-only stream buffering (`MemoryUsageSetting.setupTempFileOnly()`) and
 * position-sorted (`sortByPosition = true`) single-page extraction to keep heap usage low.
 */
@Singleton
class PdfBoxTextExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
) : PdfTextExtractor {

    override fun open(pdfFile: File, tempDir: File): OpenPdfResult {
        if (!pdfFile.isFile) {
            return OpenPdfResult.Failed("PDF file does not exist")
        }
        ensureInitialized(context)
        if (!tempDir.exists() && !tempDir.mkdirs() && !tempDir.isDirectory) {
            return OpenPdfResult.Failed("Could not create temporary scratch directory")
        }

        var document: PDDocument? = null
        return try {
            val memorySetting = MemoryUsageSetting.setupTempFileOnly().setTempDir(tempDir)
            document = PDDocument.load(pdfFile, memorySetting)

            if (document.isEncrypted) {
                runCatching { document.close() }
                return OpenPdfResult.Failed("PDF is encrypted")
            }
            val permission = document.currentAccessPermission
            if (permission != null && !permission.canExtractContent()) {
                runCatching { document.close() }
                return OpenPdfResult.Failed("PDF permissions disallow text extraction")
            }

            OpenPdfResult.Opened(PdfBoxDocumentSession(document))
        } catch (e: InvalidPasswordException) {
            runCatching { document?.close() }
            Log.w(TAG, "Password-protected PDF cannot be extracted: ${pdfFile.name}")
            OpenPdfResult.Failed("Password-protected PDF", e)
        } catch (e: SecurityException) {
            runCatching { document?.close() }
            Log.w(TAG, "Security failure opening PDF: ${pdfFile.name}", e)
            OpenPdfResult.Failed("Security error opening PDF", e)
        } catch (e: Throwable) {
            runCatching { document?.close() }
            Log.w(TAG, "Corrupted or unreadable PDF: ${pdfFile.name}", e)
            OpenPdfResult.Failed("Corrupted or unreadable PDF: ${e.message ?: "error"}", e)
        }
    }

    private class PdfBoxDocumentSession(
        private val document: PDDocument,
    ) : PdfDocumentSession {

        private val stripper = PDFTextStripper().apply {
            sortByPosition = true
        }

        override val pageCount: Int
            get() = document.numberOfPages

        override fun extractPage(pageIndex: Int): String {
            val oneBasedPage = pageIndex + 1
            stripper.startPage = oneBasedPage
            stripper.endPage = oneBasedPage
            return stripper.getText(document)
        }

        override fun close() {
            runCatching { document.close() }
        }
    }

    companion object {
        private const val TAG = "PdfBoxTextExtractor"
        private val initLock = Any()
        @Volatile
        private var initialized = false

        private fun ensureInitialized(context: Context) {
            if (initialized) return
            synchronized(initLock) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }
}
