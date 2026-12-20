package com.reader.app.core.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Stores extracted plain text for a single page of an imported PDF.
 * Cascades automatically when the parent [BookEntity] row is deleted.
 */
@Entity(
    tableName = "pdf_pages",
    indices = [
        Index(value = ["asset_id", "page_index"], unique = true),
        Index(value = ["asset_id"]),
    ],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["asset_id"],
            childColumns = ["asset_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PdfPageEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "asset_id")
    val assetId: String,

    @ColumnInfo(name = "page_index")
    val pageIndex: Int,

    @ColumnInfo(name = "text")
    val text: String,
)
