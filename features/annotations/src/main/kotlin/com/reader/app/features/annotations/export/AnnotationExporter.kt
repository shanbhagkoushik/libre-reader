package com.reader.app.features.annotations.export

import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Export annotations to various formats: JSON, Markdown, W3C Web Annotations, CSV
 */
class AnnotationExporter {

    companion object {
        private const val DATE_FORMAT = "yyyy-MM-dd HH:mm:ss"
        private val dateFormat = SimpleDateFormat(DATE_FORMAT, Locale.getDefault())
    }

    /**
     * Export annotations to JSON format (full fidelity)
     */
    fun exportToJson(annotations: List<Annotation>, bookTitle: String = "Unknown Book", bookAuthor: String = "Unknown Author"): String {
        val exportInfo = JSONObject().apply {
            put("exportedAt", dateFormat.format(Date()))
            put("bookTitle", bookTitle)
            put("bookAuthor", bookAuthor)
            put("annotationCount", annotations.size)
            put("version", "1.0")
        }
        val annotationsArray = JSONArray()
        annotations.forEach { annotationsArray.put(annotationToJson(it)) }

        val exportData = JSONObject().apply {
            put("exportInfo", exportInfo)
            put("annotations", annotationsArray)
        }
        return exportData.toString(2)
    }

    private fun annotationToJson(annotation: Annotation) = JSONObject().apply {
        put("id", annotation.id)
        put("assetId", annotation.assetId)
        put("type", annotation.type.name)
        put("color", annotation.color.displayName)
        put("chapterIndex", annotation.chapterIndex)
        put("cfiRange", annotation.cfiRange)
        put("cfiStart", annotation.cfiStart)
        put("cfiEnd", annotation.cfiEnd)
        put("selectedText", annotation.selectedText)
        put("noteText", annotation.noteText)
        put("locationContext", annotation.locationContext)
        put("createdDate", annotation.createdDate)
        put("createdDateFormatted", dateFormat.format(Date(annotation.createdDate)))
        put("modifiedDate", annotation.modifiedDate)
        put("modifiedDateFormatted", dateFormat.format(Date(annotation.modifiedDate)))
        put("deviceId", annotation.deviceId)
        put("isDeleted", annotation.isDeleted)
        put("syncStatus", annotation.syncStatus)
        put("version", annotation.version)
    }

    /**
     * Export annotations to Markdown format (human-readable)
     */
    fun exportToMarkdown(
        annotations: List<Annotation>,
        bookTitle: String = "Unknown Book",
        bookAuthor: String = "Unknown Author",
        includeMetadata: Boolean = true
    ): String {
        val builder = StringBuilder()

        // Header
        if (includeMetadata) {
            builder.append("# Annotations for: $bookTitle\n")
            builder.append("*Author: $bookAuthor*\n")
            builder.append("*Exported: ${dateFormat.format(Date())}*\n")
            builder.append("*Total Annotations: ${annotations.size}*\n\n")
            builder.append("---\n\n")
        }

        // Group by chapter
        val byChapter = annotations
            .filterNot { it.isDeleted }
            .groupBy { it.chapterIndex }
            .toSortedMap()

        byChapter.forEach { (chapterIndex, chapterAnnotations) ->
            if (chapterIndex >= 0) {
                builder.append("## Chapter ${chapterIndex + 1}\n\n")
            } else {
                builder.append("## Unknown Chapter\n\n")
            }

            // Sort by position within chapter
            val sortedAnnotations = chapterAnnotations.sortedBy { it.cfiStart }

            sortedAnnotations.forEach { annotation ->
                builder.append(formatAnnotationMarkdown(annotation))
                builder.append("\n\n")
            }
        }

        return builder.toString()
    }

    private fun formatAnnotationMarkdown(annotation: Annotation): String {
        val builder = StringBuilder()

        // Annotation type and color indicator
        val typeIcon = when (annotation.type) {
            AnnotationType.HIGHLIGHT -> "🟨"
            AnnotationType.UNDERLINE -> "🔽"
            AnnotationType.NOTE -> "📝"
            AnnotationType.BOOKMARK -> "🔖"
        }
        val colorName = annotation.color.displayName.lowercase()

        builder.append("$typeIcon **${annotation.type.displayName}** (${colorName})")
        if (annotation.hasNote) builder.append(" + Note")
        builder.append("\n\n")

        // Selected text as blockquote
        if (annotation.selectedText.isNotBlank()) {
            builder.append("> ${annotation.selectedText.replace("\n", "\n> ")}\n\n")
        }

        // Note text
        if (annotation.hasNote) {
            builder.append("**Note:** ${annotation.noteText}\n\n")
        }

        // Metadata
        builder.append("*Created: ${dateFormat.format(Date(annotation.createdDate))}*  \n")
        if (annotation.modifiedDate != annotation.createdDate) {
            builder.append("*Modified: ${dateFormat.format(Date(annotation.modifiedDate))}*  \n")
        }
        builder.append("*CFI: ${annotation.cfiRange}*  \n")
        builder.append("*ID: ${annotation.id}*")

        return builder.toString()
    }

    /**
     * Export annotations to W3C Web Annotations format (standard interoperability)
     */
    fun exportToWebAnnotations(annotations: List<Annotation>, bookId: String): String {
        val items = JSONArray()
        annotations
            .filterNot { it.isDeleted }
            .forEach { items.put(toWebAnnotationJson(it, bookId)) }

        val annotationCollection = JSONObject().apply {
            put("@context", "http://www.w3.org/ns/anno.jsonld")
            put("id", "urn:uuid:${UUID.randomUUID()}")
            put("type", "AnnotationCollection")
            put("label", "Annotations for $bookId")
            put("items", items)
        }

        return annotationCollection.toString(2)
    }

    private fun toWebAnnotationJson(annotation: Annotation, bookId: String) = JSONObject().apply {
        put("@context", "http://www.w3.org/ns/anno.jsonld")
        put("id", "urn:uuid:${annotation.id}")
        put("type", "Annotation")
        put("motivation", when (annotation.type) {
            AnnotationType.HIGHLIGHT -> "highlighting"
            AnnotationType.UNDERLINE -> "highlighting"
            AnnotationType.NOTE -> "commenting"
            AnnotationType.BOOKMARK -> "bookmarking"
        })
        put("created", annotation.createdDate)
        put("modified", annotation.modifiedDate)

        // Body
        put("body", JSONObject().apply {
            put("type", "TextualBody")
            put("value", annotation.noteText.ifBlank { annotation.selectedText })
            put("format", "text/plain")
            put("purpose", when (annotation.type) {
                AnnotationType.HIGHLIGHT, AnnotationType.UNDERLINE -> "highlighting"
                AnnotationType.NOTE -> "commenting"
                AnnotationType.BOOKMARK -> "bookmarking"
            })
            if (annotation.type == AnnotationType.HIGHLIGHT || annotation.type == AnnotationType.UNDERLINE) {
                put("style", "background-color: ${annotation.color.cssColor}; opacity: 0.4;")
            }
        })

        // Target
        put("target", JSONObject().apply {
            put("source", bookId)
            put("selector", JSONObject().apply {
                put("type", "RangeSelector")
                put("startSelector", JSONObject().apply {
                    put("type", "FragmentSelector")
                    put("conformsTo", "http://www.w3.org/TR/epub-cfi-20170105/")
                    put("value", annotation.cfiStart)
                })
                put("endSelector", JSONObject().apply {
                    put("type", "FragmentSelector")
                    put("conformsTo", "http://www.w3.org/TR/epub-cfi-20170105/")
                    put("value", annotation.cfiEnd)
                })
                if (annotation.selectedText.isNotBlank()) {
                    put("exact", annotation.selectedText)
                }
            })
        })
    }

    /**
     * Export annotations to CSV format (spreadsheet compatible)
     */
    fun exportToCsv(annotations: List<Annotation>): String {
        val builder = StringBuilder()

        // Header
        builder.append("ID,Type,Color,Chapter,CFI Range,CFI Start,CFI End,Selected Text,Note Text,Created,Modified,Device ID,Sync Status,Version\n")

        // Data rows
        annotations.filterNot { it.isDeleted }.forEach { annotation ->
            builder.append(escapeCsv(annotation.id)).append(",")
            builder.append(escapeCsv(annotation.type.name)).append(",")
            builder.append(escapeCsv(annotation.color.displayName)).append(",")
            builder.append(annotation.chapterIndex).append(",")
            builder.append(escapeCsv(annotation.cfiRange)).append(",")
            builder.append(escapeCsv(annotation.cfiStart)).append(",")
            builder.append(escapeCsv(annotation.cfiEnd)).append(",")
            builder.append(escapeCsv(annotation.selectedText.replace("\n", " "))).append(",")
            builder.append(escapeCsv(annotation.noteText.replace("\n", " "))).append(",")
            builder.append(dateFormat.format(Date(annotation.createdDate))).append(",")
            builder.append(dateFormat.format(Date(annotation.modifiedDate))).append(",")
            builder.append(escapeCsv(annotation.deviceId)).append(",")
            builder.append(annotation.syncStatus).append(",")
            builder.append(annotation.version).append("\n")
        }

        return builder.toString()
    }

    private fun escapeCsv(value: String): String {
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"${value.replace("\"", "\"\"")}\""
        }
        return value
    }

    /**
     * Export annotations to plain text format (simple backup)
     */
    fun exportToText(annotations: List<Annotation>, bookTitle: String = "Unknown Book"): String {
        val builder = StringBuilder()
        builder.append("Annotations for: $bookTitle\n")
        builder.append("Exported: ${dateFormat.format(Date())}\n")
        builder.append("=".repeat(60)).append("\n\n")

        annotations.filterNot { it.isDeleted }.forEachIndexed { index, annotation ->
            builder.append("${index + 1}. [${annotation.type.name}] [${annotation.color.displayName}]\n")
            builder.append("   Text: ${annotation.selectedText}\n")
            if (annotation.hasNote) {
                builder.append("   Note: ${annotation.noteText}\n")
            }
            builder.append("   Location: ${annotation.cfiRange}\n")
            builder.append("   Date: ${dateFormat.format(Date(annotation.createdDate))}\n\n")
        }

        return builder.toString()
    }

    /**
     * Save export to file
     */
    suspend fun saveToFile(content: String, file: File): Boolean {
        return try {
            FileWriter(file).use { writer ->
                writer.write(content)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Export annotations grouped by color (for color-based review)
     */
    fun exportByColor(annotations: List<Annotation>): Map<AnnotationColor, String> {
        return annotations
            .filterNot { it.isDeleted }
            .groupBy { it.color }
            .mapValues { (color, annos) ->
                exportToMarkdown(annos, includeMetadata = false)
            }
    }

    /**
     * Export annotations grouped by type
     */
    fun exportByType(annotations: List<Annotation>): Map<AnnotationType, String> {
        return annotations
            .filterNot { it.isDeleted }
            .groupBy { it.type }
            .mapValues { (type, annos) ->
                exportToMarkdown(annos, includeMetadata = false)
            }
    }

    /**
     * Get summary statistics for annotations
     */
    data class ExportStats(
        val total: Int,
        val byType: Map<AnnotationType, Int>,
        val byColor: Map<AnnotationColor, Int>,
        val withNotes: Int,
        val dateRange: String
    )

    fun getExportStats(annotations: List<Annotation>): ExportStats {
        val validAnnotations = annotations.filterNot { it.isDeleted }
        val byType = validAnnotations.groupingBy { it.type }.eachCount()
        val byColor = validAnnotations.groupingBy { it.color }.eachCount()
        val withNotes = validAnnotations.count { it.hasNote }

        val dates = validAnnotations.map { it.createdDate }.sorted()
        val dateRange = if (dates.isNotEmpty()) {
            "${dateFormat.format(Date(dates.first()))} - ${dateFormat.format(Date(dates.last()))}"
        } else {
            "No annotations"
        }

        return ExportStats(
            total = validAnnotations.size,
            byType = byType,
            byColor = byColor,
            withNotes = withNotes,
            dateRange = dateRange
        )
    }
}
