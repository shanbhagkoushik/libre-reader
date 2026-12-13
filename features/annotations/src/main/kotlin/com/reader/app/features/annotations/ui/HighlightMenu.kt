@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.reader.app.features.annotations.ui

import android.content.Context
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.reader.app.features.annotations.model.Annotation
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationType
import kotlin.math.roundToInt

/**
 * HighlightMenu - Floating menu that appears on text selection (long press).
 * Provides quick actions: Highlight colors, Underline, Note, Copy, Share, Search.
 */
@Composable
fun HighlightMenu(
    selectedText: String,
    cfiRange: String,
    cfiStart: String,
    cfiEnd: String,
    chapterIndex: Int,
    screenRect: Rect, // Screen coordinates of selected text
    onCreateHighlight: (AnnotationColor, Boolean) -> Unit, // color, isUnderline
    onCreateNote: (AnnotationColor) -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSearch: () -> Unit,
    onDismiss: () -> Unit,
    isVisible: Boolean
) {
    if (!isVisible || selectedText.isBlank()) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val view = LocalView.current
    val vibrator = remember { context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator }

    // Position provider for the popup
    val positionProvider = remember(screenRect, density, view) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val margin = with(density) { 16.dp.roundToPx() }
                val popupWidth = popupContentSize.width
                val popupHeight = popupContentSize.height
                val x = (screenRect.center.x - popupWidth / 2f).roundToInt().coerceIn(
                    margin,
                    (view.width - margin - popupWidth).coerceAtLeast(margin)
                )
                val y = (screenRect.top - popupHeight - with(density) { 8.dp.roundToPx() })
                    .roundToInt()
                    .coerceAtLeast(margin)
                return IntOffset(x, y)
            }
        }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Card(
            modifier = Modifier
                .padding(8.dp)
                .shadow(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Selected text preview
                Text(
                    text = if (selectedText.length > 80) selectedText.substring(0, 80) + "..." else selectedText,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp)
                )

                // Color picker row (5 Apple Books colors + underline)
                ColorPickerRow(
                    selectedColor = null,
                    onColorSelected = { color ->
                        vibrate(vibrator)
                        onCreateHighlight(color, false)
                        onDismiss()
                    },
                    onUnderlineClick = {
                        vibrate(vibrator)
                        onCreateHighlight(AnnotationColor.UNDERLINE, true)
                        onDismiss()
                    }
                )

                // Action buttons row
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Note button
                    MenuActionButton(
                        icon = Icons.Default.NoteAdd,
                        label = "Note",
                        onClick = {
                            vibrate(vibrator)
                            onCreateNote(AnnotationColor.YELLOW)
                            onDismiss()
                        }
                    )

                    // Copy button
                    MenuActionButton(
                        icon = Icons.Default.ContentCopy,
                        label = "Copy",
                        onClick = {
                            vibrate(vibrator)
                            onCopy()
                            onDismiss()
                        }
                    )

                    // Share button
                    MenuActionButton(
                        icon = Icons.Default.Share,
                        label = "Share",
                        onClick = {
                            vibrate(vibrator)
                            onShare()
                            onDismiss()
                        }
                    )

                    // Search button
                    MenuActionButton(
                        icon = Icons.Default.Search,
                        label = "Search",
                        onClick = {
                            vibrate(vibrator)
                            onSearch()
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

/**
 * Alternative Dialog-based HighlightMenu (for cases where Popup has issues)
 */
@Composable
fun HighlightMenuDialog(
    selectedText: String,
    cfiRange: String,
    cfiStart: String,
    cfiEnd: String,
    chapterIndex: Int,
    onCreateHighlight: (AnnotationColor, Boolean) -> Unit,
    onCreateNote: (AnnotationColor) -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSearch: () -> Unit,
    onDismiss: () -> Unit,
    isVisible: Boolean
) {
    if (!isVisible) return

    val context = LocalContext.current
    val vibrator = remember { context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOff
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Highlight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = "Selected Text",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (selectedText.length > 100) selectedText.substring(0, 100) + "..." else selectedText,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 3,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Color picker
                ColorPickerRow(
                    selectedColor = null,
                    onColorSelected = { color ->
                        vibrate(vibrator)
                        onCreateHighlight(color, false)
                        onDismiss()
                    },
                    onUnderlineClick = {
                        vibrate(vibrator)
                        onCreateHighlight(AnnotationColor.UNDERLINE, true)
                        onDismiss()
                    }
                )

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MenuActionButton(
                        icon = Icons.Default.NoteAdd,
                        label = "Add Note",
                        onClick = {
                            vibrate(vibrator)
                            onCreateNote(AnnotationColor.YELLOW)
                            onDismiss()
                        },
                        expanded = true
                    )
                    MenuActionButton(
                        icon = Icons.Default.ContentCopy,
                        label = "Copy",
                        onClick = {
                            vibrate(vibrator)
                            onCopy()
                            onDismiss()
                        },
                        expanded = true
                    )
                    MenuActionButton(
                        icon = Icons.Default.Share,
                        label = "Share",
                        onClick = {
                            vibrate(vibrator)
                            onShare()
                            onDismiss()
                        },
                        expanded = true
                    )
                    MenuActionButton(
                        icon = Icons.Default.Search,
                        label = "Search",
                        onClick = {
                            vibrate(vibrator)
                            onSearch()
                            onDismiss()
                        },
                        expanded = true
                    )
                }
            }
        }
    }
}

/**
 * Color picker row with 5 Apple Books colors + underline toggle
 */
@Composable
private fun ColorPickerRow(
    selectedColor: AnnotationColor?,
    onColorSelected: (AnnotationColor) -> Unit,
    onUnderlineClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 5 Apple Books highlight colors
        listOf(
            AnnotationColor.YELLOW,
            AnnotationColor.GREEN,
            AnnotationColor.BLUE,
            AnnotationColor.PINK,
            AnnotationColor.PURPLE,
            AnnotationColor.RED
        ).forEach { color ->
            MenuColorCircle(
                color = color,
                isSelected = selectedColor == color,
                onClick = { onColorSelected(color) }
            )
        }

        // Underline toggle
        UnderlineToggleButton(onClick = onUnderlineClick)
    }
}

/**
 * Color circle for color picker
 */
@Composable
private fun MenuColorCircle(
    color: AnnotationColor,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val composeColor = androidx.compose.ui.graphics.Color(color.composeColor)

    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(composeColor)
            .padding(if (isSelected) 3.dp else 0.dp)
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
                tint = if (color == AnnotationColor.YELLOW) Color.Black else Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Underline toggle button
 */
@Composable
fun UnderlineToggleButton(
    isActive: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.size(40.dp),
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            val underlineColor = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                drawLine(
                    color = underlineColor,
                    start = Offset(0f, size.height - 4),
                    end = Offset(size.width, size.height - 4),
                    strokeWidth = 3f
                )
            }
            if (isActive) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                        .padding(2.dp)
                )
            }
        }
    }
}

/**
 * Menu action button with icon and label
 */
@Composable
fun MenuActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    expanded: Boolean = false
) {
    val colors = androidx.compose.material3.ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
    )

    if (expanded) {
        Button(
            onClick = onClick,
            colors = colors,
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    } else {
        IconButton(
            onClick = onClick,
            colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = label,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Helper to get screen rect from text selection in WebView
 * This would be called from JavaScript bridge
 */
class TextSelectionHelper {

    companion object {
        /**
         * Create a screen rect from JavaScript-provided coordinates
         */
        fun fromJsRect(jsRect: Map<String, Double>, viewWidth: Int, viewHeight: Int): Rect {
            val left = (jsRect["left"] ?: 0.0) * viewWidth
            val top = (jsRect["top"] ?: 0.0) * viewHeight
            val right = (jsRect["right"] ?: 0.0) * viewWidth
            val bottom = (jsRect["bottom"] ?: 0.0) * viewHeight
            return Rect(
                left = left.toFloat(),
                top = top.toFloat(),
                right = right.toFloat(),
                bottom = bottom.toFloat()
            )
        }

        /**
         * Create a screen rect from absolute coordinates
         */
        fun fromCoordinates(left: Float, top: Float, right: Float, bottom: Float): Rect {
            return Rect(
                left = left,
                top = top,
                right = right,
                bottom = bottom
            )
        }
    }
}

/**
 * Extension functions for showing/hiding highlight menu
 */
@Composable
fun rememberHighlightMenuState(): HighlightMenuState {
    return remember { HighlightMenuState() }
}

class HighlightMenuState {
    var isVisible by mutableStateOf(false)
    var selectedText by mutableStateOf("")
    var cfiRange by mutableStateOf("")
    var cfiStart by mutableStateOf("")
    var cfiEnd by mutableStateOf("")
    var chapterIndex by mutableStateOf(-1)
    var screenRect by mutableStateOf(Rect.Zero)

    fun show(
        selectedText: String,
        cfiRange: String,
        cfiStart: String,
        cfiEnd: String,
        chapterIndex: Int,
        screenRect: Rect
    ) {
        this.selectedText = selectedText
        this.cfiRange = cfiRange
        this.cfiStart = cfiStart
        this.cfiEnd = cfiEnd
        this.chapterIndex = chapterIndex
        this.screenRect = screenRect
        this.isVisible = true
    }

    fun hide() {
        isVisible = false
    }
}

/**
 * HighlightMenuAnchor - A composable that anchors the highlight menu to text selection
 * Usage: Wrap your text content with this to enable highlight menu on selection
 */
@Composable
fun HighlightMenuAnchor(
    modifier: Modifier = Modifier,
    onTextSelected: (String, Rect, String, String, String, Int) -> Unit,
    content: @Composable () -> Unit
) {
    var selectionRect by remember { mutableStateOf<Rect?>(null) }
    var selectedText by remember { mutableStateOf("") }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = { _ ->
                        // In a real implementation, this would get the actual text selection
                        // from the WebView via JavaScript bridge
                        // For now, we provide the position for the menu
                    }
                )
            }
    ) {
        content()
    }
}


