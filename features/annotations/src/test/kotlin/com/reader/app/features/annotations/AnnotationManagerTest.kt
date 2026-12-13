package com.reader.app.features.annotations.manager

import com.reader.app.core.model.AnnotationEntity
import com.reader.app.data.repository.AnnotationRepository
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationFilter
import com.reader.app.features.annotations.model.AnnotationMapper
import com.reader.app.features.annotations.model.AnnotationType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AnnotationManagerTest {

    private lateinit var annotationRepository: AnnotationRepository
    private lateinit var annotationManager: AnnotationManager

    @Before
    fun setup() {
        annotationRepository = mockk(relaxed = true)
        annotationManager = AnnotationManager(annotationRepository)
    }

    @Test
    fun testCreateHighlight() = runTest {
        val assetId = "test-book-1"
        val cfiRange = "epubcfi(/6/4!/4/10:0,/6/4!/4/10:10)"
        val selectedText = "Test highlighted text"

        coEvery { annotationRepository.insert(any()) } returns 1L

        val annotation = annotationManager.createHighlight(
            assetId = assetId,
            cfiRange = cfiRange,
            cfiStart = "epubcfi(/6/4!/4/10:0)",
            cfiEnd = "epubcfi(/6/4!/4/10:10)",
            selectedText = selectedText,
            color = AnnotationColor.YELLOW,
            chapterIndex = 0,
            deviceId = "test-device"
        )

        assertNotNull(annotation)
        assertEquals(assetId, annotation.assetId)
        assertEquals(AnnotationType.HIGHLIGHT, annotation.type)
        assertEquals(AnnotationColor.YELLOW, annotation.color)
        assertEquals(selectedText, annotation.selectedText)
        assertEquals(0, annotation.chapterIndex)
        assertFalse(annotation.isDeleted)
    }

    @Test
    fun testCreateNote() = runTest {
        val assetId = "test-book-1"
        val cfiRange = "epubcfi(/6/4!/4/10:0,/6/4!/4/10:10)"
        val selectedText = "Test note text"
        val noteText = "This is my note"

        coEvery { annotationRepository.insert(any()) } returns 1L

        val annotation = annotationManager.createNote(
            assetId = assetId,
            cfiRange = cfiRange,
            cfiStart = "epubcfi(/6/4!/4/10:0)",
            cfiEnd = "epubcfi(/6/4!/4/10:10)",
            selectedText = selectedText,
            noteText = noteText,
            color = AnnotationColor.BLUE,
            chapterIndex = 1,
            deviceId = "test-device"
        )

        assertNotNull(annotation)
        assertEquals(AnnotationType.NOTE, annotation.type)
        assertEquals(AnnotationColor.BLUE, annotation.color)
        assertEquals(noteText, annotation.noteText)
        assertTrue(annotation.hasNote)
    }

    @Test
    fun testCreateUnderline() = runTest {
        val assetId = "test-book-1"
        val cfiRange = "epubcfi(/6/4!/4/10:0,/6/4!/4/10:10)"
        val selectedText = "Underlined text"

        coEvery { annotationRepository.insert(any()) } returns 1L

        val annotation = annotationManager.createUnderline(
            assetId = assetId,
            cfiRange = cfiRange,
            cfiStart = "epubcfi(/6/4!/4/10:0)",
            cfiEnd = "epubcfi(/6/4!/4/10:10)",
            selectedText = selectedText,
            chapterIndex = 0,
            deviceId = "test-device"
        )

        assertNotNull(annotation)
        assertEquals(AnnotationType.UNDERLINE, annotation.type)
        assertEquals(AnnotationColor.UNDERLINE, annotation.color)
        assertTrue(annotation.isUnderline)
    }

    @Test
    fun testCreateBookmark() = runTest {
        val assetId = "test-book-1"
        val cfiRange = "epubcfi(/6/4!/4/10:0)"

        coEvery { annotationRepository.insert(any()) } returns 1L

        val annotation = annotationManager.createBookmark(
            assetId = assetId,
            cfiRange = cfiRange,
            chapterIndex = 2,
            deviceId = "test-device"
        )

        assertNotNull(annotation)
        assertEquals(AnnotationType.BOOKMARK, annotation.type)
        assertEquals(2, annotation.chapterIndex)
        assertTrue(annotation.isBookmark)
        assertEquals(cfiRange, annotation.cfiRange)
    }

    @Test
    fun testUpdateAnnotation() = runTest {
        val existingAnnotation = Annotation(
            id = "test-1",
            assetId = "book-1",
            type = AnnotationType.HIGHLIGHT,
            color = AnnotationColor.YELLOW,
            cfiRange = "epubcfi(/6/4!/4/10:0,/6/4!/4/10:10)",
            selectedText = "Original text"
        )

        coEvery { annotationRepository.update(any()) } returns 1

        val updated = existingAnnotation.copy(
            noteText = "Added note",
            color = AnnotationColor.GREEN
        )

        val result = annotationManager.updateAnnotation(updated)

        assertTrue(result)
        coVerify { annotationRepository.update(any()) }
    }

    @Test
    fun testUpdateNoteText() = runTest {
        coEvery { annotationRepository.updateNoteText("test-1", "New note") } returns 1

        val result = annotationManager.updateNoteText("test-1", "New note")

        assertTrue(result)
    }

    @Test
    fun testUpdateHighlightColor() = runTest {
        coEvery {
            annotationRepository.updateHighlightColor(
                "test-1",
                AnnotationColor.toEntityColor(AnnotationColor.RED)
            )
        } returns 1

        val result = annotationManager.updateHighlightColor("test-1", AnnotationColor.RED)

        assertTrue(result)
    }

    @Test
    fun testDeleteAnnotation() = runTest {
        coEvery { annotationRepository.softDelete("test-1") } returns 1

        val result = annotationManager.deleteAnnotation("test-1")

        assertTrue(result)
    }

    @Test
    fun testAnnotationFilter() {
        val annotations = listOf(
            Annotation(id = "1", assetId = "book-1", type = AnnotationType.HIGHLIGHT, color = AnnotationColor.YELLOW, selectedText = "Text 1"),
            Annotation(id = "2", assetId = "book-1", type = AnnotationType.NOTE, color = AnnotationColor.BLUE, selectedText = "Text 2", noteText = "Note"),
            Annotation(id = "3", assetId = "book-1", type = AnnotationType.HIGHLIGHT, color = AnnotationColor.GREEN, selectedText = "Text 3", isDeleted = true),
            Annotation(id = "4", assetId = "book-1", type = AnnotationType.BOOKMARK, color = AnnotationColor.YELLOW, selectedText = "")
        )

        var filter = AnnotationFilter(type = AnnotationType.HIGHLIGHT)
        var filtered = annotations.filter { filterMatches(it, filter) }
        assertEquals(1, filtered.size)

        filter = AnnotationFilter(color = AnnotationColor.BLUE)
        filtered = annotations.filter { filterMatches(it, filter) }
        assertEquals(1, filtered.size)

        filter = AnnotationFilter(hasNote = true)
        filtered = annotations.filter { filterMatches(it, filter) }
        assertEquals(1, filtered.size)

        filter = AnnotationFilter(includeDeleted = true)
        filtered = annotations.filter { filterMatches(it, filter) }
        assertEquals(4, filtered.size)

        filter = AnnotationFilter()
        filtered = annotations.filter { filterMatches(it, filter) }
        assertEquals(3, filtered.size)
    }

    @Test
    fun testAnnotationMapper() {
        val domainAnnotation = Annotation(
            id = "test-1",
            assetId = "book-1",
            type = AnnotationType.HIGHLIGHT,
            color = AnnotationColor.YELLOW,
            chapterIndex = 0,
            cfiRange = "epubcfi(/6/4!/4/10:0,/6/4!/4/10:10)",
            cfiStart = "epubcfi(/6/4!/4/10:0)",
            cfiEnd = "epubcfi(/6/4!/4/10:10)",
            selectedText = "Test text",
            noteText = "Test note",
            createdDate = 1000,
            modifiedDate = 2000,
            deviceId = "device-1",
            version = 1
        )

        val entity = AnnotationMapper.toEntity(domainAnnotation)

        assertEquals(domainAnnotation.id, entity.annotationId)
        assertEquals(domainAnnotation.assetId, entity.assetId)
        assertEquals(AnnotationEntity.TYPE_HIGHLIGHT, entity.type)
        assertEquals(AnnotationEntity.COLOR_YELLOW, entity.color)
        assertEquals(domainAnnotation.chapterIndex, entity.chapterIndex)
        assertEquals(domainAnnotation.cfiRange, entity.cfiRange)
        assertEquals(domainAnnotation.selectedText, entity.selectedText)
        assertEquals(domainAnnotation.noteText, entity.noteText)
        assertEquals(domainAnnotation.createdDate, entity.createdDate)
        assertEquals(domainAnnotation.modifiedDate, entity.modifiedDate)

        val backToDomain = AnnotationMapper.toDomain(entity)

        assertEquals(domainAnnotation.id, backToDomain.id)
        assertEquals(domainAnnotation.type, backToDomain.type)
        assertEquals(domainAnnotation.color, backToDomain.color)
        assertEquals(domainAnnotation.noteText, backToDomain.noteText)
    }

    @Test
    fun testAnnotationTypeConversion() {
        assertEquals(AnnotationType.HIGHLIGHT, AnnotationType.fromEntityType(0))
        assertEquals(AnnotationType.NOTE, AnnotationType.fromEntityType(1))
        assertEquals(AnnotationType.BOOKMARK, AnnotationType.fromEntityType(2))
        assertEquals(AnnotationType.UNDERLINE, AnnotationType.fromEntityType(3))
        assertEquals(AnnotationType.HIGHLIGHT, AnnotationType.fromEntityType(99))

        assertEquals(0, AnnotationType.toEntityType(AnnotationType.HIGHLIGHT))
        assertEquals(1, AnnotationType.toEntityType(AnnotationType.NOTE))
        assertEquals(2, AnnotationType.toEntityType(AnnotationType.BOOKMARK))
        // Underlines are persisted as highlights with the underline colour.
        assertEquals(0, AnnotationType.toEntityType(AnnotationType.UNDERLINE))
    }

    @Test
    fun testAnnotationColorConversion() {
        assertEquals(AnnotationColor.YELLOW, AnnotationColor.fromEntityColor(0))
        assertEquals(AnnotationColor.GREEN, AnnotationColor.fromEntityColor(1))
        assertEquals(AnnotationColor.BLUE, AnnotationColor.fromEntityColor(2))
        assertEquals(AnnotationColor.PINK, AnnotationColor.fromEntityColor(3))
        assertEquals(AnnotationColor.PURPLE, AnnotationColor.fromEntityColor(4))
        assertEquals(AnnotationColor.UNDERLINE, AnnotationColor.fromEntityColor(5))
        assertEquals(AnnotationColor.YELLOW, AnnotationColor.fromEntityColor(99))

        assertEquals(0, AnnotationColor.toEntityColor(AnnotationColor.YELLOW))
        assertEquals(1, AnnotationColor.toEntityColor(AnnotationColor.GREEN))
        assertEquals(2, AnnotationColor.toEntityColor(AnnotationColor.BLUE))
        assertEquals(3, AnnotationColor.toEntityColor(AnnotationColor.PINK))
        assertEquals(4, AnnotationColor.toEntityColor(AnnotationColor.PURPLE))
        assertEquals(5, AnnotationColor.toEntityColor(AnnotationColor.UNDERLINE))
    }

    companion object {
        /** Mirrors the filter rules used by the annotation list screen. */
        fun filterMatches(annotation: Annotation, filter: AnnotationFilter): Boolean {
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
}
