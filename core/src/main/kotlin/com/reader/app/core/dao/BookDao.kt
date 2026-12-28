package com.reader.app.core.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.reader.app.core.model.BookEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(book: BookEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(books: List<BookEntity>): List<Long>

    @Update
    suspend fun update(book: BookEntity): Int

    @Update
    suspend fun updateAll(books: List<BookEntity>): Int

    @Query("DELETE FROM books WHERE asset_id = :assetId")
    suspend fun deleteByAssetId(assetId: String): Int

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun getById(id: Long): BookEntity?

    @Query("SELECT * FROM books WHERE asset_id = :assetId")
    suspend fun getByAssetId(assetId: String): BookEntity?

    @Query("SELECT * FROM books WHERE asset_guid = :assetGuid")
    suspend fun getByAssetGuid(assetGuid: String): BookEntity?

    @Query("SELECT * FROM books ORDER BY sort_title ASC")
    fun getAllSortedByTitle(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books ORDER BY sort_author ASC, sort_title ASC")
    fun getAllSortedByAuthor(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books ORDER BY last_engaged_date DESC")
    fun getAllSortedByRecent(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE content_type = :contentType ORDER BY sort_title ASC")
    fun getByContentType(contentType: Int): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE is_finished = 1 ORDER BY date_finished DESC")
    fun getFinishedBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE reading_progress > 0 AND reading_progress < 1 AND is_finished = 0 ORDER BY last_engaged_date DESC")
    fun getInProgressBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE series_id = :seriesId ORDER BY sequence_number ASC")
    fun getBooksInSeries(seriesId: String): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE author LIKE :authorPattern ORDER BY sort_title ASC")
    fun getBooksByAuthor(authorPattern: String): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE genre LIKE :genrePattern ORDER BY sort_title ASC")
    fun getBooksByGenre(genrePattern: String): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE title LIKE :searchPattern OR author LIKE :searchPattern OR genre LIKE :searchPattern OR series_id LIKE :searchPattern OR sequence_display_name LIKE :searchPattern OR epub_id LIKE :searchPattern ORDER BY last_engaged_date DESC")
    fun searchBooks(searchPattern: String): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE path != '' ORDER BY sort_title ASC")
    fun getDownloadedBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE asset_id IN (:assetIds)")
    suspend fun getByAssetIds(assetIds: List<String>): List<BookEntity>

    @Query("SELECT COUNT(*) FROM books")
    suspend fun getTotalCount(): Int

    @Query("SELECT COUNT(*) FROM books WHERE is_finished = 1")
    suspend fun getFinishedCount(): Int

    @Query("SELECT COUNT(*) FROM books WHERE content_type = :contentType")
    suspend fun getCountByContentType(contentType: Int): Int

    @Query("SELECT DISTINCT series_id FROM books WHERE series_id != '' ORDER BY series_id ASC")
    suspend fun getAllSeriesIds(): List<String>

    @Query("SELECT DISTINCT author FROM books WHERE author != '' ORDER BY sort_author ASC")
    suspend fun getAllAuthors(): List<String>

    @Query("SELECT DISTINCT genre FROM books WHERE genre != '' ORDER BY genre ASC")
    suspend fun getAllGenres(): List<String>

    @Query(
        "UPDATE books SET reading_progress = :progress, " +
            "high_watermark_progress = MAX(high_watermark_progress, :progress), " +
            "last_engaged_date = :timestamp WHERE asset_id = :assetId"
    )
    suspend fun updateReadingProgress(assetId: String, progress: Float, timestamp: Long): Int

    @Query(
        "UPDATE books SET is_finished = 1, date_finished = :timestamp, " +
            "reading_progress = 1.0, high_watermark_progress = 1.0 WHERE asset_id = :assetId"
    )
    suspend fun markAsFinished(assetId: String, timestamp: Long): Int

    @Query("UPDATE books SET rating = :rating, modification_date = :timestamp WHERE asset_id = :assetId")
    suspend fun updateRating(assetId: String, rating: Int, timestamp: Long): Int

    @Query(
        "UPDATE books SET text_extraction_status = :status, " +
            "extracted_page_count = :extractedPageCount, " +
            "modification_date = :timestamp WHERE asset_id = :assetId",
    )
    suspend fun updateTextExtractionState(
        assetId: String,
        status: Int,
        extractedPageCount: Int,
        timestamp: Long,
    ): Int

    @Query("SELECT * FROM books ORDER BY RANDOM() LIMIT :limit")
    suspend fun getRandomBooks(limit: Int): List<BookEntity>
}
