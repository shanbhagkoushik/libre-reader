package com.reader.app.data.pdf

import com.reader.app.core.dao.BookDao
import com.reader.app.core.dao.PdfPageDao
import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.PdfExtractionState
import com.reader.app.core.model.PdfPageEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PdfTextExtractionRunnerTest {

    private data class BatchCall(
        val assetId: String,
        val pages: List<PdfPageEntity>,
        val status: Int,
        val extractedPageCount: Int,
    )

    private data class StateCall(
        val assetId: String,
        val status: Int,
        val extractedPageCount: Int,
    )

    private class FakeSession(
        override val pageCount: Int,
        private val textProvider: (Int) -> String,
        private val onExtract: (Int) -> Unit = {},
    ) : PdfDocumentSession {
        var closed: Boolean = false
            private set

        override fun extractPage(pageIndex: Int): String {
            onExtract(pageIndex)
            return textProvider(pageIndex)
        }

        override fun close() {
            closed = true
        }
    }

    private inline fun withTempPdfAndDir(block: (pdfFile: File, runTempDir: File) -> Unit) {
        val baseDir = Files.createTempDirectory("pdf_runner_test_").toFile()
        try {
            val pdfFile = File(baseDir, "sample.pdf").apply { writeText("stub") }
            val runTempDir = File(baseDir, "run_temp").apply { mkdirs() }
            block(pdfFile, runTempDir)
        } finally {
            baseDir.deleteRecursively()
        }
    }

    @Test
    fun extractsAllPagesInBatchesPreservesEmptyPagesAndCleansTempDir() = runBlocking {
        withTempPdfAndDir { pdfFile, runTempDir ->
            val assetId = "book-25"
            var book = BookEntity.create(
                assetId = assetId,
                assetGuid = assetId,
                title = "Test PDF",
                contentType = BookEntity.CONTENT_TYPE_PDF,
            ).copy(path = pdfFile.absolutePath)
            val storedPages = linkedMapOf<Int, PdfPageEntity>()
            val batches = mutableListOf<BatchCall>()
            val logs = mutableListOf<String>()

            val bookDao = mockk<BookDao>()
            val pdfPageDao = mockk<PdfPageDao>()

            coEvery { bookDao.getByAssetId(assetId) } answers { book }
            coEvery {
                bookDao.updateTextExtractionState(assetId, any(), any(), any())
            } answers {
                val status = secondArg<Int>()
                val count = thirdArg<Int>()
                book = book.copy(textExtractionStatus = status, extractedPageCount = count)
                1
            }
            coEvery { pdfPageDao.bookExistsCount(assetId) } returns 1
            coEvery { pdfPageDao.getMaxPageIndex(assetId) } answers { storedPages.keys.maxOrNull() }
            coEvery { pdfPageDao.getNonEmptyPageCount(assetId) } answers {
                storedPages.values.count { it.text.isNotBlank() }
            }
            coEvery {
                pdfPageDao.upsertBatchAndUpdateProgress(assetId, any(), any(), any(), any())
            } answers {
                val pages = secondArg<List<PdfPageEntity>>()
                val status = thirdArg<Int>()
                val count = arg<Int>(3)
                batches.add(BatchCall(assetId, pages, status, count))
                pages.forEach { storedPages[it.pageIndex] = it }
                book = book.copy(textExtractionStatus = status, extractedPageCount = count)
                true
            }

            val session = FakeSession(
                pageCount = 25,
                textProvider = { idx ->
                    if (idx == 1 || idx == 12) "  \n  " else "hyph-\nenated   words $idx"
                },
            )
            val extractor = object : PdfTextExtractor {
                override fun open(pdfFile: File, tempDir: File): OpenPdfResult = OpenPdfResult.Opened(session)
            }

            val runner = PdfTextExtractionRunner(
                bookDao = bookDao,
                pdfPageDao = pdfPageDao,
                pdfTextExtractor = extractor,
                batchSize = 10,
                reopenIntervalPages = 50,
                debugLogger = { logs.add(it) },
            )

            val outcome = runner.run(
                assetId = assetId,
                runTempDir = runTempDir,
                resolvePdfFile = { File(it) },
                isStopped = { false },
            )

            assertEquals(PdfTextExtractionRunner.Outcome.Completed(PdfExtractionState.COMPLETE, 25), outcome)
            assertEquals(3, batches.size)
            assertEquals(10, batches[0].pages.size)
            assertEquals(PdfExtractionState.IN_PROGRESS, batches[0].status)
            assertEquals(10, batches[0].extractedPageCount)

            assertEquals(10, batches[1].pages.size)
            assertEquals(PdfExtractionState.IN_PROGRESS, batches[1].status)
            assertEquals(20, batches[1].extractedPageCount)

            assertEquals(5, batches[2].pages.size)
            assertEquals(PdfExtractionState.COMPLETE, batches[2].status)
            assertEquals(25, batches[2].extractedPageCount)

            assertEquals("", storedPages[1]?.text)
            assertEquals("", storedPages[12]?.text)
            assertEquals("hyphenated words 0", storedPages[0]?.text)
            assertEquals("hyphenated words 24", storedPages[24]?.text)
            assertEquals(PdfExtractionState.COMPLETE, book.textExtractionStatus)
            assertEquals(25, book.extractedPageCount)
            assertTrue(logs.any { it.contains("25 pages") && it.contains("ms/page") && it.contains("status=COMPLETE") })
            assertTrue(session.closed)
            assertFalse(runTempDir.exists())
        }
    }

    @Test
    fun marksBookAsNoTextWhenAllSpreadSampledPagesAreEmpty() = runBlocking {
        withTempPdfAndDir { pdfFile, runTempDir ->
            val assetId = "scanned-100"
            var book = BookEntity.create(
                assetId = assetId,
                assetGuid = assetId,
                title = "Scanned PDF",
                contentType = BookEntity.CONTENT_TYPE_PDF,
            ).copy(path = pdfFile.absolutePath)
            val stateUpdates = mutableListOf<StateCall>()
            val extractedIndices = mutableListOf<Int>()
            val logs = mutableListOf<String>()

            val bookDao = mockk<BookDao>()
            val pdfPageDao = mockk<PdfPageDao>()
            coEvery { bookDao.getByAssetId(assetId) } answers { book }
            coEvery {
                bookDao.updateTextExtractionState(assetId, any(), any(), any())
            } answers {
                val status = secondArg<Int>()
                val count = thirdArg<Int>()
                stateUpdates.add(StateCall(assetId, status, count))
                book = book.copy(textExtractionStatus = status, extractedPageCount = count)
                1
            }
            coEvery { pdfPageDao.bookExistsCount(assetId) } returns 1
            coEvery { pdfPageDao.getMaxPageIndex(assetId) } returns null
            coEvery { pdfPageDao.getNonEmptyPageCount(assetId) } returns 0

            val session = FakeSession(
                pageCount = 100,
                textProvider = { " \t\n " },
                onExtract = { extractedIndices.add(it) },
            )
            val extractor = object : PdfTextExtractor {
                override fun open(pdfFile: File, tempDir: File): OpenPdfResult = OpenPdfResult.Opened(session)
            }

            val runner = PdfTextExtractionRunner(
                bookDao = bookDao,
                pdfPageDao = pdfPageDao,
                pdfTextExtractor = extractor,
                debugLogger = { logs.add(it) },
            )

            val outcome = runner.run(
                assetId = assetId,
                runTempDir = runTempDir,
                resolvePdfFile = { File(it) },
                isStopped = { false },
            )

            val expectedSamples = PdfPageSampler.samplePageIndices(100)
            assertEquals(PdfTextExtractionRunner.Outcome.Completed(PdfExtractionState.NO_TEXT, 0), outcome)
            assertEquals(expectedSamples, extractedIndices)
            assertEquals(listOf(StateCall(assetId, PdfExtractionState.NO_TEXT, 0)), stateUpdates)
            coVerify(exactly = 0) {
                pdfPageDao.upsertBatchAndUpdateProgress(any(), any(), any(), any(), any())
            }
            assertTrue(logs.any { it.contains("${expectedSamples.size} pages") && it.contains("status=NO_TEXT") })
            assertTrue(session.closed)
            assertFalse(runTempDir.exists())
        }
    }

    @Test
    fun continuesExtractionWhenFirstFourPagesAreEmptyButLaterSampleHasText() = runBlocking {
        withTempPdfAndDir { pdfFile, runTempDir ->
            val assetId = "blank-front-40"
            var book = BookEntity.create(
                assetId = assetId,
                assetGuid = assetId,
                title = "Blank Front Matter",
                contentType = BookEntity.CONTENT_TYPE_PDF,
            ).copy(path = pdfFile.absolutePath)
            val storedPages = linkedMapOf<Int, PdfPageEntity>()

            val bookDao = mockk<BookDao>()
            val pdfPageDao = mockk<PdfPageDao>()
            coEvery { bookDao.getByAssetId(assetId) } answers { book }
            coEvery {
                bookDao.updateTextExtractionState(assetId, any(), any(), any())
            } answers {
                book = book.copy(textExtractionStatus = secondArg(), extractedPageCount = thirdArg())
                1
            }
            coEvery { pdfPageDao.bookExistsCount(assetId) } returns 1
            coEvery { pdfPageDao.getMaxPageIndex(assetId) } returns null
            coEvery { pdfPageDao.getNonEmptyPageCount(assetId) } returns 0
            coEvery {
                pdfPageDao.upsertBatchAndUpdateProgress(assetId, any(), any(), any(), any())
            } answers {
                val pages = secondArg<List<PdfPageEntity>>()
                pages.forEach { storedPages[it.pageIndex] = it }
                book = book.copy(textExtractionStatus = thirdArg(), extractedPageCount = arg(3))
                true
            }

            val session = FakeSession(
                pageCount = 40,
                textProvider = { idx -> if (idx < 4) "" else "Chapter content" },
            )
            val extractor = object : PdfTextExtractor {
                override fun open(pdfFile: File, tempDir: File): OpenPdfResult = OpenPdfResult.Opened(session)
            }

            val runner = PdfTextExtractionRunner(
                bookDao = bookDao,
                pdfPageDao = pdfPageDao,
                pdfTextExtractor = extractor,
                debugLogger = {},
            )

            val outcome = runner.run(
                assetId = assetId,
                runTempDir = runTempDir,
                resolvePdfFile = { File(it) },
                isStopped = { false },
            )

            assertEquals(PdfTextExtractionRunner.Outcome.Completed(PdfExtractionState.COMPLETE, 40), outcome)
            assertEquals(40, storedPages.size)
            for (i in 0..3) {
                assertEquals("", storedPages[i]?.text)
            }
            for (i in 4..39) {
                assertEquals("Chapter content", storedPages[i]?.text)
            }
            assertEquals(PdfExtractionState.COMPLETE, book.textExtractionStatus)
            assertEquals(40, book.extractedPageCount)
            assertFalse(runTempDir.exists())
        }
    }

    @Test
    fun flushesPartialBatchOnStopAndResumesFromNextPage() = runBlocking {
        withTempPdfAndDir { pdfFile, runTempDir ->
            val assetId = "resumable-25"
            var book = BookEntity.create(
                assetId = assetId,
                assetGuid = assetId,
                title = "Resumable PDF",
                contentType = BookEntity.CONTENT_TYPE_PDF,
            ).copy(path = pdfFile.absolutePath)
            val storedPages = linkedMapOf<Int, PdfPageEntity>()
            val batches = mutableListOf<BatchCall>()
            val secondRunExtracted = mutableListOf<Int>()
            var stopNow = false

            val bookDao = mockk<BookDao>()
            val pdfPageDao = mockk<PdfPageDao>()
            coEvery { bookDao.getByAssetId(assetId) } answers { book }
            coEvery {
                bookDao.updateTextExtractionState(assetId, any(), any(), any())
            } answers {
                book = book.copy(textExtractionStatus = secondArg(), extractedPageCount = thirdArg())
                1
            }
            coEvery { pdfPageDao.bookExistsCount(assetId) } returns 1
            coEvery { pdfPageDao.getMaxPageIndex(assetId) } answers { storedPages.keys.maxOrNull() }
            coEvery { pdfPageDao.getNonEmptyPageCount(assetId) } answers {
                storedPages.values.count { it.text.isNotBlank() }
            }
            coEvery {
                pdfPageDao.upsertBatchAndUpdateProgress(assetId, any(), any(), any(), any())
            } answers {
                val pages = secondArg<List<PdfPageEntity>>()
                val status = thirdArg<Int>()
                val count = arg<Int>(3)
                batches.add(BatchCall(assetId, pages, status, count))
                pages.forEach { storedPages[it.pageIndex] = it }
                book = book.copy(textExtractionStatus = status, extractedPageCount = count)
                true
            }

            val firstSession = FakeSession(
                pageCount = 25,
                textProvider = { idx -> "Page text $idx" },
                onExtract = { idx -> if (idx == 13) stopNow = true },
            )
            val firstExtractor = object : PdfTextExtractor {
                override fun open(pdfFile: File, tempDir: File): OpenPdfResult = OpenPdfResult.Opened(firstSession)
            }
            val runner1 = PdfTextExtractionRunner(
                bookDao = bookDao,
                pdfPageDao = pdfPageDao,
                pdfTextExtractor = firstExtractor,
                batchSize = 10,
                debugLogger = {},
            )

            val firstOutcome = runner1.run(
                assetId = assetId,
                runTempDir = runTempDir,
                resolvePdfFile = { File(it) },
                isStopped = { stopNow },
            )

            assertEquals(PdfTextExtractionRunner.Outcome.Interrupted(14), firstOutcome)
            assertEquals(2, batches.size)
            assertEquals((0..9).toList(), batches[0].pages.map { it.pageIndex })
            assertEquals((10..13).toList(), batches[1].pages.map { it.pageIndex })
            assertEquals(PdfExtractionState.IN_PROGRESS, batches[1].status)
            assertEquals(14, batches[1].extractedPageCount)
            assertFalse(runTempDir.exists())

            val runTempDir2 = File(runTempDir.parentFile, "run_temp_2").apply { mkdirs() }
            val secondSession = FakeSession(
                pageCount = 25,
                textProvider = { idx -> "Page text $idx" },
                onExtract = { idx -> secondRunExtracted.add(idx) },
            )
            val secondExtractor = object : PdfTextExtractor {
                override fun open(pdfFile: File, tempDir: File): OpenPdfResult = OpenPdfResult.Opened(secondSession)
            }
            val runner2 = PdfTextExtractionRunner(
                bookDao = bookDao,
                pdfPageDao = pdfPageDao,
                pdfTextExtractor = secondExtractor,
                batchSize = 10,
                debugLogger = {},
            )

            val secondOutcome = runner2.run(
                assetId = assetId,
                runTempDir = runTempDir2,
                resolvePdfFile = { File(it) },
                isStopped = { false },
            )

            assertEquals(PdfTextExtractionRunner.Outcome.Completed(PdfExtractionState.COMPLETE, 11), secondOutcome)
            assertEquals((14..24).toList(), secondRunExtracted)
            assertEquals(25, storedPages.size)
            assertEquals(PdfExtractionState.COMPLETE, book.textExtractionStatus)
            assertEquals(25, book.extractedPageCount)
            assertFalse(runTempDir2.exists())
        }
    }

    @Test
    fun reopensPdfSessionAtConfiguredPageInterval() = runBlocking {
        withTempPdfAndDir { pdfFile, runTempDir ->
            val assetId = "reopen-25"
            var book = BookEntity.create(
                assetId = assetId,
                assetGuid = assetId,
                title = "Large PDF",
                contentType = BookEntity.CONTENT_TYPE_PDF,
            ).copy(path = pdfFile.absolutePath)
            val openedSessions = mutableListOf<FakeSession>()

            val bookDao = mockk<BookDao>()
            val pdfPageDao = mockk<PdfPageDao>()
            coEvery { bookDao.getByAssetId(assetId) } answers { book }
            coEvery {
                bookDao.updateTextExtractionState(assetId, any(), any(), any())
            } answers {
                book = book.copy(textExtractionStatus = secondArg(), extractedPageCount = thirdArg())
                1
            }
            coEvery { pdfPageDao.bookExistsCount(assetId) } returns 1
            coEvery { pdfPageDao.getMaxPageIndex(assetId) } returns null
            coEvery { pdfPageDao.getNonEmptyPageCount(assetId) } returns 0
            coEvery {
                pdfPageDao.upsertBatchAndUpdateProgress(assetId, any(), any(), any(), any())
            } answers {
                book = book.copy(textExtractionStatus = thirdArg(), extractedPageCount = arg(3))
                true
            }

            val extractor = object : PdfTextExtractor {
                override fun open(pdfFile: File, tempDir: File): OpenPdfResult {
                    val session = FakeSession(pageCount = 25, textProvider = { idx -> "Text $idx" })
                    openedSessions.add(session)
                    return OpenPdfResult.Opened(session)
                }
            }

            val runner = PdfTextExtractionRunner(
                bookDao = bookDao,
                pdfPageDao = pdfPageDao,
                pdfTextExtractor = extractor,
                batchSize = 10,
                reopenIntervalPages = 10,
                debugLogger = {},
            )

            val outcome = runner.run(
                assetId = assetId,
                runTempDir = runTempDir,
                resolvePdfFile = { File(it) },
                isStopped = { false },
            )

            assertEquals(PdfTextExtractionRunner.Outcome.Completed(PdfExtractionState.COMPLETE, 25), outcome)
            assertEquals(3, openedSessions.size)
            assertTrue(openedSessions.all { it.closed })
            assertFalse(runTempDir.exists())
        }
    }

    @Test
    fun marksEncryptedOrCorruptedPdfAsFailedWithoutCrashing() = runBlocking {
        withTempPdfAndDir { pdfFile, runTempDir ->
            val assetId = "encrypted-1"
            var book = BookEntity.create(
                assetId = assetId,
                assetGuid = assetId,
                title = "Locked PDF",
                contentType = BookEntity.CONTENT_TYPE_PDF,
            ).copy(path = pdfFile.absolutePath)
            val stateUpdates = mutableListOf<StateCall>()

            val bookDao = mockk<BookDao>()
            val pdfPageDao = mockk<PdfPageDao>()
            coEvery { bookDao.getByAssetId(assetId) } answers { book }
            coEvery {
                bookDao.updateTextExtractionState(assetId, any(), any(), any())
            } answers {
                val status = secondArg<Int>()
                val count = thirdArg<Int>()
                stateUpdates.add(StateCall(assetId, status, count))
                book = book.copy(textExtractionStatus = status, extractedPageCount = count)
                1
            }
            coEvery { pdfPageDao.bookExistsCount(assetId) } returns 1
            coEvery { pdfPageDao.getMaxPageIndex(assetId) } returns null

            val extractor = object : PdfTextExtractor {
                override fun open(pdfFile: File, tempDir: File): OpenPdfResult =
                    OpenPdfResult.Failed("Password-protected PDF")
            }

            val runner = PdfTextExtractionRunner(
                bookDao = bookDao,
                pdfPageDao = pdfPageDao,
                pdfTextExtractor = extractor,
                debugLogger = {},
            )

            val outcome = runner.run(
                assetId = assetId,
                runTempDir = runTempDir,
                resolvePdfFile = { File(it) },
                isStopped = { false },
            )

            assertEquals(PdfTextExtractionRunner.Outcome.Completed(PdfExtractionState.FAILED, 0), outcome)
            assertEquals(listOf(StateCall(assetId, PdfExtractionState.FAILED, 0)), stateUpdates)
            assertEquals(PdfExtractionState.FAILED, book.textExtractionStatus)
            assertFalse(runTempDir.exists())
        }
    }
}
