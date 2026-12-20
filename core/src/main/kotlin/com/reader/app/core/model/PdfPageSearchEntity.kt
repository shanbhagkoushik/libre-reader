package com.reader.app.core.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey

/**
 * External-content FTS4 virtual table indexing ONLY [PdfPageEntity.text].
 * Search queries join back to `pdf_pages` via `rowid` to retrieve and filter
 * by `asset_id` and `page_index`.
 */
@Fts4(
    contentEntity = PdfPageEntity::class,
    tokenizer = "porter unicode61",
)
@Entity(tableName = "pdf_pages_fts")
data class PdfPageSearchEntity(
    @PrimaryKey(autoGenerate = false)
    @ColumnInfo(name = "rowid")
    val rowId: Long = 0,

    @ColumnInfo(name = "text")
    val text: String,
)

/**
 * Result row returned by full-text searches over `pdf_pages_fts` joined back to `pdf_pages`.
 */
data class PdfPageSearchMatch(
    @ColumnInfo(name = "id")
    val id: Long,

    @ColumnInfo(name = "asset_id")
    val assetId: String,

    @ColumnInfo(name = "page_index")
    val pageIndex: Int,

    @ColumnInfo(name = "text")
    val text: String,

    @ColumnInfo(name = "snippet")
    val snippet: String,
)
