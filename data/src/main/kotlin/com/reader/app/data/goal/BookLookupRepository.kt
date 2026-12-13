package com.reader.app.data.goal

import com.reader.app.core.model.BookEntity
import kotlinx.coroutines.flow.Flow

/**
 * Minimal interface for looking up book details by assetId
 * Used by GoalManager to populate book info in GoalProgress
 * Avoids circular dependency between data and features:library modules
 */
interface BookLookupRepository {

    /**
     * Gets a book by its assetId
     */
    suspend fun getBookByAssetId(assetId: String): BookEntity?

    /**
     * Gets multiple books by their assetIds
     */
    suspend fun getBooksByAssetIds(assetIds: List<String>): List<BookEntity>
}