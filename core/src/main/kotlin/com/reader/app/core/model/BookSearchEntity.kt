package com.reader.app.core.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Ignore
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * BookSearchEntity - FTS4 virtual table for full-text search across books.
 *
 * This table is kept in sync with the main books table via SQLite triggers.
 * FTS4 is used for better performance and features like:
 * - Prefix matching with *
 * - NEAR operator for proximity search
 * - Built-in ranking with matchinfo()
 * - Offsets for highlighting matched terms
 *
 * The 'content' option points to the main books table for content-less FTS
 * which saves space by not storing the text twice.
 */
@Fts4(
    contentEntity = BookEntity::class,
    tokenizer = "porter unicode61"
)
@Serializable
@Entity(tableName = "books_fts")
data class BookSearchEntity(
    @PrimaryKey(autoGenerate = false)
    @ColumnInfo(name = "rowid")
    val id: Long = 0,

    @ColumnInfo(name = "title")
    val title: String = "",

    @ColumnInfo(name = "author")
    val author: String = "",

    @ColumnInfo(name = "genre")
    val genre: String = "",

    @ColumnInfo(name = "series_id")
    val seriesId: String = "",

    @ColumnInfo(name = "sequence_display_name")
    val sequenceDisplayName: String = "",

    @ColumnInfo(name = "asset_id")
    val assetId: String = "",
) {
    companion object {
        /**
         * Creates a BookSearchEntity from a BookEntity.
         * This is used for manual indexing if needed.
         */
        fun fromBookEntity(book: BookEntity): BookSearchEntity {
            return BookSearchEntity(
                id = book.id,
                title = book.title,
                author = book.author,
                genre = book.genre,
                seriesId = book.seriesId,
                sequenceDisplayName = book.sequenceDisplayName,
                assetId = book.assetId,
            )
        }
    }
}

/**
 * Search result for books containing matched terms and ranking info.
 */
data class BookSearchResult(
    @Embedded
    val book: BookEntity,
    val snippet: String,
    val rank: Float,
) {
    @Ignore
    var matchedFields: List<String> = emptyList()
        private set

    companion object {
        fun create(
            book: BookEntity,
            matchedFields: List<String> = emptyList(),
            snippet: String = "",
            rank: Float = 0f,
        ): BookSearchResult {
            val result = BookSearchResult(
                book = book,
                snippet = snippet,
                rank = rank,
            )
            result.matchedFields = matchedFields
            return result
        }
    }
}
