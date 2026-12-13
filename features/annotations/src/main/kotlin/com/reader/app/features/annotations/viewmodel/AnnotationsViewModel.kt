package com.reader.app.features.annotations.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reader.app.features.annotations.manager.AnnotationManager
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationFilter
import com.reader.app.features.annotations.model.AnnotationType
import com.reader.app.features.annotations.model.AnnotationWithContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AnnotationsViewModel @Inject constructor(
    private val annotationManager: AnnotationManager
) : ViewModel() {

    // Current book ID being viewed
    private var currentAssetId: String? = null

    // All annotations for current book
    private val _annotations = MutableStateFlow<List<Annotation>>(emptyList())
    val annotations: StateFlow<List<Annotation>> = _annotations

    // Filtered annotations
    private val _filter = MutableStateFlow(AnnotationFilter())
    val filter: StateFlow<AnnotationFilter> = _filter

    private val _filteredAnnotations = MutableStateFlow<List<Annotation>>(emptyList())
    val filteredAnnotations: StateFlow<List<Annotation>> = _filteredAnnotations

    // Loading state
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    // Error state
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    // Selected annotation for editing
    private val _selectedAnnotation = MutableStateFlow<Annotation?>(null)
    val selectedAnnotation: StateFlow<Annotation?> = _selectedAnnotation

    // Annotation counts
    private val _counts = mutableStateOf(AnnotationCounts(0, 0, 0, 0))
    var counts: AnnotationCounts by mutableStateOf(AnnotationCounts(0, 0, 0, 0))
        private set

    data class AnnotationCounts(
        val total: Int,
        val highlights: Int,
        val notes: Int,
        val bookmarks: Int
    )

    init {
        // Combine annotations and filter for filtered results
        viewModelScope.launch {
            combine(annotations, filter) { annos, filter ->
                annos.filter { annotation ->
                    filterMatches(annotation, filter)
                }
            }.collect { filtered ->
                _filteredAnnotations.value = filtered
            }
        }
    }

    /**
     * Set the current book and load annotations
     */
    fun setBook(assetId: String) {
        currentAssetId = assetId
        loadAnnotations(assetId)
        loadCounts(assetId)
    }

    private fun loadAnnotations(assetId: String) {
        _isLoading.value = true
        _error.value = null

        viewModelScope.launch {
            try {
                annotationManager.getAnnotationsForBook(assetId)
                    .collect { annotationList ->
                        _annotations.value = annotationList
                        _isLoading.value = false
                    }
            } catch (e: Exception) {
                _error.value = e.message
                _isLoading.value = false
            }
        }
    }

    private fun loadCounts(assetId: String) {
        viewModelScope.launch {
            try {
                val total = annotationManager.getAnnotationCount(assetId)
                val highlights = annotationManager.getAnnotationCountByType(assetId, AnnotationType.HIGHLIGHT)
                val notes = annotationManager.getAnnotationCountByType(assetId, AnnotationType.NOTE)
                val bookmarks = annotationManager.getAnnotationCountByType(assetId, AnnotationType.BOOKMARK)

                counts = AnnotationCounts(total, highlights, notes, bookmarks)
            } catch (e: Exception) {
                // Ignore count errors
            }
        }
    }

    /**
     * Update filter and refresh filtered results
     */
    fun updateFilter(newFilter: AnnotationFilter) {
        _filter.value = newFilter
    }

    fun setTypeFilter(type: AnnotationType?) {
        _filter.value = _filter.value.copy(type = type)
    }

    fun setColorFilter(color: AnnotationColor?) {
        _filter.value = _filter.value.copy(color = color)
    }

    fun setChapterFilter(chapterIndex: Int?) {
        _filter.value = _filter.value.copy(chapterIndex = chapterIndex)
    }

    fun setHasNoteFilter(hasNote: Boolean?) {
        _filter.value = _filter.value.copy(hasNote = hasNote)
    }

    fun clearFilters() {
        _filter.value = AnnotationFilter()
    }

    /**
     * Create a new highlight annotation
     */
    suspend fun createHighlight(
        assetId: String,
        cfiRange: String,
        cfiStart: String,
        cfiEnd: String,
        selectedText: String,
        color: AnnotationColor = AnnotationColor.YELLOW,
        chapterIndex: Int = -1,
        deviceId: String = "",
        locationContext: String = ""
    ): Annotation {
        return annotationManager.createHighlight(
            assetId = assetId,
            cfiRange = cfiRange,
            cfiStart = cfiStart,
            cfiEnd = cfiEnd,
            selectedText = selectedText,
            color = color,
            chapterIndex = chapterIndex,
            deviceId = deviceId,
            locationContext = locationContext
        )
    }

    /**
     * Create a new note annotation
     */
    suspend fun createNote(
        assetId: String,
        cfiRange: String,
        cfiStart: String,
        cfiEnd: String,
        selectedText: String,
        noteText: String,
        color: AnnotationColor = AnnotationColor.YELLOW,
        chapterIndex: Int = -1,
        deviceId: String = "",
        locationContext: String = ""
    ): Annotation {
        return annotationManager.createNote(
            assetId = assetId,
            cfiRange = cfiRange,
            cfiStart = cfiStart,
            cfiEnd = cfiEnd,
            selectedText = selectedText,
            noteText = noteText,
            color = color,
            chapterIndex = chapterIndex,
            deviceId = deviceId,
            locationContext = locationContext
        )
    }

    /**
     * Create a new underline annotation
     */
    suspend fun createUnderline(
        assetId: String,
        cfiRange: String,
        cfiStart: String,
        cfiEnd: String,
        selectedText: String,
        chapterIndex: Int = -1,
        deviceId: String = "",
        locationContext: String = ""
    ): Annotation {
        return annotationManager.createUnderline(
            assetId = assetId,
            cfiRange = cfiRange,
            cfiStart = cfiStart,
            cfiEnd = cfiEnd,
            selectedText = selectedText,
            chapterIndex = chapterIndex,
            deviceId = deviceId,
            locationContext = locationContext
        )
    }

    /**
     * Create a new bookmark annotation
     */
    suspend fun createBookmark(
        assetId: String,
        cfiRange: String,
        chapterIndex: Int = -1,
        deviceId: String = "",
        locationContext: String = ""
    ): Annotation {
        return annotationManager.createBookmark(
            assetId = assetId,
            cfiRange = cfiRange,
            chapterIndex = chapterIndex,
            deviceId = deviceId,
            locationContext = locationContext
        )
    }

    /**
     * Update an existing annotation
     */
    suspend fun updateAnnotation(annotation: Annotation): Boolean {
        val result = annotationManager.updateAnnotation(annotation)
        if (result) {
            // Refresh will happen automatically via Flow
        }
        return result
    }

    /**
     * Update note text
     */
    suspend fun updateNoteText(annotationId: String, noteText: String): Boolean {
        return annotationManager.updateNoteText(annotationId, noteText)
    }

    /**
     * Update highlight color
     */
    suspend fun updateHighlightColor(annotationId: String, color: AnnotationColor): Boolean {
        return annotationManager.updateHighlightColor(annotationId, color)
    }

    /**
     * Update annotation type
     */
    suspend fun updateAnnotationType(annotationId: String, newType: AnnotationType): Boolean {
        return annotationManager.updateAnnotationType(annotationId, newType)
    }

    /**
     * Delete an annotation
     */
    suspend fun deleteAnnotation(annotationId: String): Boolean {
        return annotationManager.deleteAnnotation(annotationId)
    }

    /**
     * Select an annotation for editing
     */
    fun selectAnnotation(annotation: Annotation?) {
        _selectedAnnotation.value = annotation
    }

    /**
     * Get annotation by ID
     */
    suspend fun getAnnotation(annotationId: String): Annotation? {
        return annotationManager.getAnnotation(annotationId)
    }

    /**
     * Get annotations for a chapter
     */
    suspend fun getAnnotationsForChapter(assetId: String, chapterIndex: Int): List<Annotation> {
        return annotationManager.getAnnotationsForChapter(assetId, chapterIndex)
    }

    /**
     * Get annotations at CFI location
     */
    suspend fun getAnnotationsAtCfi(assetId: String, cfiPattern: String): List<Annotation> {
        return annotationManager.getAnnotationsAtCfi(assetId, cfiPattern)
    }

    /**
     * Get recent annotations across all books
     */
    suspend fun getRecentAnnotations(limit: Int = 50): List<Annotation> {
        return annotationManager.getRecentAnnotations(limit)
    }

    /**
     * Export annotations for current book
     */
    suspend fun exportAnnotations(): List<Annotation> {
        currentAssetId?.let { assetId ->
            return annotationManager.exportAnnotationsForBook(assetId)
        }
        return emptyList()
    }

    /**
     * Import annotations (from backup/sync)
     */
    suspend fun importAnnotations(annotations: List<Annotation>): Int {
        currentAssetId?.let { assetId ->
            // Filter to only this book's annotations
            val bookAnnotations = annotations.filter { it.assetId == assetId }
            return annotationManager.importAnnotations(bookAnnotations)
        }
        return 0
    }

    /**
     * Get annotations with context (chapter titles)
     */
    suspend fun getAnnotationsWithContext(chapterTitles: Map<Int, String>): List<AnnotationWithContext> {
        currentAssetId?.let { assetId ->
            return annotationManager.getAnnotationsWithContext(assetId, chapterTitles)
        }
        return emptyList()
    }

    /**
     * Sync operations
     */
    suspend fun getUnsyncedAnnotations(deviceId: String): List<Annotation> {
        return annotationManager.getUnsyncedAnnotations(deviceId)
    }

    suspend fun markAsSynced(annotationId: String): Boolean {
        return annotationManager.markAsSynced(annotationId)
    }

    suspend fun markAsConflict(annotationId: String): Boolean {
        return annotationManager.markAsConflict(annotationId)
    }

    private fun filterMatches(annotation: Annotation, filter: AnnotationFilter): Boolean {
        if (annotation.isDeleted && !filter.includeDeleted) return false
        if (filter.type != null && annotation.type != filter.type) return false
        if (filter.color != null && annotation.color != filter.color) return false
        if (filter.chapterIndex != null && annotation.chapterIndex != filter.chapterIndex) return false
        if (filter.hasNote != null && annotation.hasNote != filter.hasNote) return false
        if (filter.startDate != null && annotation.createdDate < filter.startDate!!) return false
        if (filter.endDate != null && annotation.createdDate > filter.endDate!!) return false
        return true
    }
}