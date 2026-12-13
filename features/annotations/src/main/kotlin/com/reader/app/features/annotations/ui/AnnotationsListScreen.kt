@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.reader.app.features.annotations.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import com.reader.app.features.annotations.export.AnnotationExporter
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationFilter
import com.reader.app.features.annotations.model.AnnotationType
import com.reader.app.features.annotations.viewmodel.AnnotationsViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Screen showing all annotations for a book with filtering and management options
 */
@Composable
fun AnnotationsListScreen(
    viewModel: AnnotationsViewModel,
    onAnnotationClick: (Annotation) -> Unit,
    onClose: () -> Unit
) {
    val annotations by viewModel.filteredAnnotations.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val counts = viewModel.counts
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var showFilterDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val groupedAnnotations = annotations
        .groupBy { it.chapterIndex }
        .toSortedMap()

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Top
    ) {
        // Top App Bar
        TopAppBar(
            modifier = Modifier.fillMaxWidth(),
            title = {
                Text(
                    text = "Annotations",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            actions = {
                // Filter button
                IconButton(onClick = { showFilterDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.FilterList,
                        contentDescription = "Filter annotations",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                // Share/Export button
                IconButton(onClick = { showExportDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Export annotations",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        )

        // Stats bar
        if (counts.total > 0) {
            AnnotationStatsBar(counts = counts)
        }

        // Active filter chips
        if (filter != AnnotationFilter()) {
            ActiveFilterChips(filter = filter, viewModel = viewModel, onClear = { viewModel.clearFilters() })
        }

        // Content
        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.CircularProgressIndicator()
            }
        } else if (annotations.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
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
                        text = "No annotations yet",
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Select text in the book to create highlights, notes, or bookmarks",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                groupedAnnotations.forEach { (chapterIndex, chapterAnnotations) ->
                    item {
                        ChapterAnnotationSection(
                            chapterIndex = chapterIndex,
                            annotations = chapterAnnotations,
                            onAnnotationClick = onAnnotationClick
                        )
                    }
                }
            }
        }
    }

    if (showFilterDialog) {
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            title = { Text("Filter annotations") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Type", style = MaterialTheme.typography.titleSmall)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = filter.type == null,
                            onClick = { viewModel.setTypeFilter(null) },
                            label = { Text("All types") },
                        )
                        AnnotationType.values().forEach { type ->
                            FilterChip(
                                selected = filter.type == type,
                                onClick = { viewModel.setTypeFilter(type) },
                                label = { Text(type.displayName) },
                            )
                        }
                    }
                    Text("Color", style = MaterialTheme.typography.titleSmall)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = filter.color == null,
                            onClick = { viewModel.setColorFilter(null) },
                            label = { Text("All colors") },
                        )
                        AnnotationColor.values().forEach { color ->
                            FilterChip(
                                selected = filter.color == color,
                                onClick = { viewModel.setColorFilter(color) },
                                label = { Text(color.displayName) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFilterDialog = false }) { Text("Done") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::clearFilters) { Text("Clear") }
            },
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export annotations") },
            text = {
                Column {
                    Text("Share the currently visible annotations as:")
                    TextButton(onClick = {
                        shareAnnotations(context, AnnotationExporter().exportToMarkdown(annotations))
                        showExportDialog = false
                    }) { Text("Markdown") }
                    TextButton(onClick = {
                        shareAnnotations(context, AnnotationExporter().exportToJson(annotations))
                        showExportDialog = false
                    }) { Text("JSON") }
                    TextButton(onClick = {
                        shareAnnotations(context, AnnotationExporter().exportToCsv(annotations))
                        showExportDialog = false
                    }) { Text("CSV") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Cancel") }
            },
        )
    }
}

private fun shareAnnotations(context: android.content.Context, content: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Book annotations")
        putExtra(Intent.EXTRA_TEXT, content)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Export annotations"))
}

@Composable
fun AnnotationStatsBar(counts: AnnotationsViewModel.AnnotationCounts) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        StatChip(
            label = "Total",
            count = counts.total,
            icon = Icons.Default.Highlight
        )
        StatChip(
            label = "Highlights",
            count = counts.highlights,
            icon = Icons.Default.Highlight
        )
        StatChip(
            label = "Notes",
            count = counts.notes,
            icon = Icons.Default.NoteAdd
        )
        StatChip(
            label = "Bookmarks",
            count = counts.bookmarks,
            icon = Icons.Default.Bookmark
        )
    }
}

@Composable
fun StatChip(label: String, count: Int, icon: ImageVector) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = count.toString(),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ActiveFilterChips(filter: AnnotationFilter, viewModel: AnnotationsViewModel, onClear: () -> Unit) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filter.type?.let { type ->
                FilterChip(
                    label = type.displayName,
                    onDismiss = { viewModel.setTypeFilter(null) }
                )
            }
            filter.color?.let { color ->
                FilterChip(
                    label = color.displayName,
                    color = androidx.compose.ui.graphics.Color(color.composeColor),
                    onDismiss = { viewModel.setColorFilter(null) }
                )
            }
            filter.chapterIndex?.let { chapter ->
                FilterChip(
                    label = "Chapter ${chapter + 1}",
                    onDismiss = { viewModel.setChapterFilter(null) }
                )
            }
            filter.hasNote?.let { hasNote ->
                if (hasNote) {
                    FilterChip(
                        label = "Has Note",
                        onDismiss = { viewModel.setHasNoteFilter(null) }
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            TextButton(onClick = onClear) {
                Text("Clear all", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun FilterChip(
    label: String,
    color: Color = MaterialTheme.colorScheme.primaryContainer,
    onDismiss: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = color),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.height(32.dp).padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove filter",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun ChapterAnnotationSection(
    chapterIndex: Int,
    annotations: List<Annotation>,
    onAnnotationClick: (Annotation) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Chapter header
        Text(
            text = if (chapterIndex >= 0) "Chapter ${chapterIndex + 1}" else "Unknown Chapter",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        // Annotations in this chapter
        annotations.forEach { annotation ->
            AnnotationListItem(
                annotation = annotation,
                onClick = { onAnnotationClick(annotation) }
            )
        }
    }
}

@Composable
fun AnnotationListItem(
    annotation: Annotation,
    onClick: () -> Unit
) {
    val typeColor = getTypeColor(annotation)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
        ),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row: type, color, date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Type indicator
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(typeColor, RoundedCornerShape(6.dp))
                )

                Text(
                    text = annotation.type.displayName,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Color indicator (for highlights)
                if (annotation.type == AnnotationType.HIGHLIGHT || annotation.type == AnnotationType.NOTE) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(
                                androidx.compose.ui.graphics.Color(annotation.color.composeColor),
                                RoundedCornerShape(6.dp)
                            )
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
                    )
                }

                // Underline indicator
                if (annotation.isUnderline) {
                    Icon(
                        imageVector = Icons.Default.FormatUnderlined,
                        contentDescription = "Underline",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Note indicator
                if (annotation.hasNote) {
                    Icon(
                        imageVector = Icons.Default.NoteAdd,
                        contentDescription = "Has note",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // Date
                Text(
                    text = formatRelativeTime(annotation.createdDate),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }

            // Selected text
            if (annotation.selectedText.isNotBlank()) {
                Text(
                    text = annotation.selectedText,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Note text
            if (annotation.hasNote) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Divider(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                        thickness = 1.dp
                    )
                    Text(
                        text = annotation.noteText,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun getTypeColor(annotation: Annotation): Color {
    return when (annotation.type) {
        AnnotationType.HIGHLIGHT -> MaterialTheme.colorScheme.secondary
        AnnotationType.UNDERLINE -> MaterialTheme.colorScheme.tertiary
        AnnotationType.NOTE -> MaterialTheme.colorScheme.primary
        AnnotationType.BOOKMARK -> MaterialTheme.colorScheme.error
    }
}

private fun formatRelativeTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000} min ago"
        diff < 86_400_000 -> "${diff / 3_600_000} hours ago"
        diff < 604_800_000 -> "${diff / 86_400_000} days ago"
        else -> java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault())
            .format(java.util.Date(timestamp))
    }
}


