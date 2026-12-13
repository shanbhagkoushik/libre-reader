package com.reader.app.features.annotations.renderer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.annotation.FloatRange
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.epub.renderer.JavaScriptBridge
import com.epub.renderer.model.Highlight
import com.epub.renderer.model.HighlightColor
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * HighlightRenderer handles rendering of annotations in the WebView (EPUB) and as overlay views (PDF).
 * Communicates with the JavaScript layer for EPUB highlighting.
 */
class HighlightRenderer(
    private val context: Context,
    private val javaScriptBridge: JavaScriptBridge?,
    private val coroutineScope: CoroutineScope
) {

    companion object {
        private const val TAG = "HighlightRenderer"
    }

    /**
     * Render all annotations for a book in the WebView (EPUB)
     */
    fun renderAnnotationsInWebView(annotations: List<Annotation>) {
        javaScriptBridge?.let { bridge ->
            coroutineScope.launch {
                // Clear existing highlights first
                clearAllHighlights(bridge)

                // Add each annotation as a highlight
                for (annotation in annotations) {
                    if (!annotation.isDeleted && annotation.isHighlight) {
                        addHighlightToWebView(annotation)
                    }
                }
            }
        }
    }

    /**
     * Add a single highlight to the WebView
     */
    fun addHighlightToWebView(annotation: Annotation): Boolean {
        return javaScriptBridge?.let { bridge ->
            val color = mapToHighlightColor(annotation.color)
            val note = annotation.noteText
            val result = bridge.addHighlight(annotation.cfiRange, color, note)
            result != null
        } ?: false
    }

    /**
     * Add a single highlight to the WebView asynchronously
     */
    fun addHighlightToWebViewAsync(
        annotation: Annotation,
        onComplete: (Boolean) -> Unit
    ) {
        javaScriptBridge?.let { bridge ->
            val color = mapToHighlightColor(annotation.color)
            val note = annotation.noteText
            bridge.addHighlightAsync(annotation.cfiRange, color, note) { highlight ->
                onComplete(highlight != null)
            }
        } ?: onComplete(false)
    }

    /**
     * Remove a highlight from the WebView
     */
    fun removeHighlightFromWebView(highlightId: String): Boolean {
        return javaScriptBridge?.removeHighlight(highlightId) ?: false
    }

    /**
     * Remove a highlight from the WebView asynchronously
     */
    fun removeHighlightFromWebViewAsync(highlightId: String, onComplete: (Boolean) -> Unit) {
        javaScriptBridge?.removeHighlightAsync(highlightId, onComplete) ?: onComplete(false)
    }

    /**
     * Update highlight color in the WebView
     */
    fun updateHighlightColorInWebView(highlightId: String, color: AnnotationColor): Boolean {
        return javaScriptBridge?.updateHighlightColor(highlightId, mapToHighlightColor(color)) ?: false
    }

    /**
     * Update highlight color in the WebView asynchronously
     */
    fun updateHighlightColorInWebViewAsync(
        highlightId: String,
        color: AnnotationColor,
        onComplete: (Boolean) -> Unit
    ) {
        javaScriptBridge?.updateHighlightColor(highlightId, mapToHighlightColor(color))?.let { result ->
            onComplete(result)
        } ?: onComplete(false)
    }

    /**
     * Update highlight note in the WebView
     */
    fun updateHighlightNoteInWebView(highlightId: String, note: String): Boolean {
        return javaScriptBridge?.updateHighlightNote(highlightId, note) ?: false
    }

    /**
     * Update highlight note in the WebView asynchronously
     */
    fun updateHighlightNoteInWebViewAsync(
        highlightId: String,
        note: String,
        onComplete: (Boolean) -> Unit
    ) {
        javaScriptBridge?.updateHighlightNote(highlightId, note)?.let { result ->
            onComplete(result)
        } ?: onComplete(false)
    }

    /**
     * Get all highlights from the WebView
     */
    fun getHighlightsFromWebView(): List<Highlight> {
        return javaScriptBridge?.getHighlights() ?: emptyList()
    }

    /**
     * Get all highlights from the WebView asynchronously
     */
    fun getHighlightsFromWebViewAsync(onComplete: (List<Highlight>) -> Unit) {
        javaScriptBridge?.getHighlightsAsync(onComplete) ?: onComplete(emptyList())
    }

    /**
     * Clear all highlights from the WebView
     */
    fun clearAllHighlights() {
        javaScriptBridge?.let { bridge ->
            coroutineScope.launch {
                clearAllHighlights(bridge)
            }
        }
    }

    private fun clearAllHighlights(bridge: JavaScriptBridge) {
        val highlights = bridge.getHighlights()
        for (highlight in highlights) {
            bridge.removeHighlight(highlight.id)
        }
    }

    /**
     * Map domain AnnotationColor to JavaScript bridge HighlightColor
     */
    private fun mapToHighlightColor(color: AnnotationColor): HighlightColor {
        return when (color) {
            AnnotationColor.YELLOW -> HighlightColor.YELLOW
            AnnotationColor.GREEN -> HighlightColor.GREEN
            AnnotationColor.BLUE -> HighlightColor.BLUE
            AnnotationColor.PINK -> HighlightColor.PINK
            AnnotationColor.PURPLE -> HighlightColor.PURPLE
            AnnotationColor.RED -> HighlightColor.RED
            AnnotationColor.UNDERLINE -> HighlightColor.UNDERLINE
        }
    }

    /**
     * Map JavaScript bridge HighlightColor to domain AnnotationColor
     */
    fun mapFromHighlightColor(color: HighlightColor): AnnotationColor {
        return when (color) {
            HighlightColor.YELLOW -> AnnotationColor.YELLOW
            HighlightColor.GREEN -> AnnotationColor.GREEN
            HighlightColor.BLUE -> AnnotationColor.BLUE
            HighlightColor.PINK -> AnnotationColor.PINK
            HighlightColor.PURPLE -> AnnotationColor.PURPLE
            HighlightColor.RED -> AnnotationColor.RED
            HighlightColor.UNDERLINE -> AnnotationColor.UNDERLINE
        }
    }

    /**
     * Convert Annotation to JSON for W3C Web Annotations export
     */
    fun annotationToWebAnnotationJson(annotation: Annotation): JSONObject {
        return JSONObject().apply {
            put("@context", "http://www.w3.org/ns/anno.jsonld")
            put("id", "urn:uuid:${annotation.id}")
            put("type", "Annotation")
            put("motivation", when (annotation.type) {
                AnnotationType.HIGHLIGHT -> "highlighting"
                AnnotationType.UNDERLINE -> "highlighting"
                AnnotationType.NOTE -> "commenting"
                AnnotationType.BOOKMARK -> "bookmarking"
            })
            put("created", annotation.createdDate)
            put("modified", annotation.modifiedDate)

            // Body - the note text or highlight color
            val body = JSONObject().apply {
                put("type", "TextualBody")
                put("value", annotation.noteText.ifBlank { annotation.selectedText })
                put("format", "text/plain")
                if (annotation.type == AnnotationType.HIGHLIGHT || annotation.type == AnnotationType.UNDERLINE) {
                    put("purpose", "highlighting")
                    put("style", "background-color: ${annotation.color.cssColor}")
                }
            }
            put("body", body)

            // Target - the EPUB location via CFI
            val target = JSONObject().apply {
                put("source", annotation.assetId)
                put("selector", JSONObject().apply {
                    put("type", "RangeSelector")
                    put("startSelector", JSONObject().apply {
                        put("type", "FragmentSelector")
                        put("conformsTo", "http://www.w3.org/TR/epub-cfi-20170105/")
                        put("value", annotation.cfiStart)
                    })
                    put("endSelector", JSONObject().apply {
                        put("type", "FragmentSelector")
                        put("conformsTo", "http://www.w3.org/TR/epub-cfi-20170105/")
                        put("value", annotation.cfiEnd)
                    })
                })
            }
            put("target", target)
        }
    }

    /**
     * Export all annotations as W3C Web Annotations JSON
     */
    fun exportAsWebAnnotations(annotations: List<Annotation>): String {
        val array = JSONArray()
        for (annotation in annotations.filterNot { it.isDeleted }) {
            array.put(annotationToWebAnnotationJson(annotation))
        }
        return JSONObject().apply {
            put("@context", "http://www.w3.org/ns/anno.jsonld")
            put("type", "AnnotationCollection")
            put("items", array)
        }.toString(2)
    }
}

/**
 * Custom View for rendering highlights as overlay (for PDF or custom rendering)
 */
class HighlightOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val noteIndicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 12f
        color = Color.WHITE
    }

    // List of highlights to render (in view coordinates)
    private var highlights: List<HighlightRect> = emptyList()

    data class HighlightRect(
        val rect: RectF,
        val color: AnnotationColor,
        val type: AnnotationType,
        val annotationId: String,
        val hasNote: Boolean = false
    )

    fun setHighlights(highlights: List<HighlightRect>) {
        this.highlights = highlights
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        for (highlight in highlights) {
            drawHighlight(canvas, highlight)
        }
    }

    private fun drawHighlight(canvas: Canvas, highlight: HighlightRect) {
        val colorInt = ComposeColor(highlight.color.composeColor).toArgb()

        when (highlight.type) {
            AnnotationType.HIGHLIGHT, AnnotationType.NOTE -> {
                // Draw highlight background with alpha
                highlightPaint.color = ColorUtils.setAlphaComponent(colorInt, 100)
                canvas.drawRect(highlight.rect, highlightPaint)

                // Draw note indicator if has note
                if (highlight.hasNote) {
                    drawNoteIndicator(canvas, highlight)
                }
            }
            AnnotationType.UNDERLINE -> {
                // Draw underline
                underlinePaint.color = colorInt
                val baseline = highlight.rect.bottom
                canvas.drawLine(
                    highlight.rect.left,
                    baseline,
                    highlight.rect.right,
                    baseline,
                    underlinePaint
                )
            }
            AnnotationType.BOOKMARK -> {
                // Draw bookmark indicator (triangle at margin)
                drawBookmarkIndicator(canvas, highlight)
            }
        }
    }

    private fun drawNoteIndicator(canvas: Canvas, highlight: HighlightRect) {
        val indicatorSize = 16f
        val x = highlight.rect.right - indicatorSize - 4
        val y = highlight.rect.top - indicatorSize - 4

        // Draw small circle indicator
        noteIndicatorPaint.color = ComposeColor(highlight.color.composeColor).toArgb()
        canvas.drawCircle(x + indicatorSize / 2, y + indicatorSize / 2, indicatorSize / 2, noteIndicatorPaint)

        // Draw "note" text or icon
        textPaint.color = Color.WHITE
        canvas.drawText("Ã°Å¸â€œÂ", x, y + indicatorSize, textPaint)
    }

    private fun drawBookmarkIndicator(canvas: Canvas, highlight: HighlightRect) {
        val path = Path()
        val x = highlight.rect.left - 20
        val y = highlight.rect.centerY()
        val size = 16f

        path.moveTo(x, y - size)
        path.lineTo(x + size, y)
        path.lineTo(x, y + size)
        path.close()

        noteIndicatorPaint.color = Color.RED
        canvas.drawPath(path, noteIndicatorPaint)
    }

    /**
     * Check if a point touches any highlight
     */
    fun getHighlightAt(x: Float, y: Float): HighlightRect? {
        return highlights.firstOrNull { it.rect.contains(x, y) }
    }
}

/**
 * Helper for converting CFI to screen coordinates
 */
class CfiToScreenMapper {

    /**
     * Convert CFI range to screen rects via JavaScript bridge
     * This would be called from the JavaScript side when highlights are created
     */
    fun getScreenRectsForCfi(
        javaScriptBridge: JavaScriptBridge,
        cfiRange: String,
        onResult: (List<RectF>) -> Unit
    ) {
        // This requires JavaScript implementation to measure element positions
        // The JS bridge would need a method like "getRectsForCfi(cfiRange)"
        // For now, we'll use the onTextSelected callback which provides rects
    }
}

/**
 * Annotation data class for JSON serialization (W3C Web Annotation format)
 */
data class WebAnnotation(
    val contextJsonLd: String = "http://www.w3.org/ns/anno.jsonld",
    val id: String,
    val type: String = "Annotation",
    val motivation: String,
    val body: WebAnnotationBody,
    val target: WebAnnotationTarget,
    val created: Long,
    val modified: Long
)

data class WebAnnotationBody(
    val type: String = "TextualBody",
    val value: String,
    val format: String = "text/plain",
    val purpose: String? = null,
    val style: String? = null
)

data class WebAnnotationTarget(
    val source: String,
    val selector: WebAnnotationSelector
)

data class WebAnnotationSelector(
    val type: String = "RangeSelector",
    val startSelector: WebAnnotationFragmentSelector,
    val endSelector: WebAnnotationFragmentSelector
)

data class WebAnnotationFragmentSelector(
    val type: String = "FragmentSelector",
    val conformsTo: String = "http://www.w3.org/TR/epub-cfi-20170105/",
    val value: String
)