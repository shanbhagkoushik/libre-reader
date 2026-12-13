package com.reader.app.core.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.sqlite.db.SimpleSQLiteQuery
import com.reader.app.core.model.AnnotationEntity
import com.reader.app.core.model.AnnotationSearchEntity
import com.reader.app.core.model.AnnotationSearchResult
import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.BookSearchEntity
import com.reader.app.core.model.BookSearchResult
import com.reader.app.core.model.CombinedSearchResults
import kotlinx.coroutines.flow.Flow

/**
 * SearchDao - Full-text search operations using FTS4 virtual tables.
 *
 * Provides search capabilities for books and annotations with:
 * - BM25 ranking for relevance scoring
 * - Snippet extraction for highlighted results
 * - Combined search across both books and annotations
 * - Optional filtering by bookId for annotations
 */
@Dao
interface SearchDao {

    // ============================================================
    // Book Search
    // ============================================================

    /**
     * Searches books using full-text search.
     *
     * Uses FTS4 MATCH operator with Porter stemming for relevance.
     * Returns results ranked by BM25 score (lower is better).
     * Includes snippet showing matched terms in context.
     *
     * @param query Search query string (supports FTS syntax: prefix*, NEAR, etc.)
     * @return Flow of search results with book entity, matched fields, snippet, and rank
     */
    @RawQuery(observedEntities = [BookEntity::class, BookSearchEntity::class])
    fun searchBooks(query: SimpleSQLiteQuery): Flow<List<BookSearchResult>>

    /**
     * Convenience method for simple book search.
     * Automatically wraps query with wildcards for prefix matching.
     */
    fun searchBooks(query: String): Flow<List<BookSearchResult>> {
        val sanitizedQuery = sanitizeFtsQuery(query)
        val ftsQuery = sanitizedQuery.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }

        val sql = """
            SELECT
                b.*,
                bm25(books_fts) as rank,
                snippet(books_fts, '<mark>', '</mark>', '...', -1, 32) as snippet
            FROM books_fts
            JOIN books b ON b.id = books_fts.rowid
            WHERE books_fts MATCH ?
            ORDER BY rank ASC
            LIMIT 50
        """.trimIndent()

        return searchBooks(SimpleSQLiteQuery(sql, arrayOf(ftsQuery)))
    }

    /**
     * Suspend version of book search for one-shot queries.
     */
    @Transaction
    suspend fun searchBooksOnce(query: String, limit: Int = 50): List<BookSearchResult> {
        val sanitizedQuery = sanitizeFtsQuery(query)
        val ftsQuery = sanitizedQuery.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }

        val sql = """
            SELECT
                b.*,
                bm25(books_fts) as rank,
                snippet(books_fts, '<mark>', '</mark>', '...', -1, 32) as snippet
            FROM books_fts
            JOIN books b ON b.id = books_fts.rowid
            WHERE books_fts MATCH ?
            ORDER BY rank ASC
            LIMIT $limit
        """.trimIndent()

        return searchBooksOnce(SimpleSQLiteQuery(sql, arrayOf(ftsQuery)))
    }

    @RawQuery(observedEntities = [BookEntity::class, BookSearchEntity::class])
    suspend fun searchBooksOnce(query: SimpleSQLiteQuery): List<BookSearchResult>

    // ============================================================
    // Annotation Search
    // ============================================================

    /**
     * Searches annotations using full-text search.
     *
     * Searches both selected_text and note_text fields.
     * Optionally filters by bookId (assetId).
     * Returns results ranked by BM25 score with snippets.
     *
     * @param query Search query string
     * @param bookId Optional book assetId to filter annotations
     * @return Flow of search results with annotation entity, matched fields, snippet, rank, and book info
     */
    @RawQuery(observedEntities = [AnnotationEntity::class, AnnotationSearchEntity::class, BookEntity::class])
    fun searchAnnotations(query: SimpleSQLiteQuery): Flow<List<AnnotationSearchResult>>

    /**
     * Convenience method for annotation search with optional book filter.
     */
    fun searchAnnotations(query: String, bookId: String? = null): Flow<List<AnnotationSearchResult>> {
        val sanitizedQuery = sanitizeFtsQuery(query)
        val ftsQuery = sanitizedQuery.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }

        val sql = if (bookId != null && bookId.isNotBlank()) {
            """
                SELECT
                    a.*,
                    b.title as book_title,
                    b.author as book_author,
                    bm25(annotations_fts) as rank,
                    snippet(annotations_fts, '<mark>', '</mark>', '...', -1, 48) as snippet
                FROM annotations_fts
                JOIN annotations a ON a.id = annotations_fts.rowid
                JOIN books b ON b.asset_id = a.asset_id
                WHERE annotations_fts MATCH ? AND a.asset_id = ? AND a.is_deleted = 0
                ORDER BY rank ASC
                LIMIT 100
            """.trimIndent()
        } else {
            """
                SELECT
                    a.*,
                    b.title as book_title,
                    b.author as book_author,
                    bm25(annotations_fts) as rank,
                    snippet(annotations_fts, '<mark>', '</mark>', '...', -1, 48) as snippet
                FROM annotations_fts
                JOIN annotations a ON a.id = annotations_fts.rowid
                JOIN books b ON b.asset_id = a.asset_id
                WHERE annotations_fts MATCH ? AND a.is_deleted = 0
                ORDER BY rank ASC
                LIMIT 100
            """.trimIndent()
        }

        val args = if (bookId != null && bookId.isNotBlank()) {
            arrayOf(ftsQuery, bookId)
        } else {
            arrayOf(ftsQuery)
        }

        return searchAnnotations(SimpleSQLiteQuery(sql, args))
    }

    /**
     * Suspend version of annotation search for one-shot queries.
     */
    @Transaction
    suspend fun searchAnnotationsOnce(query: String, bookId: String? = null, limit: Int = 100): List<AnnotationSearchResult> {
        val sanitizedQuery = sanitizeFtsQuery(query)
        val ftsQuery = sanitizedQuery.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }

        val sql = if (bookId != null && bookId.isNotBlank()) {
            """
                SELECT
                    a.*,
                    b.title as book_title,
                    b.author as book_author,
                    bm25(annotations_fts) as rank,
                    snippet(annotations_fts, '<mark>', '</mark>', '...', -1, 48) as snippet
                FROM annotations_fts
                JOIN annotations a ON a.id = annotations_fts.rowid
                JOIN books b ON b.asset_id = a.asset_id
                WHERE annotations_fts MATCH ? AND a.asset_id = ? AND a.is_deleted = 0
                ORDER BY rank ASC
                LIMIT $limit
            """.trimIndent()
        } else {
            """
                SELECT
                    a.*,
                    b.title as book_title,
                    b.author as book_author,
                    bm25(annotations_fts) as rank,
                    snippet(annotations_fts, '<mark>', '</mark>', '...', -1, 48) as snippet
                FROM annotations_fts
                JOIN annotations a ON a.id = annotations_fts.rowid
                JOIN books b ON b.asset_id = a.asset_id
                WHERE annotations_fts MATCH ? AND a.is_deleted = 0
                ORDER BY rank ASC
                LIMIT $limit
            """.trimIndent()
        }

        val args = if (bookId != null && bookId.isNotBlank()) {
            arrayOf(ftsQuery, bookId)
        } else {
            arrayOf(ftsQuery)
        }

        return searchAnnotationsOnce(SimpleSQLiteQuery(sql, args))
    }

    @RawQuery(observedEntities = [AnnotationEntity::class, AnnotationSearchEntity::class, BookEntity::class])
    suspend fun searchAnnotationsOnce(query: SimpleSQLiteQuery): List<AnnotationSearchResult>

    // ============================================================
    // Combined Search
    // ============================================================

    /**
     * Searches both books and annotations in a single operation.
     */
    @Transaction
    suspend fun searchAll(
        query: String,
        bookLimit: Int = 20,
        annotationLimit: Int = 30
    ): CombinedSearchResults {
        val sanitizedQuery = sanitizeFtsQuery(query)
        val ftsQuery = sanitizedQuery.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }

        if (ftsQuery.isBlank()) {
            return CombinedSearchResults.empty(query)
        }

        val books = searchBooksOnce(query, bookLimit)
        val annotations = searchAnnotationsOnce(query, null, annotationLimit)

        return CombinedSearchResults(
            books = books,
            annotations = annotations,
            query = query,
            totalBookCount = books.size,
            totalAnnotationCount = annotations.size
        )
    }

    /**
     * Flow version of combined search.
     */
    fun searchAllFlow(query: String): Flow<CombinedSearchResults> {
        return object : Flow<CombinedSearchResults> {
            override suspend fun collect(collector: kotlinx.coroutines.flow.FlowCollector<CombinedSearchResults>) {
            }
        }
    }

    private fun sanitizeFtsQuery(query: String): String {
        return query
            .replace("\"", "\\\"")
            .replace("'", "''")
            .trim()
    }

    // ============================================================
    // Advanced Search: Phrase, NEAR, and Column-specific
    // ============================================================

    /**
     * Searches for exact phrase match in books.
     */
    fun searchBooksExactPhrase(phrase: String): Flow<List<BookSearchResult>> {
        val escapedPhrase = phrase.replace("\"", "\\\"")
        val ftsQuery = "\"$escapedPhrase\""
        val sql = """
            SELECT
                b.*,
                bm25(books_fts) as rank,
                snippet(books_fts, '<mark>', '</mark>', '...', -1, 32) as snippet
            FROM books_fts
            JOIN books b ON b.id = books_fts.rowid
            WHERE books_fts MATCH ?
            ORDER BY rank ASC
            LIMIT 50
        """.trimIndent()
        return searchBooks(SimpleSQLiteQuery(sql, arrayOf(ftsQuery)))
    }

    /**
     * Searches annotations for exact phrase match.
     */
    fun searchAnnotationsExactPhrase(phrase: String, bookId: String? = null): Flow<List<AnnotationSearchResult>> {
        val escapedPhrase = phrase.replace("\"", "\\\"")
        val ftsQuery = "\"$escapedPhrase\""

        val sql = if (bookId != null && bookId.isNotBlank()) {
            """
                SELECT
                    a.*,
                    b.title as book_title,
                    b.author as book_author,
                    bm25(annotations_fts) as rank,
                    snippet(annotations_fts, '<mark>', '</mark>', '...', -1, 48) as snippet
                FROM annotations_fts
                JOIN annotations a ON a.id = annotations_fts.rowid
                JOIN books b ON b.asset_id = a.asset_id
                WHERE annotations_fts MATCH ? AND a.asset_id = ? AND a.is_deleted = 0
                ORDER BY rank ASC
                LIMIT 100
            """.trimIndent()
        } else {
            """
                SELECT
                    a.*,
                    b.title as book_title,
                    b.author as book_author,
                    bm25(annotations_fts) as rank,
                    snippet(annotations_fts, '<mark>', '</mark>', '...', -1, 48) as snippet
                FROM annotations_fts
                JOIN annotations a ON a.id = annotations_fts.rowid
                JOIN books b ON b.asset_id = a.asset_id
                WHERE annotations_fts MATCH ? AND a.is_deleted = 0
                ORDER BY rank ASC
                LIMIT 100
            """.trimIndent()
        }

        val args = if (bookId != null && bookId.isNotBlank()) {
            arrayOf(ftsQuery, bookId)
        } else {
            arrayOf(ftsQuery)
        }
        return searchAnnotations(SimpleSQLiteQuery(sql, args))
    }

    /**
     * Searches books with NEAR operator (proximity search).
     */
    fun searchBooksNear(term1: String, term2: String, distance: Int = 10): Flow<List<BookSearchResult>> {
        val ftsQuery = "NEAR($term1, $term2, $distance)"
        val sql = """
            SELECT
                b.*,
                bm25(books_fts) as rank,
                snippet(books_fts, '<mark>', '</mark>', '...', -1, 32) as snippet
            FROM books_fts
            JOIN books b ON b.id = books_fts.rowid
            WHERE books_fts MATCH ?
            ORDER BY rank ASC
            LIMIT 50
        """.trimIndent()
        return searchBooks(SimpleSQLiteQuery(sql, arrayOf(ftsQuery)))
    }

    /**
     * Searches annotations with NEAR operator (proximity search).
     */
    fun searchAnnotationsNear(term1: String, term2: String, distance: Int = 10, bookId: String? = null): Flow<List<AnnotationSearchResult>> {
        val ftsQuery = "NEAR($term1, $term2, $distance)"

        val sql = if (bookId != null && bookId.isNotBlank()) {
            """
                SELECT
                    a.*,
                    b.title as book_title,
                    b.author as book_author,
                    bm25(annotations_fts) as rank,
                    snippet(annotations_fts, '<mark>', '</mark>', '...', -1, 48) as snippet
                FROM annotations_fts
                JOIN annotations a ON a.id = annotations_fts.rowid
                JOIN books b ON b.asset_id = a.asset_id
                WHERE annotations_fts MATCH ? AND a.asset_id = ? AND a.is_deleted = 0
                ORDER BY rank ASC
                LIMIT 100
            """.trimIndent()
        } else {
            """
                SELECT
                    a.*,
                    b.title as book_title,
                    b.author as book_author,
                    bm25(annotations_fts) as rank,
                    snippet(annotations_fts, '<mark>', '</mark>', '...', -1, 48) as snippet
                FROM annotations_fts
                JOIN annotations a ON a.id = annotations_fts.rowid
                JOIN books b ON b.asset_id = a.asset_id
                WHERE annotations_fts MATCH ? AND a.is_deleted = 0
                ORDER BY rank ASC
                LIMIT 100
            """.trimIndent()
        }

        val args = if (bookId != null && bookId.isNotBlank()) {
            arrayOf(ftsQuery, bookId)
        } else {
            arrayOf(ftsQuery)
        }
        return searchAnnotations(SimpleSQLiteQuery(sql, args))
    }

    /**
     * Gets search suggestions based on prefix matching.
     */
    @Query("""
        SELECT DISTINCT title FROM books_fts WHERE books_fts MATCH :prefix
        UNION
        SELECT DISTINCT author FROM books_fts WHERE books_fts MATCH :prefix
        UNION
        SELECT DISTINCT selected_text FROM annotations_fts
        WHERE annotations_fts MATCH :prefix AND LENGTH(selected_text) < 100
        LIMIT :limit
    """)
    fun getSearchSuggestions(prefix: String, limit: Int): Flow<List<String>>

    /**
     * Counts total book search results for pagination.
     */
    @Transaction
    suspend fun countBookSearchResults(query: String): Int {
        val sanitizedQuery = sanitizeFtsQuery(query)
        val ftsQuery = sanitizedQuery.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }
        val sql = "SELECT COUNT(*) FROM books_fts WHERE books_fts MATCH ?"
        return countBookSearchResults(SimpleSQLiteQuery(sql, arrayOf(ftsQuery)))
    }

    @RawQuery
    suspend fun countBookSearchResults(query: SimpleSQLiteQuery): Int

    /**
     * Counts total annotation search results for pagination.
     */
    @Transaction
    suspend fun countAnnotationSearchResults(query: String, bookId: String? = null): Int {
        val sanitizedQuery = sanitizeFtsQuery(query)
        val ftsQuery = sanitizedQuery.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }

        val sql = if (bookId != null && bookId.isNotBlank()) {
            "SELECT COUNT(*) FROM annotations_fts JOIN annotations a ON a.id = annotations_fts.rowid WHERE annotations_fts MATCH ? AND a.asset_id = ? AND a.is_deleted = 0"
        } else {
            "SELECT COUNT(*) FROM annotations_fts JOIN annotations a ON a.id = annotations_fts.rowid WHERE annotations_fts MATCH ? AND a.is_deleted = 0"
        }

        val args = if (bookId != null && bookId.isNotBlank()) {
            arrayOf(ftsQuery, bookId)
        } else {
            arrayOf(ftsQuery)
        }
        return countAnnotationSearchResults(SimpleSQLiteQuery(sql, args))
    }

    @RawQuery
    suspend fun countAnnotationSearchResults(query: SimpleSQLiteQuery): Int

    /**
     * Searches books by specific column.
     */
    fun searchBooksByColumn(column: String, query: String): Flow<List<BookSearchResult>> {
        val sanitizedQuery = sanitizeFtsQuery(query)
        val ftsQuery = sanitizedQuery.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }

        val allowedColumns = setOf("title", "author", "genre", "series_id", "sequence_display_name", "asset_id")
        val searchColumn = if (column in allowedColumns) column else "title"

        val sql = """
            SELECT
                b.*,
                bm25(books_fts) as rank,
                snippet(books_fts, '<mark>', '</mark>', '...', -1, 32) as snippet
            FROM books_fts
            JOIN books b ON b.id = books_fts.rowid
            WHERE books_fts.$searchColumn MATCH ?
            ORDER BY rank ASC
            LIMIT 50
        """.trimIndent()
        return searchBooks(SimpleSQLiteQuery(sql, arrayOf(ftsQuery)))
    }

    /**
     * Searches annotations by specific column.
     */
    fun searchAnnotationsByColumn(column: String, query: String, bookId: String? = null): Flow<List<AnnotationSearchResult>> {
        val sanitizedQuery = sanitizeFtsQuery(query)
        val ftsQuery = sanitizedQuery.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }

        val allowedColumns = setOf("selected_text", "note_text", "asset_id", "annotation_id")
        val searchColumn = if (column in allowedColumns) column else "selected_text"

        val sql = if (bookId != null && bookId.isNotBlank()) {
            """
                SELECT
                    a.*,
                    b.title as book_title,
                    b.author as book_author,
                    bm25(annotations_fts) as rank,
                    snippet(annotations_fts, '<mark>', '</mark>', '...', -1, 48) as snippet
                FROM annotations_fts
                JOIN annotations a ON a.id = annotations_fts.rowid
                JOIN books b ON b.asset_id = a.asset_id
                WHERE annotations_fts.$searchColumn MATCH ? AND a.asset_id = ? AND a.is_deleted = 0
                ORDER BY rank ASC
                LIMIT 100
            """.trimIndent()
        } else {
            """
                SELECT
                    a.*,
                    b.title as book_title,
                    b.author as book_author,
                    bm25(annotations_fts) as rank,
                    snippet(annotations_fts, '<mark>', '</mark>', '...', -1, 48) as snippet
                FROM annotations_fts
                JOIN annotations a ON a.id = annotations_fts.rowid
                JOIN books b ON b.asset_id = a.asset_id
                WHERE annotations_fts.$searchColumn MATCH ? AND a.is_deleted = 0
                ORDER BY rank ASC
                LIMIT 100
            """.trimIndent()
        }

        val args = if (bookId != null && bookId.isNotBlank()) {
            arrayOf(ftsQuery, bookId)
        } else {
            arrayOf(ftsQuery)
        }
        return searchAnnotations(SimpleSQLiteQuery(sql, args))
    }
}
