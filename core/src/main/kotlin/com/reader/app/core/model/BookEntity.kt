package com.reader.app.core.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * BookEntity maps to ZBKLIBRARYASSET table from Apple Books BKLibrary database.
 * Based on schema documented in ryneandal/apple-books-exporter research.
 */
@Entity(
    tableName = "books",
    indices = [
        Index(value = ["asset_id"], unique = true),
        Index(value = ["asset_guid"], unique = true),
        Index(value = ["title"]),
        Index(value = ["author"]),
        Index(value = ["sort_title"]),
        Index(value = ["sort_author"]),
        Index(value = ["series_id"]),
        Index(value = ["content_type"]),
        Index(value = ["is_finished"]),
        Index(value = ["last_engaged_date"]),
    ]
)
@Serializable
data class BookEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "asset_id")
    val assetId: String,

    @ColumnInfo(name = "asset_guid")
    val assetGuid: String,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "sort_title")
    val sortTitle: String = "",

    @ColumnInfo(name = "author")
    val author: String = "",

    @ColumnInfo(name = "sort_author")
    val sortAuthor: String = "",

    /**
     * Content type: 0 = ebook, 1 = audiobook, 2 = PDF
     */
    @ColumnInfo(name = "content_type")
    val contentType: Int = 0,

    /**
     * Reading progress as fraction 0.0 to 1.0
     */
    @ColumnInfo(name = "reading_progress")
    val readingProgress: Float = 0.0f,

    /**
     * High watermark progress (furthest read position)
     */
    @ColumnInfo(name = "high_watermark_progress")
    val highWatermarkProgress: Float = 0.0f,

    @ColumnInfo(name = "is_finished")
    val isFinished: Boolean = false,

    @ColumnInfo(name = "rating")
    val rating: Int = 0,

    @ColumnInfo(name = "genre")
    val genre: String = "",

    @ColumnInfo(name = "series_id")
    val seriesId: String = "",

    @ColumnInfo(name = "sequence_number")
    val sequenceNumber: Double = 0.0,

    @ColumnInfo(name = "sequence_display_name")
    val sequenceDisplayName: String = "",

    @ColumnInfo(name = "page_count")
    val pageCount: Int = 0,

    /**
     * Duration in seconds (for audiobooks)
     */
    @ColumnInfo(name = "duration")
    val duration: Float = 0.0f,

    @ColumnInfo(name = "file_size")
    val fileSize: Long = 0,

    @ColumnInfo(name = "path")
    val path: String = "",

    @ColumnInfo(name = "epub_id")
    val epubId: String = "",

    @ColumnInfo(name = "cover_url")
    val coverUrl: String = "",

    /**
     * Whether the book has DRM protection
     */
    @ColumnInfo(name = "is_locked")
    val isLocked: Boolean = false,

    @ColumnInfo(name = "is_sample")
    val isSample: Boolean = false,

    @ColumnInfo(name = "date_finished")
    val dateFinished: Long = 0,

    @ColumnInfo(name = "last_engaged_date")
    val lastEngagedDate: Long = 0,

    @ColumnInfo(name = "last_open_date")
    val lastOpenDate: Long = 0,

    @ColumnInfo(name = "creation_date")
    val creationDate: Long = 0,

    @ColumnInfo(name = "modification_date")
    val modificationDate: Long = 0,

    /**
     * Serialized author names blob from ZAUTHORNAMES
     */
    @ColumnInfo(name = "author_names_blob")
    val authorNamesBlob: ByteArray = byteArrayOf(),

    /**
     * Serialized genres blob from ZGENRES
     */
    @ColumnInfo(name = "genres_blob")
    val genresBlob: ByteArray = byteArrayOf(),

    /**
     * Serialized narrator names blob from ZNARRATORNAMES
     */
    @ColumnInfo(name = "narrator_names_blob")
    val narratorNamesBlob: ByteArray = byteArrayOf(),

    /**
     * PDF text extraction state (see [PdfExtractionState]).
     */
    @ColumnInfo(name = "text_extraction_status", defaultValue = "0")
    val textExtractionStatus: Int = PdfExtractionState.NOT_STARTED,

    /**
     * Number of PDF pages processed and persisted into `pdf_pages`.
     */
    @ColumnInfo(name = "extracted_page_count", defaultValue = "0")
    val extractedPageCount: Int = 0,
) {
    companion object {
        const val CONTENT_TYPE_EBOOK = 0
        const val CONTENT_TYPE_AUDIOBOOK = 1
        const val CONTENT_TYPE_PDF = 2

        fun create(
            assetId: String,
            assetGuid: String,
            title: String,
            author: String = "",
            contentType: Int = CONTENT_TYPE_EBOOK
        ): BookEntity {
            return BookEntity(
                assetId = assetId,
                assetGuid = assetGuid,
                title = title,
                sortTitle = title.lowercase(),
                author = author,
                sortAuthor = author.lowercase(),
                contentType = contentType
            )
        }
    }

    val isAudiobook: Boolean
        get() = contentType == CONTENT_TYPE_AUDIOBOOK

    val isEbook: Boolean
        get() = contentType == CONTENT_TYPE_EBOOK

    val isPdf: Boolean
        get() = contentType == CONTENT_TYPE_PDF

    val hasValidPath: Boolean
        get() = path.isNotBlank()
}