package com.reader.app.core.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Ignore
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * AnnotationSearchEntity - FTS4 virtual table for full-text search across annotations (highlights and notes).
 *
 * This table is kept in sync with the main annotations table via SQLite triggers.
 * Searches the selected_text and note_text fields for highlights and notes.
 */
@Fts4(
    contentEntity = AnnotationEntity::class,
    tokenizer = "porter unicode61"
)
@Serializable
@Entity(tableName = "annotations_fts")
data class AnnotationSearchEntity(
    @PrimaryKey(autoGenerate = false)
    @ColumnInfo(name = "rowid")
    val id: Long = 0,

    @ColumnInfo(name = "selected_text")
    val selectedText: String = "",

    @ColumnInfo(name = "note_text")
    val noteText: String = "",

    @ColumnInfo(name = "asset_id")
    val assetId: String = "",

    @ColumnInfo(name = "chapter_index")
    val chapterIndex: Int = -1,

    @ColumnInfo(name = "cfi_start")
    val cfiStart: String = "",

    @ColumnInfo(name = "cfi_end")
    val cfiEnd: String = "",

    @ColumnInfo(name = "annotation_id")
    val annotationId: String = "",

    @ColumnInfo(name = "type")
    val type: Int = 0,

    @ColumnInfo(name = "color")
    val color: Int = 0,

    @ColumnInfo(name = "created_date")
    val createdDate: Long = 0,
) {
    companion object {
        /**
         * Creates an AnnotationSearchEntity from an AnnotationEntity.
         */
        fun fromAnnotationEntity(annotation: AnnotationEntity): AnnotationSearchEntity {
            return AnnotationSearchEntity(
                id = annotation.id,
                selectedText = annotation.selectedText,
                noteText = annotation.noteText,
                assetId = annotation.assetId,
                chapterIndex = annotation.chapterIndex,
                cfiStart = annotation.cfiStart,
                cfiEnd = annotation.cfiEnd,
                annotationId = annotation.annotationId,
                type = annotation.type,
                color = annotation.color,
                createdDate = annotation.createdDate,
            )
        }
    }
}

/**
 * Search result for annotations containing matched terms and location info.
 */
data class AnnotationSearchResult(
    @Embedded
    val annotation: AnnotationEntity,
    val snippet: String,
    val rank: Float,
    @ColumnInfo(name = "book_title")
    val bookTitle: String = "",
    @ColumnInfo(name = "book_author")
    val bookAuthor: String = "",
) {
    @Ignore
    var matchedFields: List<String> = emptyList()
        private set

    companion object {
        fun create(
            annotation: AnnotationEntity,
            matchedFields: List<String> = emptyList(),
            snippet: String = "",
            rank: Float = 0f,
            bookTitle: String = "",
            bookAuthor: String = "",
        ): AnnotationSearchResult {
            val result = AnnotationSearchResult(
                annotation = annotation,
                snippet = snippet,
                rank = rank,
                bookTitle = bookTitle,
                bookAuthor = bookAuthor,
            )
            result.matchedFields = matchedFields
            return result
        }
    }
}

/**
 * Combined search result type for unified search across books and annotations.
 */
sealed interface SearchResult {
    data class BookResult(
        val book: BookSearchResult,
    ) : SearchResult

    data class AnnotationResult(
        val annotation: AnnotationSearchResult,
    ) : SearchResult
}

/**
 * Container for combined search results from both books and annotations.
 */
data class CombinedSearchResults(
    val books: List<BookSearchResult>,
    val annotations: List<AnnotationSearchResult>,
    val query: String,
    val totalBookCount: Int = 0,
    val totalAnnotationCount: Int = 0,
) {
    val totalCount: Int
        get() = books.size + annotations.size

    val isEmpty: Boolean
        get() = books.isEmpty() && annotations.isEmpty()

    companion object {
        fun empty(query: String): CombinedSearchResults {
            return CombinedSearchResults(
                books = emptyList(),
                annotations = emptyList(),
                query = query,
            )
        }
    }
}
