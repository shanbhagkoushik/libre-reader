package com.reader.app.core.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * AnnotationEntity maps to AEAnnotation schema from Apple Books.
 * Represents highlights, notes, and bookmarks.
 */
@Entity(
    tableName = "annotations",
    indices = [
        Index(value = ["annotation_id"], unique = true),
        Index(value = ["asset_id"]),
        Index(value = ["chapter_index"]),
        Index(value = ["created_date"]),
        Index(value = ["modified_date"]),
        Index(value = ["type"]),
        Index(value = ["is_deleted"]),
    ],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["asset_id"],
            childColumns = ["asset_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
@Serializable
data class AnnotationEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "annotation_id")
    val annotationId: String,

    @ColumnInfo(name = "asset_id")
    val assetId: String,

    /**
     * Annotation type: 0 = highlight, 1 = note, 2 = bookmark
     */
    @ColumnInfo(name = "type")
    val type: Int = 0,

    /**
     * Highlight color: 0 = yellow, 1 = green, 2 = blue, 3 = pink, 4 = purple, 5 = underline
     */
    @ColumnInfo(name = "color")
    val color: Int = 0,

    @ColumnInfo(name = "chapter_index")
    val chapterIndex: Int = -1,

    /**
     * CFI (Canonical Fragment Identifier) for EPUB position
     */
    @ColumnInfo(name = "cfi_range")
    val cfiRange: String = "",

    /**
     * Start CFI for the annotation range
     */
    @ColumnInfo(name = "cfi_start")
    val cfiStart: String = "",

    /**
     * End CFI for the annotation range
     */
    @ColumnInfo(name = "cfi_end")
    val cfiEnd: String = "",

    /**
     * Selected text content (for highlights and notes)
     */
    @ColumnInfo(name = "selected_text")
    val selectedText: String = "",

    /**
     * Note text content (for notes)
     */
    @ColumnInfo(name = "note_text")
    val noteText: String = "",

    /**
     * Text style information (serialized)
     */
    @ColumnInfo(name = "style_blob")
    val styleBlob: ByteArray = byteArrayOf(),

    /**
     * Location context for restoration
     */
    @ColumnInfo(name = "location_context")
    val locationContext: String = "",

    @ColumnInfo(name = "created_date")
    val createdDate: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "modified_date")
    val modifiedDate: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "device_id")
    val deviceId: String = "",

    @ColumnInfo(name = "is_deleted")
    val isDeleted: Boolean = false,

    @ColumnInfo(name = "sync_status")
    val syncStatus: Int = 0, // 0 = pending, 1 = synced, 2 = conflict

    @ColumnInfo(name = "version")
    val version: Int = 1
) {
    companion object {
        const val TYPE_HIGHLIGHT = 0
        const val TYPE_NOTE = 1
        const val TYPE_BOOKMARK = 2

        const val COLOR_YELLOW = 0
        const val COLOR_GREEN = 1
        const val COLOR_BLUE = 2
        const val COLOR_PINK = 3
        const val COLOR_PURPLE = 4
        const val COLOR_UNDERLINE = 5

        const val SYNC_PENDING = 0
        const val SYNC_SYNCED = 1
        const val SYNC_CONFLICT = 2

        fun createHighlight(
            annotationId: String,
            assetId: String,
            cfiRange: String,
            cfiStart: String,
            cfiEnd: String,
            selectedText: String,
            color: Int = COLOR_YELLOW,
            chapterIndex: Int = -1,
            deviceId: String = ""
        ): AnnotationEntity {
            val now = System.currentTimeMillis()
            return AnnotationEntity(
                annotationId = annotationId,
                assetId = assetId,
                type = TYPE_HIGHLIGHT,
                color = color,
                chapterIndex = chapterIndex,
                cfiRange = cfiRange,
                cfiStart = cfiStart,
                cfiEnd = cfiEnd,
                selectedText = selectedText,
                createdDate = now,
                modifiedDate = now,
                deviceId = deviceId
            )
        }

        fun createNote(
            annotationId: String,
            assetId: String,
            cfiRange: String,
            cfiStart: String,
            cfiEnd: String,
            selectedText: String,
            noteText: String,
            color: Int = COLOR_YELLOW,
            chapterIndex: Int = -1,
            deviceId: String = ""
        ): AnnotationEntity {
            val now = System.currentTimeMillis()
            return AnnotationEntity(
                annotationId = annotationId,
                assetId = assetId,
                type = TYPE_NOTE,
                color = color,
                chapterIndex = chapterIndex,
                cfiRange = cfiRange,
                cfiStart = cfiStart,
                cfiEnd = cfiEnd,
                selectedText = selectedText,
                noteText = noteText,
                createdDate = now,
                modifiedDate = now,
                deviceId = deviceId
            )
        }

        fun createBookmark(
            annotationId: String,
            assetId: String,
            cfiRange: String,
            chapterIndex: Int = -1,
            deviceId: String = ""
        ): AnnotationEntity {
            val now = System.currentTimeMillis()
            return AnnotationEntity(
                annotationId = annotationId,
                assetId = assetId,
                type = TYPE_BOOKMARK,
                cfiRange = cfiRange,
                chapterIndex = chapterIndex,
                createdDate = now,
                modifiedDate = now,
                deviceId = deviceId
            )
        }
    }

    val isHighlight: Boolean
        get() = type == TYPE_HIGHLIGHT

    val isNote: Boolean
        get() = type == TYPE_NOTE

    val isBookmark: Boolean
        get() = type == TYPE_BOOKMARK

    val hasNoteText: Boolean
        get() = noteText.isNotBlank()
}
