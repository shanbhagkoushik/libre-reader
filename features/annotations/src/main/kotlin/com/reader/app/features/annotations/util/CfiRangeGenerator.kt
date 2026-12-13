package com.reader.app.features.annotations.util

import com.example.epub.cfi.Cfi
import com.example.epub.cfi.CfiParser
import com.example.epub.cfi.CfiRange
import com.example.epub.cfi.CfiPathStep
import com.example.epub.cfi.TextLocation
import com.reader.app.features.annotations.model.Annotation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * CFI Range Generator - Creates CFI ranges from text selections in EPUB WebView.
 * Communicates with JavaScript bridge to get precise text positions.
 */
class CfiRangeGenerator(
    private val javaScriptBridge: com.epub.renderer.JavaScriptBridge?,
    private val coroutineScope: CoroutineScope
) {

    companion object {
        const val MAX_CONTEXT_LENGTH = 50
        const val MIN_SELECTION_LENGTH = 1
    }

    /**
     * Generate CFI range from a text selection in the WebView.
     * This calls the JavaScript bridge to get the CFI for the current selection.
     */
    fun generateFromSelection(
        onResult: (CfiRangeResult) -> Unit
    ) {
        javaScriptBridge?.let { bridge ->
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    // Request CFI range from JavaScript
                    bridge.getCfiRangeForSelection { jsResult ->
                        val result = parseJsResult(jsResult)
                        onResult(result)
                    }
                } catch (e: Exception) {
                    onResult(CfiRangeResult.Error(e.message ?: "Unknown error"))
                }
            }
        } ?: onResult(CfiRangeResult.Error("JavaScript bridge not available"))
    }

    /**
     * Generate CFI range from explicit start/end CFIs (e.g., from long press selection handles)
     */
    fun generateFromCfiRange(
        startCfi: String,
        endCfi: String,
        selectedText: String,
        onResult: (CfiRangeResult) -> Unit
    ) {
        coroutineScope.launch(Dispatchers.IO) {
            try {
                val parser = CfiParser()
                val start = parser.parse(startCfi)
                val end = parser.parse(endCfi)

                // Verify they're in the same spine item
                if (!isSameSpineItem(start, end)) {
                    onResult(CfiRangeResult.Error("Selection spans multiple chapters"))
                    return@launch
                }

                val chapterIndex = getSpineIndex(start) ?: 0
                val range = CfiRange(start, end)

                // Extract context text for verification
                val contextBefore = selectedText.take(MAX_CONTEXT_LENGTH)
                val contextAfter = selectedText.takeLast(MAX_CONTEXT_LENGTH)

                onResult(CfiRangeResult.Success(
                    cfiRange = range.toString(),
                    cfiStart = startCfi,
                    cfiEnd = endCfi,
                    chapterIndex = chapterIndex,
                    selectedText = selectedText,
                    contextBefore = contextBefore,
                    contextAfter = contextAfter
                ))
            } catch (e: Exception) {
                onResult(CfiRangeResult.Error(e.message ?: "Failed to generate CFI range"))
            }
        }
    }

    /**
     * Generate CFI for a bookmark position (single point, no range)
     */
    fun generateBookmarkCfi(
        cfi: String,
        onResult: (CfiRangeResult) -> Unit
    ) {
        coroutineScope.launch(Dispatchers.IO) {
            try {
                val parser = CfiParser()
                val parsed = parser.parse(cfi)
                val chapterIndex = getSpineIndex(parsed) ?: 0

                onResult(CfiRangeResult.Success(
                    cfiRange = cfi,
                    cfiStart = cfi,
                    cfiEnd = cfi,
                    chapterIndex = chapterIndex,
                    selectedText = "",
                    contextBefore = "",
                    contextAfter = ""
                ))
            } catch (e: Exception) {
                onResult(CfiRangeResult.Error(e.message ?: "Failed to generate bookmark CFI"))
            }
        }
    }

    /**
     * Create CFI range from JavaScript-provided selection data
     */
    fun createFromJsSelection(
        jsSelection: Map<String, Any>
    ): CfiRangeResult {
        return try {
            val cfiRange = jsSelection["cfiRange"] as? String ?: return CfiRangeResult.Error("Missing cfiRange")
            val cfiStart = jsSelection["cfiStart"] as? String ?: return CfiRangeResult.Error("Missing cfiStart")
            val cfiEnd = jsSelection["cfiEnd"] as? String ?: return CfiRangeResult.Error("Missing cfiEnd")
            val selectedText = jsSelection["selectedText"] as? String ?: ""
            val chapterIndex = (jsSelection["chapterIndex"] as? Number)?.toInt() ?: -1
            val contextBefore = jsSelection["contextBefore"] as? String ?: selectedText.take(MAX_CONTEXT_LENGTH)
            val contextAfter = jsSelection["contextAfter"] as? String ?: selectedText.takeLast(MAX_CONTEXT_LENGTH)

            // Validate CFIs
            val parser = CfiParser()
            parser.parse(cfiStart)
            parser.parse(cfiEnd)

            CfiRangeResult.Success(
                cfiRange = cfiRange,
                cfiStart = cfiStart,
                cfiEnd = cfiEnd,
                chapterIndex = chapterIndex,
                selectedText = selectedText,
                contextBefore = contextBefore,
                contextAfter = contextAfter
            )
        } catch (e: Exception) {
            CfiRangeResult.Error(e.message ?: "Invalid JavaScript selection data")
        }
    }

    /**
     * Verify that a CFI range still matches the current text content
     * (useful for detecting content changes after book updates)
     */
    fun verifyCfiRange(
        cfiRange: String,
        expectedText: String,
        onResult: (Boolean) -> Unit
    ) {
        javaScriptBridge?.let { bridge ->
            coroutineScope.launch(Dispatchers.IO) {
                bridge.verifyCfiRange(cfiRange, expectedText) { matches ->
                    onResult(matches)
                }
            }
        } ?: onResult(false)
    }

    /**
     * Get the text content at a CFI range (for verification/export)
     */
    fun getTextAtCfiRange(
        cfiRange: String,
        onResult: (String?) -> Unit
    ) {
        javaScriptBridge?.let { bridge ->
            coroutineScope.launch(Dispatchers.IO) {
                bridge.getTextAtCfiRange(cfiRange) { text ->
                    onResult(text)
                }
            }
        } ?: onResult(null)
    }

    // Private helper methods

    private fun parseJsResult(jsResult: String): CfiRangeResult {
        return try {
            val json = JSONObject(jsResult)
            val cfiRange = json.getString("cfiRange")
            val cfiStart = json.getString("cfiStart")
            val cfiEnd = json.getString("cfiEnd")
            val selectedText = json.optString("selectedText", "")
            val chapterIndex = json.optInt("chapterIndex", -1)
            val contextBefore = json.optString("contextBefore", selectedText.take(MAX_CONTEXT_LENGTH))
            val contextAfter = json.optString("contextAfter", selectedText.takeLast(MAX_CONTEXT_LENGTH))

            CfiRangeResult.Success(
                cfiRange = cfiRange,
                cfiStart = cfiStart,
                cfiEnd = cfiEnd,
                chapterIndex = chapterIndex,
                selectedText = selectedText,
                contextBefore = contextBefore,
                contextAfter = contextAfter
            )
        } catch (e: Exception) {
            CfiRangeResult.Error("Failed to parse JavaScript result: ${e.message}")
        }
    }

    private fun isSameSpineItem(cfi1: com.example.epub.cfi.Cfi, cfi2: com.example.epub.cfi.Cfi): Boolean {
        val spineId1 = com.example.epub.cfi.CfiUtils.getSpineItemId(cfi1)
        val spineId2 = com.example.epub.cfi.CfiUtils.getSpineItemId(cfi2)
        return spineId1 == spineId2 && spineId1 != null
    }

    private fun getSpineIndex(cfi: com.example.epub.cfi.Cfi): Int? {
        return com.example.epub.cfi.CfiUtils.getSpineIndex(cfi)
    }
}

/**
 * Result of CFI range generation
 */
sealed class CfiRangeResult {
    data class Success(
        val cfiRange: String,
        val cfiStart: String,
        val cfiEnd: String,
        val chapterIndex: Int,
        val selectedText: String,
        val contextBefore: String,
        val contextAfter: String
    ) : CfiRangeResult()

    data class Error(val message: String) : CfiRangeResult()
}

/**
 * Extension functions for AnnotationManager to create annotations from CFI range results
 */
fun CfiRangeResult.Success.toAnnotationParams(
    assetId: String,
    type: com.reader.app.features.annotations.model.AnnotationType = com.reader.app.features.annotations.model.AnnotationType.HIGHLIGHT,
    color: com.reader.app.features.annotations.model.AnnotationColor = com.reader.app.features.annotations.model.AnnotationColor.YELLOW,
    deviceId: String = "",
    noteText: String = ""
): AnnotationCreationParams {
    return AnnotationCreationParams(
        assetId = assetId,
        type = type,
        color = color,
        cfiRange = cfiRange,
        cfiStart = cfiStart,
        cfiEnd = cfiEnd,
        chapterIndex = chapterIndex,
        selectedText = selectedText,
        noteText = noteText,
        locationContext = JSONObject().apply {
            put("contextBefore", contextBefore)
            put("contextAfter", contextAfter)
        }.toString(),
        deviceId = deviceId
    )
}

/**
 * Parameters for creating an annotation
 */
data class AnnotationCreationParams(
    val assetId: String,
    val type: com.reader.app.features.annotations.model.AnnotationType,
    val color: com.reader.app.features.annotations.model.AnnotationColor,
    val cfiRange: String,
    val cfiStart: String,
    val cfiEnd: String,
    val chapterIndex: Int,
    val selectedText: String,
    val noteText: String,
    val locationContext: String,
    val deviceId: String
)

/**
 * JavaScript interface for CFI range generation
 * Add this to the WebView JavaScript bridge
 */
interface CfiJavaScriptInterface {

    /**
     * Get CFI range for current text selection
     * Expected JS implementation:
     * function getCfiRangeForSelection() {
     *   const selection = window.getSelection();
     *   if (!selection.rangeCount) return null;
     *   const range = selection.getRangeAt(0);
     *   return {
     *     cfiRange: EPUBcfi.generateCfiRange(range),
     *     cfiStart: EPUBcfi.generateCfi(range.startContainer, range.startOffset),
     *     cfiEnd: EPUBcfi.generateCfi(range.endContainer, range.endOffset),
     *     selectedText: selection.toString(),
     *     chapterIndex: getCurrentChapterIndex(),
     *     contextBefore: getContextBefore(range),
     *     contextAfter: getContextAfter(range)
     *   };
     * }
     */
    fun getCfiRangeForSelection(callback: (String) -> Unit)

    /**
     * Verify that a CFI range matches expected text
     */
    fun verifyCfiRange(cfiRange: String, expectedText: String, callback: (Boolean) -> Unit)

    /**
     * Get text content at a CFI range
     */
    fun getTextAtCfiRange(cfiRange: String, callback: (String?) -> Unit)

    /**
     * Add highlight to WebView (for rendering)
     */
    fun addHighlight(cfiRange: String, color: String, note: String): String?

    /**
     * Remove highlight from WebView
     */
    fun removeHighlight(highlightId: String): Boolean

    /**
     * Update highlight color in WebView
     */
    fun updateHighlightColor(highlightId: String, color: String): Boolean

    /**
     * Update highlight note in WebView
     */
    fun updateHighlightNote(highlightId: String, note: String): Boolean

    /**
     * Get all highlights from WebView
     */
    fun getHighlights(): String

    /**
     * Get screen rect for CFI range (for popup positioning)
     */
    fun getRectForCfiRange(cfiRange: String): String
}

/**
 * CFI Generator for creating CFIs from known positions
 * Useful when you have element IDs and offsets
 */
class CfiGenerator {

    private val parser = CfiParser()

    /**
     * Generate CFI for a specific element by ID
     */
    fun generateForElement(
        spineIndex: Int,
        spineItemId: String,
        elementId: String,
        textOffset: Int = 0
    ): String {
        val spineStep = CfiPathStep(
            index = (spineIndex + 1) * 2 + 4,
            idAssertion = spineItemId
        )
        val elementStep = CfiPathStep(
            index = 2, // body is typically index 2 in HTML
            idAssertion = elementId
        )
        val textLocation = if (textOffset > 0) TextLocation(start = textOffset, end = textOffset) else null
        return parser.generate(listOf(spineStep, elementStep), textLocation).cfiString
    }

    /**
     * Generate CFI range between two elements
     */
    fun generateRange(
        spineIndex: Int,
        spineItemId: String,
        startElementId: String,
        startOffset: Int,
        endElementId: String,
        endOffset: Int
    ): CfiRange {
        val startCfi = generateForElement(spineIndex, spineItemId, startElementId, startOffset)
        val endCfi = generateForElement(spineIndex, spineItemId, endElementId, endOffset)
        return CfiRange(parser.parse(startCfi), parser.parse(endCfi))
    }

    /**
     * Generate CFI for text range within a single element
     */
    fun generateTextRange(
        spineIndex: Int,
        spineItemId: String,
        elementId: String,
        startOffset: Int,
        endOffset: Int,
        selectedText: String
    ): CfiRange {
        return parser.createTextRangeCfi(
            spineIndex = spineIndex,
            spineItemId = spineItemId,
            elementPath = listOf(
                CfiPathStep((spineIndex + 1) * 2 + 4, spineItemId),
                CfiPathStep(2, elementId)
            ),
            startOffset = startOffset,
            endOffset = endOffset,
            textBefore = selectedText.take(CfiRangeGenerator.MAX_CONTEXT_LENGTH),
            textAfter = selectedText.takeLast(CfiRangeGenerator.MAX_CONTEXT_LENGTH)
        )
    }
}

/**
 * Utilities for working with CFI ranges in annotations
 */
object CfiAnnotationUtils {

    /**
     * Check if two annotations overlap
     */
    fun annotationsOverlap(a1: Annotation, a2: Annotation): Boolean {
        if (a1.assetId != a2.assetId) return false
        if (a1.chapterIndex != a2.chapterIndex) return false

        val parser = CfiParser()
        try {
            val range1 = parser.parse(a1.cfiRange)
            val range2 = parser.parse(a2.cfiRange)
            // Simplified overlap check - in reality would need proper CFI comparison
            return cfiRangesOverlap(range1, range2)
        } catch (e: Exception) {
            return false
        }
    }

    private fun cfiRangesOverlap(range1: Cfi, range2: Cfi): Boolean {
        // This is a simplified check - proper implementation would compare CFI positions
        val start1 = range1.start.textLocation?.start ?: 0
        val end1 = range1.end.textLocation?.end ?: Int.MAX_VALUE
        val start2 = range2.start.textLocation?.start ?: 0
        val end2 = range2.end.textLocation?.end ?: Int.MAX_VALUE

        return start1 < end2 && start2 < end1
    }

    /**
     * Merge overlapping annotations of the same type/color
     */
    fun mergeOverlappingAnnotations(annotations: List<Annotation>): List<Annotation> {
        if (annotations.size <= 1) return annotations

        val sorted = annotations.sortedBy { it.cfiStart }
        val merged = mutableListOf<Annotation>()

        var current = sorted[0]
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if (canMerge(current, next)) {
                current = mergeAnnotations(current, next)
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }

    private fun canMerge(a1: Annotation, a2: Annotation): Boolean {
        return a1.assetId == a2.assetId &&
               a1.type == a2.type &&
               a1.color == a2.color &&
               a1.chapterIndex == a2.chapterIndex &&
               annotationsOverlap(a1, a2)
    }

    private fun mergeAnnotations(a1: Annotation, a2: Annotation): Annotation {
        // Merge the text and expand the range
        val combinedText = "${a1.selectedText} ${a2.selectedText}".trim()
        val parser = CfiParser()
        val range1 = parser.parse(a1.cfiRange)
        val range2 = parser.parse(a2.cfiRange)

        // Use the earlier start and later end
        val start = if (parser.compare(range1.start.cfiString, range2.start.cfiString) <= 0) range1.start else range2.start
        val end = if (parser.compare(range1.end.cfiString, range2.end.cfiString) >= 0) range1.end else range2.end

        return a1.copy(
            cfiRange = CfiRange(start, end).toString(),
            cfiStart = start.cfiString,
            cfiEnd = end.cfiString,
            selectedText = combinedText,
            modifiedDate = System.currentTimeMillis(),
            version = maxOf(a1.version, a2.version) + 1
        )
    }

    /**
     * Sort annotations by reading order
     */
    fun sortByReadingOrder(annotations: List<Annotation>): List<Annotation> {
        return annotations.sortedWith(compareBy(
            { it.chapterIndex },
            { it.cfiStart }
        ))
    }

    /**
     * Group annotations by chapter
     */
    fun groupByChapter(annotations: List<Annotation>): Map<Int, List<Annotation>> {
        return annotations
            .filter { it.chapterIndex >= 0 }
            .groupBy { it.chapterIndex }
            .mapValues { (_, annos) -> sortByReadingOrder(annos) }
    }
}