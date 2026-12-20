package com.reader.app.data.pdf

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.reader.app.core.dao.BookDao
import com.reader.app.core.dao.PdfPageDao
import com.reader.app.core.model.PdfExtractionState
import com.reader.app.core.model.PdfPageEntity
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.Locale

/**
 * Testable page-by-page extraction coordinator invoked by [PdfTextExtractionWorker].
 */
internal class PdfTextExtractionRunner(
    private val bookDao: BookDao,
    private val pdfPageDao: PdfPageDao,
    private val pdfTextExtractor: PdfTextExtractor,
    private val batchSize: Int = DEFAULT_BATCH_SIZE,
    private val reopenIntervalPages: Int = DEFAULT_REOPEN_INTERVAL_PAGES,
    private val debugLogger: (String) -> Unit = { message -> runCatching { Log.d(TAG, message) } },
) {

    sealed interface Outcome {
        data class Completed(val finalStatus: Int, val pagesProcessed: Int) : Outcome
        data class Interrupted(val pagesProcessed: Int) : Outcome
        object BookMissingOrIgnored : Outcome
    }

    suspend fun run(
        assetId: String,
        runTempDir: File,
        resolvePdfFile: (rawPath: String) -> File?,
        isStopped: () -> Boolean,
    ): Outcome {
        val startNs = System.nanoTime()
        var pagesProcessed = 0
        var finalStatusForLog = PdfExtractionState.NOT_STARTED
        var currentSession: PdfDocumentSession? = null
        val batch = ArrayList<PdfPageEntity>(batchSize)

        try {
            val book = bookDao.getByAssetId(assetId)
            if (book == null || !book.isPdf) {
                return Outcome.BookMissingOrIgnored
            }
            if (PdfExtractionState.isTerminal(book.textExtractionStatus)) {
                return Outcome.Completed(book.textExtractionStatus, 0)
            }
            if (isStopped()) {
                return Outcome.Interrupted(0)
            }

            val pdfFile = resolvePdfFile(book.path)
            if (pdfFile == null || !pdfFile.isFile) {
                markStateIfBookExists(assetId, PdfExtractionState.FAILED, book.extractedPageCount)
                finalStatusForLog = PdfExtractionState.FAILED
                return Outcome.Completed(PdfExtractionState.FAILED, 0)
            }

            val maxStoredPage = pdfPageDao.getMaxPageIndex(assetId)
            val startPageIndex = PdfExtractionState.resolveResumeStartPage(
                maxStoredPageIndex = maxStoredPage,
                extractedPageCount = book.extractedPageCount,
            )

            var chunkIndex = 0
            var chunkTempDir = File(runTempDir, "chunk_$chunkIndex").apply { mkdirs() }
            when (val openResult = pdfTextExtractor.open(pdfFile, chunkTempDir)) {
                is OpenPdfResult.Failed -> {
                    markStateIfBookExists(assetId, PdfExtractionState.FAILED, startPageIndex)
                    finalStatusForLog = PdfExtractionState.FAILED
                    logTiming(assetId, pagesProcessed, startNs, finalStatusForLog)
                    return Outcome.Completed(PdfExtractionState.FAILED, 0)
                }
                is OpenPdfResult.Opened -> {
                    currentSession = openResult.session
                }
            }

            val session = currentSession!!
            val totalPages = session.pageCount
            if (totalPages <= 0) {
                markStateIfBookExists(assetId, PdfExtractionState.FAILED, 0)
                finalStatusForLog = PdfExtractionState.FAILED
                logTiming(assetId, pagesProcessed, startNs, finalStatusForLog)
                return Outcome.Completed(PdfExtractionState.FAILED, 0)
            }

            if (startPageIndex >= totalPages) {
                markStateIfBookExists(assetId, PdfExtractionState.COMPLETE, totalPages)
                finalStatusForLog = PdfExtractionState.COMPLETE
                logTiming(assetId, pagesProcessed, startNs, finalStatusForLog)
                return Outcome.Completed(PdfExtractionState.COMPLETE, 0)
            }

            // Sample ~10 spread pages across the document if we have not yet confirmed a text layer
            val sampledCleanCache = HashMap<Int, String>()
            if (pdfPageDao.getNonEmptyPageCount(assetId) == 0) {
                var foundAnyText = false
                for (sampleIdx in PdfPageSampler.samplePageIndices(totalPages)) {
                    if (isStopped()) {
                        return if (bookDao.getByAssetId(assetId) == null) {
                            Outcome.BookMissingOrIgnored
                        } else {
                            Outcome.Interrupted(pagesProcessed)
                        }
                    }
                    val cleanedSample = PdfTextCleaner.clean(session.extractPage(sampleIdx))
                    sampledCleanCache[sampleIdx] = cleanedSample
                    if (cleanedSample.isNotEmpty()) {
                        foundAnyText = true
                        break
                    }
                }
                if (!foundAnyText) {
                    markStateIfBookExists(assetId, PdfExtractionState.NO_TEXT, 0)
                    finalStatusForLog = PdfExtractionState.NO_TEXT
                    logTiming(assetId, sampledCleanCache.size, startNs, finalStatusForLog)
                    return Outcome.Completed(PdfExtractionState.NO_TEXT, 0)
                }
            }

            if (book.textExtractionStatus != PdfExtractionState.IN_PROGRESS) {
                val exists = markStateIfBookExists(assetId, PdfExtractionState.IN_PROGRESS, startPageIndex)
                if (!exists) return Outcome.BookMissingOrIgnored
            }

            var pagesSinceReopen = sampledCleanCache.size
            for (pageIndex in startPageIndex until totalPages) {
                if (isStopped()) {
                    if (batch.isNotEmpty()) {
                        pdfPageDao.upsertBatchAndUpdateProgress(
                            assetId = assetId,
                            pages = batch.toList(),
                            status = PdfExtractionState.IN_PROGRESS,
                            extractedPageCount = pageIndex,
                        )
                        batch.clear()
                    }
                    finalStatusForLog = PdfExtractionState.IN_PROGRESS
                    logTiming(assetId, pagesProcessed, startNs, finalStatusForLog)
                    return if (bookDao.getByAssetId(assetId) == null) {
                        Outcome.BookMissingOrIgnored
                    } else {
                        Outcome.Interrupted(pagesProcessed)
                    }
                }

                if (pagesSinceReopen >= reopenIntervalPages) {
                    currentSession?.close()
                    currentSession = null
                    PdfTempFileCleaner.deleteDirQuietly(chunkTempDir)
                    chunkIndex++
                    chunkTempDir = File(runTempDir, "chunk_$chunkIndex").apply { mkdirs() }
                    when (val reopened = pdfTextExtractor.open(pdfFile, chunkTempDir)) {
                        is OpenPdfResult.Failed -> {
                            if (batch.isNotEmpty()) {
                                pdfPageDao.upsertBatchAndUpdateProgress(
                                    assetId = assetId,
                                    pages = batch.toList(),
                                    status = PdfExtractionState.FAILED,
                                    extractedPageCount = pageIndex,
                                )
                                batch.clear()
                            } else {
                                markStateIfBookExists(assetId, PdfExtractionState.FAILED, pageIndex)
                            }
                            finalStatusForLog = PdfExtractionState.FAILED
                            logTiming(assetId, pagesProcessed, startNs, finalStatusForLog)
                            return Outcome.Completed(PdfExtractionState.FAILED, pagesProcessed)
                        }
                        is OpenPdfResult.Opened -> {
                            currentSession = reopened.session
                            pagesSinceReopen = 0
                        }
                    }
                }

                val activeSession = currentSession!!
                val cleanedText = sampledCleanCache.remove(pageIndex)
                    ?: PdfTextCleaner.clean(activeSession.extractPage(pageIndex))
                pagesSinceReopen++
                pagesProcessed++

                batch.add(
                    PdfPageEntity(
                        assetId = assetId,
                        pageIndex = pageIndex,
                        text = cleanedText,
                    ),
                )

                val isLastPage = pageIndex == totalPages - 1
                if (batch.size >= batchSize || isLastPage) {
                    val completedCount = pageIndex + 1
                    val nextStatus = PdfExtractionState.nextStatusAfterBatch(completedCount, totalPages)
                    val persisted = pdfPageDao.upsertBatchAndUpdateProgress(
                        assetId = assetId,
                        pages = batch.toList(),
                        status = nextStatus,
                        extractedPageCount = completedCount,
                    )
                    batch.clear()
                    if (!persisted) {
                        return Outcome.BookMissingOrIgnored
                    }
                    finalStatusForLog = nextStatus
                }
            }

            logTiming(assetId, pagesProcessed, startNs, finalStatusForLog)
            return Outcome.Completed(finalStatusForLog, pagesProcessed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            runCatching { Log.w(TAG, "PDF text extraction failed for $assetId", e) }
            val fallbackCount = runCatching { bookDao.getByAssetId(assetId)?.extractedPageCount ?: 0 }.getOrDefault(0)
            runCatching { markStateIfBookExists(assetId, PdfExtractionState.FAILED, fallbackCount) }
            finalStatusForLog = PdfExtractionState.FAILED
            logTiming(assetId, pagesProcessed, startNs, finalStatusForLog)
            return Outcome.Completed(PdfExtractionState.FAILED, pagesProcessed)
        } finally {
            runCatching { currentSession?.close() }
            PdfTempFileCleaner.deleteDirQuietly(runTempDir)
        }
    }

    private suspend fun markStateIfBookExists(
        assetId: String,
        status: Int,
        extractedPageCount: Int,
    ): Boolean {
        if (pdfPageDao.bookExistsCount(assetId) == 0) return false
        bookDao.updateTextExtractionState(
            assetId = assetId,
            status = status,
            extractedPageCount = extractedPageCount,
            timestamp = System.currentTimeMillis(),
        )
        return true
    }

    private fun logTiming(assetId: String, pagesProcessed: Int, startNs: Long, status: Int) {
        val totalMs = (System.nanoTime() - startNs) / 1_000_000.0
        val msPerPage = if (pagesProcessed > 0) totalMs / pagesProcessed else 0.0
        val message = String.format(
            Locale.US,
            "PDF text extraction [%s]: %d pages in %.1f ms (%.2f ms/page), status=%s",
            assetId,
            pagesProcessed,
            totalMs,
            msPerPage,
            PdfExtractionState.statusLabel(status),
        )
        debugLogger(message)
    }

    companion object {
        const val TAG = "PdfTextExtraction"
        const val DEFAULT_BATCH_SIZE = 10
        const val DEFAULT_REOPEN_INTERVAL_PAGES = 50
    }
}

/**
 * Background [WorkManager] worker that extracts and indexes per-page text of imported PDFs.
 */
class PdfTextExtractionWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface PdfExtractionEntryPoint {
        fun bookDao(): BookDao
        fun pdfPageDao(): PdfPageDao
        fun pdfTextExtractor(): PdfTextExtractor
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val assetId = inputData.getString(KEY_ASSET_ID)?.trim().orEmpty()
        if (assetId.isEmpty()) {
            return@withContext Result.failure()
        }

        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            PdfExtractionEntryPoint::class.java,
        )
        val runner = PdfTextExtractionRunner(
            bookDao = entryPoint.bookDao(),
            pdfPageDao = entryPoint.pdfPageDao(),
            pdfTextExtractor = entryPoint.pdfTextExtractor(),
        )
        val runTempDir = PdfTempFileCleaner.createRunTempDir(applicationContext, assetId)
        var copiedUriTempFile: File? = null

        try {
            val outcome = runner.run(
                assetId = assetId,
                runTempDir = runTempDir,
                resolvePdfFile = { rawPath ->
                    resolvePdfSourceFile(applicationContext, rawPath, runTempDir).also { resolved ->
                        if (resolved != null && resolved.parentFile == runTempDir) {
                            copiedUriTempFile = resolved
                        }
                    }
                },
                isStopped = { isStopped },
            )
            when (outcome) {
                is PdfTextExtractionRunner.Outcome.Completed -> Result.success()
                is PdfTextExtractionRunner.Outcome.BookMissingOrIgnored -> Result.success()
                is PdfTextExtractionRunner.Outcome.Interrupted -> Result.retry()
            }
        } catch (e: CancellationException) {
            val stillExists = runCatching { entryPoint.pdfPageDao().bookExistsCount(assetId) > 0 }.getOrDefault(false)
            if (isStopped && stillExists) {
                Result.retry()
            } else {
                throw e
            }
        } finally {
            runCatching { copiedUriTempFile?.delete() }
            PdfTempFileCleaner.deleteDirQuietly(runTempDir)
        }
    }

    private fun resolvePdfSourceFile(context: Context, rawPath: String, scratchDir: File): File? {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("content://") || trimmed.startsWith("android.resource://")) {
            return runCatching {
                scratchDir.mkdirs()
                val dest = File(scratchDir, "resolved_source.pdf")
                context.contentResolver.openInputStream(Uri.parse(trimmed))?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                } ?: return null
                dest.takeIf { it.isFile && it.length() > 0L }
            }.getOrNull()
        }

        val directPath = if (trimmed.startsWith("file://")) {
            Uri.parse(trimmed).path ?: trimmed.removePrefix("file://")
        } else {
            trimmed
        }
        val directFile = File(directPath)
        if (directFile.isFile) return directFile

        val decoded = runCatching { URLDecoder.decode(directPath, "UTF-8") }.getOrNull()
        if (decoded != null && decoded != directPath) {
            val decodedFile = File(decoded)
            if (decodedFile.isFile) return decodedFile
        }
        return null
    }

    companion object {
        const val KEY_ASSET_ID = "asset_id"
    }
}
