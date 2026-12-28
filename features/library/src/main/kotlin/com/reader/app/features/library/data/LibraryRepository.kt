package com.reader.app.features.library.data

import com.reader.app.features.library.model.ContentTypeFilter
import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.CollectionEntity
import com.reader.app.core.model.ReadingProgressEntity
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.model.CollectionDisplayModel
import com.reader.app.features.library.model.LibraryFilterState
import com.reader.app.features.library.model.SearchResult
import com.reader.app.features.library.model.SearchSuggestion
import com.reader.app.features.library.model.SeriesModel
import kotlinx.coroutines.flow.Flow
import com.reader.app.features.library.data.LibraryRepository

interface LibraryRepository {

    // Book operations
    fun getBooks(filterState: LibraryFilterState): Flow<List<BookDisplayModel>>

    suspend fun getBookByAssetId(assetId: String): BookDisplayModel?

    suspend fun getBooksByAssetIds(assetIds: List<String>): List<BookDisplayModel>

    suspend fun getTotalBookCount(filterState: LibraryFilterState): Int

    suspend fun getFilteredBookCount(filterState: LibraryFilterState): Int

    suspend fun updateReadingProgress(assetId: String, progress: Float): Int

    suspend fun markAsFinished(assetId: String): Int

    suspend fun updateRating(assetId: String, rating: Int): Int

    suspend fun deleteBook(assetId: String): Int

    suspend fun addToCollection(assetId: String, collectionId: String): Long

    suspend fun removeFromCollection(assetId: String, collectionId: String): Int

    // Collection operations
    fun getAllCollections(): Flow<List<CollectionDisplayModel>>

    fun getUserCollections(): Flow<List<CollectionDisplayModel>>

    fun getSmartCollections(): Flow<List<CollectionDisplayModel>>

    fun getSystemCollections(): Flow<List<CollectionDisplayModel>>

    suspend fun getCollectionById(collectionId: String): CollectionDisplayModel?

    suspend fun getCollectionBooks(collectionId: String): Flow<List<BookDisplayModel>>

    suspend fun createCollection(action: CollectionAction): Long

    suspend fun updateCollection(collectionId: String, action: CollectionAction): Int

    suspend fun deleteCollection(collectionId: String): Int

    suspend fun reorderCollections(collectionIds: List<String>): Int

    // Series operations
    fun getAllSeries(): Flow<List<SeriesModel>>

    suspend fun getSeriesById(seriesId: String): SeriesModel?

    suspend fun getSeriesBooks(seriesId: String): Flow<List<BookDisplayModel>>

    suspend fun getAllSeriesIds(): List<String>

    // Search operations
    suspend fun searchBooks(
        query: String,
        contentTypeFilter: ContentTypeFilter?,
        readingStatusFilter: String?
    ): SearchResult

    suspend fun getRecentSearches(limit: Int): List<String>

    suspend fun saveRecentSearch(query: String)

    suspend fun clearRecentSearches()

    fun getSearchSuggestions(query: String): Flow<List<SearchSuggestion>>

    // Statistics
    suspend fun getTotalBooksCount(): Int

    suspend fun getFinishedBooksCount(): Int

    suspend fun getInProgressBooksCount(): Int

    suspend fun getBooksCountByContentType(contentType: Int): Int

    // Import/Export
    suspend fun importBooks(books: List<BookEntity>): List<Long>

    suspend fun exportBooks(): List<BookEntity>
}

/**
 * Collection action for create/update operations
 */
data class CollectionAction(
    val name: String,
    val description: String = "",
    val iconName: String = "",
    val queryPredicate: String = "",
    val type: Int = com.reader.app.core.model.CollectionEntity.TYPE_USER,
)
