package com.reader.app.features.library.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reader.app.features.library.importer.BookImportViewModel
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.ui.components.ImportBooksBottomSheet
import com.reader.app.features.library.viewmodel.LibraryViewModel
import com.reader.app.ui.R
import com.reader.app.ui.components.LibreBookCoverArtwork
import com.reader.app.ui.components.LibreBottomNavigation
import com.reader.app.ui.components.LibreImportButton
import com.reader.app.ui.components.LibreLogo
import com.reader.app.ui.components.LibreNavTab
import com.reader.app.ui.theme.LibrePalette
import com.reader.app.ui.theme.LibreTextStyles
import com.reader.app.ui.theme.LocalLibrePalette
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Libre Reader home screen.
 */
@Composable
fun HomeScreen(
    viewModel: LibraryViewModel = hiltViewModel(),
    onReadBook: (String) -> Unit,
    onSelectTab: (LibreNavTab) -> Unit,
    onSettingsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    importViewModel: BookImportViewModel = hiltViewModel(),
) {
    val palette = LocalLibrePalette.current
    val allBooks by viewModel.allBooks.collectAsStateWithLifecycle()

    val isImporting by importViewModel.isImporting.collectAsStateWithLifecycle()
    val stage by importViewModel.stage.collectAsStateWithLifecycle()
    if (isImporting) com.reader.app.features.library.ui.components.ImportProgressDialog(stage, importViewModel::cancel)
    val importMessage by importViewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showImportSheet by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            importViewModel.import(uri)
        }
    }

    LaunchedEffect(importMessage) {
        val message = importMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            importViewModel.clearMessage()
        }
    }

    val continueBook = remember(allBooks) {
        allBooks
            .sortedWith(
                compareByDescending<BookDisplayModel> { it.hasProgress && !it.isFinished }
                    .thenByDescending { it.progress?.lastReadDate ?: it.book.lastOpenDate }
                    .thenByDescending { it.book.creationDate }
            )
            .firstOrNull()
    }

    val nightstandBooks = remember(allBooks, continueBook) {
        allBooks
            .sortedWith(
                compareByDescending<BookDisplayModel> { it.progress?.lastReadDate ?: it.book.lastEngagedDate }
                    .thenByDescending { it.book.creationDate }
            )
            .take(8)
    }

    val justAddedBooks = remember(allBooks) {
        allBooks
            .sortedByDescending { max(it.book.creationDate, it.book.id) }
            .take(8)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.pageBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            LibreBottomNavigation(
                selectedTab = LibreNavTab.HOME,
                onSelectTab = onSelectTab,
                palette = palette,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.pageBackground)
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                top = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Top brand header
            item {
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
                        Text(
                            text = "LIBRE READER",
                            style = LibreTextStyles.Eyebrow.copy(
                                color = palette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.8.sp,
                            ),
                        )
                        LibreLogo(
                            compact = true,
                            palette = palette,
                            modifier = Modifier.clickable(onClick = onSettingsClick),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Make room\nfor a good book.",
                        style = LibreTextStyles.Headline30.copy(color = palette.primaryText),
                    )
                }
            }

            // Continue reading hero card
            item {
                if (continueBook != null) {
                    ContinueReadingHeroCard(
                        model = continueBook,
                        palette = palette,
                        onClick = { onReadBook(continueBook.book.assetId) },
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                } else {
                    EmptyHomeHeroCard(
                        palette = palette,
                        isImporting = isImporting,
                        onImportClick = { showImportSheet = true },
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }

            // On your nightstand
            if (nightstandBooks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .clickable { onSelectTab(LibreNavTab.LIBRARY) },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "On your nightstand",
                                style = LibreTextStyles.Title22.copy(color = palette.primaryText),
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_libre_arrow),
                                contentDescription = "Open library",
                                tint = palette.secondaryText,
                                modifier = Modifier.size(24.dp),
                            )
                        }

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(nightstandBooks, key = { "nightstand_${it.book.assetId}" }) { book ->
                                NightstandBookItem(
                                    model = book,
                                    palette = palette,
                                    onClick = { onReadBook(book.book.assetId) },
                                )
                            }
                        }
                    }
                }
            }

            // Just added
            if (justAddedBooks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Just added",
                            style = LibreTextStyles.Title22.copy(color = palette.secondaryText),
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(justAddedBooks, key = { "added_${it.book.assetId}" }) { book ->
                                JustAddedPillCard(
                                    model = book,
                                    palette = palette,
                                    onClick = { onReadBook(book.book.assetId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showImportSheet) {
        ImportBooksBottomSheet(
            onDismiss = { showImportSheet = false },
            onPickFiles = { mimes -> importLauncher.launch(mimes) },
            palette = palette,
        )
    }
}

@Composable
private fun ContinueReadingHeroCard(
    model: BookDisplayModel,
    palette: LibrePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progressFraction = model.displayProgress.coerceIn(0f, 1f)
    val percent = (progressFraction * 100f).roundToInt()
    val chapterLabel = remember(model) {
        val progress = model.progress
        when {
            model.book.isPdf && model.book.pageCount > 0 -> {
                val page = ((progress?.lastPage ?: 0) + 1).coerceAtLeast(1)
                "Page $page of ${model.book.pageCount}"
            }
            progress != null && progress.totalChapters > 0 -> {
                "Chapter ${(progress.currentChapter + 1).coerceAtLeast(1)} of ${progress.totalChapters}"
            }
            progress != null && progress.currentChapter > 0 -> {
                "Chapter ${progress.currentChapter + 1}"
            }
            model.hasProgress -> "In progress"
            else -> "Chapter 1 · Ready to begin"
        }
    }
    val remainingLabel = remember(model, progressFraction) {
        estimateRemainingTime(model, progressFraction)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.container)
            .clickable(onClick = onClick)
            .padding(20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibreBookCoverArtwork(
            title = model.book.title,
            author = model.book.author,
            seed = model.book.assetId,
            coverPath = model.book.coverUrl,
            cornerRadius = 12.dp,
            titleFontSize = 15.sp,
            authorFontSize = 8.sp,
            palette = palette,
            modifier = Modifier
                .width(106.dp)
                .height(168.dp),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "CONTINUE READING",
                style = LibreTextStyles.Eyebrow.copy(
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Text(
                text = model.book.title,
                style = LibreTextStyles.HeroBookTitle24.copy(color = palette.primaryText),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = model.book.author.ifBlank { model.contentTypeLabel },
                style = LibreTextStyles.Label14.copy(color = palette.secondaryText),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = chapterLabel,
                style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(4.dp))

            // 3dp progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.progressTrack),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction.coerceAtLeast(if (model.hasProgress) 0.03f else 0f))
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.accent),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$percent%  ·  $remainingLabel",
                    style = LibreTextStyles.Caption12.copy(color = palette.primaryText),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.primaryText)
                        .clickable(onClick = onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_libre_arrow),
                        contentDescription = "Continue reading",
                        tint = palette.pageBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyHomeHeroCard(
    palette: LibrePalette,
    isImporting: Boolean,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.container)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "A QUIET PLACE TO READ",
            style = LibreTextStyles.Eyebrow.copy(color = palette.accent),
        )
        Text(
            text = "Bring your first book.",
            style = LibreTextStyles.HeroBookTitle24.copy(color = palette.primaryText),
        )
        Text(
            text = "Import books and documents from your device. Everything stays offline and yours.",
            style = LibreTextStyles.Label14.copy(color = palette.secondaryText),
        )
        Spacer(modifier = Modifier.height(4.dp))
        LibreImportButton(
            onClick = onImportClick,
            isLoading = isImporting,
            palette = palette,
        )
    }
}

@Composable
private fun NightstandBookItem(
    model: BookDisplayModel,
    palette: LibrePalette,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(104.dp)
            .clickable(onClick = onClick),
    ) {
        LibreBookCoverArtwork(
            title = model.book.title,
            author = model.book.author,
            seed = model.book.assetId,
            coverPath = model.book.coverUrl,
            cornerRadius = 12.dp,
            titleFontSize = 14.sp,
            authorFontSize = 8.sp,
            progress = model.displayProgress,
            showProgress = model.hasProgress,
            palette = palette,
            modifier = Modifier
                .width(104.dp)
                .height(152.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = model.book.title,
            style = LibreTextStyles.Label14Medium.copy(color = palette.primaryText),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = model.book.author.ifBlank { model.contentTypeLabel },
            style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun JustAddedPillCard(
    model: BookDisplayModel,
    palette: LibrePalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .width(216.dp)
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibreBookCoverArtwork(
            title = model.book.title,
            author = model.book.author,
            seed = model.book.assetId,
            coverPath = model.book.coverUrl,
            cornerRadius = 6.dp,
            compactMini = true,
            palette = palette,
            modifier = Modifier
                .width(30.dp)
                .height(40.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = model.book.title,
                style = LibreTextStyles.Label14Medium.copy(color = palette.primaryText),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = model.book.author.ifBlank { model.contentTypeLabel },
                style = LibreTextStyles.Micro10.copy(
                    color = palette.secondaryText,
                    fontSize = 11.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun estimateRemainingTime(model: BookDisplayModel, progress: Float): String {
    val totalPages = when {
        model.book.pageCount > 0 -> model.book.pageCount
        model.progress != null && model.progress.totalPages > 0 -> model.progress.totalPages
        else -> 240
    }
    val remainingMinutes = ((1f - progress).coerceIn(0f, 1f) * totalPages * 1.4f).roundToInt()
    if (remainingMinutes <= 1) return if (progress >= 0.99f) "Finished" else "2m left"
    val hours = remainingMinutes / 60
    val minutes = remainingMinutes % 60
    return if (hours > 0) "${hours}h ${minutes}m left" else "${minutes}m left"
}
