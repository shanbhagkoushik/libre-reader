@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.reader.app.features.annotations.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationFilter
import com.reader.app.features.annotations.model.AnnotationType
import com.reader.app.features.annotations.model.AnnotationWithContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Screen showing a filterable list of annotations for a book.
 * Supports filtering by type, color, chapter, date range, and search.
 */
@Composable
fun AnnotationListScreen(
    annotations: List<AnnotationWithContext>,
    onAnnotationClick: (Annotation) -> Unit,
    onAnnotationEdit: (Annotation) -> Unit,
    onAnnotationDelete: (Annotation) -> Unit,
    onFilterChange: (AnnotationFilter) -> Unit,
    currentFilter: AnnotationFilter = AnnotationFilter(),
    searchQuery: String = "",
    onSearchChange: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // Search bar
        AnnotationSearchBar(
            query = searchQuery,
            onQueryChange = onSearchChange,
            onFilterClick = { /* Handled by filter chip */ }
        )

        // Filter chips
        AnnotationFilterChips(
            currentFilter = currentFilter,
            onFilterChange = onFilterChange,
            annotationCount = annotations.size
        )

        // Results count
        if (annotations.isNotEmpty()) {
            Text(
                text = "${annotations.size} annotation${if (annotations.size != 1) "s" else ""}",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp, 8.dp)
            )
        }

        // Annotation list
        if (annotations.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Highlight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(64.dp)
                    )
                    Text(
                        text = if (searchQuery.isNotBlank() || currentFilter != AnnotationFilter()) {
                            "No annotations match your filters"
                        } else {
                            "No annotations yet"
                        },
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (searchQuery.isNotBlank() || currentFilter != AnnotationFilter()) {
                        Text(
                            text = "Try adjusting your search or filters",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(annotations) { annotationWithContext ->
                    AnnotationListItem(
                        annotationWithContext = annotationWithContext,
                        onClick = { onAnnotationClick(annotationWithContext.annotation) },
                        onEdit = { onAnnotationEdit(annotationWithContext.annotation) },
                        onDelete = { onAnnotationDelete(annotationWithContext.annotation) }
                    )
                }
            }
        }
    }
}

/**
 * Search bar for annotations
 */
@Composable
fun AnnotationSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onFilterClick: () -> Unit
) {
    val context = LocalContext.current

    androidx.compose.material3.TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp, 8.dp),
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            if (query.isNotBlank()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                IconButton(onClick = onFilterClick) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Filters",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        singleLine = true,
        label = { Text("Search annotations") },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
    )
}

/**
 * Filter chips row for quick filtering
 */
@Composable
fun AnnotationFilterChips(
    currentFilter: AnnotationFilter,
    onFilterChange: (AnnotationFilter) -> Unit,
    annotationCount: Int
) {
    val showTypeFilter = remember { mutableStateOf(false) }
    val showColorFilter = remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Type filter
        FilterChip(
            label = currentFilter.type?.displayName ?: "All Types",
            icon = currentFilter.type?.let { type ->
                when (type) {
                    AnnotationType.HIGHLIGHT -> Icons.Default.Highlight
                    AnnotationType.UNDERLINE -> Icons.Default.FormatUnderlined
                    AnnotationType.NOTE -> Icons.Default.NoteAdd
                    AnnotationType.BOOKMARK -> Icons.Default.Bookmark
                }
            },
            isSelected = currentFilter.type != null,
            onClick = { showTypeFilter.value = true },
            onClear = { onFilterChange(currentFilter.copy(type = null)) }
        )

        // Color filter
        FilterChip(
            label = currentFilter.color?.name ?: "All Colors",
            icon = currentFilter.color?.let { color ->
                // Color indicator handled in chip
                null
            },
            isSelected = currentFilter.color != null,
            onClick = { showColorFilter.value = true },
            onClear = { onFilterChange(currentFilter.copy(color = null)) },
            colorIndicator = currentFilter.color?.composeColorObj
        )

        // Chapter filter
        FilterChip(
            label = currentFilter.chapterIndex?.let { "Chapter ${it + 1}" } ?: "All Chapters",
            icon = Icons.Default.Bookmark,
            isSelected = currentFilter.chapterIndex != null,
            onClick = { /* Chapter picker */ },
            onClear = { onFilterChange(currentFilter.copy(chapterIndex = null)) }
        )

        // Has note filter
        FilterChip(
            label = when (currentFilter.hasNote) {
                true -> "With Notes"
                false -> "Without Notes"
                null -> "All"
            },
            icon = Icons.Default.NoteAdd,
            isSelected = currentFilter.hasNote != null,
            onClick = { /* Toggle */ },
            onClear = { onFilterChange(currentFilter.copy(hasNote = null)) }
        )

        // Date range
        if (currentFilter.startDate != null || currentFilter.endDate != null) {
            FilterChip(
                label = "Date Range",
                icon = Icons.Default.CalendarMonth,
                isSelected = true,
                onClick = { /* Date picker */ },
                onClear = { onFilterChange(currentFilter.copy(startDate = null, endDate = null)) }
            )
        }

        Spacer(modifier = Modifier.width(8.dp))
    }
}

/**
 * Individual filter chip with optional color indicator
 */
@Composable
private fun FilterChip(
    label: String,
    icon: ImageVector?,
    isSelected: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
    colorIndicator: Color? = null
) {
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }

    Card(
        onClick = onClick,
        modifier = Modifier.height(32.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (colorIndicator != null) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(colorIndicator, RoundedCornerShape(6.dp))
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(text = label, fontSize = 12.sp)
            if (isSelected) {
                IconButton(onClick = onClear, modifier = Modifier.size(20.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear filter",
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

/**
 * Individual annotation list item
 */
@Composable
private fun AnnotationListItem(
    annotationWithContext: AnnotationWithContext,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val annotation = annotationWithContext.annotation
    val context = LocalContext.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .pointerInput(Unit) {
                // Long press for context menu
            },
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header: type, color, chapter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Type icon with color
                Box(
                    modifier = Modifier.size(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val icon = when (annotation.type) {
                        AnnotationType.HIGHLIGHT -> Icons.Default.Highlight
                        AnnotationType.UNDERLINE -> Icons.Default.FormatUnderlined
                        AnnotationType.NOTE -> Icons.Default.NoteAdd
                        AnnotationType.BOOKMARK -> Icons.Default.Bookmark
                    }
                    val color = if (annotation.isUnderline) {
                        Color.Black
                    } else {
                        annotation.color.composeColorObj
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = annotation.type.displayName,
                        tint = color,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Type and color label
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = annotation.type.displayName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!annotation.isUnderline && annotation.type != AnnotationType.BOOKMARK) {
                            Text(
                                text = annotation.color.displayName,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Chapter and date
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        annotationWithContext.chapterTitle?.let { title ->
                            Text(
                                text = title,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = formatDate(annotation.createdDate),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Note indicator
                if (annotation.hasNote) {
                    Icon(
                        imageVector = Icons.Default.NoteAdd,
                        contentDescription = "Has note",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Selected text preview
            if (annotation.selectedText.isNotBlank()) {
                Text(
                    text = "\"${annotation.selectedText}\"",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // Note text preview
            if (annotation.hasNote) {
                Text(
                    text = annotation.noteText,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp)
                        .background(
                            color = annotation.color.composeColorObj.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp)
                )
            }

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit annotation",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete annotation",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

/**
 * Format date for display
 */
private fun formatDate(timestamp: Long): String {
    val date = java.util.Date(timestamp)
    val now = java.util.Date()
    val calendar = java.util.Calendar.getInstance()
    calendar.time = now
    val todayStart = calendar.timeInMillis

    calendar.add(java.util.Calendar.DAY_OF_MONTH, -1)
    val yesterdayStart = calendar.timeInMillis

    return if (timestamp >= todayStart) {
        android.text.format.DateFormat.format("HH:mm", date).toString()
    } else if (timestamp >= yesterdayStart) {
        "Yesterday ${android.text.format.DateFormat.format("HH:mm", date)}"
    } else {
        android.text.format.DateFormat.format("MMM d, yyyy", date).toString()
    }
}

/**
 * Expanded annotation detail view (for when item is clicked)
 */
@Composable
fun AnnotationDetailSheet(
    annotation: Annotation,
    chapterTitle: String? = null,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState()
    ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val icon = when (annotation.type) {
                            AnnotationType.HIGHLIGHT -> Icons.Default.Highlight
                            AnnotationType.UNDERLINE -> Icons.Default.FormatUnderlined
                            AnnotationType.NOTE -> Icons.Default.NoteAdd
                            AnnotationType.BOOKMARK -> Icons.Default.Bookmark
                        }
                        val color = if (annotation.isUnderline) {
                            Color.Black
                        } else {
                            annotation.color.composeColorObj
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Column {
                        Text(
                            text = annotation.type.displayName,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${annotation.color.displayName} · ${formatDate(annotation.createdDate)}",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                Spacer(modifier = Modifier.weight(1f))

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Chapter info
                chapterTitle?.let { title ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp).padding(end = 8.dp)
                        )
                        Text(
                            text = title,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Selected text
                if (annotation.selectedText.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Selected Text",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = annotation.selectedText,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    shape = RoundedCornerShape(8.dp)
                                )
                        )
                    }
                }

                // Note
                if (annotation.hasNote) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Note",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = annotation.noteText,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                                .background(
                                    color = annotation.color.composeColorObj.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                        )
                    }
                }

                // Metadata
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetadataRow("Created", formatDateTime(annotation.createdDate))
                    if (annotation.modifiedDate != annotation.createdDate) {
                        MetadataRow("Modified", formatDateTime(annotation.modifiedDate))
                    }
                    MetadataRow("CFI", annotation.cfiRange.take(50) + (if (annotation.cfiRange.length > 50) "..." else ""))
                    MetadataRow("ID", annotation.id.take(8) + "...")
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onEdit(); onDismiss() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Edit")
                    }
                    Button(
                        onClick = { onDelete(); onDismiss() },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Delete")
                    }
                }
            }
        }
    }

@Composable
fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(80.dp)
        )
        Text(
            text = value,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatDateTime(timestamp: Long): String {
    return android.text.format.DateFormat.format("MMM d, yyyy HH:mm", java.util.Date(timestamp)).toString()
}

