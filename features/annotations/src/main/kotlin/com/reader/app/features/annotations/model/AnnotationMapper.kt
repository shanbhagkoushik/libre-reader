package com.reader.app.features.annotations.model

import com.reader.app.core.model.AnnotationEntity

/**
 * Mapper between AnnotationEntity (Room) and Annotation (Domain)
 */
object AnnotationMapper {

    /**
     * Convert AnnotationEntity to domain Annotation
     */
    fun toDomain(entity: AnnotationEntity): Annotation {
        return Annotation(
            id = entity.annotationId,
            assetId = entity.assetId,
            type = AnnotationType.fromEntityType(entity.type),
            color = AnnotationColor.fromEntityColor(entity.color),
            chapterIndex = entity.chapterIndex,
            cfiRange = entity.cfiRange,
            cfiStart = entity.cfiStart,
            cfiEnd = entity.cfiEnd,
            selectedText = entity.selectedText,
            noteText = entity.noteText,
            styleBlob = entity.styleBlob,
            locationContext = entity.locationContext,
            createdDate = entity.createdDate,
            modifiedDate = entity.modifiedDate,
            deviceId = entity.deviceId,
            isDeleted = entity.isDeleted,
            syncStatus = entity.syncStatus,
            version = entity.version
        )
    }

    /**
     * Convert domain Annotation to AnnotationEntity for persistence
     */
    fun toEntity(annotation: Annotation): AnnotationEntity {
        return when (annotation.type) {
            AnnotationType.HIGHLIGHT -> AnnotationEntity.createHighlight(
                annotationId = annotation.id,
                assetId = annotation.assetId,
                cfiRange = annotation.cfiRange,
                cfiStart = annotation.cfiStart,
                cfiEnd = annotation.cfiEnd,
                selectedText = annotation.selectedText,
                color = AnnotationColor.toEntityColor(annotation.color),
                chapterIndex = annotation.chapterIndex,
                deviceId = annotation.deviceId
            ).copy(
                noteText = annotation.noteText,
                styleBlob = annotation.styleBlob,
                locationContext = annotation.locationContext,
                createdDate = annotation.createdDate,
                modifiedDate = annotation.modifiedDate,
                isDeleted = annotation.isDeleted,
                syncStatus = annotation.syncStatus,
                version = annotation.version
            )
            AnnotationType.NOTE -> AnnotationEntity.createNote(
                annotationId = annotation.id,
                assetId = annotation.assetId,
                cfiRange = annotation.cfiRange,
                cfiStart = annotation.cfiStart,
                cfiEnd = annotation.cfiEnd,
                selectedText = annotation.selectedText,
                noteText = annotation.noteText,
                color = AnnotationColor.toEntityColor(annotation.color),
                chapterIndex = annotation.chapterIndex,
                deviceId = annotation.deviceId
            ).copy(
                styleBlob = annotation.styleBlob,
                locationContext = annotation.locationContext,
                createdDate = annotation.createdDate,
                modifiedDate = annotation.modifiedDate,
                isDeleted = annotation.isDeleted,
                syncStatus = annotation.syncStatus,
                version = annotation.version
            )
            AnnotationType.UNDERLINE -> AnnotationEntity(
                annotationId = annotation.id,
                assetId = annotation.assetId,
                type = AnnotationEntity.TYPE_HIGHLIGHT, // Stored as highlight with underline color
                color = AnnotationEntity.COLOR_UNDERLINE,
                chapterIndex = annotation.chapterIndex,
                cfiRange = annotation.cfiRange,
                cfiStart = annotation.cfiStart,
                cfiEnd = annotation.cfiEnd,
                selectedText = annotation.selectedText,
                noteText = annotation.noteText,
                styleBlob = annotation.styleBlob,
                locationContext = annotation.locationContext,
                createdDate = annotation.createdDate,
                modifiedDate = annotation.modifiedDate,
                deviceId = annotation.deviceId,
                isDeleted = annotation.isDeleted,
                syncStatus = annotation.syncStatus,
                version = annotation.version
            )
            AnnotationType.BOOKMARK -> AnnotationEntity.createBookmark(
                annotationId = annotation.id,
                assetId = annotation.assetId,
                cfiRange = annotation.cfiRange,
                chapterIndex = annotation.chapterIndex,
                deviceId = annotation.deviceId
            ).copy(
                createdDate = annotation.createdDate,
                modifiedDate = annotation.modifiedDate,
                isDeleted = annotation.isDeleted,
                syncStatus = annotation.syncStatus,
                version = annotation.version
            )
        }
    }

    /**
     * Convert list of entities to domain annotations
     */
    fun toDomainList(entities: List<AnnotationEntity>): List<Annotation> {
        return entities.map { toDomain(it) }
    }

    /**
     * Convert list of domain annotations to entities
     */
    fun toEntityList(annotations: List<Annotation>): List<AnnotationEntity> {
        return annotations.map { toEntity(it) }
    }
}