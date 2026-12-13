package com.reader.app.features.annotations.model

import androidx.compose.ui.graphics.Color
import java.util.UUID

/**
 * Annotation type matching AEAnnotation schema from Apple Books.
 * HIGHLIGHT = text highlight with color
 * UNDERLINE = text underline (no background color)
 * NOTE = highlight with attached note text
 * BOOKMARK = position bookmark (no text selection)
 */
enum class AnnotationType(val value: Int, val displayName: String) {
    HIGHLIGHT(0, "Highlight"),
    NOTE(1, "Note"),
    BOOKMARK(2, "Bookmark"),
    UNDERLINE(3, "Underline");

    companion object {
        fun fromValue(value: Int): AnnotationType = values().firstOrNull { it.value == value } ?: HIGHLIGHT
        fun fromEntityType(entityType: Int): AnnotationType =
            values().firstOrNull { it.value == entityType } ?: HIGHLIGHT

        /** Underlines are stored as highlights with the underline colour. */
        fun toEntityType(type: AnnotationType): Int = when (type) {
            UNDERLINE -> HIGHLIGHT.value
            else -> type.value
        }
    }
}

/**
 * Annotation colors matching Apple Books: Yellow, Green, Blue, Pink, Purple, Red, Underline
 * Underline is a special "color" that renders as underline only (no background)
 */
enum class AnnotationColor(val value: Int, val displayName: String, val cssColor: String, val composeColor: Long) {
    YELLOW(0, "Yellow", "#FFEB3B", 0xFFFFEB3B.toLong()),
    GREEN(1, "Green", "#4CAF50", 0xFF4CAF50.toLong()),
    BLUE(2, "Blue", "#2196F3", 0xFF2196F3.toLong()),
    PINK(3, "Pink", "#E91E63", 0xFFE91E63.toLong()),
    PURPLE(4, "Purple", "#9C27B0", 0xFF9C27B0.toLong()),
    UNDERLINE(5, "Underline", "transparent", 0xFF000000.toLong()),
    RED(6, "Red", "#F44336", 0xFFF44336.toLong());

    companion object {
        fun fromValue(value: Int): AnnotationColor = values().firstOrNull { it.value == value } ?: YELLOW
        fun fromEntityColor(entityColor: Int): AnnotationColor = when (entityColor) {
            0 -> YELLOW
            1 -> GREEN
            2 -> BLUE
            3 -> PINK
            4 -> PURPLE
            5 -> UNDERLINE
            else -> YELLOW
        }
        fun toEntityColor(color: AnnotationColor): Int = color.value
    }

    val composeColorObj: Color = Color(composeColor)
}

/**
 * Domain model for Annotation - clean representation independent of persistence layer.
 * Maps to AEAnnotation schema from Apple Books.
 */
data class Annotation(
    /** Unique identifier (UUID) */
    val id: String = UUID.randomUUID().toString(),

    /** Book asset ID this annotation belongs to */
    val assetId: String,

    /** Type of annotation */
    val type: AnnotationType = AnnotationType.HIGHLIGHT,

    /** Color/style of the annotation */
    val color: AnnotationColor = AnnotationColor.YELLOW,

    /** EPUB spine/chapter index */
    val chapterIndex: Int = -1,

    /** Full CFI range string (e.g., "epubcfi(/6/4!/4/10:0,/6/4!/4/10:20)") */
    val cfiRange: String = "",

    /** Start CFI for the range */
    val cfiStart: String = "",

    /** End CFI for the range */
    val cfiEnd: String = "",

    /** Selected/highlighted text content */
    val selectedText: String = "",

    /** Note text content (for notes) */
    val noteText: String = "",

    /** Serialized style information (for rich text, etc.) */
    val styleBlob: ByteArray = byteArrayOf(),

    /** Location context for restoration (JSON serialized) */
    val locationContext: String = "",

    /** Creation timestamp (milliseconds since epoch) */
    val createdDate: Long = System.currentTimeMillis(),

    /** Last modification timestamp */
    val modifiedDate: Long = System.currentTimeMillis(),

    /** Device ID that created this annotation (for sync conflict resolution) */
    val deviceId: String = "",

    /** Soft delete flag */
    val isDeleted: Boolean = false,

    /** Sync status: 0=pending, 1=synced, 2=conflict */
    val syncStatus: Int = 0,

    /** Version for optimistic locking/conflict resolution */
    val version: Int = 1
) {
    /** Check if this annotation has a note attached */
    val hasNote: Boolean = noteText.isNotBlank()

    /** Check if this is a highlight (including note which is a highlight + text) */
    val isHighlight: Boolean = type == AnnotationType.HIGHLIGHT || type == AnnotationType.NOTE

    /** Check if this is an underline annotation */
    val isUnderline: Boolean = type == AnnotationType.UNDERLINE

    /** Check if this is a bookmark */
    val isBookmark: Boolean = type == AnnotationType.BOOKMARK

    /** Create a copy with updated note text */
    fun withNote(note: String): Annotation = copy(noteText = note, modifiedDate = System.currentTimeMillis(), version = version + 1)

    /** Create a copy with updated color */
    fun withColor(newColor: AnnotationColor): Annotation = copy(color = newColor, modifiedDate = System.currentTimeMillis(), version = version + 1)

    /** Create a copy with updated type */
    fun withType(newType: AnnotationType): Annotation = copy(type = newType, modifiedDate = System.currentTimeMillis(), version = version + 1)

    /** Create a copy marked as deleted */
    fun markedDeleted(): Annotation = copy(isDeleted = true, modifiedDate = System.currentTimeMillis(), version = version + 1)

    /** Create a copy with sync status updated */
    fun withSyncStatus(status: Int): Annotation = copy(syncStatus = status, version = version + 1)

    /** Get display color for UI (handles underline special case) */
    val displayColor: AnnotationColor = if (isUnderline) AnnotationColor.UNDERLINE else color
}

/**
 * Filter options for annotation queries
 */
data class AnnotationFilter(
    val type: AnnotationType? = null,
    val color: AnnotationColor? = null,
    val chapterIndex: Int? = null,
    val hasNote: Boolean? = null,
    val startDate: Long? = null,
    val endDate: Long? = null,
    val includeDeleted: Boolean = false
)

/**
 * Annotation with additional UI metadata for display
 */
data class AnnotationWithContext(
    val annotation: Annotation,
    val chapterTitle: String? = null,
    val surroundingText: String? = null,
    val pageNumber: Int? = null
)