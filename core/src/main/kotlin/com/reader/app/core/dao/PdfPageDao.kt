package com.reader.app.core.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.reader.app.core.model.PdfPageEntity
import com.reader.app.core.model.PdfPageSearchMatch
import kotlinx.coroutines.flow.Flow

data class PdfIndexProgress(val status: Int, val indexedPages: Int, val total: Int)

@Dao
interface PdfPageDao {
    @Query(
        "SELECT text_extraction_status AS status, extracted_page_count AS indexedPages, " +
            "page_count AS total FROM books WHERE asset_id = :assetId",
    )
    fun observeIndexProgress(assetId: String): Flow<PdfIndexProgress>

    @Upsert
    suspend fun upsertPages(pages: List<PdfPageEntity>)

    @Update
    suspend fun updatePages(pages: List<PdfPageEntity>)

    @Query("SELECT id FROM pdf_pages WHERE asset_id = :assetId AND page_index = :pageIndex LIMIT 1")
    suspend fun findPageId(assetId: String, pageIndex: Int): Long?

    @Query("SELECT MAX(page_index) FROM pdf_pages WHERE asset_id = :assetId")
    suspend fun getMaxPageIndex(assetId: String): Int?

    @Query("SELECT COUNT(*) FROM pdf_pages WHERE asset_id = :assetId")
    suspend fun getPageCount(assetId: String): Int

    @Query("SELECT COUNT(*) FROM pdf_pages WHERE asset_id = :assetId AND TRIM(text) != ''")
    suspend fun getNonEmptyPageCount(assetId: String): Int

    @Query("SELECT * FROM pdf_pages WHERE asset_id = :assetId AND page_index = :pageIndex LIMIT 1")
    suspend fun getPage(assetId: String, pageIndex: Int): PdfPageEntity?

    @Query("SELECT * FROM pdf_pages WHERE asset_id = :assetId ORDER BY page_index ASC")
    suspend fun getPagesForBook(assetId: String): List<PdfPageEntity>

    @Query("SELECT COUNT(*) FROM books WHERE asset_id = :assetId")
    suspend fun bookExistsCount(assetId: String): Int

    @Query(
        "UPDATE books SET text_extraction_status = :status, " +
            "extracted_page_count = :extractedPageCount, " +
            "modification_date = :timestamp WHERE asset_id = :assetId",
    )
    suspend fun updateBookExtractionProgress(
        assetId: String,
        status: Int,
        extractedPageCount: Int,
        timestamp: Long,
    ): Int

    /**
     * Atomically upserts a batch of extracted pages and updates the parent book's
     * extraction status and `extracted_page_count` inside a single Room transaction.
     *
     * Resolves any existing row `id` for `(asset_id, page_index)` before calling `@Upsert`
     * so updates hit the existing primary key without relying on SQLite `ON CONFLICT` targets.
     * Returns `false` if the parent book no longer exists (e.g. deleted mid-run).
     */
    @Transaction
    suspend fun upsertBatchAndUpdateProgress(
        assetId: String,
        pages: List<PdfPageEntity>,
        status: Int,
        extractedPageCount: Int,
        timestamp: Long = System.currentTimeMillis(),
    ): Boolean {
        if (bookExistsCount(assetId) == 0) return false
        if (pages.isNotEmpty()) {
            val deduplicated = pages.associateBy { it.pageIndex }.values
            val toInsert = ArrayList<PdfPageEntity>(deduplicated.size)
            val toUpdate = ArrayList<PdfPageEntity>()
            for (page in deduplicated) {
                val existingId = findPageId(assetId, page.pageIndex)
                if (existingId != null && existingId > 0L) {
                    toUpdate.add(page.copy(id = existingId, assetId = assetId))
                } else {
                    toInsert.add(page.copy(id = 0L, assetId = assetId))
                }
            }
            if (toInsert.isNotEmpty()) {
                upsertPages(toInsert)
            }
            if (toUpdate.isNotEmpty()) {
                updatePages(toUpdate)
            }
        }
        updateBookExtractionProgress(assetId, status, extractedPageCount, timestamp)
        return true
    }

    /**
     * Searches extracted text within a single PDF book by joining `pdf_pages_fts`
     * back to `pdf_pages` on `rowid` and filtering by `asset_id` on `pdf_pages`.
     */
    @Query(
        """
        SELECT p.id, p.asset_id, p.page_index, p.text,
               snippet(pdf_pages_fts, char(57344), char(57345), ' … ', 0, 32) AS snippet
        FROM pdf_pages_fts
        JOIN pdf_pages p ON p.id = pdf_pages_fts.rowid
        WHERE pdf_pages_fts MATCH :ftsQuery AND p.asset_id = :assetId
        ORDER BY p.page_index ASC
        LIMIT :limit
        """,
    )
    suspend fun searchInBook(
        assetId: String,
        ftsQuery: String,
        limit: Int = 50,
    ): List<PdfPageSearchMatch>

    /**
     * Searches extracted text across all PDF books by joining `pdf_pages_fts` back to `pdf_pages`.
     */
    @Query(
        """
        SELECT p.id, p.asset_id, p.page_index, p.text,
               snippet(pdf_pages_fts, '<mark>', '</mark>', '...', 0, 32) AS snippet
        FROM pdf_pages_fts
        JOIN pdf_pages p ON p.id = pdf_pages_fts.rowid
        WHERE pdf_pages_fts MATCH :ftsQuery
        ORDER BY p.asset_id ASC, p.page_index ASC
        LIMIT :limit
        """,
    )
    suspend fun searchAllBooks(
        ftsQuery: String,
        limit: Int = 50,
    ): List<PdfPageSearchMatch>
}
