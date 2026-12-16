package com.reader.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.reader.app.ui.R
import com.reader.app.ui.theme.LibreDesignTokens
import com.reader.app.ui.theme.LibrePageTheme
import com.reader.app.ui.theme.LibrePalette
import com.reader.app.ui.theme.LibreTextStyles
import com.reader.app.ui.theme.LocalLibrePalette
import java.io.File
import kotlin.math.roundToInt

enum class LibreNavTab(
    val route: String,
    val label: String,
    @DrawableRes val iconRes: Int,
) {
    HOME("home", "Home", R.drawable.ic_libre_home),
    LIBRARY("library", "Library", R.drawable.ic_libre_library),
    COLLECTIONS("collections", "Collections", R.drawable.ic_libre_collections),
}

/**
 * Libre Reader brand mark (96dp large for Splash / Empty library, 48dp compact for Home header).
 */
@Composable
fun LibreLogo(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    palette: LibrePalette = LocalLibrePalette.current,
) {
    val outerSize = if (compact) 48.dp else 96.dp
    val cornerRadius = if (compact) 10.dp else 20.dp
    val innerSize = if (compact) 32.dp else 64.dp
    val drawableRes = when {
        palette.isDark -> R.drawable.ic_libre_logo_open_book_dark
        compact -> R.drawable.ic_libre_logo_open_book_small_light
        else -> R.drawable.ic_libre_logo_open_book_light
    }

    Box(
        modifier = modifier
            .size(outerSize)
            .clip(RoundedCornerShape(cornerRadius))
            .background(palette.container),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(drawableRes),
            contentDescription = "Libre Reader",
            modifier = Modifier.size(innerSize),
        )
    }
}

/**
 * 48dp rounded-square icon button (20dp radius).
 */
@Composable
fun LibreIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalLibrePalette.current.surface,
    iconTint: Color = LocalLibrePalette.current.primaryText,
    size: Dp = 48.dp,
    cornerRadius: Dp = 20.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(containerColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * Bottom navigation bar for top-level destinations.
 */
@Composable
fun LibreBottomNavigation(
    selectedTab: LibreNavTab,
    onSelectTab: (LibreNavTab) -> Unit,
    modifier: Modifier = Modifier,
    palette: LibrePalette = LocalLibrePalette.current,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp))
            .background(palette.surface)
            .navigationBarsPadding()
            .height(88.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibreNavTab.values().forEach { tab ->
            val selected = tab == selectedTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected && tab != LibreNavTab.HOME) palette.container else Color.Transparent)
                    .clickable { onSelectTab(tab) },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(60.dp)
                            .height(36.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (selected && tab == LibreNavTab.HOME) palette.container else Color.Transparent
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = tab.label,
                            tint = palette.primaryText,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tab.label,
                        style = LibreTextStyles.Caption12.copy(
                            color = palette.primaryText,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        ),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/**
 * 56dp rounded-square search input field.
 */
@Composable
fun LibreSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    palette: LibrePalette = LocalLibrePalette.current,
    onSearch: (() -> Unit)? = null,
    readOnlyClick: (() -> Unit)? = null,
) {
    val clickModifier = if (readOnlyClick != null) {
        Modifier.clickable(onClick = readOnlyClick)
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(palette.surface)
            .then(clickModifier)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_libre_search),
            contentDescription = null,
            tint = palette.secondaryText,
            modifier = Modifier.size(24.dp),
        )
        if (readOnlyClick != null) {
            Text(
                text = value.ifBlank { placeholder },
                style = LibreTextStyles.Body16.copy(
                    color = if (value.isBlank()) palette.secondaryText else palette.primaryText
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = LibreTextStyles.Body16.copy(color = palette.secondaryText),
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = LibreTextStyles.Body16.copy(color = palette.primaryText),
                    cursorBrush = SolidColor(palette.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (value.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_libre_close),
                        contentDescription = "Clear search",
                        tint = palette.secondaryText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * Primary "+ Import" action button (56dp height, 20dp radius).
 */
@Composable
fun LibreImportButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    label: String = "Import",
    palette: LibrePalette = LocalLibrePalette.current,
) {
    Row(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(palette.accent)
            .clickable(enabled = !isLoading, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = palette.onAccent,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_libre_plus),
                contentDescription = null,
                tint = palette.onAccent,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = if (isLoading) "Importing…" else label,
            style = LibreTextStyles.Label16Medium.copy(color = palette.onAccent),
        )
    }
}

/**
 * Segmented control and tab switcher.
 *
 * When [invertSelected] is false (Tabs: Text | Page | Theme, Chapters | Bookmarks | Highlights),
 * the selected item uses `palette.pageBackground` with `palette.primaryText`.
 * When [invertSelected] is true (Segments: Slide | Flip | Fade | Scroll, Auto | One | Two),
 * the selected item uses `palette.primaryText` with `palette.pageBackground`.
 */
@Composable
fun LibreSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    invertSelected: Boolean = false,
    containerColor: Color = LocalLibrePalette.current.container,
    palette: LibrePalette = LocalLibrePalette.current,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(containerColor)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, title ->
            val selected = index == selectedIndex
            val itemBg = when {
                !selected -> Color.Transparent
                invertSelected -> palette.primaryText
                else -> palette.pageBackground
            }
            val itemFg = when {
                !selected -> palette.primaryText
                invertSelected -> palette.pageBackground
                else -> palette.primaryText
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(itemBg)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = title,
                    style = LibreTextStyles.Label14.copy(
                        color = itemFg,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        fontSize = 13.5.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Custom Libre slider (8dp track, 8×28dp rounded-rect accent thumb).
 */
@Composable
fun LibreSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    modifier: Modifier = Modifier,
    palette: LibrePalette = LocalLibrePalette.current,
) {
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val trackWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val thumbWidth = 8.dp
        val thumbWidthPx = with(density) { thumbWidth.toPx() }

        fun updateFromX(xPx: Float) {
            val f = (xPx / trackWidthPx).coerceIn(0f, 1f)
            onValueChange(valueRange.start + f * span)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(valueRange) {
                    detectTapGestures { offset -> updateFromX(offset.x) }
                }
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        updateFromX(change.position.x)
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // Inactive rail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.container),
            )
            // Active rail
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.primaryText),
            )
            // 8x28dp accent thumb
            val thumbOffsetPx = ((trackWidthPx - thumbWidthPx) * fraction).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbOffsetPx, 0) }
                    .width(thumbWidth)
                    .height(28.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.accent),
            )
        }
    }
}

/**
 * Custom 52×32dp square-rounded toggle switch.
 */
@Composable
fun LibreToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    palette: LibrePalette = LocalLibrePalette.current,
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.primaryText else palette.outline,
        label = "toggleTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 4.dp,
        label = "toggleThumb",
    )
    Box(
        modifier = modifier
            .width(52.dp)
            .height(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.pageBackground),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    painter = painterResource(R.drawable.ic_libre_check_16),
                    contentDescription = null,
                    tint = palette.primaryText,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * 40dp filter and sort chip.
 */
@Composable
fun LibreChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes leadingIconRes: Int? = null,
    palette: LibrePalette = LocalLibrePalette.current,
) {
    val containerColor = if (selected) palette.container else palette.surface
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (leadingIconRes != null) {
            Icon(
                painter = painterResource(leadingIconRes),
                contentDescription = null,
                tint = palette.primaryText,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = label,
            style = LibreTextStyles.Label14.copy(
                color = palette.primaryText,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            ),
            maxLines = 1,
        )
    }
}

/**
 * 104×124dp page-theme swatch card.
 */
@Composable
fun LibreThemeSwatchCard(
    pageTheme: LibrePageTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    chromePalette: LibrePalette = LocalLibrePalette.current,
) {
    val borderColor = if (selected) chromePalette.accent else chromePalette.outline
    Box(
        modifier = modifier
            .width(104.dp)
            .height(124.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(pageTheme.pageBackground)
            .border(2.dp, borderColor, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Text(
            text = "Aa",
            style = LibreTextStyles.ReadingTitle30.copy(color = pageTheme.primaryText),
            modifier = Modifier.align(Alignment.TopStart),
        )
        Text(
            text = "A quiet page.",
            style = LibreTextStyles.Micro10.copy(
                fontFamily = com.reader.app.ui.theme.LibreReadingFontFamily,
                color = pageTheme.secondaryText,
            ),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(top = 10.dp),
        )
        Text(
            text = pageTheme.displayName,
            style = LibreTextStyles.Caption12.copy(color = pageTheme.primaryText),
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

/**
 * Book cover card with extracted EPUB cover image support and typographic wave-motif fallback.
 */
@Composable
fun LibreBookCoverArtwork(
    title: String,
    author: String,
    seed: String,
    modifier: Modifier = Modifier,
    coverPath: String = "",
    cornerRadius: Dp = 12.dp,
    titleFontSize: TextUnit = 19.sp,
    authorFontSize: TextUnit = 9.sp,
    compactMini: Boolean = false,
    progress: Float = 0f,
    showProgress: Boolean = false,
    palette: LibrePalette = LocalLibrePalette.current,
) {
    val bgColor = remember(seed) { LibreDesignTokens.coverBackgroundFor(seed.ifBlank { title }) }
    var coverLoadFailed by remember(coverPath) { mutableStateOf(false) }
    val showCoverImage = coverPath.isNotBlank() && !coverLoadFailed
    val coverFile = remember(coverPath) {
        if (coverPath.isNotBlank()) File(coverPath) else null
    }
    val formattedMiniTitle = remember(title) { title.uppercase() }
    val formattedCoverTitle = remember(title) {
        title.uppercase().split(" ")
            .chunked(2)
            .joinToString("\n") { it.joinToString(" ") }
    }
    val formattedAuthor = remember(author) {
        author.ifBlank { "LIBRE EDITION" }.uppercase()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(bgColor),
    ) {
        if (showCoverImage && coverFile != null) {
            AsyncImage(
                model = coverFile,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                onError = { coverLoadFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (compactMini) {
            Text(
                text = formattedMiniTitle,
                style = LibreTextStyles.Micro10.copy(
                    fontFamily = com.reader.app.ui.theme.LibreReadingFontFamily,
                    color = LibreDesignTokens.CoverCreamInk,
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                ),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(8.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formattedCoverTitle,
                    style = LibreTextStyles.BookCover22.copy(
                        color = LibreDesignTokens.CoverCreamInk,
                        fontSize = titleFontSize,
                        lineHeight = (titleFontSize.value * 1.32f).sp,
                    ),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Image(
                        painter = painterResource(R.drawable.ic_libre_garden_wave_motif),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(16.dp),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.8.dp)
                            .background(LibreDesignTokens.CoverGoldRule),
                    )
                    Text(
                        text = formattedAuthor,
                        style = LibreTextStyles.Micro10.copy(
                            color = LibreDesignTokens.CoverCreamInk,
                            fontSize = authorFontSize,
                            letterSpacing = 0.5.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (showProgress && progress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.Black.copy(alpha = 0.22f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(palette.accent),
                )
            }
        }
    }
}

/**
 * 5-action floating Reading Dock.
 */
@Composable
fun LibreReadingDock(
    isBookmarked: Boolean,
    onContentsClick: () -> Unit,
    onSearchClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onTextSettingsClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    palette: LibrePalette = LocalLibrePalette.current,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(80.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(palette.surface)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockTarget(
            iconRes = R.drawable.ic_libre_contents,
            contentDescription = "Inside this book",
            highlighted = false,
            palette = palette,
            onClick = onContentsClick,
        )
        DockTarget(
            iconRes = R.drawable.ic_libre_search,
            contentDescription = "Search in book",
            highlighted = false,
            palette = palette,
            onClick = onSearchClick,
        )
        DockTarget(
            iconRes = if (isBookmarked) R.drawable.ic_libre_bookmark_saved else R.drawable.ic_libre_bookmark,
            contentDescription = "Bookmark page",
            highlighted = isBookmarked,
            palette = palette,
            iconTint = if (isBookmarked) palette.accent else palette.primaryText,
            onClick = onBookmarkClick,
        )
        DockTarget(
            iconRes = R.drawable.ic_libre_text,
            contentDescription = "Reading settings",
            highlighted = false,
            palette = palette,
            onClick = onTextSettingsClick,
        )
        DockTarget(
            iconRes = R.drawable.ic_libre_more,
            contentDescription = "More options",
            highlighted = false,
            palette = palette,
            onClick = onMoreClick,
        )
    }
}

@Composable
private fun DockTarget(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    highlighted: Boolean,
    palette: LibrePalette,
    iconTint: Color = palette.primaryText,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(64.dp)
            .height(56.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (highlighted) palette.container else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * Standard drag handle + title + close button header used across Contents, Reading Settings, and Import sheets.
 */
@Composable
fun LibreSheetHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    closeContainerColor: Color = LocalLibrePalette.current.surface,
    palette: LibrePalette = LocalLibrePalette.current,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.outline),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = LibreTextStyles.SheetTitle26.copy(color = palette.primaryText),
                modifier = Modifier.weight(1f),
            )
            LibreIconButton(
                iconRes = R.drawable.ic_libre_close,
                contentDescription = "Close",
                onClick = onClose,
                containerColor = closeContainerColor,
                iconTint = palette.primaryText,
            )
        }
    }
}
