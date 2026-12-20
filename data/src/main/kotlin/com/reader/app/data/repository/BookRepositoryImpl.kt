package com.reader.app.data.repository

import com.reader.app.core.dao.BookDao
import com.reader.app.core.model.BookEntity
import com.reader.app.data.pdf.PdfTextExtractionScheduler
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BookRepositoryImpl @Inject constructor(
    private val bookDao: BookDao,
    private val pdfTextExtractionScheduler: PdfTextExtractionScheduler,
) : BookRepository {

    override suspend fun insert(book: BookEntity): Long = bookDao.insert(book)

    override suspend fun insertAll(books: List<BookEntity>): List<Long> = bookDao.insertAll(books)

    override suspend fun update(book: BookEntity): Int = bookDao.update(book)

    override suspend fun deleteByAssetId(assetId: String): Int {
        pdfTextExtractionScheduler.cancel(assetId)
        return bookDao.deleteByAssetId(assetId)
    }

    override suspend fun getById(id: Long): BookEntity? = bookDao.getById(id)

    override suspend fun getByAssetId(assetId: String): BookEntity? = bookDao.getByAssetId(assetId)

    override suspend fun getByAssetGuid(assetGuid: String): BookEntity? = bookDao.getByAssetGuid(assetGuid)

    override fun getAllSortedByTitle(): Flow<List<BookEntity>> = bookDao.getAllSortedByTitle()

    override fun getAllSortedByAuthor(): Flow<List<BookEntity>> = bookDao.getAllSortedByAuthor()

    override fun getAllSortedByRecent(): Flow<List<BookEntity>> = bookDao.getAllSortedByRecent()

    override fun getByContentType(contentType: Int): Flow<List<BookEntity>> = bookDao.getByContentType(contentType)

    override fun getFinishedBooks(): Flow<List<BookEntity>> = bookDao.getFinishedBooks()

    override fun getInProgressBooks(): Flow<List<BookEntity>> = bookDao.getInProgressBooks()

    override fun getBooksInSeries(seriesId: String): Flow<List<BookEntity>> = bookDao.getBooksInSeries(seriesId)

    override fun searchBooks(query: String): Flow<List<BookEntity>> {
        val pattern = "%$query%"
        return bookDao.searchBooks(pattern)
    }

    override fun getDownloadedBooks(): Flow<List<BookEntity>> = bookDao.getDownloadedBooks()

    override suspend fun getTotalCount(): Int = bookDao.getTotalCount()

    override suspend fun getFinishedCount(): Int = bookDao.getFinishedCount()

    override suspend fun getCountByContentType(contentType: Int): Int = bookDao.getCountByContentType(contentType)

    override suspend fun getAllSeriesIds(): List<String> = bookDao.getAllSeriesIds()

    override suspend fun getAllAuthors(): List<String> = bookDao.getAllAuthors()

    override suspend fun getAllGenres(): List<String> = bookDao.getAllGenres()

    override suspend fun updateReadingProgress(assetId: String, progress: Float): Int {
        val timestamp = System.currentTimeMillis()
        return bookDao.updateReadingProgress(assetId, progress, timestamp)
    }

    override suspend fun markAsFinished(assetId: String): Int {
        val timestamp = System.currentTimeMillis()
        return bookDao.markAsFinished(assetId, timestamp)
    }

    override suspend fun updateRating(assetId: String, rating: Int): Int {
        val timestamp = System.currentTimeMillis()
        return bookDao.updateRating(assetId, rating, timestamp)
    }

    override suspend fun getRandomBooks(limit: Int): List<BookEntity> = bookDao.getRandomBooks(limit)
}
