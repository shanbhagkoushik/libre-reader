package com.reader.app.features.library.data

import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.CollectionEntity
import com.reader.app.core.model.CollectionMemberEntity
import com.reader.app.data.repository.BookRepository
import com.reader.app.data.repository.CollectionRepository
import com.reader.app.data.repository.ReadingProgressRepository
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.model.CollectionDisplayModel
import com.reader.app.features.library.model.ContentTypeFilter
import com.reader.app.features.library.model.LibraryFilter
import com.reader.app.features.library.model.LibraryFilterState
import com.reader.app.features.library.model.LibrarySortOption
import com.reader.app.features.library.model.ReadingStatusFilter
import com.reader.app.features.library.model.SearchResult
import com.reader.app.features.library.model.SearchSuggestion
import com.reader.app.features.library.model.SeriesModel
import com.reader.app.features.library.model.SuggestionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepositoryImpl @Inject constructor(
    private val bookRepository: BookRepository,
    private val collectionRepository: CollectionRepository,
    private val progressRepository: ReadingProgressRepository,
) : LibraryRepository {

    // ---------------------------------------------------------------------
    // Book operations
    // ---------------------------------------------------------------------

    override fun getBooks(filterState: LibraryFilterState): Flow<List<BookDisplayModel>> {
        val booksFlow: Flow<List<BookEntity>> = when (filterState.filter) {
            LibraryFilter.ALL -> bookRepository.getAllSortedByRecent()
            LibraryFilter.BOOKS -> bookRepository.getByContentType(BookEntity.CONTENT_TYPE_EBOOK)
            LibraryFilter.AUDIOBOOKS -> bookRepository.getByContentType(BookEntity.CONTENT_TYPE_AUDIOBOOK)
            LibraryFilter.PDFS -> bookRepository.getByContentType(BookEntity.CONTENT_TYPE_PDF)
            LibraryFilter.SAMPLES -> bookRepository.getByContentType(BookEntity.CONTENT_TYPE_EBOOK)
            LibraryFilter.FINISHED -> bookRepository.getFinishedBooks()
        }

        return booksFlow
            .map { books ->
                val visible = if (filterState.filter == LibraryFilter.SAMPLES) {
                    books.filter { it.isSample }
                } else {
                    books
                }
                hydrateBooks(visible)
            }
            .map { books -> applyFilters(books, filterState) }
            .distinctUntilChanged()
    }

    private fun applyFilters(
        books: List<BookDisplayModel>,
        filterState: LibraryFilterState,
    ): List<BookDisplayModel> {
        var filtered = books

        if (filterState.contentTypeFilter != ContentTypeFilter.ALL) {
            filtered = filtered.filter {
                it.book.contentType == filterState.contentTypeFilter.contentType
            }
        }

        filtered = when (filterState.readingStatusFilter) {
            ReadingStatusFilter.ALL -> filtered
            ReadingStatusFilter.UNREAD -> filtered.filter { !it.hasProgress }
            ReadingStatusFilter.IN_PROGRESS -> filtered.filter { it.hasProgress && !it.isFinished }
            ReadingStatusFilter.FINISHED -> filtered.filter { it.isFinished }
        }

        if (filterState.searchQuery.isNotBlank()) {
            val query = filterState.searchQuery.lowercase()
            filtered = filtered.filter {
                it.book.title.lowercase().contains(query) ||
                    it.book.author.lowercase().contains(query) ||
                    it.book.seriesId.lowercase().contains(query) ||
                    it.book.epubId.lowercase().contains(query)
            }
        }

        return when (filterState.sortOption) {
            LibrarySortOption.RECENT -> filtered.sortedByDescending { it.book.lastEngagedDate }
            LibrarySortOption.TITLE -> filtered.sortedBy { it.book.sortTitle.ifBlank { it.book.title } }
            LibrarySortOption.AUTHOR -> filtered.sortedBy { it.book.sortAuthor.ifBlank { it.book.author } }
            LibrarySortOption.PROGRESS -> filtered.sortedByDescending { it.displayProgress }
            LibrarySortOption.DATE_ADDED -> filtered.sortedByDescending { it.book.creationDate }
            LibrarySortOption.SERIES -> filtered.sortedBy { it.book.sequenceDisplayName }
        }
    }

    override suspend fun getBookByAssetId(assetId: String): BookDisplayModel? {
        val book = bookRepository.getByAssetId(assetId) ?: return null
        return hydrateBook(book)
    }

    override suspend fun getBooksByAssetIds(assetIds: List<String>): List<BookDisplayModel> {
        val books = assetIds.mapNotNull { bookRepository.getByAssetId(it) }
        return hydrateBooks(books)
    }

    override suspend fun getTotalBookCount(filterState: LibraryFilterState): Int {
        return when (filterState.filter) {
            LibraryFilter.ALL -> bookRepository.getTotalCount()
            LibraryFilter.BOOKS -> bookRepository.getCountByContentType(BookEntity.CONTENT_TYPE_EBOOK)
            LibraryFilter.AUDIOBOOKS -> bookRepository.getCountByContentType(BookEntity.CONTENT_TYPE_AUDIOBOOK)
            LibraryFilter.PDFS -> bookRepository.getCountByContentType(BookEntity.CONTENT_TYPE_PDF)
            LibraryFilter.SAMPLES -> bookRepository.getCountByContentType(BookEntity.CONTENT_TYPE_EBOOK)
            LibraryFilter.FINISHED -> bookRepository.getFinishedCount()
        }
    }

    override suspend fun getFilteredBookCount(filterState: LibraryFilterState): Int {
        return getBooks(filterState).first().size
    }

    override suspend fun updateReadingProgress(assetId: String, progress: Float): Int {
        return bookRepository.updateReadingProgress(assetId, progress)
    }

    override suspend fun markAsFinished(assetId: String): Int {
        return bookRepository.markAsFinished(assetId)
    }

    override suspend fun updateRating(assetId: String, rating: Int): Int {
        return bookRepository.updateRating(assetId, rating)
    }

    override suspend fun deleteBook(assetId: String): Int {
        return bookRepository.deleteByAssetId(assetId)
    }

    override suspend fun addToCollection(assetId: String, collectionId: String): Long {
        val member = CollectionMemberEntity(
            collectionId = collectionId,
            bookId = assetId,
            sortOrder = 0,
        )
        return collectionRepository.addMember(member)
    }

    override suspend fun removeFromCollection(assetId: String, collectionId: String): Int {
        return collectionRepository.removeMember(collectionId, assetId)
    }

    // ---------------------------------------------------------------------
    // Collection operations
    // ---------------------------------------------------------------------

    override fun getAllCollections(): Flow<List<CollectionDisplayModel>> {
        return collectionRepository.getAll()
            .map { collections -> buildCollectionModels(collections) }
            .distinctUntilChanged()
    }

    override fun getUserCollections(): Flow<List<CollectionDisplayModel>> {
        return collectionRepository.getUserCollections()
            .map { collections -> buildCollectionModels(collections) }
            .distinctUntilChanged()
    }

    override fun getSmartCollections(): Flow<List<CollectionDisplayModel>> {
        return collectionRepository.getAll()
            .map { collections ->
                buildCollectionModels(collections.filter { it.type == CollectionEntity.TYPE_SMART })
            }
            .distinctUntilChanged()
    }

    override fun getSystemCollections(): Flow<List<CollectionDisplayModel>> {
        return collectionRepository.getSystemCollections()
            .map { collections -> buildCollectionModels(collections) }
            .distinctUntilChanged()
    }

    override suspend fun getCollectionById(collectionId: String): CollectionDisplayModel? {
        val collection = collectionRepository.getByCollectionId(collectionId) ?: return null
        return buildCollectionModel(collection)
    }

    override suspend fun getCollectionBooks(collectionId: String): Flow<List<BookDisplayModel>> {
        return collectionRepository.getBooksInCollection(collectionId)
            .map { books -> hydrateBooks(books) }
            .distinctUntilChanged()
    }

    override suspend fun createCollection(action: CollectionAction): Long {
        val collection = CollectionEntity.createUserCollection(
            action.name,
            java.util.UUID.randomUUID().toString(),
        )
        return collectionRepository.insert(
            collection.copy(
                iconName = action.iconName,
                queryPredicate = action.queryPredicate,
                type = action.type,
            )
        )
    }

    override suspend fun updateCollection(collectionId: String, action: CollectionAction): Int {
        val collection = collectionRepository.getByCollectionId(collectionId) ?: return 0
        return collectionRepository.update(
            collection.copy(
                name = action.name,
                sortName = action.name.lowercase(),
                iconName = action.iconName,
                queryPredicate = action.queryPredicate,
                modificationDate = System.currentTimeMillis(),
            )
        )
    }

    override suspend fun deleteCollection(collectionId: String): Int {
        return collectionRepository.deleteByCollectionId(collectionId)
    }

    override suspend fun reorderCollections(collectionIds: List<String>): Int {
        var updated = 0
        collectionIds.forEachIndexed { index, collectionId ->
            val collection = collectionRepository.getByCollectionId(collectionId) ?: return@forEachIndexed
            updated += collectionRepository.update(collection.copy(sortOrder = index))
        }
        return updated
    }

    // ---------------------------------------------------------------------
    // Series operations
    // ---------------------------------------------------------------------

    override fun getAllSeries(): Flow<List<SeriesModel>> {
        return bookRepository.getAllSortedByTitle()
            .map { books -> buildSeriesModels(books) }
            .distinctUntilChanged()
    }

    override suspend fun getSeriesById(seriesId: String): SeriesModel? {
        val books = bookRepository.getBooksInSeries(seriesId).first()
        if (books.isEmpty()) return null
        return buildSeriesModels(books).firstOrNull { it.seriesId == seriesId }
    }

    override suspend fun getSeriesBooks(seriesId: String): Flow<List<BookDisplayModel>> {
        return bookRepository.getBooksInSeries(seriesId)
            .map { books ->
                hydrateBooks(books).sortedBy { it.book.sequenceNumber }
            }
            .distinctUntilChanged()
    }

    override suspend fun getAllSeriesIds(): List<String> {
        return bookRepository.getAllSeriesIds()
    }

    // ---------------------------------------------------------------------
    // Search operations
    // ---------------------------------------------------------------------

    override suspend fun searchBooks(
        query: String,
        contentTypeFilter: Int?,
        readingStatusFilter: String?,
    ): SearchResult {
        val books = bookRepository.searchBooks(query).first()
        var filteredBooks = hydrateBooks(books)

        if (contentTypeFilter != null) {
            filteredBooks = filteredBooks.filter { it.book.contentType == contentTypeFilter }
        }

        if (!readingStatusFilter.isNullOrBlank() && readingStatusFilter != "ALL") {
            filteredBooks = when (readingStatusFilter) {
                "UNREAD" -> filteredBooks.filter { !it.hasProgress }
                "IN_PROGRESS" -> filteredBooks.filter { it.hasProgress && !it.isFinished }
                "FINISHED" -> filteredBooks.filter { it.isFinished }
                else -> filteredBooks
            }
        }

        val allCollections = collectionRepository.getAll().first()
        val collectionModels = buildCollectionModels(allCollections)
            .filter { it.collection.name.contains(query, ignoreCase = true) }

        val seriesModels = buildSeriesModels(books)
            .filter { it.seriesName.contains(query, ignoreCase = true) }

        return SearchResult(
            query = query,
            books = filteredBooks,
            collections = collectionModels,
            series = seriesModels,
            recentSearches = getRecentSearches(10),
        )
    }

    override suspend fun getRecentSearches(limit: Int): List<String> {
        return emptyList()
    }

    override suspend fun saveRecentSearch(query: String) {
        // Recent searches are not persisted yet.
    }

    override suspend fun clearRecentSearches() {
        // Recent searches are not persisted yet.
    }

    override fun getSearchSuggestions(query: String): Flow<List<SearchSuggestion>> {
        return flow {
            if (query.isBlank()) {
                emit(emptyList())
                return@flow
            }

            val suggestions = mutableListOf<SearchSuggestion>()
            val books = bookRepository.searchBooks(query).first()

            books.map { it.title }.filter { it.isNotBlank() }.distinct().take(5)
                .forEach { suggestions.add(SearchSuggestion(it, SuggestionType.TITLE)) }
            books.map { it.author }.filter { it.isNotBlank() }.distinct().take(5)
                .forEach { suggestions.add(SearchSuggestion(it, SuggestionType.AUTHOR)) }
            books.map { it.sequenceDisplayName }.filter { it.isNotBlank() }.distinct().take(5)
                .forEach { suggestions.add(SearchSuggestion(it, SuggestionType.SERIES)) }
            books.map { it.epubId }.filter { it.isNotBlank() }.distinct().take(3)
                .forEach { suggestions.add(SearchSuggestion(it, SuggestionType.ISBN)) }

            getRecentSearches(5)
                .filter { it.contains(query, ignoreCase = true) }
                .forEach { suggestions.add(SearchSuggestion(it, SuggestionType.RECENT_SEARCH)) }

            emit(suggestions)
        }
    }

    // ---------------------------------------------------------------------
    // Statistics
    // ---------------------------------------------------------------------

    override suspend fun getTotalBooksCount(): Int = bookRepository.getTotalCount()

    override suspend fun getFinishedBooksCount(): Int = bookRepository.getFinishedCount()

    override suspend fun getInProgressBooksCount(): Int {
        val total = bookRepository.getTotalCount()
        val finished = bookRepository.getFinishedCount()
        return (total - finished).coerceAtLeast(0)
    }

    override suspend fun getBooksCountByContentType(contentType: Int): Int {
        return bookRepository.getCountByContentType(contentType)
    }

    // ---------------------------------------------------------------------
    // Import / Export
    // ---------------------------------------------------------------------

    override suspend fun importBooks(books: List<BookEntity>): List<Long> {
        return bookRepository.insertAll(books)
    }

    override suspend fun exportBooks(): List<BookEntity> {
        return bookRepository.getAllSortedByTitle().first()
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private suspend fun hydrateBooks(books: List<BookEntity>): List<BookDisplayModel> {
        val result = ArrayList<BookDisplayModel>(books.size)
        for (book in books) {
            result.add(hydrateBook(book))
        }
        return result
    }

    private suspend fun hydrateBook(book: BookEntity): BookDisplayModel {
        val progress = progressRepository.getByAssetId(book.assetId)
        return BookDisplayModel(
            book = book,
            progress = progress,
            collectionNames = collectionNamesFor(book.assetId),
        )
    }

    private suspend fun collectionNamesFor(assetId: String): List<String> {
        val ids = collectionRepository.getCollectionsForBook(assetId)
        val names = ArrayList<String>(ids.size)
        for (id in ids) {
            val collection = collectionRepository.getByCollectionId(id)
            if (collection != null) names.add(collection.name)
        }
        return names
    }

    private suspend fun buildCollectionModels(
        collections: List<CollectionEntity>,
    ): List<CollectionDisplayModel> {
        val result = ArrayList<CollectionDisplayModel>(collections.size)
        for (collection in collections) {
            result.add(buildCollectionModel(collection))
        }
        return result
    }

    private suspend fun buildCollectionModel(collection: CollectionEntity): CollectionDisplayModel {
        val recentBooks = collectionRepository.getBooksInCollection(collection.collectionId).first()
        val bookDisplayModels = hydrateBooks(recentBooks)
        return CollectionDisplayModel(
            collection = collection,
            bookCount = collection.memberCount.coerceAtLeast(recentBooks.size),
            recentBooks = bookDisplayModels.take(4),
        )
    }

    private suspend fun buildSeriesModels(books: List<BookEntity>): List<SeriesModel> {
        val seriesMap = LinkedHashMap<String, MutableList<BookEntity>>()
        for (book in books) {
            if (book.seriesId.isNotBlank()) {
                seriesMap.getOrPut(book.seriesId) { mutableListOf() }.add(book)
            }
        }

        val result = ArrayList<SeriesModel>(seriesMap.size)
        for ((seriesId, seriesBooks) in seriesMap) {
            val sortedBooks = seriesBooks.sortedBy { it.sequenceNumber }
            val firstBook = sortedBooks.first()
            val seriesName = if (firstBook.sequenceDisplayName.isNotBlank()) {
                firstBook.sequenceDisplayName
            } else {
                firstBook.title
            }
            val displayModels = hydrateBooks(sortedBooks)
            result.add(
                SeriesModel(
                    seriesId = seriesId,
                    seriesName = seriesName,
                    books = displayModels,
                    totalBooks = displayModels.size,
                    readBooks = displayModels.count { it.isFinished },
                    inProgressBooks = displayModels.count { it.hasProgress && !it.isFinished },
                    unreadBooks = displayModels.count { !it.hasProgress },
                )
            )
        }
        return result.sortedByDescending { it.totalBooks }
    }
}
