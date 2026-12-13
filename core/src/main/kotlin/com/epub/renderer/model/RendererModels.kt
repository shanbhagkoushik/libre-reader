package com.epub.renderer.model

/**
 * Colors a highlight can take in the reader. Mirrors the annotation palette so
 * the JavaScript bridge and the app agree on a single vocabulary.
 */
enum class HighlightColor {
    YELLOW,
    GREEN,
    BLUE,
    PINK,
    PURPLE,
    RED,
    UNDERLINE
}

/**
 * A rectangle, in WebView viewport coordinates, that a selection covers.
 */
data class SelectionRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun contains(x: Float, y: Float): Boolean =
        x >= left && x <= right && y >= top && y <= bottom
}

/**
 * A highlight currently rendered inside the reader WebView.
 */
data class Highlight(
    val id: String,
    val cfiRange: String = "",
    val text: String = "",
    val color: HighlightColor = HighlightColor.YELLOW,
    val note: String = ""
)

/**
 * The current reading position reported by the reader.
 */
data class ReadingPosition(
    val cfi: String,
    val progress: Float = 0f,
    val chapterIndex: Int = -1
)
