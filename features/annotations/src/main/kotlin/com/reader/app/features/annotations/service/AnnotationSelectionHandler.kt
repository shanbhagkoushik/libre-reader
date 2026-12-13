package com.reader.app.features.annotations.service

import android.graphics.RectF
import androidx.lifecycle.LifecycleOwner
import com.epub.renderer.JavaScriptBridge
import com.epub.renderer.model.SelectionRect
import com.reader.app.features.annotations.manager.AnnotationManager
import com.reader.app.features.annotations.mapper.CfiAnnotationMapper
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Handles text selection from the reader WebView and creates annotations.
 * Bridges between JavaScript selection callbacks and the annotation system.
 */
class AnnotationSelectionHandler(
    private val annotationManager: AnnotationManager,
    private val cfiAnnotationMapper: CfiAnnotationMapper,
    private val javaScriptBridge: JavaScriptBridge?,
    private val coroutineScope: CoroutineScope,
    private val assetId: String,
    private val chapterIndex: Int,
    private val deviceId: String
) {

    // Callbacks for UI
    var onSelectionChanged: ((SelectionInfo?) -> Unit)? = null
    var onAnnotationCreated: ((Annotation) -> Unit)? = null
    var onAnnotationDeleted: ((String) -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    // Current selection state
    private var currentSelection: SelectionInfo? = null

    /**
     * Handle text selection from JavaScript bridge
     */
    fun handleTextSelected(cfiRange: String, selectedText: String, rect: SelectionRect?) {
        val selectionInfo = SelectionInfo(
            cfiRange = cfiRange,
            selectedText = selectedText,
            rect = rect?.toRectF(),
            chapterIndex = chapterIndex
        )

        currentSelection = selectionInfo
        onSelectionChanged?.invoke(selectionInfo)

        // Cache the screen rects for this CFI range
        rect?.let { r ->
            cfiAnnotationMapper.cacheScreenRects(cfiRange, listOf(r.toRectF()))
        }
    }

    /**
     * Clear current selection
     */
    fun clearSelection() {
        currentSelection = null
        onSelectionChanged?.invoke(null)
        javaScriptBridge?.clearSelection()
    }

    /**
     * Create highlight from current selection
     */
    suspend fun createHighlight(
        color: AnnotationColor = AnnotationColor.YELLOW,
        locationContext: String = ""
    ): Annotation? {
        val selection = currentSelection
            ?: return null.also { onError?.invoke("No text selected") }

        return try {
            val annotation = annotationManager.createHighlight(
                assetId = assetId,
                cfiRange = selection.cfiRange,
                cfiStart = cfiAnnotationMapper.parseCfiRange(selection.cfiRange).first,
                cfiEnd = cfiAnnotationMapper.parseCfiRange(selection.cfiRange).second,
                selectedText = selection.selectedText,
                color = color,
                chapterIndex = selection.chapterIndex,
                deviceId = deviceId,
                locationContext = locationContext
            )

            // Also add to WebView
            javaScriptBridge?.let { bridge ->
                coroutineScope.launch {
                    bridge.addHighlightAsync(
                        annotation.cfiRange,
                        mapToHighlightColor(color),
                        ""
                    ) { highlight ->
                        // Highlight created in WebView
                    }
                }
            }

            onAnnotationCreated?.invoke(annotation)
            clearSelection()
            annotation
        } catch (e: Exception) {
            onError?.invoke("Failed to create highlight: ${e.message}")
            null
        }
    }

    /**
     * Create note from current selection
     */
    suspend fun createNote(
        noteText: String,
        color: AnnotationColor = AnnotationColor.YELLOW,
        locationContext: String = ""
    ): Annotation? {
        val selection = currentSelection
            ?: return null.also { onError?.invoke("No text selected") }

        return try {
            val annotation = annotationManager.createNote(
                assetId = assetId,
                cfiRange = selection.cfiRange,
                cfiStart = cfiAnnotationMapper.parseCfiRange(selection.cfiRange).first,
                cfiEnd = cfiAnnotationMapper.parseCfiRange(selection.cfiRange).second,
                selectedText = selection.selectedText,
                noteText = noteText,
                color = color,
                chapterIndex = selection.chapterIndex,
                deviceId = deviceId,
                locationContext = locationContext
            )

            // Also add to WebView
            javaScriptBridge?.let { bridge ->
                coroutineScope.launch {
                    bridge.addHighlightAsync(
                        annotation.cfiRange,
                        mapToHighlightColor(color),
                        noteText
                    ) { highlight ->
                        // Highlight created in WebView
                    }
                }
            }

            onAnnotationCreated?.invoke(annotation)
            clearSelection()
            annotation
        } catch (e: Exception) {
            onError?.invoke("Failed to create note: ${e.message}")
            null
        }
    }

    /**
     * Create underline from current selection
     */
    suspend fun createUnderline(locationContext: String = ""): Annotation? {
        val selection = currentSelection
            ?: return null.also { onError?.invoke("No text selected") }

        return try {
            val annotation = annotationManager.createUnderline(
                assetId = assetId,
                cfiRange = selection.cfiRange,
                cfiStart = cfiAnnotationMapper.parseCfiRange(selection.cfiRange).first,
                cfiEnd = cfiAnnotationMapper.parseCfiRange(selection.cfiRange).second,
                selectedText = selection.selectedText,
                chapterIndex = selection.chapterIndex,
                deviceId = deviceId,
                locationContext = locationContext
            )

            // Also add to WebView
            javaScriptBridge?.let { bridge ->
                coroutineScope.launch {
                    bridge.addHighlightAsync(
                        annotation.cfiRange,
                        com.epub.renderer.model.HighlightColor.UNDERLINE,
                        ""
                    ) { highlight ->
                        // Highlight created in WebView
                    }
                }
            }

            onAnnotationCreated?.invoke(annotation)
            clearSelection()
            annotation
        } catch (e: Exception) {
            onError?.invoke("Failed to create underline: ${e.message}")
            null
        }
    }

    /**
     * Create bookmark at current reading position
     */
    suspend fun createBookmarkAtCurrentPosition(locationContext: String = ""): Annotation? {
        return try {
            val position = javaScriptBridge?.getReadingPosition()
                ?.getOrNull()
                ?.cfi
                ?: return null.also { onError?.invoke("Could not get reading position") }

            val annotation = annotationManager.createBookmark(
                assetId = assetId,
                cfiRange = position,
                chapterIndex = chapterIndex,
                deviceId = deviceId,
                locationContext = locationContext
            )

            onAnnotationCreated?.invoke(annotation)
            annotation
        } catch (e: Exception) {
            onError?.invoke("Failed to create bookmark: ${e.message}")
            null
        }
    }

    /**
     * Delete an annotation by ID
     */
    suspend fun deleteAnnotation(annotationId: String): Boolean {
        return try {
            val result = annotationManager.deleteAnnotation(annotationId)
            if (result) {
                // Remove from WebView
                javaScriptBridge?.removeHighlight(annotationId)
                onAnnotationDeleted?.invoke(annotationId)
            }
            result
        } catch (e: Exception) {
            onError?.invoke("Failed to delete annotation: ${e.message}")
            false
        }
    }

    /**
     * Update note text for an annotation
     */
    suspend fun updateAnnotationNote(annotationId: String, noteText: String): Boolean {
        return try {
            val result = annotationManager.updateNoteText(annotationId, noteText)
            if (result) {
                javaScriptBridge?.updateHighlightNote(annotationId, noteText)
            }
            result
        } catch (e: Exception) {
            onError?.invoke("Failed to update note: ${e.message}")
            false
        }
    }

    /**
     * Update highlight color for an annotation
     */
    suspend fun updateAnnotationColor(annotationId: String, color: AnnotationColor): Boolean {
        return try {
            val result = annotationManager.updateHighlightColor(annotationId, color)
            if (result) {
                javaScriptBridge?.updateHighlightColor(annotationId, mapToHighlightColor(color))
            }
            result
        } catch (e: Exception) {
            onError?.invoke("Failed to update color: ${e.message}")
            false
        }
    }

    /**
     * Get current selection info
     */
    fun getCurrentSelection(): SelectionInfo? = currentSelection

    /**
     * Check if there's an active selection
     */
    fun hasSelection(): Boolean = currentSelection != null

    /**
     * Get selected text
     */
    fun getSelectedText(): String = currentSelection?.selectedText ?: ""

    /**
     * Get selection CFI range
     */
    fun getSelectionCfiRange(): String = currentSelection?.cfiRange ?: ""

    private fun mapToHighlightColor(color: AnnotationColor): com.epub.renderer.model.HighlightColor {
        return when (color) {
            AnnotationColor.YELLOW -> com.epub.renderer.model.HighlightColor.YELLOW
            AnnotationColor.GREEN -> com.epub.renderer.model.HighlightColor.GREEN
            AnnotationColor.BLUE -> com.epub.renderer.model.HighlightColor.BLUE
            AnnotationColor.PINK -> com.epub.renderer.model.HighlightColor.PINK
            AnnotationColor.PURPLE -> com.epub.renderer.model.HighlightColor.PURPLE
            AnnotationColor.RED -> com.epub.renderer.model.HighlightColor.RED
            AnnotationColor.UNDERLINE -> com.epub.renderer.model.HighlightColor.UNDERLINE
        }
    }

    /**
     * Selection information from text selection
     */
    data class SelectionInfo(
        val cfiRange: String,
        val selectedText: String,
        val rect: RectF? = null,
        val chapterIndex: Int = -1
    )

    /**
     * Extension to convert SelectionRect to RectF
     */
    private fun SelectionRect.toRectF(): RectF {
        return RectF(left, top, right, bottom)
    }
}

/**
 * Interface for the reader to implement for annotation integration
 */
interface AnnotationReaderIntegration {

    /**
     * Called when user selects text in the reader
     */
    fun onTextSelected(cfiRange: String, selectedText: String, rect: SelectionRect?)

    /**
     * Called when user taps on an existing highlight
     */
    fun onHighlightTapped(highlightId: String, cfiRange: String)

    /**
     * Called when user long-presses on a highlight
     */
    fun onHighlightLongPressed(highlightId: String, cfiRange: String)

    /**
     * Request to show annotation creation dialog
     */
    fun showAnnotationDialog(selection: AnnotationSelectionHandler.SelectionInfo)

    /**
     * Request to show annotation editor for existing annotation
     */
    fun showAnnotationEditor(annotation: Annotation)

    /**
     * Request to show annotation list for current book
     */
    fun showAnnotationList()

    /**
     * Get current reading position CFI
     */
    fun getCurrentCfi(): String?

    /**
     * Get current chapter index
     */
    fun getCurrentChapterIndex(): Int
}

/**
 * Callback interface for highlight rendering events
 */
interface HighlightRenderCallback {
    fun onHighlightCreated(highlightId: String, cfiRange: String)
    fun onHighlightRemoved(highlightId: String)
    fun onHighlightUpdated(highlightId: String, color: String, note: String)
    fun onHighlightTapped(highlightId: String, cfiRange: String)
}