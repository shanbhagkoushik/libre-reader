package com.reader.app.data.repository

import com.reader.app.core.model.BookEntity
import kotlinx.coroutines.flow.Flow

interface BookRepository {

    suspend fun insert(book: BookEntity): Long

    suspend fun insertAll(books: List<BookEntity>): List<Long>

    suspend fun update(book: BookEntity): Int

    suspend fun deleteByAssetId(assetId: String): Int

    suspend fun getById(id: Long): BookEntity?

    suspend fun getByAssetId(assetId: String): BookEntity?

    suspend fun getByAssetGuid(assetGuid: String): BookEntity?

    fun getAllSortedByTitle(): Flow<List<BookEntity>>

    fun getAllSortedByAuthor(): Flow<List<BookEntity>>

    fun getAllSortedByRecent(): Flow<List<BookEntity>>

    fun getByContentType(contentType: Int): Flow<List<BookEntity>>

    fun getFinishedBooks(): Flow<List<BookEntity>>

    fun getInProgressBooks(): Flow<List<BookEntity>>

    fun getBooksInSeries(seriesId: String): Flow<List<BookEntity>>

    fun searchBooks(query: String): Flow<List<BookEntity>>

    fun getDownloadedBooks(): Flow<List<BookEntity>>

    suspend fun getTotalCount(): Int

    suspend fun getFinishedCount(): Int

    suspend fun getCountByContentType(contentType: Int): Int

    suspend fun getAllSeriesIds(): List<String>

    suspend fun getAllAuthors(): List<String>

    suspend fun getAllGenres(): List<String>

    suspend fun updateReadingProgress(assetId: String, progress: Float): Int

    suspend fun markAsFinished(assetId: String): Int

    suspend fun updateRating(assetId: String, rating: Int): Int

    suspend fun getRandomBooks(limit: Int): List<BookEntity>
}