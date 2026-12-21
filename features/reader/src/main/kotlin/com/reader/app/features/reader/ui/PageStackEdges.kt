package com.reader.app.features.reader.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.reader.app.ui.theme.LibreDesignTokens
import com.reader.app.ui.theme.LibrePalette

// Match the existing book-wide progress indicator, including its one-based PDF numerator.
internal fun pdfReadingFraction(pageIndex: Int, count: Int): Float =
    if (count <= 1) 1f else (pageIndex.coerceIn(0, count - 1) + 1).toFloat() / count

internal fun stackWidth(fraction: Float, maximum: Float): Float =
    fraction.coerceIn(0f, 1f) * maximum

@Composable
internal fun PageStackEdges(progress: Float, palette: LibrePalette, modifier: Modifier) {
    val position = animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 220),
        label = "Page stack position",
    )
    Canvas(modifier) {
        // Read animation state only in drawing. The reader never needs to remeasure.
        val fraction = position.value
        val maximum = LibreDesignTokens.PageStackWidth.toPx()
        val stroke = LibreDesignTokens.PageStackLine.toPx()
        for (side in 0..1) {
            val left = side == 0
            val thickness = stackWidth(if (left) fraction else 1f - fraction, maximum)
            if (thickness <= 0f) continue
            val start = if (left) 0f else size.width - thickness
            drawRect(
                color = palette.pageBackground,
                topLeft = Offset(start, 0f),
                size = Size(thickness, size.height),
                alpha = .8f,
            )
            // Translucent leaves with a stronger hairline at the inner edge.
            val spacing = thickness / 4f
            val line = minOf(stroke, spacing)
            for (leaf in 1..4) {
                val x = if (left) leaf * spacing - line else size.width - leaf * spacing
                drawRect(
                    color = if (leaf == 4) palette.secondaryText else palette.outline,
                    topLeft = Offset(x, 0f),
                    size = Size(line, size.height),
                    alpha = if (leaf == 4) .36f else .65f,
                )
            }
        }
    }
}
