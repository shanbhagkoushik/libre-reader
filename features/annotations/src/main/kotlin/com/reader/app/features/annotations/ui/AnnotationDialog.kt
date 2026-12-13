package com.reader.app.features.annotations.ui

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationType

/**
 * Dialog for creating/editing annotations.
 * Shows color picker, underline toggle, note input, and type selector.
 */
@Composable
fun AnnotationDialog(
    selectedText: String,
    initialAnnotation: Annotation? = null,
    onConfirm: (Annotation) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var annotationType by mutableStateOf(initialAnnotation?.type ?: AnnotationType.HIGHLIGHT)
    var selectedColor by mutableStateOf(initialAnnotation?.color ?: AnnotationColor.YELLOW)
    var noteText by mutableStateOf(initialAnnotation?.noteText ?: "")
    var isUnderline by mutableStateOf(initialAnnotation?.type == AnnotationType.UNDERLINE)

    // Vibration feedback
    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(320.dp)
            .padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header with selected text preview
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp)
            ) {
                Text(
                    text = "Selected Text",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = selectedText,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }

            // Type selector row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnnotationTypeButton(
                    type = AnnotationType.HIGHLIGHT,
                    isSelected = annotationType == AnnotationType.HIGHLIGHT && !isUnderline,
                    onClick = {
                        annotationType = AnnotationType.HIGHLIGHT
                        isUnderline = false
                        vibrate(vibrator)
                    }
                )
                AnnotationTypeButton(
                    type = AnnotationType.UNDERLINE,
                    isSelected = isUnderline,
                    onClick = {
                        annotationType = AnnotationType.HIGHLIGHT
                        isUnderline = true
                        selectedColor = AnnotationColor.UNDERLINE
                        vibrate(vibrator)
                    }
                )
                AnnotationTypeButton(
                    type = AnnotationType.NOTE,
                    isSelected = annotationType == AnnotationType.NOTE,
                    onClick = {
                        annotationType = AnnotationType.NOTE
                        isUnderline = false
                        vibrate(vibrator)
                    }
                )
            }

            // Color picker (hidden for underline)
            if (!isUnderline) {
                ColorPickerRow(
                    selectedColor = selectedColor,
                    onColorSelected = { color ->
                        selectedColor = color
                        vibrate(vibrator)
                    }
                )
            }

            // Note input field (shown for notes, optional for highlights)
            if (annotationType == AnnotationType.NOTE || noteText.isNotBlank()) {
                NoteInputField(
                    noteText = noteText,
                    onTextChange = { noteText = it },
                    placeholder = "Add a note..."
                )
            }

            // Action buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (initialAnnotation != null && onDelete != null) {
                    IconButton(
                        onClick = {
                            onDelete()
                            vibrate(vibrator)
                        },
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
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Spacer(modifier = Modifier.weight(1f))

                Button(
                    onClick = { onDismiss() },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = {
                        val newAnnotation = buildAnnotation(
                            initialAnnotation = initialAnnotation,
                            type = annotationType,
                            color = selectedColor,
                            noteText = noteText,
                            isUnderline = isUnderline
                        )
                        onConfirm(newAnnotation)
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(if (initialAnnotation != null) "Save" else "Create")
                }
            }
        }
    }
}

@Composable
fun AnnotationTypeButton(
    type: AnnotationType,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val (icon, label) = when (type) {
        AnnotationType.HIGHLIGHT -> Icons.Default.Highlight to "Highlight"
        AnnotationType.UNDERLINE -> Icons.Default.FormatUnderlined to "Underline"
        AnnotationType.NOTE -> Icons.Default.NoteAdd to "Note"
        AnnotationType.BOOKMARK -> Icons.Default.Bookmark to "Bookmark"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(vertical = 4.dp),
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
        ),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 2.dp else 0.dp)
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
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun ColorPickerRow(
    selectedColor: AnnotationColor,
    onColorSelected: (AnnotationColor) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnnotationColor.values().forEach { color ->
            if (color != AnnotationColor.UNDERLINE) {
                ColorCircle(
                    color = color,
                    isSelected = selectedColor == color,
                    onClick = { onColorSelected(color) }
                )
            }
        }
    }
}

@Composable
fun ColorCircle(
    color: AnnotationColor,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val composeColor = androidx.compose.ui.graphics.Color(color.composeColor)

    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(composeColor)
            .padding(if (isSelected) 2.dp else 0.dp)
            .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent, androidx.compose.foundation.shape.CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClick() })
            },
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = Color.White
            )
        }
    }
}

@Composable
fun NoteInputField(
    noteText: String,
    onTextChange: (String) -> Unit,
    placeholder: String
) {
    var text by mutableStateOf(noteText)
    var isFocused by mutableStateOf(false)

    TextField(
        value = text,
        onValueChange = { newText ->
            text = newText
            onTextChange(newText)
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        label = { Text(placeholder) },
        singleLine = false,
        maxLines = 3,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            cursorColor = MaterialTheme.colorScheme.primary
        ),
        shape = RoundedCornerShape(12.dp),
        interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource()
    )
}

/**
 * Compact inline annotation toolbar for quick actions
 */
@Composable
fun InlineAnnotationToolbar(
    annotation: Annotation,
    onEdit: () -> Unit,
    onChangeColor: (AnnotationColor) -> Unit,
    onDelete: () -> Unit,
    onToggleUnderline: () -> Unit
) {
    Row(
        modifier = Modifier.padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Color pills
        AnnotationColor.values().filter { it != AnnotationColor.UNDERLINE }.forEach { color ->
            ColorPill(
                color = color,
                isSelected = annotation.color == color && !annotation.isUnderline,
                onClick = { onChangeColor(color) }
            )
        }

        // Underline toggle
        IconButton(
            onClick = onToggleUnderline,
            colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(
                containerColor = if (annotation.isUnderline) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
            )
        ) {
            Icon(
                imageVector = Icons.Default.FormatUnderlined,
                contentDescription = "Toggle underline",
                tint = if (annotation.isUnderline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Edit note
        if (annotation.hasNote || annotation.type == AnnotationType.NOTE) {
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit note",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Delete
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

@Composable
fun ColorPill(
    color: AnnotationColor,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val composeColor = androidx.compose.ui.graphics.Color(color.composeColor)

    Box(
        modifier = Modifier
            .height(28.dp)
            .width(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(composeColor)
            .padding(if (isSelected) 2.dp else 0.dp)
            .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClick() })
            },
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Vibration helper
 */
internal fun vibrate(vibrator: Vibrator) {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createOneShot(15, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(15)
    }
}

/**
 * Build annotation from dialog state
 */
private fun buildAnnotation(
    initialAnnotation: Annotation?,
    type: AnnotationType,
    color: AnnotationColor,
    noteText: String,
    isUnderline: Boolean
): Annotation {
    val baseAnnotation = initialAnnotation ?: Annotation(
        assetId = "",
        cfiRange = "",
        cfiStart = "",
        cfiEnd = "",
        selectedText = ""
    )

    return baseAnnotation.copy(
        type = if (isUnderline) AnnotationType.UNDERLINE else type,
        color = if (isUnderline) AnnotationColor.UNDERLINE else color,
        noteText = if (type == AnnotationType.NOTE || noteText.isNotBlank()) noteText else "",
        modifiedDate = System.currentTimeMillis(),
        version = baseAnnotation.version + 1
    )
}
