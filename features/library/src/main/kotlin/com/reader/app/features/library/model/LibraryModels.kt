package com.reader.app.features.library.model

import com.reader.app.core.model.BookEntity
import com.reader.app.data.importer.BookFormat
import com.reader.app.core.model.CollectionEntity
import com.reader.app.core.model.ReadingProgressEntity
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.model.CollectionDisplayModel
import com.reader.app.features.library.model.LibraryFilterState
import com.reader.app.features.library.model.LibrarySortOption
import com.reader.app.features.library.model.LibraryUiState
import com.reader.app.features.library.model.LibraryViewMode
import com.reader.app.features.library.model.SeriesModel

/**
 * View modes for the library
 */
enum class LibraryViewMode {
    GRID,
    LIST
}

/**
 * Sort options for the library
 */
enum class LibrarySortOption(
    val displayName: String,
    val iconName: String
) {
    RECENT("Recent", "ic_sort_recent"),
    TITLE("Title", "ic_sort_title"),
    AUTHOR("Author", "ic_sort_author"),
    PROGRESS("Progress", "ic_sort_progress"),
    DATE_ADDED("Date Added", "ic_sort_date"),
    SERIES("Series", "ic_sort_series"),
}

/**
 * Filter options for the library
 */
enum class LibraryFilter(
    val displayName: String,
    val iconName: String,
    val systemCollectionId: String?
) {
    ALL("All Books", "ic_filter_all", CollectionEntity.SYSTEM_ALL_BOOKS),
    BOOKS("Books", "ic_filter_books", null),
    AUDIOBOOKS("Audiobooks", "ic_filter_audiobook", CollectionEntity.SYSTEM_AUDIOBOOKS),
    PDFS("PDFs", "ic_filter_pdf", CollectionEntity.SYSTEM_PDFS),
    SAMPLES("Samples", "ic_filter_sample", CollectionEntity.SYSTEM_SAMPLES),
    FINISHED("Finished", "ic_filter_finished", CollectionEntity.SYSTEM_FINISHED),
}

/**
 * Content type for filtering
 */
enum class ContentTypeFilter(
    val displayName: String,
    val format: BookFormat?,
) {
    ALL("All Types", null),
    EBOOK("EPUB", BookFormat.EPUB),
    AUDIOBOOK("Audiobooks", null),
    PDF("PDF", BookFormat.PDF),
    TXT("TXT", BookFormat.TXT),
    MARKDOWN("Markdown", BookFormat.MARKDOWN),
    HTML("HTML", BookFormat.HTML),
    FB2("FB2", BookFormat.FB2),
    FBZ("FBZ", BookFormat.FBZ),
    DOCX("DOCX", BookFormat.DOCX),
    ODT("ODT", BookFormat.ODT),
    RTF("RTF", BookFormat.RTF);

    fun matches(book: BookEntity) = when {
        this == ALL -> true
        book.isAudiobook -> this == AUDIOBOOK
        book.isPdf -> this == PDF
        else -> format == BookFormat.ebookAt(book.path)
    }
}

/**
 * Reading status filter
 */
enum class ReadingStatusFilter(
    val displayName: String
) {
    ALL("All"),
    UNREAD("Unread"),
    IN_PROGRESS("In Progress"),
    FINISHED("Finished"),
}

/**
 * Combined filter state
 */
data class LibraryFilterState(
    val filter: LibraryFilter = LibraryFilter.ALL,
    val contentTypeFilter: ContentTypeFilter = ContentTypeFilter.ALL,
    val readingStatusFilter: ReadingStatusFilter = ReadingStatusFilter.ALL,
    val sortOption: LibrarySortOption = LibrarySortOption.RECENT,
    val viewMode: LibraryViewMode = LibraryViewMode.GRID,
    val searchQuery: String = "",
)

/**
 * Book display model for UI (combines BookEntity with ReadingProgressEntity)
 */
data class BookDisplayModel(
    val book: BookEntity,
    val progress: ReadingProgressEntity? = null,
    val collectionNames: List<String> = emptyList(),
) {
    val displayProgress: Float
        get() = progress?.completionPercentage?.div(100f) ?: book.readingProgress

    val isFinished: Boolean
        get() = book.isFinished || (progress?.isFinished == true)

    val isUnread: Boolean
        get() = !isFinished && !hasProgress

    // FictionBook stores the series title in seriesId and the volume in sequenceDisplayName.
    val seriesTitle: String
        get() = book.seriesTitle

    val hasProgress: Boolean
        get() = displayProgress > 0f

    val formattedProgress: String
        get() = "${(displayProgress * 100).roundToInt()}%"

    val readingTimeDisplay: String
        get() = progress?.formattedTotalTime ?: ""

    val contentTypeIcon: String
        get() = when (book.contentType) {
            BookEntity.CONTENT_TYPE_AUDIOBOOK -> "ic_audiobook"
            BookEntity.CONTENT_TYPE_PDF -> "ic_pdf"
            else -> "ic_book"
        }

    val contentTypeLabel: String
        get() = when (book.contentType) {
            BookEntity.CONTENT_TYPE_AUDIOBOOK -> "Audiobook"
            BookEntity.CONTENT_TYPE_PDF -> "PDF"
            else -> if (book.isSample) "Sample" else BookFormat.ebookAt(book.path).label
        }
}

/**
 * Series model for grouping books
 */
data class SeriesModel(
    val seriesId: String,
    val seriesName: String,
    val books: List<BookDisplayModel>,
    val totalBooks: Int,
    val readBooks: Int,
    val inProgressBooks: Int,
    val unreadBooks: Int,
) {
    val progressPercentage: Float
        get() = if (totalBooks > 0) readBooks.toFloat() / totalBooks else 0f

    val isComplete: Boolean
        get() = readBooks == totalBooks && totalBooks > 0

    val sortedBooks: List<BookDisplayModel>
        get() = books.sortedBy { it.book.sequenceNumber }
}

/**
 * Collection display model
 */
data class CollectionDisplayModel(
    val collection: CollectionEntity,
    val bookCount: Int,
    val recentBooks: List<BookDisplayModel> = emptyList(),
) {
    val isSystemCollection: Boolean
        get() = collection.isSystemCollection

    val isSmartCollection: Boolean
        get() = collection.isSmartCollection

    val isUserCollection: Boolean
        get() = collection.isUserCollection
}

/**
 * Search result model
 */
data class SearchResult(
    val query: String,
    val books: List<BookDisplayModel>,
    val collections: List<CollectionDisplayModel>,
    val series: List<SeriesModel>,
    val recentSearches: List<String>,
)

/**
 * Search suggestion
 */
data class SearchSuggestion(
    val text: String,
    val type: SuggestionType,
    val count: Int = 0,
)

enum class SuggestionType {
    RECENT_SEARCH,
    TITLE,
    AUTHOR,
    SERIES,
    ISBN,
    COLLECTION,
}

/**
 * UI State for Library Screen
 */
sealed interface LibraryUiState {
    data class Success(
        val books: List<BookDisplayModel>,
        val filterState: LibraryFilterState,
        val collections: List<CollectionDisplayModel>,
        val series: List<SeriesModel>,
        val totalCount: Int,
        val filteredCount: Int,
    ) : LibraryUiState

    data class Loading(
        val filterState: LibraryFilterState
    ) : LibraryUiState

    data class Error(
        val message: String,
        val filterState: LibraryFilterState
    ) : LibraryUiState

    object Empty : LibraryUiState
}

/**
 * UI State for Book Detail Screen
 */
sealed interface BookDetailUiState {
    data class Success(
        val book: BookDisplayModel,
        val series: SeriesModel?,
        val collections: List<CollectionDisplayModel>,
        val collectionIds: Set<String>,
        val isInCollection: Boolean,
    ) : BookDetailUiState

    data class Loading(val assetId: String) : BookDetailUiState

    data class Error(val message: String, val assetId: String) : BookDetailUiState

    object NotFound : BookDetailUiState
}

/**
 * UI State for Collection Screen
 */
sealed interface CollectionUiState {
    data class Success(
        val collections: List<CollectionDisplayModel>,
        val smartCollections: List<CollectionDisplayModel>,
        val systemCollections: List<CollectionDisplayModel>,
    ) : CollectionUiState

    object Loading : CollectionUiState

    data class Error(val message: String) : CollectionUiState
}

/**
 * UI State for Series Screen
 */
sealed interface SeriesUiState {
    data class Success(
        val series: List<SeriesModel>,
    ) : SeriesUiState

    object Loading : SeriesUiState

    data class Error(val message: String) : SeriesUiState
}

/**
 * UI State for Series Detail Screen
 */
sealed interface SeriesDetailUiState {
    data class Success(
        val series: SeriesModel,
    ) : SeriesDetailUiState

    data class Loading(val seriesId: String) : SeriesDetailUiState

    data class Error(val message: String, val seriesId: String) : SeriesDetailUiState
}

/**
 * UI State for Search Screen
 */
sealed interface SearchUiState {
    data class Success(
        val result: SearchResult,
        val suggestions: List<SearchSuggestion>,
        val isLoading: Boolean = false,
    ) : SearchUiState

    data class Loading(val query: String) : SearchUiState

    data class Error(val message: String, val query: String) : SearchUiState

    object Initial : SearchUiState
}

/**
 * Action for creating/editing collections
 */
data class CollectionAction(
    val name: String,
    val description: String = "",
    val iconName: String = "",
    val queryPredicate: String = "",
    val type: Int = CollectionEntity.TYPE_USER,
)

internal val BookEntity.seriesTitle: String
    get() = when (BookFormat.ebookAt(path)) {
        BookFormat.FB2, BookFormat.FBZ -> seriesId
        else -> sequenceDisplayName.ifBlank { seriesId }
    }
