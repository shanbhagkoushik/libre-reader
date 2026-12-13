package com.reader.app.core.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.reader.app.core.model.AnnotationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnnotationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(annotation: AnnotationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(annotations: List<AnnotationEntity>): List<Long>

    @Update
    suspend fun update(annotation: AnnotationEntity): Int

    @Update
    suspend fun updateAll(annotations: List<AnnotationEntity>): Int

    @Query("DELETE FROM annotations WHERE annotation_id = :annotationId")
    suspend fun deleteByAnnotationId(annotationId: String): Int

    @Query("DELETE FROM annotations WHERE asset_id = :assetId")
    suspend fun deleteAllForBook(assetId: String): Int

    @Query("SELECT * FROM annotations WHERE annotation_id = :annotationId")
    suspend fun getByAnnotationId(annotationId: String): AnnotationEntity?

    @Query("SELECT * FROM annotations WHERE asset_id = :assetId AND is_deleted = 0 ORDER BY chapter_index ASC, cfi_start ASC")
    fun getAnnotationsForBook(assetId: String): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE asset_id = :assetId AND type = :type AND is_deleted = 0 ORDER BY chapter_index ASC, cfi_start ASC")
    fun getAnnotationsByType(assetId: String, type: Int): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE asset_id = :assetId AND type = :type AND color = :color AND is_deleted = 0")
    suspend fun getAnnotationsByTypeAndColor(assetId: String, type: Int, color: Int): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE asset_id = :assetId AND chapter_index = :chapterIndex AND is_deleted = 0 ORDER BY cfi_start ASC")
    suspend fun getAnnotationsForChapter(assetId: String, chapterIndex: Int): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE asset_id = :assetId AND cfi_range LIKE :cfiPattern AND is_deleted = 0")
    suspend fun getAnnotationsAtCfi(assetId: String, cfiPattern: String): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE is_deleted = 0 ORDER BY created_date DESC LIMIT :limit")
    suspend fun getRecentAnnotations(limit: Int): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE sync_status = :status AND is_deleted = 0")
    suspend fun getAnnotationsBySyncStatus(status: Int): List<AnnotationEntity>

    @Query("SELECT COUNT(*) FROM annotations WHERE asset_id = :assetId AND is_deleted = 0")
    suspend fun getAnnotationCountForBook(assetId: String): Int

    @Query("SELECT COUNT(*) FROM annotations WHERE asset_id = :assetId AND type = :type AND is_deleted = 0")
    suspend fun getAnnotationCountByType(assetId: String, type: Int): Int

    @Query("UPDATE annotations SET note_text = :noteText, modified_date = :timestamp, sync_status = 0 WHERE annotation_id = :annotationId")
    suspend fun updateNoteText(annotationId: String, noteText: String, timestamp: Long): Int

    @Query("UPDATE annotations SET color = :color, modified_date = :timestamp, sync_status = 0 WHERE annotation_id = :annotationId")
    suspend fun updateHighlightColor(annotationId: String, color: Int, timestamp: Long): Int

    @Query("UPDATE annotations SET is_deleted = 1, modified_date = :timestamp, sync_status = 0 WHERE annotation_id = :annotationId")
    suspend fun softDelete(annotationId: String, timestamp: Long): Int

    @Query("UPDATE annotations SET sync_status = :status WHERE annotation_id = :annotationId")
    suspend fun updateSyncStatus(annotationId: String, status: Int): Int

    @Query("UPDATE annotations SET version = version + 1, modified_date = :timestamp WHERE annotation_id = :annotationId")
    suspend fun incrementVersion(annotationId: String, timestamp: Long): Int

    @Transaction
    @Query("SELECT * FROM annotations WHERE asset_id IN (:assetIds) AND is_deleted = 0")
    suspend fun getAnnotationsForBooks(assetIds: List<String>): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE device_id != :deviceId AND sync_status = 0 AND is_deleted = 0")
    suspend fun getUnsyncedAnnotations(deviceId: String): List<AnnotationEntity>
}
