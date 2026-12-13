package com.reader.app.data.repository

import com.reader.app.core.dao.AnnotationDao
import com.reader.app.core.model.AnnotationEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnnotationRepositoryImpl @Inject constructor(
    private val annotationDao: AnnotationDao
) : AnnotationRepository {

    override suspend fun insert(annotation: AnnotationEntity): Long = annotationDao.insert(annotation)

    override suspend fun insertAll(annotations: List<AnnotationEntity>): List<Long> = annotationDao.insertAll(annotations)

    override suspend fun update(annotation: AnnotationEntity): Int = annotationDao.update(annotation)

    override suspend fun deleteByAnnotationId(annotationId: String): Int = annotationDao.deleteByAnnotationId(annotationId)

    override suspend fun deleteAllForBook(assetId: String): Int = annotationDao.deleteAllForBook(assetId)

    override suspend fun getByAnnotationId(annotationId: String): AnnotationEntity? = annotationDao.getByAnnotationId(annotationId)

    override fun getAnnotationsForBook(assetId: String): Flow<List<AnnotationEntity>> = annotationDao.getAnnotationsForBook(assetId)

    override fun getAnnotationsByType(assetId: String, type: Int): Flow<List<AnnotationEntity>> = annotationDao.getAnnotationsByType(assetId, type)

    override suspend fun getAnnotationsByTypeAndColor(assetId: String, type: Int, color: Int): List<AnnotationEntity> = annotationDao.getAnnotationsByTypeAndColor(assetId, type, color)

    override suspend fun getAnnotationsForChapter(assetId: String, chapterIndex: Int): List<AnnotationEntity> = annotationDao.getAnnotationsForChapter(assetId, chapterIndex)

    override suspend fun getAnnotationsAtCfi(assetId: String, cfiPattern: String): List<AnnotationEntity> = annotationDao.getAnnotationsAtCfi(assetId, cfiPattern)

    override suspend fun getRecentAnnotations(limit: Int): List<AnnotationEntity> = annotationDao.getRecentAnnotations(limit)

    override suspend fun getAnnotationsBySyncStatus(status: Int): List<AnnotationEntity> = annotationDao.getAnnotationsBySyncStatus(status)

    override suspend fun getAnnotationCountForBook(assetId: String): Int = annotationDao.getAnnotationCountForBook(assetId)

    override suspend fun getAnnotationCountByType(assetId: String, type: Int): Int = annotationDao.getAnnotationCountByType(assetId, type)

    override suspend fun updateNoteText(annotationId: String, noteText: String): Int = annotationDao.updateNoteText(annotationId, noteText, System.currentTimeMillis())

    override suspend fun updateHighlightColor(annotationId: String, color: Int): Int = annotationDao.updateHighlightColor(annotationId, color, System.currentTimeMillis())

    override suspend fun softDelete(annotationId: String): Int = annotationDao.softDelete(annotationId, System.currentTimeMillis())

    override suspend fun updateSyncStatus(annotationId: String, status: Int): Int = annotationDao.updateSyncStatus(annotationId, status)

    override suspend fun incrementVersion(annotationId: String): Int = annotationDao.incrementVersion(annotationId, System.currentTimeMillis())

    override suspend fun getAnnotationsForBooks(assetIds: List<String>): List<AnnotationEntity> = annotationDao.getAnnotationsForBooks(assetIds)

    override suspend fun getUnsyncedAnnotations(deviceId: String): List<AnnotationEntity> = annotationDao.getUnsyncedAnnotations(deviceId)
}
