package com.reader.app.features.annotations.mapper

import android.graphics.RectF
import com.example.epub.cfi.Cfi
import com.example.epub.cfi.CfiParser
import com.example.epub.cfi.CfiRange
import com.example.epub.cfi.TextLocation
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Mapper between CFI (Canonical Fragment Identifier) and UI positions.
 * Handles conversion between EPUB CFI ranges and screen coordinates for highlight rendering.
 */
class CfiAnnotationMapper(
    private val coroutineScope: CoroutineScope,
    private val javaScriptBridge: com.epub.renderer.JavaScriptBridge?
) {

    companion object {
        private const val CFI_PREFIX = "epubcfi("
        private const val CFI_SUFFIX = ")"
    }

    // Cache for CFI to screen rect mappings
    private val cfiRectCache = ConcurrentHashMap<String, List<RectF>>()

    /**
     * Create an Annotation from a text selection (CFI range + selected text)
     */
    fun createAnnotationFromSelection(
        assetId: String,
        cfiRange: String,
        selectedText: String,
        chapterIndex: Int = -1,
        color: com.reader.app.features.annotations.model.AnnotationColor = com.reader.app.features.annotations.model.AnnotationColor.YELLOW,
        type: AnnotationType = AnnotationType.HIGHLIGHT,
        noteText: String = "",
        deviceId: String = "",
        locationContext: String = ""
    ): Annotation {
        val (cfiStart, cfiEnd) = parseCfiRange(cfiRange)

        return Annotation(
            id = UUID.randomUUID().toString(),
            assetId = assetId,
            type = type,
            color = color,
            chapterIndex = chapterIndex,
            cfiRange = cfiRange,
            cfiStart = cfiStart,
            cfiEnd = cfiEnd,
            selectedText = selectedText,
            noteText = noteText,
            locationContext = locationContext,
            deviceId = deviceId
        )
    }

    /**
     * Parse CFI range into start and end CFIs
     */
    fun parseCfiRange(cfiRange: String): Pair<String, String> {
        val trimmed = cfiRange.trim()

        if (!trimmed.startsWith(CFI_PREFIX) || !trimmed.endsWith(CFI_SUFFIX)) {
            // Not a valid CFI range, return as both start and end
            return trimmed to trimmed
        }

        val content = trimmed.substring(CFI_PREFIX.length, trimmed.length - CFI_SUFFIX.length)

        // Check if it's a range format: epubcfi(start,end)
        if (content.contains(",")) {
            val parts = content.split(",", limit = 2)
            if (parts.size == 2) {
                val start = parts[0].trim()
                val end = parts[1].trim()

                // Ensure both parts have epubcfi() wrapper
                val startCfi = if (start.startsWith(CFI_PREFIX)) start else "$CFI_PREFIX$start$CFI_SUFFIX"
                val endCfi = if (end.startsWith(CFI_PREFIX)) end else "$CFI_PREFIX$end$CFI_SUFFIX"

                return startCfi to endCfi
            }
        }

        // Single CFI - use as both start and end
        return trimmed to trimmed
    }

    /**
     * Generate CFI range from start and end CFIs
     */
    fun generateCfiRange(cfiStart: String, cfiEnd: String): String {
        val start = stripCfiWrapper(cfiStart)
        val end = stripCfiWrapper(cfiEnd)
        return "$CFI_PREFIX$start,$end$CFI_SUFFIX"
    }

    private fun stripCfiWrapper(cfi: String): String {
        val trimmed = cfi.trim()
        if (trimmed.startsWith(CFI_PREFIX) && trimmed.endsWith(CFI_SUFFIX)) {
            return trimmed.substring(CFI_PREFIX.length, trimmed.length - CFI_SUFFIX.length)
        }
        return trimmed
    }

    /**
     * Get screen rectangles for a CFI range (for positioning UI elements)
     * This uses the JavaScript bridge to get actual screen coordinates
     */
    fun getScreenRectsForCfiRange(
        cfiRange: String,
        onResult: (List<RectF>) -> Unit
    ) {
        // Check cache first
        val cached = cfiRectCache[cfiRange]
        if (cached != null) {
            onResult(cached)
            return
        }

        // Request from JavaScript bridge
        javaScriptBridge?.let { bridge ->
            coroutineScope.launch {
                // The JS bridge would need a method like getRectsForCfiRange
                // For now, we'll use the text selection callback mechanism
                requestRectsFromJs(bridge, cfiRange, onResult)
            }
        } ?: onResult(emptyList())
    }

    private fun requestRectsFromJs(
        bridge: com.epub.renderer.JavaScriptBridge,
        cfiRange: String,
        onResult: (List<RectF>) -> Unit
    ) {
        // This would call a JavaScript function to get rects for CFI
        // Example JS function needed: getRectsForCfiRange(cfiRange)
        // Returns array of {left, top, right, bottom} in viewport coordinates

        // For now, return empty and let the JS side push via onTextSelected callback
        onResult(emptyList())
    }

    /**
     * Cache screen rects for a CFI range
     */
    fun cacheScreenRects(cfiRange: String, rects: List<RectF>) {
        cfiRectCache[cfiRange] = rects
    }

    /**
     * Clear cache
     */
    fun clearCache() {
        cfiRectCache.clear()
    }

    /**
     * Convert screen coordinates to CFI range (for creating annotations from touch)
     * This requires JavaScript to get CFI from screen position
     */
    fun getCfiRangeFromScreenPoint(
        x: Float,
        y: Float,
        onResult: (String?) -> Unit
    ) {
        javaScriptBridge?.let { bridge ->
            coroutineScope.launch {
                // Call JS function to get CFI at screen point
                // Example: getCfiAtPoint(x, y)
                requestCfiFromPoint(bridge, x, y, onResult)
            }
        } ?: onResult(null)
    }

    private fun requestCfiFromPoint(
        bridge: com.epub.renderer.JavaScriptBridge,
        x: Float,
        y: Float,
        onResult: (String?) -> Unit
    ) {
        // This would call a JavaScript function to get CFI at screen point
        // For now, return null
        onResult(null)
    }

    /**
     * Validate that a CFI range is well-formed and points to valid content
     */
    fun validateCfiRange(cfiRange: String): Boolean {
        return try {
            val parser = CfiParser()
            val (start, end) = parseCfiRange(cfiRange)
            parser.parse(start)
            parser.parse(end)
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Compare two CFI ranges for ordering (which comes first in reading order)
     */
    fun compareCfiRanges(cfiRange1: String, cfiRange2: String): Int {
        val parser = CfiParser()
        val (start1, _) = parseCfiRange(cfiRange1)
        val (start2, _) = parseCfiRange(cfiRange2)
        return parser.compare(start1, start2)
    }

    /**
     * Check if a CFI position falls within a CFI range
     */
    fun isPositionInRange(positionCfi: String, rangeCfi: String): Boolean {
        val parser = CfiParser()
        val (rangeStart, rangeEnd) = parseCfiRange(rangeCfi)

        val posCompareStart = parser.compare(positionCfi, rangeStart)
        val posCompareEnd = parser.compare(positionCfi, rangeEnd)

        return posCompareStart >= 0 && posCompareEnd <= 0
    }

    /**
     * Get chapter index from CFI
     */
    fun getChapterIndexFromCfi(cfi: String): Int {
        return try {
            val parser = CfiParser()
            val parsed = parser.parse(cfi)
            com.example.epub.cfi.CfiUtils.getSpineIndex(parsed) ?: -1
        } catch (e: Exception) {
            -1
        }
    }

    /**
     * Get text content for a CFI range (for verification/context)
     */
    fun getTextContentForCfiRange(cfiRange: String, onResult: (String?) -> Unit) {
        javaScriptBridge?.let { bridge ->
            coroutineScope.launch {
                bridge.getTextContentAsync(cfiRange) { text ->
                    onResult(text)
                }
            }
        } ?: onResult(null)
    }

    /**
     * Create CFI range from selection callbacks (from JS bridge)
     */
    data class SelectionInfo(
        val cfiRange: String,
        val selectedText: String,
        val rect: com.epub.renderer.model.SelectionRect?
    )

    /**
     * Normalize CFI range (ensure consistent format)
     */
    fun normalizeCfiRange(cfiRange: String): String {
        val parser = CfiParser()
        return try {
            val (start, end) = parseCfiRange(cfiRange)
            val normalizedStart = parser.normalize(start)
            val normalizedEnd = parser.normalize(end)
            generateCfiRange(normalizedStart, normalizedEnd)
        } catch (e: Exception) {
            cfiRange // Return original if parsing fails
        }
    }

    /**
     * Extend CFI range by context characters (for better matching)
     */
    fun extendCfiRangeWithContext(
        cfiRange: String,
        contextChars: Int = 50,
        onResult: (String) -> Unit
    ) {
        // This would require access to the text content to extend the range
        // For now, return the original range
        onResult(cfiRange)
    }

    /**
     * Serialize CFI range for storage/transfer
     */
    fun serializeCfiRange(cfiRange: String): String {
        return normalizeCfiRange(cfiRange)
    }

    /**
     * Deserialize CFI range from storage
     */
    fun deserializeCfiRange(serialized: String): String {
        return serialized // Already normalized
    }

    /**
     * Generate CFI for a specific element by ID
     */
    fun generateCfiForElementId(
        spineIndex: Int,
        spineItemId: String,
        elementId: String
    ): String {
        val parser = CfiParser()
        val spineStepNumber = (spineIndex + 1) * 2 + 4
        val spineStep = com.example.epub.cfi.CfiPathStep(spineStepNumber, spineItemId)
        val elementStep = com.example.epub.cfi.CfiPathStep(0, elementId) // ID assertion
        return parser.generate(listOf(spineStep, elementStep)).cfiString
    }

    /**
     * Generate CFI for text offset within an element
     */
    fun generateCfiForTextOffset(
        spineIndex: Int,
        spineItemId: String,
        elementPath: List<com.example.epub.cfi.CfiPathStep>,
        offset: Int
    ): String {
        val parser = CfiParser()
        val location = TextLocation(start = offset, end = offset)
        return parser.generateForElement(spineIndex, spineItemId, elementPath, location).cfiString
    }
}

/**
 * Helper class for managing highlight positions in the WebView
 */
class HighlightPositionManager(
    private val cfiAnnotationMapper: CfiAnnotationMapper
) {

    // Track highlights by their annotation ID
    private val highlightPositions = mutableMapOf<String, List<RectF>>()

    fun updateHighlightPosition(annotationId: String, rects: List<RectF>) {
        highlightPositions[annotationId] = rects
    }

    fun getHighlightPosition(annotationId: String): List<RectF>? {
        return highlightPositions[annotationId]
    }

    fun removeHighlightPosition(annotationId: String) {
        highlightPositions.remove(annotationId)
    }

    fun clearAll() {
        highlightPositions.clear()
    }

    /**
     * Find highlight at screen coordinates
     */
    fun findHighlightAt(x: Float, y: Float): String? {
        return highlightPositions.entries.firstOrNull { (_, rects) ->
            rects.any { rect -> rect.contains(x, y) }
        }?.key
    }

    /**
     * Get all highlight rects for rendering overlay
     */
    fun getAllHighlightRects(): List<Pair<String, RectF>> {
        val result = mutableListOf<Pair<String, RectF>>()
        highlightPositions.forEach { (id, rects) ->
            rects.forEach { rect ->
                result.add(id to rect)
            }
        }
        return result
    }
}

/**
 * CFI Range utilities for working with ranges
 */
object CfiRangeUtils {

    /**
     * Check if two CFI ranges overlap
     */
    fun rangesOverlap(range1: String, range2: String): Boolean {
        val mapper = CfiAnnotationMapper(
            coroutineScope = kotlinx.coroutines.GlobalScope,
            javaScriptBridge = null
        )
        val (start1, end1) = mapper.parseCfiRange(range1)
        val (start2, end2) = mapper.parseCfiRange(range2)

        val parser = CfiParser()
        val start1VsEnd2 = parser.compare(start1, end2)
        val start2VsEnd1 = parser.compare(start2, end1)

        return start1VsEnd2 <= 0 && start2VsEnd1 <= 0
    }

    /**
     * Merge overlapping or adjacent CFI ranges
     */
    fun mergeRanges(ranges: List<String>): List<String> {
        if (ranges.size <= 1) return ranges

        val mapper = CfiAnnotationMapper(
            coroutineScope = kotlinx.coroutines.GlobalScope,
            javaScriptBridge = null
        )
        val parser = CfiParser()

        val sortedRanges = ranges.sortedWith(compareBy { mapper.parseCfiRange(it).first })

        val merged = mutableListOf<String>()
        var current = sortedRanges[0]

        for (i in 1 until sortedRanges.size) {
            val next = sortedRanges[i]
            val (currentStart, currentEnd) = mapper.parseCfiRange(current)
            val (nextStart, nextEnd) = mapper.parseCfiRange(next)

            val currentEndVsNextStart = parser.compare(currentEnd, nextStart)

            // If overlapping or adjacent (within 1 character), merge
            if (currentEndVsNextStart >= -1) {
                // Merge: keep earlier start, later end
                val newStart = if (parser.compare(currentStart, nextStart) <= 0) currentStart else nextStart
                val newEnd = if (parser.compare(currentEnd, nextEnd) >= 0) currentEnd else nextEnd
                current = mapper.generateCfiRange(newStart, newEnd)
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)

        return merged
    }

    /**
     * Split a CFI range at a specific position
     */
    fun splitRangeAtPosition(range: String, positionCfi: String): Pair<String, String>? {
        val mapper = CfiAnnotationMapper(
            coroutineScope = kotlinx.coroutines.GlobalScope,
            javaScriptBridge = null
        )
        val parser = CfiParser()

        val (start, end) = mapper.parseCfiRange(range)

        val posVsStart = parser.compare(positionCfi, start)
        val posVsEnd = parser.compare(positionCfi, end)

        if (posVsStart <= 0 || posVsEnd >= 0) {
            return null // Position not within range
        }

        val leftRange = mapper.generateCfiRange(start, positionCfi)
        val rightRange = mapper.generateCfiRange(positionCfi, end)

        return leftRange to rightRange
    }
}