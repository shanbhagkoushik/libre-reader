package com.reader.app.core.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.reader.app.core.database.AppDatabase
import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.PdfExtractionState
import com.reader.app.core.model.PdfPageEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfPageDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var bookDao: BookDao
    private lateinit var pdfPageDao: PdfPageDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
        bookDao = database.bookDao()
        pdfPageDao = database.pdfPageDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun upsertBatchStoresPagesAtomicallyIncludingEmptyPagesAndUpdatesBookProgress() = runTest {
        insertPdfBook("book-a", pageCount = 3)

        val batch = listOf(
            PdfPageEntity(assetId = "book-a", pageIndex = 0, text = "Chapter One Introduction to Thermodynamics"),
            PdfPageEntity(assetId = "book-a", pageIndex = 1, text = ""),
            PdfPageEntity(assetId = "book-a", pageIndex = 2, text = "Entropy always increases in isolated systems"),
        )
        val saved = pdfPageDao.upsertBatchAndUpdateProgress(
            assetId = "book-a",
            pages = batch,
            status = PdfExtractionState.COMPLETE,
            extractedPageCount = 3,
            timestamp = 5000L,
        )

        assertTrue(saved)
        assertEquals(3, pdfPageDao.getPageCount("book-a"))
        assertEquals(2, pdfPageDao.getNonEmptyPageCount("book-a"))
        assertEquals(2, pdfPageDao.getMaxPageIndex("book-a"))
        assertEquals("", pdfPageDao.getPage("book-a", 1)?.text)

        val updatedBook = bookDao.getByAssetId("book-a")
        assertNotNull(updatedBook)
        assertEquals(PdfExtractionState.COMPLETE, updatedBook?.textExtractionStatus)
        assertEquals(3, updatedBook?.extractedPageCount)
    }

    @Test
    fun reUpsertUpdatesExistingPageInPlaceAndRefreshesFtsIndex() = runTest {
        insertPdfBook("book-b", pageCount = 2)

        pdfPageDao.upsertBatchAndUpdateProgress(
            assetId = "book-b",
            pages = listOf(PdfPageEntity(assetId = "book-b", pageIndex = 0, text = "Original quantum mechanics draft")),
            status = PdfExtractionState.IN_PROGRESS,
            extractedPageCount = 1,
        )
        val firstRowId = pdfPageDao.getPage("book-b", 0)?.id

        pdfPageDao.upsertBatchAndUpdateProgress(
            assetId = "book-b",
            pages = listOf(PdfPageEntity(assetId = "book-b", pageIndex = 0, text = "Revised relativistic electrodynamics")),
            status = PdfExtractionState.COMPLETE,
            extractedPageCount = 1,
        )

        assertEquals(1, pdfPageDao.getPageCount("book-b"))
        assertEquals(firstRowId, pdfPageDao.getPage("book-b", 0)?.id)
        assertTrue("Stale FTS token must be removed on update", pdfPageDao.searchInBook("book-b", "quantum*").isEmpty())

        val matches = pdfPageDao.searchInBook("book-b", "relativistic*")
        assertEquals(1, matches.size)
        assertEquals(0, matches[0].pageIndex)
        assertTrue(matches[0].snippet.contains("\uE000relativistic\uE001"))
    }

    @Test
    fun typedSearchIsSafeAndMatchesInPageOrder() = runTest {
        insertPdfBook("pdf", pageCount = 3)
        pdfPageDao.upsertPages(
            listOf("red fox", "blue fox", "red foxes").mapIndexed { index, text ->
                PdfPageEntity(assetId = "pdf", pageIndex = index, text = text)
            },
        )
        val inputs = listOf("\"", "OR", "AND", "NOT", "NEAR/2", "()", "-fox", "fox*", "🔥", "x".repeat(10000))
        for (input in inputs) {
            // Ignored inputs are also exercised alongside a searchable term.
            pdfSearchQuery(input)?.let { pdfPageDao.searchInBook("pdf", it) }
            pdfPageDao.searchInBook("pdf", checkNotNull(pdfSearchQuery("red $input")))
        }
        val hits = pdfPageDao.searchInBook("pdf", checkNotNull(pdfSearchQuery("red fo")))
        assertEquals(listOf(0, 2), hits.map { it.pageIndex })
    }

    @Test
    fun quotesWordsAndPrefixesOnlyLastToken() {
        assertEquals(null, pdfSearchQuery("\" () 🔥 a*"))
        assertEquals("\"OR\" \"AND\" \"NOT\" \"NEAR2\" \"café*\"", pdfSearchQuery("OR AND NOT NEAR/2 -café*"))
        assertEquals("\"東京*\"", pdfSearchQuery("東\"京"))
    }

    @Test
    fun searchInBookJoinsByRowIdAndFiltersByAssetIdWhileCascadeDeleteCleansFts() = runTest {
        insertPdfBook("book-1", pageCount = 2)
        insertPdfBook("book-2", pageCount = 2)

        pdfPageDao.upsertBatchAndUpdateProgress(
            assetId = "book-1",
            pages = listOf(PdfPageEntity(assetId = "book-1", pageIndex = 4, text = " Fourier transform spectroscopy ")),
            status = PdfExtractionState.COMPLETE,
            extractedPageCount = 2,
        )
        pdfPageDao.upsertBatchAndUpdateProgress(
            assetId = "book-2",
            pages = listOf(PdfPageEntity(assetId = "book-2", pageIndex = 1, text = " Fourier series convergence ")),
            status = PdfExtractionState.COMPLETE,
            extractedPageCount = 2,
        )

        val book1Hits = pdfPageDao.searchInBook("book-1", "fourier*")
        assertEquals(1, book1Hits.size)
        assertEquals("book-1", book1Hits[0].assetId)
        assertEquals(4, book1Hits[0].pageIndex)

        assertEquals(2, pdfPageDao.searchAllBooks("fourier*").size)

        // Delete book-1 and verify cascade removes both pdf_pages and pdf_pages_fts tokens
        bookDao.deleteByAssetId("book-1")
        assertEquals(0, pdfPageDao.getPageCount("book-1"))
        assertTrue(pdfPageDao.searchInBook("book-1", "fourier*").isEmpty())
        assertEquals(1, pdfPageDao.searchAllBooks("fourier*").size)

        // Upserting for a deleted book returns false cleanly without FK crash
        val savedForDeleted = pdfPageDao.upsertBatchAndUpdateProgress(
            assetId = "book-1",
            pages = listOf(PdfPageEntity(assetId = "book-1", pageIndex = 0, text = "Orphan page")),
            status = PdfExtractionState.IN_PROGRESS,
            extractedPageCount = 1,
        )
        assertFalse(savedForDeleted)
    }

    @Test
    fun librarySearchUsesFts4AndAcceptsLiteralInput() = runTest {
        insertPdfBook("algebra", 1)
        val search = database.searchDao()
        assertEquals("algebra", search.searchBooksOnce("alg").single().book.assetId)
        assertTrue(search.searchBooksOnce("book").single().rank < 0)
        for (query in listOf("OR", "NEAR/2", "(", "word-", "NOT", "\"")) {
            search.searchBooksOnce(query)
            search.searchAnnotationsOnce(query)
        }
    }

    private suspend fun insertPdfBook(assetId: String, pageCount: Int) {
        bookDao.insert(
            BookEntity(
                assetId = assetId,
                assetGuid = assetId,
                title = "Book $assetId",
                sortTitle = "book $assetId",
                contentType = BookEntity.CONTENT_TYPE_PDF,
                pageCount = pageCount,
                path = "/tmp/$assetId.pdf",
            ),
        )
    }
}
