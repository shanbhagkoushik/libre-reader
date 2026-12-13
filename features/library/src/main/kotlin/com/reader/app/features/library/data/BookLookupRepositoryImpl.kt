package com.reader.app.features.library.data

import com.reader.app.core.model.BookEntity
import com.reader.app.data.goal.BookLookupRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adapter that exposes the library repository as the minimal book lookup
 * interface required by the reading-goal feature in `:data`.
 *
 * It lives in the library module (not in `:app`) so the Hilt binding can be
 * declared next to the repository it adapts.
 */
@Singleton
class BookLookupRepositoryImpl @Inject constructor(
    private val libraryRepository: LibraryRepository
) : BookLookupRepository {

    override suspend fun getBookByAssetId(assetId: String): BookEntity? {
        return libraryRepository.getBookByAssetId(assetId)?.book
    }

    override suspend fun getBooksByAssetIds(assetIds: List<String>): List<BookEntity> {
        return libraryRepository.getBooksByAssetIds(assetIds).map { it.book }
    }
}
