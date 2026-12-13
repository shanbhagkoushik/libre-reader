package com.reader.app.core.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * CollectionEntity maps to ZBKCOLLECTION table from Apple Books BKLibrary database.
 * Represents user-created collections (playlists) and smart collections.
 */
@Entity(
    tableName = "collections",
    indices = [
        Index(value = ["collection_id"], unique = true),
        Index(value = ["name"]),
        Index(value = ["type"]),
        Index(value = ["parent_collection_id"]),
    ]
)
@Serializable
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "collection_id")
    val collectionId: String,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "sort_name")
    val sortName: String = "",

    /**
     * Collection type: 0 = user collection, 1 = smart collection,
     * 2 = system collection (All Books, Audiobooks, PDFs, etc.)
     */
    @ColumnInfo(name = "type")
    val type: Int = 0,

    @ColumnInfo(name = "parent_collection_id")
    val parentCollectionId: String = "",

    @ColumnInfo(name = "icon_name")
    val iconName: String = "",

    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,

    @ColumnInfo(name = "is_visible")
    val isVisible: Boolean = true,

    @ColumnInfo(name = "creation_date")
    val creationDate: Long = 0,

    @ColumnInfo(name = "modification_date")
    val modificationDate: Long = 0,

    @ColumnInfo(name = "query_predicate")
    val queryPredicate: String = "",

    @ColumnInfo(name = "member_count")
    val memberCount: Int = 0
) {
    companion object {
        const val TYPE_USER = 0
        const val TYPE_SMART = 1
        const val TYPE_SYSTEM = 2

        const val SYSTEM_ALL_BOOKS = "com.apple.iBooks.allBooks"
        const val SYSTEM_AUDIOBOOKS = "com.apple.iBooks.audiobooks"
        const val SYSTEM_PDFS = "com.apple.iBooks.pdfs"
        const val SYSTEM_SAMPLES = "com.apple.iBooks.samples"
        const val SYSTEM_FINISHED = "com.apple.iBooks.finished"
        const val SYSTEM_DOWNLOADED = "com.apple.iBooks.downloaded"

        fun createUserCollection(name: String, collectionId: String): CollectionEntity {
            return CollectionEntity(
                collectionId = collectionId,
                name = name,
                sortName = name.lowercase(),
                type = TYPE_USER,
                creationDate = System.currentTimeMillis(),
                modificationDate = System.currentTimeMillis()
            )
        }
    }

    val isSystemCollection: Boolean
        get() = type == TYPE_SYSTEM

    val isSmartCollection: Boolean
        get() = type == TYPE_SMART

    val isUserCollection: Boolean
        get() = type == TYPE_USER
}