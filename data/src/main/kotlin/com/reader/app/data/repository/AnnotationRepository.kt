package com.reader.app.data.repository

import com.reader.app.core.model.AnnotationEntity
import kotlinx.coroutines.flow.Flow

interface AnnotationRepository {

    suspend fun insert(annotation: AnnotationEntity): Long

    suspend fun insertAll(annotations: List<AnnotationEntity>): List<Long>

    suspend fun update(annotation: AnnotationEntity): Int

    suspend fun deleteByAnnotationId(annotationId: String): Int

    suspend fun deleteAllForBook(assetId: String): Int

    suspend fun getByAnnotationId(annotationId: String): AnnotationEntity?

    fun getAnnotationsForBook(assetId: String): Flow<List<AnnotationEntity>>

    fun getAnnotationsByType(assetId: String, type: Int): Flow<List<AnnotationEntity>>

    suspend fun getAnnotationsByTypeAndColor(assetId: String, type: Int, color: Int): List<AnnotationEntity>

    suspend fun getAnnotationsForChapter(assetId: String, chapterIndex: Int): List<AnnotationEntity>

    suspend fun getAnnotationsAtCfi(assetId: String, cfiPattern: String): List<AnnotationEntity>

    suspend fun getRecentAnnotations(limit: Int): List<AnnotationEntity>

    suspend fun getAnnotationsBySyncStatus(status: Int): List<AnnotationEntity>

    suspend fun getAnnotationCountForBook(assetId: String): Int

    suspend fun getAnnotationCountByType(assetId: String, type: Int): Int

    suspend fun updateNoteText(annotationId: String, noteText: String): Int

    suspend fun updateHighlightColor(annotationId: String, color: Int): Int

    suspend fun softDelete(annotationId: String): Int

    suspend fun updateSyncStatus(annotationId: String, status: Int): Int

    suspend fun incrementVersion(annotationId: String): Int

    suspend fun getAnnotationsForBooks(assetIds: List<String>): List<AnnotationEntity>

    suspend fun getUnsyncedAnnotations(deviceId: String): List<AnnotationEntity>
}