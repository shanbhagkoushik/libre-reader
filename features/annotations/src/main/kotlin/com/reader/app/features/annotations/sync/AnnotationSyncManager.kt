package com.reader.app.features.annotations.sync

import com.reader.app.features.annotations.manager.AnnotationManager
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages synchronization of annotations across devices.
 * Handles conflict resolution, pending changes queue, and sync status tracking.
 */
class AnnotationSyncManager(
    private val annotationManager: AnnotationManager,
    private val coroutineScope: CoroutineScope,
    private val deviceId: String
) {

    // Pending changes to sync
    private val pendingChanges = ConcurrentHashMap<String, PendingChange>()

    // Conflict queue
    private val conflicts = ConcurrentHashMap<String, AnnotationConflict>()

    // Sync listeners
    var onSyncStarted: (() -> Unit)? = null
    var onSyncCompleted: ((SyncResult) -> Unit)? = null
    var onConflictDetected: ((AnnotationConflict) -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    data class PendingChange(
        val annotationId: String,
        val action: ChangeAction,
        val annotation: Annotation?,
        val timestamp: Long = System.currentTimeMillis()
    )

    enum class ChangeAction {
        CREATE, UPDATE, DELETE
    }

    data class AnnotationConflict(
        val localAnnotation: Annotation,
        val remoteAnnotation: Annotation,
        val conflictType: ConflictType
    )

    enum class ConflictType {
        CONTENT_MISMATCH,      // Different note text or selected text
        COLOR_MISMATCH,        // Different highlight colors
        TYPE_MISMATCH,         // Different annotation types
        POSITION_MISMATCH,     // Different CFI ranges
        DELETED_VS_MODIFIED    // One deleted, other modified
    }

    data class SyncResult(
        val syncedCount: Int,
        val conflictCount: Int,
        val errorCount: Int,
        val conflicts: List<AnnotationConflict>
    )

    /**
     * Queue a local change for sync
     */
    suspend fun queueChange(annotation: Annotation, action: ChangeAction) {
        val pending = PendingChange(
            annotationId = annotation.id,
            action = action,
            annotation = annotation
        )
        pendingChanges[annotation.id] = pending

        // Update local sync status to pending
        annotationManager.updateSyncStatus(annotation.id, 0) // SYNC_PENDING
    }

    /**
     * Process incoming remote annotations (from sync server)
     */
    suspend fun processRemoteAnnotations(remoteAnnotations: List<Annotation>): SyncResult {
        onSyncStarted?.invoke()

        var syncedCount = 0
        var conflictCount = 0
        var errorCount = 0
        val detectedConflicts = mutableListOf<AnnotationConflict>()

        for (remote in remoteAnnotations) {
            try {
                val local = annotationManager.getAnnotation(remote.id)

                when {
                    local == null -> {
                        // New annotation from remote - create locally
                        createFromRemote(remote)
                        syncedCount++
                    }
                    local.isDeleted && !remote.isDeleted -> {
                        // Remote has it but local deleted - conflict
                        val conflict = handleDeletedVsModified(local, remote)
                        conflicts[remote.id] = conflict
                        detectedConflicts.add(conflict)
                        conflictCount++
                        onConflictDetected?.invoke(conflict)
                    }
                    !local.isDeleted && remote.isDeleted -> {
                        // Local has it but remote deleted - delete locally
                        annotationManager.deleteAnnotation(local.id)
                        syncedCount++
                    }
                    local.modifiedDate >= remote.modifiedDate -> {
                        // Local is newer or same - keep local, push to remote later
                        queueChange(local, ChangeAction.UPDATE)
                    }
                    else -> {
                        // Remote is newer - apply remote changes
                        applyRemoteChanges(local, remote)
                        syncedCount++
                    }
                }
            } catch (e: Exception) {
                errorCount++
                onError?.invoke("Failed to process annotation ${remote.id}: ${e.message}")
            }
        }

        val result = SyncResult(syncedCount, conflictCount, errorCount, detectedConflicts)
        onSyncCompleted?.invoke(result)
        return result
    }

    /**
     * Create annotation from remote data
     */
    private suspend fun createFromRemote(remote: Annotation) {
        annotationManager.importAnnotations(
            listOf(
                remote.copy(
                    syncStatus = 1, // SYNC_SYNCED
                    deviceId = deviceId
                )
            )
        )
    }

    /**
     * Apply remote changes to local annotation
     */
    private suspend fun applyRemoteChanges(local: Annotation, remote: Annotation) {
        // Check for conflicts
        val conflictType = detectConflict(local, remote)
        if (conflictType != null) {
            val conflict = AnnotationConflict(local, remote, conflictType)
            conflicts[remote.id] = conflict
            onConflictDetected?.invoke(conflict)
            return
        }

        // No conflict - apply remote
        val merged = local.copy(
            noteText = remote.noteText,
            color = remote.color,
            type = remote.type,
            cfiRange = remote.cfiRange,
            cfiStart = remote.cfiStart,
            cfiEnd = remote.cfiEnd,
            selectedText = remote.selectedText,
            modifiedDate = remote.modifiedDate,
            syncStatus = 1, // SYNC_SYNCED
            version = remote.version
        )

        annotationManager.updateAnnotation(merged)
    }

    /**
     * Detect conflict between local and remote
     */
    private fun detectConflict(local: Annotation, remote: Annotation): ConflictType? {
        if (local.noteText != remote.noteText) return ConflictType.CONTENT_MISMATCH
        if (local.color != remote.color) return ConflictType.COLOR_MISMATCH
        if (local.type != remote.type) return ConflictType.TYPE_MISMATCH
        if (local.cfiRange != remote.cfiRange) return ConflictType.POSITION_MISMATCH
        return null
    }

    /**
     * Handle deleted locally vs modified remotely
     */
    private fun handleDeletedVsModified(local: Annotation, remote: Annotation): AnnotationConflict {
        return AnnotationConflict(local, remote, ConflictType.DELETED_VS_MODIFIED)
    }

    /**
     * Resolve a conflict with a chosen strategy
     */
    suspend fun resolveConflict(
        conflictId: String,
        strategy: ResolutionStrategy
    ): Boolean {
        val conflict = conflicts[conflictId] ?: return false

        return when (strategy) {
            ResolutionStrategy.KEEP_LOCAL -> {
                // Keep local, push to remote
                val local = conflict.localAnnotation
                queueChange(local, ChangeAction.UPDATE)
                conflicts.remove(conflictId)
                true
            }
            ResolutionStrategy.KEEP_REMOTE -> {
                // Apply remote
                applyRemoteChanges(conflict.localAnnotation, conflict.remoteAnnotation)
                conflicts.remove(conflictId)
                true
            }
            ResolutionStrategy.MERGE_NOTES -> {
                // Merge note text (append both)
                val merged = mergeNotes(conflict.localAnnotation, conflict.remoteAnnotation)
                annotationManager.updateAnnotation(merged)
                queueChange(merged, ChangeAction.UPDATE)
                conflicts.remove(conflictId)
                true
            }
            ResolutionStrategy.MERGE_COLORS -> {
                // Use local color, remote note
                val merged = conflict.localAnnotation.copy(
                    noteText = conflict.remoteAnnotation.noteText,
                    modifiedDate = System.currentTimeMillis(),
                    version = conflict.localAnnotation.version + 1
                )
                annotationManager.updateAnnotation(merged)
                queueChange(merged, ChangeAction.UPDATE)
                conflicts.remove(conflictId)
                true
            }
        }
    }

    private fun mergeNotes(local: Annotation, remote: Annotation): Annotation {
        val mergedNote = buildString {
            if (local.noteText.isNotBlank()) append("Local: ${local.noteText}\n")
            if (remote.noteText.isNotBlank()) append("Remote: ${remote.noteText}")
        }

        return local.copy(
            noteText = mergedNote,
            modifiedDate = System.currentTimeMillis(),
            version = local.version + 1
        )
    }

    /**
     * Get pending changes for upload to server
     */
    fun getPendingChanges(): List<PendingChange> {
        return pendingChanges.values.toList()
    }

    /**
     * Mark changes as synced (after successful server upload)
     */
    suspend fun markChangesSynced(annotationIds: List<String>) {
        annotationIds.forEach { id ->
            pendingChanges.remove(id)
            annotationManager.markAsSynced(id)
        }
    }

    /**
     * Get unresolved conflicts
     */
    fun getConflicts(): List<AnnotationConflict> {
        return conflicts.values.toList()
    }

    /**
     * Clear resolved conflict
     */
    fun clearConflict(conflictId: String) {
        conflicts.remove(conflictId)
    }

    /**
     * Full sync cycle - push local changes, pull remote, resolve
     */
    suspend fun performFullSync(
        uploadChanges: (List<PendingChange>) -> Result<List<Annotation>>,
        downloadChanges: () -> Result<List<Annotation>>
    ): SyncResult {
        onSyncStarted?.invoke()

        var syncedCount = 0
        var conflictCount = 0
        var errorCount = 0
        val detectedConflicts = mutableListOf<AnnotationConflict>()

        // Upload local changes
        val pending = getPendingChanges()
        if (pending.isNotEmpty()) {
            val uploadResult = uploadChanges(pending)
            uploadResult.onSuccess { remoteAnnotations ->
                // Server returned merged annotations
                markChangesSynced(pending.map { it.annotationId })
                syncedCount += pending.size
            }.onFailure { e ->
                errorCount += pending.size
                onError?.invoke("Upload failed: ${e.message}")
            }
        }

        // Download remote changes
        val downloadResult = downloadChanges()
        downloadResult.onSuccess { remoteAnnotations ->
            val result = processRemoteAnnotations(remoteAnnotations)
            syncedCount += result.syncedCount
            conflictCount += result.conflictCount
            errorCount += result.errorCount
            detectedConflicts.addAll(result.conflicts)
        }.onFailure { e ->
            errorCount++
            onError?.invoke("Download failed: ${e.message}")
        }

        val result = SyncResult(syncedCount, conflictCount, errorCount, detectedConflicts)
        onSyncCompleted?.invoke(result)
        return result
    }

    enum class ResolutionStrategy {
        KEEP_LOCAL,
        KEEP_REMOTE,
        MERGE_NOTES,
        MERGE_COLORS
    }

    /**
     * Generate a sync payload for backup/export
     */
    suspend fun generateSyncPayload(): SyncPayload {
        return SyncPayload(
            deviceId = deviceId,
            timestamp = System.currentTimeMillis(),
            annotations = annotationManager.getUnsyncedAnnotations(deviceId),
            conflicts = getConflicts()
        )
    }

    data class SyncPayload(
        val deviceId: String,
        val timestamp: Long,
        val annotations: List<Annotation>,
        val conflicts: List<AnnotationConflict>
    )
}