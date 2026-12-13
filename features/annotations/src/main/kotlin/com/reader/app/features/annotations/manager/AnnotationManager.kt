package com.reader.app.features.annotations.manager

import com.reader.app.core.model.AnnotationEntity
import com.reader.app.data.repository.AnnotationRepository
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationFilter
import com.reader.app.features.annotations.model.AnnotationMapper
import com.reader.app.features.annotations.model.AnnotationType
import com.reader.app.features.annotations.model.AnnotationWithContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * High-level manager for annotation operations.
 * Handles create, read, update, delete operations with business logic.
 */
@Singleton
class AnnotationManager @Inject constructor(
    private val annotationRepository: AnnotationRepository
) {

    /**
     * Create a new highlight annotation from text selection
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
        val annotation = Annotation(
            id = UUID.randomUUID().toString(),
            assetId = assetId,
            type = AnnotationType.HIGHLIGHT,
            color = color,
            chapterIndex = chapterIndex,
            cfiRange = cfiRange,
            cfiStart = cfiStart,
            cfiEnd = cfiEnd,
            selectedText = selectedText,
            locationContext = locationContext,
            deviceId = deviceId
        )
        val entity = AnnotationMapper.toEntity(annotation)
        annotationRepository.insert(entity)
        return annotation
    }

    /**
     * Create a new note annotation (highlight + note text)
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
        val annotation = Annotation(
            id = UUID.randomUUID().toString(),
            assetId = assetId,
            type = AnnotationType.NOTE,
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
        val entity = AnnotationMapper.toEntity(annotation)
        annotationRepository.insert(entity)
        return annotation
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
        val annotation = Annotation(
            id = UUID.randomUUID().toString(),
            assetId = assetId,
            type = AnnotationType.UNDERLINE,
            color = AnnotationColor.UNDERLINE,
            chapterIndex = chapterIndex,
            cfiRange = cfiRange,
            cfiStart = cfiStart,
            cfiEnd = cfiEnd,
            selectedText = selectedText,
            locationContext = locationContext,
            deviceId = deviceId
        )
        val entity = AnnotationMapper.toEntity(annotation)
        annotationRepository.insert(entity)
        return annotation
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
        val annotation = Annotation(
            id = UUID.randomUUID().toString(),
            assetId = assetId,
            type = AnnotationType.BOOKMARK,
            chapterIndex = chapterIndex,
            cfiRange = cfiRange,
            locationContext = locationContext,
            deviceId = deviceId
        )
        val entity = AnnotationMapper.toEntity(annotation)
        annotationRepository.insert(entity)
        return annotation
    }

    /**
     * Update an existing annotation
     */
    suspend fun updateAnnotation(annotation: Annotation): Boolean {
        val entity = AnnotationMapper.toEntity(annotation.copy(modifiedDate = System.currentTimeMillis(), version = annotation.version + 1))
        return annotationRepository.update(entity) > 0
    }

    /**
     * Update note text for an annotation
     */
    suspend fun updateNoteText(annotationId: String, noteText: String): Boolean {
        return annotationRepository.updateNoteText(annotationId, noteText) > 0
    }

    /**
     * Update highlight color for an annotation
     */
    suspend fun updateHighlightColor(annotationId: String, color: AnnotationColor): Boolean {
        return annotationRepository.updateHighlightColor(annotationId, AnnotationColor.toEntityColor(color)) > 0
    }

    /**
     * Update annotation type (e.g., highlight -> note, highlight -> underline)
     */
    suspend fun updateAnnotationType(annotationId: String, newType: AnnotationType): Boolean {
        val existing = annotationRepository.getByAnnotationId(annotationId)
        return if (existing != null) {
            val annotation = AnnotationMapper.toDomain(existing).withType(newType)
            updateAnnotation(annotation)
        } else false
    }

    /**
     * Soft delete an annotation (marks as deleted, keeps for sync)
     */
    suspend fun deleteAnnotation(annotationId: String): Boolean {
        return annotationRepository.softDelete(annotationId) > 0
    }

    /**
     * Hard delete an annotation (permanent removal)
     */
    suspend fun hardDeleteAnnotation(annotationId: String): Boolean {
        return annotationRepository.deleteByAnnotationId(annotationId) > 0
    }

    /**
     * Delete all annotations for a book
     */
    suspend fun deleteAllForBook(assetId: String): Int {
        return annotationRepository.deleteAllForBook(assetId)
    }

    /**
     * Get a single annotation by ID
     */
    suspend fun getAnnotation(annotationId: String): Annotation? {
        val entity = annotationRepository.getByAnnotationId(annotationId)
        return entity?.let { AnnotationMapper.toDomain(it) }
    }

    /**
     * Get all annotations for a book as a Flow (live updates)
     */
    fun getAnnotationsForBook(assetId: String): Flow<List<Annotation>> {
        return annotationRepository.getAnnotationsForBook(assetId)
            .map { AnnotationMapper.toDomainList(it) }
    }

    /**
     * Get annotations for a book with filter options
     */
    suspend fun getAnnotationsForBookFiltered(assetId: String, filter: AnnotationFilter): List<Annotation> {
        // For complex filtering, we fetch all and filter in memory
        // In a production app, you might want to add more specific DAO queries
        val allAnnotations = annotationRepository.getAnnotationsForBook(assetId).first()
        return AnnotationMapper.toDomainList(allAnnotations).filter { annotation ->
            filterMatches(annotation, filter)
        }
    }

    /**
     * Get annotations by type for a book
     */
    fun getAnnotationsByType(assetId: String, type: AnnotationType): Flow<List<Annotation>> {
        return annotationRepository.getAnnotationsByType(assetId, AnnotationType.toEntityType(type))
            .map { AnnotationMapper.toDomainList(it) }
    }

    /**
     * Get annotations by type and color for a book
     */
    suspend fun getAnnotationsByTypeAndColor(assetId: String, type: AnnotationType, color: AnnotationColor): List<Annotation> {
        val entities = annotationRepository.getAnnotationsByTypeAndColor(
            assetId,
            AnnotationType.toEntityType(type),
            AnnotationColor.toEntityColor(color)
        )
        return AnnotationMapper.toDomainList(entities)
    }

    /**
     * Get annotations for a specific chapter
     */
    suspend fun getAnnotationsForChapter(assetId: String, chapterIndex: Int): List<Annotation> {
        val entities = annotationRepository.getAnnotationsForChapter(assetId, chapterIndex)
        return AnnotationMapper.toDomainList(entities)
    }

    /**
     * Get annotations at a specific CFI location
     */
    suspend fun getAnnotationsAtCfi(assetId: String, cfiPattern: String): List<Annotation> {
        val entities = annotationRepository.getAnnotationsAtCfi(assetId, cfiPattern)
        return AnnotationMapper.toDomainList(entities)
    }

    /**
     * Get recent annotations across all books
     */
    suspend fun getRecentAnnotations(limit: Int = 50): List<Annotation> {
        val entities = annotationRepository.getRecentAnnotations(limit)
        return AnnotationMapper.toDomainList(entities)
    }

    /**
     * Get annotation count for a book
     */
    suspend fun getAnnotationCount(assetId: String): Int {
        return annotationRepository.getAnnotationCountForBook(assetId)
    }

    /**
     * Get annotation count by type for a book
     */
    suspend fun getAnnotationCountByType(assetId: String, type: AnnotationType): Int {
        return annotationRepository.getAnnotationCountByType(assetId, AnnotationType.toEntityType(type))
    }

    /**
     * Get annotations with context (chapter titles, etc.)
     */
    suspend fun getAnnotationsWithContext(
        assetId: String,
        chapterTitles: Map<Int, String>
    ): List<AnnotationWithContext> {
        val annotations = getAnnotationsForBookFiltered(assetId, AnnotationFilter())
        return annotations.map { annotation ->
            AnnotationWithContext(
                annotation = annotation,
                chapterTitle = chapterTitles[annotation.chapterIndex]
            )
        }
    }

    /**
     * Export annotations for a book as a list for sharing/backup
     */
    suspend fun exportAnnotationsForBook(assetId: String): List<Annotation> {
        val entities = annotationRepository.getAnnotationsForBook(assetId).first()
        return AnnotationMapper.toDomainList(entities).filterNot { it.isDeleted }
    }

    /**
     * Import annotations (e.g., from backup or sync)
     */
    suspend fun importAnnotations(annotations: List<Annotation>): Int {
        val entities = AnnotationMapper.toEntityList(annotations)
        val results = annotationRepository.insertAll(entities)
        return results.count { it > 0 }
    }

    /**
     * Sync operations
     */
    suspend fun getUnsyncedAnnotations(deviceId: String): List<Annotation> {
        val entities = annotationRepository.getUnsyncedAnnotations(deviceId)
        return AnnotationMapper.toDomainList(entities)
    }

    suspend fun markAsSynced(annotationId: String): Boolean {
        return annotationRepository.updateSyncStatus(annotationId, 1) > 0 // SYNC_SYNCED = 1
    }

    suspend fun updateSyncStatus(annotationId: String, status: Int): Boolean {
        return annotationRepository.updateSyncStatus(annotationId, status) > 0
    }

    suspend fun markAsConflict(annotationId: String): Boolean {
        return annotationRepository.updateSyncStatus(annotationId, 2) > 0 // SYNC_CONFLICT = 2
    }

    suspend fun incrementVersion(annotationId: String): Boolean {
        return annotationRepository.incrementVersion(annotationId) > 0
    }

    /**
     * Resolve conflict between local and remote annotation
     * Strategy: last-write-wins based on modifiedDate
     */
    suspend fun resolveConflict(local: Annotation, remote: Annotation): Annotation {
        return if (local.modifiedDate >= remote.modifiedDate) {
            local.copy(syncStatus = 1, version = local.version + 1) // Keep local, mark synced
        } else {
            remote.copy(syncStatus = 1, version = remote.version + 1) // Take remote, mark synced
        }
    }

    /**
     * Check if filter matches annotation
     */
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