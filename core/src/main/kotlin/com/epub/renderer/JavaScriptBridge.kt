package com.epub.renderer

import com.epub.renderer.model.Highlight
import com.epub.renderer.model.HighlightColor
import com.epub.renderer.model.ReadingPosition


/**
 * Contract between the annotation layer and the EPUB WebView renderer.
 *
 * The reader module supplies the implementation (backed by `@JavascriptInterface`
 * methods in the WebView); the annotations module only depends on this interface
 * so it can be used without a live renderer (in which case `null` is injected).
 */
interface JavaScriptBridge {

    // region Highlights

    /** Adds a highlight and returns its id, or null when the renderer refused it. */
    fun addHighlight(cfiRange: String, color: HighlightColor, note: String): String?

    /** Adds a highlight and reports the resulting id asynchronously. */
    fun addHighlightAsync(
        cfiRange: String,
        color: HighlightColor,
        note: String,
        onComplete: (String?) -> Unit
    )

    /** Removes a highlight by id. */
    fun removeHighlight(highlightId: String): Boolean

    /** Removes a highlight by id, reporting completion asynchronously. */
    fun removeHighlightAsync(highlightId: String, onComplete: (Boolean) -> Unit)

    /** Changes the color of an existing highlight. */
    fun updateHighlightColor(highlightId: String, color: HighlightColor): Boolean

    /** Changes the color of an existing highlight asynchronously. */
    fun updateHighlightColorAsync(
        highlightId: String,
        color: HighlightColor,
        onComplete: (Boolean) -> Unit
    )

    /** Updates the note attached to an existing highlight. */
    fun updateHighlightNote(highlightId: String, note: String): Boolean

    /** Updates the note attached to an existing highlight asynchronously. */
    fun updateHighlightNoteAsync(
        highlightId: String,
        note: String,
        onComplete: (Boolean) -> Unit
    )

    /** All highlights currently rendered in the reader. */
    fun getHighlights(): List<Highlight>

    /** All highlights currently rendered in the reader, reported asynchronously. */
    fun getHighlightsAsync(onComplete: (List<Highlight>) -> Unit)

    /** Removes every highlight from the reader view. */
    fun clearHighlights()

    // endregion

    // region Selection and position

    /** Current reading position, or a failure when the renderer has none yet. */
    fun getReadingPosition(): Result<ReadingPosition>?

    /** Clears the current text selection in the reader. */
    fun clearSelection()

    /** CFI range of the current selection, reported asynchronously. */
    fun getCfiRangeForSelection(onComplete: (String) -> Unit)

    /** Reads the text covered by a CFI range. */
    fun getTextAtCfiRange(cfiRange: String, onComplete: (String?) -> Unit)

    /** Reads the text covered by a CFI range. */
    fun getTextContentAsync(cfiRange: String, onComplete: (String?) -> Unit)

    /** Checks that a CFI range still covers the expected text. */
    fun verifyCfiRange(cfiRange: String, expectedText: String, onComplete: (Boolean) -> Unit)

    // endregion
}
