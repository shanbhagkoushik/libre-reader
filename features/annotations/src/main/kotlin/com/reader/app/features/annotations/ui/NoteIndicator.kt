package com.reader.app.features.annotations.ui

import android.content.Context
import android.os.Vibrator
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationType
import kotlin.math.roundToInt

/**
 * NoteIndicator - Small indicator that appears next to highlighted text with a note.
 * Tap to expand and show the full note content. Long press to edit.
 */
@Composable
fun NoteIndicator(
    annotation: Annotation,
    screenPosition: androidx.compose.ui.geometry.Offset, // Position on screen
    onEditNote: (String) -> Unit,
    onDeleteNote: () -> Unit,
    onDismiss: () -> Unit,
    isExpanded: Boolean = false,
    onExpandChange: (Boolean) -> Unit
) {
    if (!annotation.hasNote) return

    val context = LocalContext.current
    val vibrator = remember { context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator }

    // Note indicator (small circle) - shown when not expanded
    if (!isExpanded) {
        NoteIndicatorButton(
            annotation = annotation,
            position = screenPosition,
            onClick = {
                vibrate(vibrator)
                onExpandChange(true)
            },
            onLongPress = {
                vibrate(vibrator)
                onExpandChange(true)
            }
        )
    }

    // Expanded note popup - shown when expanded
    if (isExpanded) {
        NotePopup(
            annotation = annotation,
            anchorPosition = screenPosition,
            onEdit = { newText ->
                vibrate(vibrator)
                onEditNote(newText)
                onExpandChange(false)
            },
            onDelete = {
                vibrate(vibrator)
                onDeleteNote()
                onExpandChange(false)
            },
            onDismiss = {
                onExpandChange(false)
                onDismiss()
            }
        )
    }
}

/**
 * Small circular indicator button shown next to highlighted text
 */
@Composable
fun NoteIndicatorButton(
    annotation: Annotation,
    position: androidx.compose.ui.geometry.Offset,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val indicatorColor = annotation.color.composeColorObj
    val density = LocalDensity.current

    Popup(
        popupPositionProvider = object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                return IntOffset(
                    (position.x - windowSize.width / 2f).roundToInt(),
                    (position.y - windowSize.height - with(density) { 8.dp.roundToPx() }).roundToInt()
                )
            }
        },
        onDismissRequest = {},
        properties = PopupProperties(focusable = false)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(indicatorColor)
                .shadow(4.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onClick() },
                        onLongPress = { onLongPress() }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.NoteAdd,
                contentDescription = "Note",
                tint = if (annotation.color == AnnotationColor.YELLOW) Color.Black else Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Expanded note popup with full note content and edit/delete actions
 */
@Composable
fun NotePopup(
    annotation: Annotation,
    anchorPosition: androidx.compose.ui.geometry.Offset,
    onEdit: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var noteText by remember { mutableStateOf(annotation.noteText) }
    var isEditing by remember { mutableStateOf(false) }

    val popupWidth = 320.dp
    val popupHeight = if (isEditing) 280.dp else 200.dp
    val density = LocalDensity.current
    val view = LocalView.current

    Popup(
        popupPositionProvider = object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val margin = with(density) { 16.dp.roundToPx() }
                val x = (anchorPosition.x - with(density) { popupWidth.toPx() } / 2f).roundToInt()
                val y = (anchorPosition.y - with(density) { popupHeight.toPx() } - margin).roundToInt()
                return IntOffset(
                    x.coerceIn(margin, (view.width - margin - with(density) { popupWidth.toPx() }).roundToInt().coerceAtLeast(margin)),
                    y.coerceAtLeast(margin)
                )
            }
        },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Card(
            modifier = Modifier
                .width(popupWidth)
                .padding(8.dp)
                .shadow(16.dp)
                .animateContentSize(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header with type icon and color
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val icon = when (annotation.type) {
                            AnnotationType.NOTE -> Icons.Default.NoteAdd
                            AnnotationType.HIGHLIGHT -> Icons.Default.Highlight
                            AnnotationType.UNDERLINE -> Icons.Default.FormatUnderlined
                            AnnotationType.BOOKMARK -> Icons.Default.Bookmark
                        }
                        val color = if (annotation.isUnderline) Color.Black else annotation.color.composeColorObj
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column {
                        Text(
                            text = annotation.type.displayName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = formatDate(annotation.createdDate),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Color indicator
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (annotation.isUnderline) Color.Black else annotation.color.composeColorObj)
                    )

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Selected text (if any)
                if (annotation.selectedText.isNotBlank()) {
                    Text(
                        text = "\"${annotation.selectedText}\"",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(12.dp)
                    )
                }

                // Note content or editor
                if (isEditing) {
                    NoteEditor(
                        noteText = noteText,
                        onTextChange = { noteText = it },
                        onSave = { onEdit(noteText) },
                        onCancel = { isEditing = false },
                        annotationColor = annotation.color
                    )
                } else {
                    // Note display
                    if (noteText.isNotBlank()) {
                        Text(
                            text = noteText,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .background(
                                    color = annotation.color.composeColorObj.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(12.dp)
                        )
                    } else {
                        Text(
                            text = "Tap to add a note...",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(12.dp)
                        )
                    }

                    // Action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { isEditing = true },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit")
                        }

                        Button(
                            onClick = onDelete,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Note editor component for editing note text
 */
@Composable
fun NoteEditor(
    noteText: String,
    onTextChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    annotationColor: AnnotationColor
) {
    var text by remember { mutableStateOf(noteText) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        androidx.compose.material3.TextField(
            value = text,
            onValueChange = { newText ->
                text = newText
                onTextChange(newText)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
            label = { Text("Note") },
            singleLine = false,
            maxLines = 6,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = annotationColor.composeColorObj.copy(alpha = 0.12f),
                unfocusedContainerColor = annotationColor.composeColorObj.copy(alpha = 0.08f),
                cursorColor = annotationColor.composeColorObj,
                focusedLabelColor = annotationColor.composeColorObj
            ),
            shape = RoundedCornerShape(12.dp),
            interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onCancel,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel")
            }

            Button(
                onClick = onSave,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = annotationColor.composeColorObj
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("Save", color = if (annotationColor == AnnotationColor.YELLOW) Color.Black else Color.White)
            }
        }
    }
}

/**
 * Inline note indicator for use within text (e.g., in WebView overlay)
 * Shows a small colored dot that expands on tap
 */
@Composable
fun InlineNoteIndicator(
    annotation: Annotation,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(annotation.color.composeColorObj)
            .shadow(2.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongPress() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        if (annotation.hasNote) {
            Icon(
                imageVector = Icons.Default.NoteAdd,
                contentDescription = "Note",
                tint = if (annotation.color == AnnotationColor.YELLOW) Color.Black else Color.White,
                modifier = Modifier.size(12.dp)
            )
        } else {
            // Just a colored dot for highlights without notes
        }
    }
}

/**
 * Note indicator for PDF overlay rendering
 * Draws a small circle at the annotation position
 */
class PdfNoteIndicator(
    private val context: Context
) {
    private val notePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.FILL
    }

    private val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10f
        color = android.graphics.Color.WHITE
        textAlign = android.graphics.Paint.Align.CENTER
    }

    private val expandedPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.FILL
        color = android.graphics.Color.parseColor("#FFFFFFFF")
    }

    private val expandedTextPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 12f
        color = android.graphics.Color.BLACK
        textAlign = android.graphics.Paint.Align.CENTER
    }

    var isExpanded = false
    var annotation: Annotation? = null
    var position: android.graphics.PointF = android.graphics.PointF()
    var expandedBounds: android.graphics.RectF = android.graphics.RectF()

    fun draw(canvas: android.graphics.Canvas) {
        annotation?.let { ann ->
            val color = android.graphics.Color.parseColor(ann.color.cssColor)

            if (isExpanded) {
                drawExpandedNote(canvas, ann, color)
            } else {
                drawIndicator(canvas, color)
            }
        }
    }

    private fun drawIndicator(canvas: android.graphics.Canvas, color: Int) {
        val radius = 12f
        notePaint.color = color
        canvas.drawCircle(position.x, position.y, radius, notePaint)

        // Draw note icon or dot
        if (annotation?.hasNote == true) {
            textPaint.color = if (color == android.graphics.Color.parseColor("#FFEB3B")) {
                android.graphics.Color.BLACK
            } else {
                android.graphics.Color.WHITE
            }
            canvas.drawText("📝", position.x, position.y + 4f, textPaint)
        }
    }

    private fun drawExpandedNote(canvas: android.graphics.Canvas, annotation: Annotation, color: Int) {
        val padding = 16f
        val maxWidth = 280f
        val lineHeight = 20f

        // Measure text
        expandedTextPaint.textSize = 14f
        val lines = splitText(annotation.noteText, maxWidth - padding * 2)
        val height = padding * 2 + lines.size * lineHeight + 40f // 40 for header/actions
        val width = maxWidth

        val left = (position.x - width / 2).coerceIn(padding, canvas.width - width - padding)
        val top = (position.y - height - 20).coerceAtLeast(padding)

        expandedBounds.set(left, top, left + width, top + height)

        // Background
        canvas.drawRoundRect(expandedBounds, 12f, 12f, expandedPaint)

        // Color bar at top
        val colorBar = android.graphics.RectF(left, top, left + width, top + 6f)
        notePaint.color = color
        canvas.drawRoundRect(colorBar, 3f, 3f, notePaint)

        // Header
        val headerY = top + padding
        expandedTextPaint.color = android.graphics.Color.BLACK
        expandedTextPaint.textSize = 13f
        expandedTextPaint.isFakeBoldText = true
        canvas.drawText("${annotation.type.displayName} · ${formatDate(annotation.createdDate)}", left + width / 2, headerY, expandedTextPaint)

        // Selected text
        if (annotation.selectedText.isNotBlank()) {
            val textY = headerY + lineHeight
            expandedTextPaint.textSize = 12f
            expandedTextPaint.isFakeBoldText = false
            expandedTextPaint.color = android.graphics.Color.DKGRAY
            val shortText = if (annotation.selectedText.length > 60) {
                annotation.selectedText.substring(0, 60) + "..."
            } else {
                annotation.selectedText
            }
            canvas.drawText("\"$shortText\"", left + width / 2, textY, expandedTextPaint)
        }

        // Note text
        var currentY = headerY + lineHeight * 2
        expandedTextPaint.textSize = 13f
        expandedTextPaint.color = android.graphics.Color.BLACK
        for (line in lines) {
            canvas.drawText(line, left + width / 2, currentY, expandedTextPaint)
            currentY += lineHeight
        }

        // Action hint
        expandedTextPaint.textSize = 10f
        expandedTextPaint.color = android.graphics.Color.GRAY
        canvas.drawText("Tap to edit · Long press to delete", left + width / 2, top + height - padding / 2, expandedTextPaint)
    }

    private fun splitText(text: String, maxWidth: Float): List<String> {
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var currentLine = ""

        for (word in words) {
            val testLine = if (currentLine.isEmpty()) word else "$currentLine $word"
            if (expandedTextPaint.measureText(testLine) <= maxWidth) {
                currentLine = testLine
            } else {
                if (currentLine.isNotEmpty()) {
                    lines.add(currentLine)
                }
                currentLine = word
            }
        }
        if (currentLine.isNotEmpty()) {
            lines.add(currentLine)
        }
        return if (lines.isEmpty()) listOf("") else lines
    }

    fun checkTap(x: Float, y: Float): Boolean {
        if (isExpanded) {
            return expandedBounds.contains(x, y)
        }
        // Check indicator circle
        val dx = x - position.x
        val dy = y - position.y
        return dx * dx + dy * dy <= 144f // 12^2
    }

    fun toggleExpanded() {
        isExpanded = !isExpanded
    }

    fun collapse() {
        isExpanded = false
    }

    companion object {
        private fun formatDate(timestamp: Long): String {
            return android.text.format.DateFormat.format("MMM d, HH:mm", java.util.Date(timestamp)).toString()
        }
    }
}

/**
 * View for rendering note indicators in EPUB WebView overlay
 */
@Composable
fun WebViewNoteIndicator(
    annotation: Annotation,
    screenRect: androidx.compose.ui.geometry.Rect,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    // Position indicator at the end of the highlight
    val density = LocalDensity.current
    val indicatorX = with(density) { screenRect.right - 14.dp.toPx() }
    val indicatorY = with(density) { screenRect.top - 14.dp.toPx() }

    Box(
        modifier = Modifier
            .size(28.dp)
            .offset { IntOffset(indicatorX.roundToInt(), indicatorY.roundToInt()) }
            .clip(CircleShape)
            .background(annotation.color.composeColorObj)
            .shadow(4.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongPress() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.NoteAdd,
            contentDescription = "Note",
            tint = if (annotation.color == AnnotationColor.YELLOW) Color.Black else Color.White,
            modifier = Modifier.size(16.dp)
        )
    }
}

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
 * NoteManager - Handles note indicator state for multiple annotations
 */
class NoteIndicatorManager {

    private val expandedAnnotations = mutableSetOf<String>()
    private val indicatorPositions = mutableMapOf<String, androidx.compose.ui.geometry.Offset>()

    fun setIndicatorPosition(annotationId: String, position: androidx.compose.ui.geometry.Offset) {
        indicatorPositions[annotationId] = position
    }

    fun getIndicatorPosition(annotationId: String): androidx.compose.ui.geometry.Offset? {
        return indicatorPositions[annotationId]
    }

    fun isExpanded(annotationId: String): Boolean {
        return expandedAnnotations.contains(annotationId)
    }

    fun setExpanded(annotationId: String, expanded: Boolean) {
        if (expanded) {
            expandedAnnotations.add(annotationId)
        } else {
            expandedAnnotations.remove(annotationId)
        }
    }

    fun collapseAll() {
        expandedAnnotations.clear()
    }

    fun collapse(annotationId: String) {
        expandedAnnotations.remove(annotationId)
    }
}

/**
 * Remember note indicator manager for composition
 */
@Composable
fun rememberNoteIndicatorManager(): NoteIndicatorManager {
    return remember { NoteIndicatorManager() }
}


