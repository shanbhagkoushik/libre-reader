package com.reader.app.features.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reader.app.core.model.PdfExtractionState
import kotlinx.coroutines.flow.Flow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reader.app.ui.R
import com.reader.app.ui.components.LibreIconButton
import com.reader.app.ui.components.LibreReadingDock
import com.reader.app.ui.components.LibreSearchField
import com.reader.app.ui.components.LibreSegmentedControl
import com.reader.app.ui.components.LibreSheetHeader
import com.reader.app.ui.components.LibreSlider
import com.reader.app.ui.components.LibreThemeSwatchCard
import com.reader.app.ui.components.LibreToggle
import com.reader.app.ui.theme.LibreAppearanceMode
import com.reader.app.ui.theme.LibreDesignTokens
import com.reader.app.ui.theme.LibrePageTheme
import com.reader.app.ui.theme.LibrePalette
import com.reader.app.ui.theme.LibreReadingFontFamily
import com.reader.app.ui.theme.LibreTextStyles
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class ReaderBookmarkItem(
    val id: String,
    val chapterIndex: Int,
    val cfi: String,
    val snippet: String,
    val createdDate: Long,
)

data class ReaderHighlightItem(
    val id: String,
    val chapterIndex: Int,
    val cfi: String,
    val selectedText: String,
    val noteText: String,
    val colorHex: String,
    val createdDate: Long,
)

enum class LibreFontChoice(
    val id: String,
    val title: String,
    val subtitle: String,
    val cssStack: String,
    val composeFamily: FontFamily,
) {
    LITERATA("Literata", "Literata", "Literary serif", "Georgia, \"Noto Serif\", serif", FontFamily.Serif),
    OUTFIT("Outfit", "Outfit", "Geometric sans", "Roboto, system-ui, sans-serif", FontFamily.SansSerif),
    CLASSIC("Classic", "Baskerville", "Warm book serif", "Baskerville, \"Times New Roman\", serif", FontFamily.Serif),
    MONO("Mono", "JetBrains Mono", "Editorial mono", "monospace", FontFamily.Monospace);

    companion object {
        fun fromId(raw: String?): LibreFontChoice =
            values().firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: LITERATA
    }
}

enum class SpotlightIntensity(val label: String, val scrimAlpha: Float) {
    STRONG("Strong", 0.82f),
    MEDIUM("Medium", 0.70f),
    LIGHT("Light", 0.48f),
    OFF("Off", 0f);
}

data class ReaderTypographySettings(
    val fontChoice: LibreFontChoice = LibreFontChoice.LITERATA,
    val fontSize: Float = 18f,
    val boldText: Boolean = false,
    val lineSpacing: Float = 1.75f,
    val letterSpacingPx: Float = 0f,
    val wordSpacingPx: Float = 0f,
    val pageMarginsDp: Float = 28f,
    val columnsMode: String = "Auto", // Auto, One, Two
    val justifyText: Boolean = false,
    val pageTurnStyle: String = "Flip", // Slide, Flip, Fade, Scroll
    val pageTheme: LibrePageTheme = LibrePageTheme.PARCHMENT,
    val brightness: Float = 0.78f,
)

/**
 * Floating top bar, bottom chapter-ticked scrubber, and 5-target Reading Dock.
 */
@Composable
internal fun LibreReadingDockOverlay(
    bookTitle: String,
    chapterLabel: String,
    remainingTimeLabel: String,
    overallProgress: Float,
    chapterCount: Int,
    isBookmarked: Boolean,
    palette: LibrePalette,
    onBack: () -> Unit,
    onActivateSpotlight: () -> Unit,
    onScrubToProgress: (Float) -> Unit,
    onOpenContents: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeProgress = overallProgress.coerceIn(0f, 1f)
    val percentText = "${(safeProgress * 100f).roundToInt()}%"

    Box(modifier = modifier.fillMaxSize()) {
        // Top floating bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LibreIconButton(
                iconRes = R.drawable.ic_libre_back,
                contentDescription = "Back",
                onClick = onBack,
                containerColor = palette.surface,
                iconTint = palette.primaryText,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.surface)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = bookTitle,
                    style = LibreTextStyles.Label14Medium.copy(color = palette.primaryText),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            LibreIconButton(
                iconRes = R.drawable.ic_libre_spot,
                contentDescription = "Spotlight focus",
                onClick = onActivateSpotlight,
                containerColor = palette.surface,
                iconTint = palette.primaryText,
            )
        }

        // Bottom controls backing + scrubber + dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(palette.pageBackground.copy(alpha = 0.97f))
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 14.dp),
        ) {
            // Chapter & remaining time metadata row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = chapterLabel.uppercase(Locale.getDefault()),
                    style = LibreTextStyles.Micro10.copy(
                        color = palette.secondaryText,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.6.sp,
                    ),
                )
                Text(
                    text = remainingTimeLabel,
                    style = LibreTextStyles.Micro10.copy(color = palette.secondaryText),
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Percentage badge + chapter-ticked scrubber
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(64.dp),
            ) {
                val density = LocalDensity.current
                val railWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val badgeWidth = 58.dp
                val badgeWidthPx = with(density) { badgeWidth.toPx() }
                val thumbWidth = 10.dp
                val thumbWidthPx = with(density) { thumbWidth.toPx() }

                val badgeOffsetPx = ((railWidthPx - badgeWidthPx) * safeProgress).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(badgeOffsetPx, 0) }
                        .width(badgeWidth)
                        .height(30.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.primaryText),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = percentText,
                        style = LibreTextStyles.Caption12Medium.copy(color = palette.pageBackground),
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(30.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                onScrubToProgress((offset.x / railWidthPx).coerceIn(0f, 1f))
                            }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                onScrubToProgress((change.position.x / railWidthPx).coerceIn(0f, 1f))
                            }
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    // 4dp rail
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(palette.outline),
                    )
                    // 4dp active fill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(safeProgress)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(palette.accent),
                    )
                    // Chapter tick marks
                    val ticks = chapterCount.coerceIn(1, 24)
                    if (ticks > 1) {
                        for (i in 1 until ticks) {
                            val tickFraction = i.toFloat() / ticks.toFloat()
                            val tickX = (railWidthPx * tickFraction).roundToInt()
                            val passed = tickFraction <= safeProgress
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(tickX, 0) }
                                    .width(1.5.dp)
                                    .height(10.dp)
                                    .background(if (passed) palette.accent else palette.secondaryText),
                            )
                        }
                    }
                    // 10×24dp rounded-rect thumb
                    val thumbOffsetPx = ((railWidthPx - thumbWidthPx) * safeProgress).roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(thumbOffsetPx, 0) }
                            .width(thumbWidth)
                            .height(24.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.accent),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LibreReadingDock(
                isBookmarked = isBookmarked,
                onContentsClick = onOpenContents,
                onSearchClick = onOpenSearch,
                onBookmarkClick = onToggleBookmark,
                onTextSettingsClick = onOpenSettings,
                onMoreClick = onOpenMore,
                palette = palette,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}

/**
 * "Inside this book" full-height sheet for Chapters, Bookmarks, and Highlights.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InsideThisBookSheet(
    bookTitle: String,
    isPdf: Boolean,
    pdfPageCount: Int,
    currentChapterIndex: Int,
    chapterTitles: List<String>,
    bookmarks: List<ReaderBookmarkItem>,
    highlights: List<ReaderHighlightItem>,
    initialTab: Int,
    initialSearchQuery: String,
    pdfSearch: (String) -> Flow<PdfSearchState>,
    onRetryExtraction: () -> Unit,
    palette: LibrePalette,
    onDismiss: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    onJumpToAnnotation: (Int, String) -> Unit,
    onAddBookmarkNow: () -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onSearchInChapter: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var searchQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = palette.pageBackground,
        scrimColor = LibreDesignTokens.Scrim.copy(alpha = 0.34f),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding(),
        ) {
            LibreSheetHeader(
                title = "Inside this book",
                onClose = onDismiss,
                closeContainerColor = palette.surface,
                palette = palette,
            )

            Spacer(modifier = Modifier.height(14.dp))

            LibreSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search in this book",
                palette = palette,
                onSearch = {
                    if (!isPdf && searchQuery.isNotBlank()) {
                        onSearchInChapter(searchQuery)
                        onDismiss()
                    }
                },
                modifier = Modifier.padding(horizontal = 24.dp),
            )

            if (!isPdf && searchQuery.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.container)
                        .clickable {
                            onSearchInChapter(searchQuery)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Find \"$searchQuery\" in current chapter",
                        style = LibreTextStyles.Label14Medium.copy(color = palette.primaryText),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_libre_arrow),
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LibreSegmentedControl(
                options = listOf("Chapters", "Bookmarks", "Highlights"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                invertSelected = false,
                palette = palette,
                modifier = Modifier.padding(horizontal = 24.dp),
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (isPdf && selectedTab == 0 && searchQuery.isNotBlank()) {
                // Changing the key disposes the previous collector and cancels its Room query.
                key(searchQuery) {
                    val search = remember { pdfSearch(searchQuery) }
                    val result by search.collectAsStateWithLifecycle(initialValue = null)
                    PdfSearchResults(result, palette, onRetryExtraction, Modifier.weight(1f)) { index ->
                        onSelectChapter(index)
                        onDismiss()
                    }
                }
            } else when (selectedTab) {
                0 -> ChaptersTabContent(
                    bookTitle = bookTitle,
                    isPdf = isPdf,
                    pdfPageCount = pdfPageCount,
                    currentChapterIndex = currentChapterIndex,
                    chapterTitles = chapterTitles,
                    query = searchQuery,
                    palette = palette,
                    onSelectChapter = { index ->
                        onSelectChapter(index)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
                1 -> BookmarksTabContent(
                    bookmarks = bookmarks,
                    chapterTitles = chapterTitles,
                    isPdf = isPdf,
                    query = searchQuery,
                    palette = palette,
                    onAddBookmarkNow = onAddBookmarkNow,
                    onOpenBookmark = { item ->
                        onJumpToAnnotation(item.chapterIndex, item.cfi)
                        onDismiss()
                    },
                    onDeleteBookmark = onDeleteAnnotation,
                    modifier = Modifier.weight(1f),
                )
                else -> HighlightsTabContent(
                    highlights = highlights,
                    chapterTitles = chapterTitles,
                    isPdf = isPdf,
                    query = searchQuery,
                    palette = palette,
                    onOpenHighlight = { item ->
                        onJumpToAnnotation(item.chapterIndex, item.cfi)
                        onDismiss()
                    },
                    onDeleteHighlight = onDeleteAnnotation,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PdfSearchResults(
    state: PdfSearchState?,
    palette: LibrePalette,
    retry: () -> Unit,
    modifier: Modifier,
    openPage: (Int) -> Unit,
) {
    val progress = state?.progress
    val failed = progress?.status == PdfExtractionState.FAILED
    val message = when {
        progress == null -> "Searching…"
        failed -> "Text extraction failed. Tap to retry."
        progress.status == PdfExtractionState.NO_TEXT -> "This scanned PDF has no searchable text."
        PdfExtractionState.shouldSchedule(progress.status) ->
            "Indexing PDF · ${progress.indexedPages} of ${progress.total} pages indexed"
        !state.hasQuery -> "Enter at least two letters or digits."
        state.hits.isEmpty() -> "No matches found."
        else -> null
    }
    val padding = Modifier.padding(
        horizontal = LibreDesignTokens.SheetHorizontalPadding,
        vertical = LibreDesignTokens.SheetRowPadding,
    )
    LazyColumn(modifier.fillMaxWidth()) {
        if (message != null) item {
            Text(
                message,
                modifier = Modifier.fillMaxWidth().clickable(enabled = failed, onClick = retry).then(padding),
                style = LibreTextStyles.Label14Medium,
                color = if (failed) palette.accent else palette.secondaryText,
            )
        }
        if (!failed && progress?.status != PdfExtractionState.NO_TEXT) {
            items(state?.hits.orEmpty(), key = { it.targetIndex }) { hit ->
                Column(Modifier.fillMaxWidth().clickable { openPage(hit.targetIndex) }.then(padding)) {
                    Text("Page ${hit.pageNumber}", style = LibreTextStyles.Caption12Medium, color = palette.accent)
                    Text(hit.snippet, style = LibreTextStyles.Label14Medium, color = palette.primaryText)
                }
            }
            if (state?.hits?.size == PDF_SEARCH_LIMIT) item {
                Text(
                    "Only the first $PDF_SEARCH_LIMIT matches are shown.",
                    modifier = padding,
                    style = LibreTextStyles.Caption12Medium,
                    color = palette.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun ChaptersTabContent(
    bookTitle: String,
    isPdf: Boolean,
    pdfPageCount: Int,
    currentChapterIndex: Int,
    chapterTitles: List<String>,
    query: String,
    palette: LibrePalette,
    onSelectChapter: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = remember(isPdf, pdfPageCount, chapterTitles) {
        if (isPdf) {
            List(pdfPageCount.coerceAtLeast(1)) { idx -> idx to "Page ${idx + 1}" }
        } else {
            chapterTitles.mapIndexed { idx, title -> idx to title }
        }
    }
    val filtered = remember(entries, query) {
        if (query.isBlank()) entries
        else entries.filter { (_, title) -> title.contains(query, ignoreCase = true) }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = bookTitle.uppercase(Locale.getDefault()),
            style = LibreTextStyles.Eyebrow.copy(color = palette.secondaryText),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 24.dp),
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(filtered, key = { "ch_${it.first}" }) { (index, title) ->
                val isCurrent = index == currentChapterIndex
                val estimatedPage = if (isPdf) index + 1 else (index * 18 + 1)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isCurrent) 52.dp else 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isCurrent) palette.container else Color.Transparent)
                        .clickable { onSelectChapter(index) }
                        .padding(horizontal = if (isCurrent) 14.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (isCurrent) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accent),
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "%02d", index + 1),
                        style = LibreTextStyles.Caption12Medium.copy(
                            color = if (isCurrent) palette.accent else palette.secondaryText
                        ),
                    )
                    Text(
                        text = title,
                        style = LibreTextStyles.Body16.copy(
                            color = palette.primaryText,
                            fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "$estimatedPage",
                        style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
                    )
                }
            }
        }

        Text(
            text = if (isPdf) {
                "You’re here · Page ${currentChapterIndex + 1} of ${max(1, pdfPageCount)}"
            } else {
                "You’re here · Chapter ${currentChapterIndex + 1} of ${max(1, chapterTitles.size)}"
            },
            style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
        )
    }
}

@Composable
private fun BookmarksTabContent(
    bookmarks: List<ReaderBookmarkItem>,
    chapterTitles: List<String>,
    isPdf: Boolean,
    query: String,
    palette: LibrePalette,
    onAddBookmarkNow: () -> Unit,
    onOpenBookmark: (ReaderBookmarkItem) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filtered = remember(bookmarks, query, chapterTitles) {
        if (query.isBlank()) bookmarks
        else bookmarks.filter { item ->
            val chapterTitle = chapterTitles.getOrNull(item.chapterIndex).orEmpty()
            item.snippet.contains(query, ignoreCase = true) ||
                chapterTitle.contains(query, ignoreCase = true)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${filtered.size} SAVED ${if (filtered.size == 1) "PLACE" else "PLACES"}",
                style = LibreTextStyles.Eyebrow.copy(color = palette.secondaryText),
            )
            Text(
                text = "+ Save current page",
                style = LibreTextStyles.Caption12Medium.copy(color = palette.accent),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onAddBookmarkNow)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Tap the bookmark icon in the reading dock to keep your place.",
                    style = LibreTextStyles.Body16.copy(color = palette.secondaryText),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = { it.id }) { item ->
                    val title = if (isPdf) {
                        "Page ${item.chapterIndex + 1}"
                    } else {
                        chapterTitles.getOrNull(item.chapterIndex)
                            ?: "Chapter ${(item.chapterIndex + 1).coerceAtLeast(1)}"
                    }
                    val pageEst = if (isPdf) item.chapterIndex + 1 else (item.chapterIndex.coerceAtLeast(0) * 18 + 1)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.surface)
                            .clickable { onOpenBookmark(item) }
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_libre_bookmark_saved),
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = title,
                                style = LibreTextStyles.Label16Medium.copy(
                                    color = palette.primaryText,
                                    fontSize = 18.sp,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onDeleteBookmark(item.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_libre_close),
                                    contentDescription = "Remove bookmark",
                                    tint = palette.secondaryText,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        if (item.snippet.isNotBlank()) {
                            Text(
                                text = "“${item.snippet}”",
                                style = LibreTextStyles.Label14.copy(
                                    fontFamily = LibreReadingFontFamily,
                                    color = palette.secondaryText,
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Text(
                            text = "Page $pageEst  ·  ${formatRelativeTimestamp(item.createdDate)}",
                            style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
                        )
                    }
                }
            }
        }

        Text(
            text = "Keep a place worth coming back to.",
            style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
        )
    }
}

@Composable
private fun HighlightsTabContent(
    highlights: List<ReaderHighlightItem>,
    chapterTitles: List<String>,
    isPdf: Boolean,
    query: String,
    palette: LibrePalette,
    onOpenHighlight: (ReaderHighlightItem) -> Unit,
    onDeleteHighlight: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filtered = remember(highlights, query) {
        if (query.isBlank()) highlights
        else highlights.filter {
            it.selectedText.contains(query, ignoreCase = true) ||
                it.noteText.contains(query, ignoreCase = true)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "${filtered.size} ${if (filtered.size == 1) "HIGHLIGHT" else "HIGHLIGHTS"}",
            style = LibreTextStyles.Eyebrow.copy(color = palette.secondaryText),
            modifier = Modifier.padding(horizontal = 24.dp),
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Long-press any passage while reading to highlight or leave a note.",
                    style = LibreTextStyles.Body16.copy(color = palette.secondaryText),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
                    val markerColor = resolveLibreHighlightColor(item.colorHex, index)
                    val chapterLabel = if (isPdf) {
                        "Page ${item.chapterIndex + 1}"
                    } else {
                        chapterTitles.getOrNull(item.chapterIndex)
                            ?: "Chapter ${(item.chapterIndex + 1).coerceAtLeast(1)}"
                    }
                    val pageEst = if (isPdf) item.chapterIndex + 1 else (item.chapterIndex.coerceAtLeast(0) * 18 + 1)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.surface)
                            .clickable { onOpenHighlight(item) }
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .height(62.dp)
                                .clip(RoundedCornerShape(2.5.dp))
                                .background(markerColor),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = item.selectedText.ifBlank { item.noteText },
                                style = LibreTextStyles.Body16.copy(
                                    fontFamily = LibreReadingFontFamily,
                                    color = palette.primaryText,
                                ),
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.noteText.isNotBlank() && item.selectedText.isNotBlank()) {
                                Text(
                                    text = item.noteText,
                                    style = LibreTextStyles.Caption12.copy(
                                        color = palette.secondaryText,
                                        fontStyle = FontStyle.Italic,
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "$chapterLabel  ·  Page $pageEst",
                                    style = LibreTextStyles.Micro10.copy(
                                        color = palette.secondaryText,
                                        fontSize = 11.sp,
                                    ),
                                )
                                Text(
                                    text = "Remove",
                                    style = LibreTextStyles.Micro10.copy(color = palette.secondaryText),
                                    modifier = Modifier.clickable { onDeleteHighlight(item.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 3-Tab Reading Settings Bottom Sheet (Text, Page, Theme).
 */
@Composable
private fun PaperToggle(label: String, checked: Boolean, palette: LibrePalette, change: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = LibreTextStyles.Body16, color = palette.primaryText)
        LibreToggle(checked = checked, onCheckedChange = change, palette = palette)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReadingSettingsSheet(
    paper: PaperSettings,
    onPaperChange: (PaperSettings) -> Unit,
    settings: ReaderTypographySettings,
    appearanceMode: LibreAppearanceMode,
    palette: LibrePalette,
    onDismiss: () -> Unit,
    onUpdateSettings: (ReaderTypographySettings) -> Unit,
    onSelectAppearanceMode: (LibreAppearanceMode) -> Unit,
    onResetDefaults: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    var showFontDropdown by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = palette.surface,
        scrimColor = LibreDesignTokens.Scrim.copy(alpha = 0.34f),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            LibreSheetHeader(
                title = "Reading settings",
                onClose = onDismiss,
                closeContainerColor = palette.pageBackground,
                palette = palette,
            )

            Spacer(modifier = Modifier.height(14.dp))

            LibreSegmentedControl(
                options = listOf("Text", "Page", "Theme"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                invertSelected = false,
                palette = palette,
                modifier = Modifier.padding(horizontal = 24.dp),
            )

            Spacer(modifier = Modifier.height(20.dp))

            when (selectedTab) {
                0 -> {
                    // TEXT TAB (1:1203 / 1:1855)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        // Font family picker
                        Box {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(palette.pageBackground)
                                    .clickable { showFontDropdown = true }
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "Aa",
                                    style = LibreTextStyles.Title22.copy(
                                        fontFamily = settings.fontChoice.composeFamily,
                                        color = palette.primaryText,
                                    ),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${settings.fontChoice.title} · ${settings.fontChoice.subtitle}",
                                        style = LibreTextStyles.Label14Medium.copy(color = palette.primaryText),
                                    )
                                }
                                Icon(
                                    painter = painterResource(R.drawable.ic_libre_down),
                                    contentDescription = "Choose font",
                                    tint = palette.secondaryText,
                                    modifier = Modifier.size(20.dp),
                                )
                            }

                            DropdownMenu(
                                expanded = showFontDropdown,
                                onDismissRequest = { showFontDropdown = false },
                                modifier = Modifier.background(palette.pageBackground),
                            ) {
                                LibreFontChoice.values().forEach { font ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${font.title} · ${font.subtitle}",
                                                style = LibreTextStyles.Label14.copy(
                                                    fontFamily = font.composeFamily,
                                                    color = if (font == settings.fontChoice) {
                                                        palette.accent
                                                    } else {
                                                        palette.primaryText
                                                    },
                                                ),
                                            )
                                        },
                                        onClick = {
                                            onUpdateSettings(settings.copy(fontChoice = font))
                                            showFontDropdown = false
                                        },
                                    )
                                }
                            }
                        }

                        // Font size stepper row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Font size",
                                style = LibreTextStyles.Body16.copy(color = palette.primaryText),
                            )
                            Row(
                                modifier = Modifier
                                    .width(184.dp)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(palette.pageBackground)
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            onUpdateSettings(
                                                settings.copy(
                                                    fontSize = (settings.fontSize - 1f).coerceIn(12f, 28f)
                                                )
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_libre_minus),
                                        contentDescription = "Decrease font size",
                                        tint = palette.primaryText,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Text(
                                    text = "${settings.fontSize.roundToInt()}",
                                    style = LibreTextStyles.Label16Medium.copy(color = palette.primaryText),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            onUpdateSettings(
                                                settings.copy(
                                                    fontSize = (settings.fontSize + 1f).coerceIn(12f, 28f)
                                                )
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_libre_plus),
                                        contentDescription = "Increase font size",
                                        tint = palette.primaryText,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        // Bold text toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Bold text",
                                style = LibreTextStyles.Body16.copy(color = palette.primaryText),
                            )
                            LibreToggle(
                                checked = settings.boldText,
                                onCheckedChange = { onUpdateSettings(settings.copy(boldText = it)) },
                                palette = palette,
                            )
                        }

                        // Line spacing
                        SettingSliderBlock(
                            label = "Line spacing",
                            valueText = "${String.format(Locale.US, "%.2f", settings.lineSpacing)}×",
                            value = settings.lineSpacing,
                            range = 1.20f..2.20f,
                            palette = palette,
                            onValueChange = {
                                onUpdateSettings(settings.copy(lineSpacing = (it * 20f).roundToInt() / 20f))
                            },
                        )

                        // Letter spacing
                        SettingSliderBlock(
                            label = "Letter spacing",
                            valueText = "${String.format(Locale.US, "%.1f", settings.letterSpacingPx)} px",
                            value = settings.letterSpacingPx,
                            range = -0.5f..2.5f,
                            palette = palette,
                            onValueChange = {
                                onUpdateSettings(settings.copy(letterSpacingPx = (it * 10f).roundToInt() / 10f))
                            },
                        )

                        // Word spacing
                        SettingSliderBlock(
                            label = "Word spacing",
                            valueText = "${String.format(Locale.US, "%.1f", settings.wordSpacingPx)} px",
                            value = settings.wordSpacingPx,
                            range = 0f..6f,
                            palette = palette,
                            onValueChange = {
                                onUpdateSettings(settings.copy(wordSpacingPx = (it * 10f).roundToInt() / 10f))
                            },
                        )
                    }
                }

                1 -> {
                    // PAGE TAB (1:1241 / 1:1893)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        SettingSliderBlock(
                            label = "Page margins",
                            valueText = "${settings.pageMarginsDp.roundToInt()} dp",
                            value = settings.pageMarginsDp,
                            range = 16f..64f,
                            palette = palette,
                            onValueChange = {
                                onUpdateSettings(settings.copy(pageMarginsDp = it.roundToInt().toFloat()))
                            },
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Columns",
                                style = LibreTextStyles.Body16.copy(color = palette.primaryText),
                            )
                            val colOptions = listOf("Auto", "One", "Two")
                            LibreSegmentedControl(
                                options = colOptions,
                                selectedIndex = colOptions.indexOf(settings.columnsMode).coerceAtLeast(0),
                                onSelect = { idx ->
                                    onUpdateSettings(settings.copy(columnsMode = colOptions[idx]))
                                },
                                invertSelected = true,
                                palette = palette,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Justify text",
                                style = LibreTextStyles.Body16.copy(color = palette.primaryText),
                            )
                            LibreToggle(
                                checked = settings.justifyText,
                                onCheckedChange = { onUpdateSettings(settings.copy(justifyText = it)) },
                                palette = palette,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Page turn style",
                                style = LibreTextStyles.Body16.copy(color = palette.primaryText),
                            )
                            val turnOptions = listOf("Slide", "Flip", "Fade", "Scroll")
                            LibreSegmentedControl(
                                options = turnOptions,
                                selectedIndex = turnOptions.indexOf(settings.pageTurnStyle).coerceAtLeast(1),
                                onSelect = { idx ->
                                    onUpdateSettings(settings.copy(pageTurnStyle = turnOptions[idx]))
                                },
                                invertSelected = true,
                                palette = palette,
                            )
                            val helper = when (settings.pageTurnStyle) {
                                "Slide" -> "Slide moves pages cleanly side to side."
                                "Fade" -> "Fade transitions softly with a quiet dissolve."
                                "Scroll" -> "Scroll flows continuously from top to bottom."
                                else -> "Flip keeps a gentle paper-like motion."
                            }
                            Text(
                                text = helper,
                                style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
                            )
                        }
                        PaperToggle("Page sounds", paper.sounds, palette) {
                            onPaperChange(paper.copy(sounds = it))
                        }
                        PaperToggle("Haptic feedback", paper.haptics, palette) {
                            onPaperChange(paper.copy(haptics = it))
                        }
                        PaperToggle("Page edges", paper.edges, palette) {
                            onPaperChange(paper.copy(edges = it))
                        }
                    }
                }

                else -> {
                    // THEME TAB (1:1271 / 1:1923)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        // Brightness
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_libre_sun),
                                        contentDescription = null,
                                        tint = palette.primaryText,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = "Brightness",
                                        style = LibreTextStyles.Body16.copy(color = palette.primaryText),
                                    )
                                }
                                Text(
                                    text = "${(settings.brightness * 100f).roundToInt()}%",
                                    style = LibreTextStyles.Label14Medium.copy(color = palette.secondaryText),
                                )
                            }
                            LibreSlider(
                                value = settings.brightness,
                                onValueChange = {
                                    onUpdateSettings(settings.copy(brightness = it.coerceIn(0.05f, 1f)))
                                },
                                valueRange = 0.05f..1f,
                                palette = palette,
                            )
                        }

                        // Appearance 2x2 grid
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Appearance",
                                style = LibreTextStyles.Body16.copy(color = palette.primaryText),
                            )
                            LibreAppearanceMode.values().toList().chunked(2).forEach { rowModes ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    rowModes.forEach { mode ->
                                        val selected = appearanceMode == mode
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(
                                                    if (selected) palette.container else palette.pageBackground
                                                )
                                                .clickable { onSelectAppearanceMode(mode) }
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = mode.label,
                                                style = LibreTextStyles.Label14.copy(
                                                    color = palette.primaryText,
                                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                                    fontSize = 13.sp,
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (selected) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_libre_check_20),
                                                    contentDescription = null,
                                                    tint = palette.primaryText,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Page theme horizontal swatches
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Page theme",
                                    style = LibreTextStyles.Body16.copy(color = palette.primaryText),
                                )
                                Text(
                                    text = "Swipe to explore →",
                                    style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
                                )
                            }

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(LibrePageTheme.values().toList(), key = { it.id }) { theme ->
                                    LibreThemeSwatchCard(
                                        pageTheme = theme,
                                        selected = settings.pageTheme == theme,
                                        onClick = { onUpdateSettings(settings.copy(pageTheme = theme)) },
                                        chromePalette = palette,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Reset to defaults",
                    style = LibreTextStyles.Label14Medium.copy(color = palette.accent),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onResetDefaults)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingSliderBlock(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    palette: LibrePalette,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = LibreTextStyles.Body16.copy(color = palette.primaryText),
            )
            Text(
                text = valueText,
                style = LibreTextStyles.Label14Medium.copy(color = palette.secondaryText),
            )
        }
        LibreSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            palette = palette,
        )
    }
}

/**
 * Spotlight reading focus overlay and floating control card.
 */
@Composable
internal fun SpotlightFocusOverlay(
    intensity: SpotlightIntensity,
    focusCenterFraction: Float,
    palette: LibrePalette,
    onFocusCenterChanged: (Float) -> Unit,
    onSelectIntensity: (SpotlightIntensity) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (intensity == SpotlightIntensity.OFF) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val totalHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val windowHeight = 136.dp
        val windowHeightPx = with(density) { windowHeight.toPx() }
        val centerPx = (focusCenterFraction.coerceIn(0.16f, 0.78f) * totalHeightPx)
        val topShadeHeightPx = (centerPx - windowHeightPx / 2f).coerceAtLeast(0f)
        val bottomShadeTopPx = (centerPx + windowHeightPx / 2f).coerceAtMost(totalHeightPx)
        val bottomShadeHeightPx = (totalHeightPx - bottomShadeTopPx).coerceAtLeast(0f)
        val scrimColor = LibreDesignTokens.Scrim.copy(alpha = intensity.scrimAlpha)

        // Top dimmer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(with(density) { topShadeHeightPx.toDp() })
                .background(scrimColor)
                .pointerInput(totalHeightPx) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        onFocusCenterChanged(
                            (focusCenterFraction + dragAmount / totalHeightPx).coerceIn(0.16f, 0.78f)
                        )
                    }
                },
        )

        // Left focus accent bar inside clear reading window
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = with(density) { 20.dp.roundToPx() },
                        y = (topShadeHeightPx + (windowHeightPx - with(density) { 90.dp.toPx() }) / 2f).roundToInt(),
                    )
                }
                .width(3.dp)
                .height(90.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.accent)
                .pointerInput(totalHeightPx) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        onFocusCenterChanged(
                            (focusCenterFraction + dragAmount / totalHeightPx).coerceIn(0.16f, 0.78f)
                        )
                    }
                },
        )

        // Bottom dimmer
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(with(density) { bottomShadeHeightPx.toDp() })
                .background(scrimColor)
                .pointerInput(totalHeightPx) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        onFocusCenterChanged(
                            (focusCenterFraction + dragAmount / totalHeightPx).coerceIn(0.16f, 0.78f)
                        )
                    }
                },
        )

        // Floating Spotlight control card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.surface)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_libre_spot),
                        contentDescription = null,
                        tint = palette.primaryText,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Spotlight",
                        style = LibreTextStyles.Label16Medium.copy(color = palette.primaryText),
                    )
                }
                LibreIconButton(
                    iconRes = R.drawable.ic_libre_close,
                    contentDescription = "Close spotlight",
                    onClick = onClose,
                    containerColor = palette.pageBackground,
                    iconTint = palette.primaryText,
                    size = 36.dp,
                    cornerRadius = 12.dp,
                )
            }

            val options = SpotlightIntensity.values().toList()
            LibreSegmentedControl(
                options = options.map { it.label },
                selectedIndex = options.indexOf(intensity).coerceAtLeast(0),
                onSelect = { idx ->
                    val chosen = options[idx]
                    if (chosen == SpotlightIntensity.OFF) onClose() else onSelectIntensity(chosen)
                },
                invertSelected = true,
                palette = palette,
            )
        }
    }
}

@Composable
internal fun LibreAnnotateSelectionDialog(
    selection: ReaderTextSelection,
    palette: LibrePalette,
    onDismiss: () -> Unit,
    onSave: (ReaderAnnotationDraft) -> Unit,
) {
    var kind by remember { mutableStateOf(ReaderAnnotationKind.HIGHLIGHT) }
    // 0 = Sand (#EED286), 1 = Sage (#ADC7AA), 3 = Rose (#E4B4A5)
    var colorValue by remember { mutableIntStateOf(0) }
    var noteText by remember { mutableStateOf("") }

    val colorChoices = listOf(
        Triple(0, "Sand", LibreDesignTokens.HighlightSand),
        Triple(1, "Sage", LibreDesignTokens.HighlightSage),
        Triple(3, "Rose", LibreDesignTokens.HighlightRose),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = {
            Text(
                text = "Save highlight",
                style = LibreTextStyles.Title22.copy(color = palette.primaryText),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "“${selection.selectedText}”",
                    style = LibreTextStyles.Label14.copy(
                        fontFamily = LibreReadingFontFamily,
                        color = palette.secondaryText,
                    ),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )

                val kinds = ReaderAnnotationKind.values().toList()
                LibreSegmentedControl(
                    options = listOf("Highlight", "Note", "Underline"),
                    selectedIndex = kinds.indexOf(kind),
                    onSelect = { kind = kinds[it] },
                    invertSelected = true,
                    palette = palette,
                )

                if (kind != ReaderAnnotationKind.UNDERLINE) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        colorChoices.forEach { (value, label, swatch) ->
                            val selected = colorValue == value
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) palette.container else palette.pageBackground)
                                    .clickable { colorValue = value }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(swatch),
                                )
                                Text(
                                    text = label,
                                    style = LibreTextStyles.Caption12Medium.copy(color = palette.primaryText),
                                )
                            }
                        }
                    }
                }

                if (kind == ReaderAnnotationKind.NOTE) {
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Add a note") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(ReaderAnnotationDraft(kind = kind, colorValue = colorValue, noteText = noteText.trim()))
                },
            ) {
                Text("Save", color = palette.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.secondaryText)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibreReaderMoreSheet(
    isPdf: Boolean,
    zoomScale: Float,
    palette: LibrePalette,
    onDismiss: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHighlights: () -> Unit,
    onAddPdfNote: () -> Unit,
    onOpenFullAnnotationsScreen: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = palette.surface,
        scrimColor = LibreDesignTokens.Scrim.copy(alpha = 0.34f),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LibreSheetHeader(
                title = "Reading tools",
                onClose = onDismiss,
                closeContainerColor = palette.pageBackground,
                palette = palette,
            )

            // Zoom stepper row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.pageBackground)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Page zoom",
                        style = LibreTextStyles.Label16Medium.copy(color = palette.primaryText),
                    )
                    Text(
                        text = "Pinch on page or adjust here",
                        style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LibreIconButton(
                        iconRes = R.drawable.ic_libre_minus,
                        contentDescription = "Zoom out",
                        onClick = onZoomOut,
                        containerColor = palette.surface,
                        size = 38.dp,
                        cornerRadius = 12.dp,
                    )
                    Text(
                        text = "${(zoomScale * 100f).roundToInt()}%",
                        style = LibreTextStyles.Label14Medium.copy(color = palette.accent),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onResetZoom)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    LibreIconButton(
                        iconRes = R.drawable.ic_libre_plus,
                        contentDescription = "Zoom in",
                        onClick = onZoomIn,
                        containerColor = palette.surface,
                        size = 38.dp,
                        cornerRadius = 12.dp,
                    )
                }
            }

            MoreActionItem(
                title = "Saved places",
                subtitle = "Browse all bookmarks in this book",
                palette = palette,
                onClick = {
                    onDismiss()
                    onOpenBookmarks()
                },
            )
            MoreActionItem(
                title = "Highlights & notes",
                subtitle = "Review passages you’ve marked",
                palette = palette,
                onClick = {
                    onDismiss()
                    onOpenHighlights()
                },
            )
            if (isPdf) {
                MoreActionItem(
                    title = "Add note on this PDF page",
                    subtitle = "Attach a reading note to the current page",
                    palette = palette,
                    onClick = {
                        onDismiss()
                        onAddPdfNote()
                    },
                )
            }
            MoreActionItem(
                title = "All annotations manager",
                subtitle = "Filter or export notes and highlights",
                palette = palette,
                onClick = {
                    onDismiss()
                    onOpenFullAnnotationsScreen()
                },
            )
        }
    }
}

@Composable
private fun MoreActionItem(
    title: String,
    subtitle: String,
    palette: LibrePalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(palette.pageBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = LibreTextStyles.Label16Medium.copy(color = palette.primaryText),
            )
            Text(
                text = subtitle,
                style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_libre_arrow),
            contentDescription = null,
            tint = palette.secondaryText,
            modifier = Modifier.size(20.dp),
        )
    }
}

internal fun resolveLibreHighlightColor(cssHex: String, fallbackIndex: Int = 0): Color {
    return when (cssHex.uppercase(Locale.US)) {
        "#4CAF50", "#ADC7AA" -> LibreDesignTokens.HighlightSage
        "#E91E63", "#F44336", "#E4B4A5" -> LibreDesignTokens.HighlightRose
        "#FFEB3B", "#EED286" -> LibreDesignTokens.HighlightSand
        else -> when (fallbackIndex % 3) {
            1 -> LibreDesignTokens.HighlightSage
            2 -> LibreDesignTokens.HighlightRose
            else -> LibreDesignTokens.HighlightSand
        }
    }
}

internal fun resolveLibreHighlightCssHex(cssHex: String): String {
    return when (cssHex.uppercase(Locale.US)) {
        "#4CAF50", "#ADC7AA" -> "#ADC7AA"
        "#E91E63", "#F44336", "#E4B4A5" -> "#E4B4A5"
        else -> "#EED286"
    }
}

private fun formatRelativeTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return "Saved"
    val diffMinutes = ((System.currentTimeMillis() - epochMs) / 60_000L).coerceAtLeast(0L)
    return when {
        diffMinutes < 2L -> "Just now"
        diffMinutes < 60L -> "${diffMinutes}m ago"
        diffMinutes < 1440L -> "${diffMinutes / 60L}h ago"
        diffMinutes < 2880L -> "Yesterday"
        else -> "${diffMinutes / 1440L}d ago"
    }
}
