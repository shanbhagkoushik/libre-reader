package com.reader.app.core.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * CollectionMemberEntity maps to ZBKCOLLECTIONMEMBER table from Apple Books BKLibrary database.
 * Represents the many-to-many relationship between books and collections.
 */
@Entity(
    tableName = "collection_members",
    primaryKeys = ["collection_id", "book_id"],
    indices = [
        Index(value = ["book_id"]),
        Index(value = ["sort_order"]),
    ],
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["collection_id"],
            childColumns = ["collection_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["asset_id"],
            childColumns = ["book_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
@Serializable
data class CollectionMemberEntity(
    @ColumnInfo(name = "collection_id")
    val collectionId: String,

    @ColumnInfo(name = "book_id")
    val bookId: String,

    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,

    @ColumnInfo(name = "date_added")
    val dateAdded: Long = System.currentTimeMillis()
) {
    companion object {
        fun create(collectionId: String, bookId: String, sortOrder: Int = 0): CollectionMemberEntity {
            return CollectionMemberEntity(
                collectionId = collectionId,
                bookId = bookId,
                sortOrder = sortOrder,
                dateAdded = System.currentTimeMillis()
            )
        }
    }
}