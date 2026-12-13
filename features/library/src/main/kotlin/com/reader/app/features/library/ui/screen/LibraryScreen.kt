package com.reader.app.features.library.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reader.app.features.library.importer.BookImportViewModel
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.model.ContentTypeFilter
import com.reader.app.features.library.model.LibraryFilter
import com.reader.app.features.library.model.LibrarySortOption
import com.reader.app.features.library.model.LibraryUiState
import com.reader.app.features.library.model.ReadingStatusFilter
import com.reader.app.features.library.ui.components.BookGridItem
import com.reader.app.features.library.ui.components.ImportBooksBottomSheet
import com.reader.app.features.library.viewmodel.LibraryViewModel
import com.reader.app.ui.R
import com.reader.app.ui.components.LibreBottomNavigation
import com.reader.app.ui.components.LibreChip
import com.reader.app.ui.components.LibreImportButton
import com.reader.app.ui.components.LibreLogo
import com.reader.app.ui.components.LibreNavTab
import com.reader.app.ui.components.LibreSearchField
import com.reader.app.ui.theme.LibrePalette
import com.reader.app.ui.theme.LibreTextStyles
import com.reader.app.ui.theme.LocalLibrePalette

/**
 * Library and empty library screens.
 */
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel = viewModel(),
    onBookClick: (String) -> Unit,
    onCollectionClick: (String) -> Unit,
    onSeriesClick: (String) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    onReadBook: ((String) -> Unit)? = null,
    onSelectTab: ((LibreNavTab) -> Unit)? = null,
    onSettingsClick: () -> Unit = {},
    onStatsClick: () -> Unit = {},
) {
    val palette = LocalLibrePalette.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()

    val importViewModel: BookImportViewModel = hiltViewModel()
    val isImporting by importViewModel.isImporting.collectAsStateWithLifecycle()
    val importMessage by importViewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            importViewModel.import(uri)
        }
    }

    var showImportSheet by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }

    LaunchedEffect(importMessage) {
        val message = importMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            importViewModel.clearMessage()
        }
    }

    val totalCount = (uiState as? LibraryUiState.Success)?.totalCount ?: 0
    val isTrulyEmpty = uiState is LibraryUiState.Success && totalCount == 0
    val hasActiveFilter = filterState.contentTypeFilter != ContentTypeFilter.ALL ||
        filterState.readingStatusFilter != ReadingStatusFilter.ALL ||
        filterState.filter != LibraryFilter.ALL

    val activeFilterSummary = when {
        filterState.contentTypeFilter == ContentTypeFilter.EBOOK -> "EPUB"
        filterState.contentTypeFilter == ContentTypeFilter.PDF -> "PDF"
        filterState.readingStatusFilter != ReadingStatusFilter.ALL -> filterState.readingStatusFilter.displayName
        else -> null
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.pageBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (onSelectTab != null) {
                LibreBottomNavigation(
                    selectedTab = LibreNavTab.LIBRARY,
                    onSelectTab = onSelectTab,
                    palette = palette,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.pageBackground)
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Your library",
                        style = LibreTextStyles.Headline30.copy(color = palette.primaryText),
                    )
                    if (totalCount > 0) {
                        Text(
                            text = "$totalCount ${if (totalCount == 1) "book" else "books"} · endless places to go",
                            style = LibreTextStyles.Label14.copy(color = palette.secondaryText),
                        )
                    }
                }

                // Search input
                LibreSearchField(
                    value = filterState.searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = "Search your library",
                    palette = palette,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )

                when (val state = uiState) {
                    is LibraryUiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = palette.accent)
                        }
                    }
                    is LibraryUiState.Error -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = state.message,
                                style = LibreTextStyles.Body16.copy(color = palette.accent),
                                modifier = Modifier.padding(24.dp),
                            )
                        }
                    }
                    is LibraryUiState.Empty -> {
                        EmptyLibraryContent(
                            palette = palette,
                            isImporting = isImporting,
                            onImportClick = { showImportSheet = true },
                        )
                    }
                    is LibraryUiState.Success -> {
                        if (isTrulyEmpty) {
                            EmptyLibraryContent(
                                palette = palette,
                                isImporting = isImporting,
                                onImportClick = { showImportSheet = true },
                            )
                        } else {
                            Spacer(modifier = Modifier.height(14.dp))

                            // Filter & Sort chip row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LibreChip(
                                    label = "All books",
                                    selected = !hasActiveFilter,
                                    onClick = { viewModel.resetFilters() },
                                    palette = palette,
                                )

                                Box {
                                    LibreChip(
                                        label = if (filterState.sortOption == LibrarySortOption.RECENT) {
                                            "Sort"
                                        } else {
                                            filterState.sortOption.displayName
                                        },
                                        selected = filterState.sortOption != LibrarySortOption.RECENT,
                                        leadingIconRes = R.drawable.ic_libre_sort,
                                        onClick = { showSortMenu = true },
                                        palette = palette,
                                    )
                                    DropdownMenu(
                                        expanded = showSortMenu,
                                        onDismissRequest = { showSortMenu = false },
                                        modifier = Modifier.background(palette.surface),
                                    ) {
                                        listOf(
                                            LibrarySortOption.RECENT,
                                            LibrarySortOption.TITLE,
                                            LibrarySortOption.AUTHOR,
                                            LibrarySortOption.PROGRESS,
                                            LibrarySortOption.DATE_ADDED,
                                        ).forEach { sort ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = sort.displayName,
                                                        style = LibreTextStyles.Label14.copy(
                                                            color = if (filterState.sortOption == sort) {
                                                                palette.accent
                                                            } else {
                                                                palette.primaryText
                                                            }
                                                        ),
                                                    )
                                                },
                                                onClick = {
                                                    viewModel.setSortOption(sort)
                                                    showSortMenu = false
                                                },
                                            )
                                        }
                                    }
                                }

                                Box {
                                    LibreChip(
                                        label = activeFilterSummary ?: "Filters",
                                        selected = activeFilterSummary != null,
                                        leadingIconRes = R.drawable.ic_libre_filter,
                                        onClick = { showFilterMenu = true },
                                        palette = palette,
                                    )
                                    DropdownMenu(
                                        expanded = showFilterMenu,
                                        onDismissRequest = { showFilterMenu = false },
                                        modifier = Modifier.background(palette.surface),
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("All formats", color = palette.primaryText) },
                                            onClick = {
                                                viewModel.setContentTypeFilter(ContentTypeFilter.ALL)
                                                showFilterMenu = false
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("EPUB books", color = palette.primaryText) },
                                            onClick = {
                                                viewModel.setContentTypeFilter(ContentTypeFilter.EBOOK)
                                                showFilterMenu = false
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("PDF documents", color = palette.primaryText) },
                                            onClick = {
                                                viewModel.setContentTypeFilter(ContentTypeFilter.PDF)
                                                showFilterMenu = false
                                            },
                                        )
                                        ReadingStatusFilter.values().forEach { status ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "Status: ${status.displayName}",
                                                        color = palette.primaryText,
                                                    )
                                                },
                                                onClick = {
                                                    viewModel.setReadingStatusFilter(status)
                                                    showFilterMenu = false
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            if (state.books.isEmpty()) {
                                FilteredEmptyState(
                                    palette = palette,
                                    onClear = {
                                        viewModel.clearSearch()
                                        viewModel.resetFilters()
                                    },
                                )
                            } else {
                                LibraryBookGrid(
                                    books = state.books,
                                    onOpenBook = { assetId ->
                                        (onReadBook ?: onBookClick)(assetId)
                                    },
                                    onBookDetails = onBookClick,
                                )
                            }
                        }
                    }
                }
            }

            if (!isTrulyEmpty) {
                LibreImportButton(
                    onClick = { showImportSheet = true },
                    isLoading = isImporting,
                    palette = palette,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 24.dp, bottom = 18.dp),
                )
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
private fun LibraryBookGrid(
    books: List<BookDisplayModel>,
    onOpenBook: (String) -> Unit,
    onBookDetails: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 24.dp,
            end = 24.dp,
            top = 4.dp,
            bottom = 96.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        items(books, key = { it.book.assetId }) { book ->
            BookGridItem(
                model = book,
                onClick = { onOpenBook(book.book.assetId) },
                onInfoClick = { onBookDetails(book.book.assetId) },
            )
        }
    }
}

/**
 * Empty library shelf illustration and import call-to-action.
 */
@Composable
private fun EmptyLibraryContent(
    palette: LibrePalette,
    isImporting: Boolean,
    onImportClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // "A small shelf of possibilities" illustration card (268×232dp)
        Box(
            modifier = Modifier
                .width(268.dp)
                .height(232.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.container),
        ) {
            // Top-left open book logo mark
            LibreLogo(
                compact = false,
                palette = palette,
                modifier = Modifier.offset(x = 28.dp, y = 26.dp),
            )

            // Sand book standing on shelf
            Box(
                modifier = Modifier
                    .offset(x = 58.dp, y = 114.dp)
                    .width(28.dp)
                    .height(52.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFD7BA85)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.pageBackground),
                )
            }

            // Terracotta book standing on shelf
            Box(
                modifier = Modifier
                    .offset(x = 92.dp, y = 128.dp)
                    .width(24.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFC98063)),
            )

            // Friendly growing sprig above planter
            Image(
                painter = painterResource(R.drawable.ic_libre_friendly_growing_sprig),
                contentDescription = null,
                modifier = Modifier
                    .offset(x = 148.dp, y = 66.dp)
                    .width(64.dp)
                    .height(76.dp),
            )

            // Terracotta planter
            Box(
                modifier = Modifier
                    .offset(x = 162.dp, y = 136.dp)
                    .width(36.dp)
                    .height(30.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 4.dp,
                            topEnd = 4.dp,
                            bottomStart = 8.dp,
                            bottomEnd = 8.dp,
                        )
                    )
                    .background(Color(0xFFB36740)),
            )

            // Wooden/sage shelf plank
            Box(
                modifier = Modifier
                    .offset(x = 38.dp, y = 166.dp)
                    .width(192.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF7F977E)),
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        Text(
            text = "A new chapter starts here.",
            style = LibreTextStyles.SheetTitle26.copy(color = palette.primaryText),
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Bring a few favorites.\nWe’ll keep your place.",
            style = LibreTextStyles.Body16.copy(color = palette.secondaryText),
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(22.dp))

        LibreImportButton(
            onClick = onImportClick,
            isLoading = isImporting,
            palette = palette,
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "EPUB & PDF · Yours to keep, offline",
            style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FilteredEmptyState(
    palette: LibrePalette,
    onClear: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "No matching books",
            style = LibreTextStyles.Title22.copy(color = palette.primaryText),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Try another search or reset your active filters.",
            style = LibreTextStyles.Label14.copy(color = palette.secondaryText),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(palette.container)
                .clickable(onClick = onClear)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Text(
                text = "Show all books",
                style = LibreTextStyles.Label14Medium.copy(color = palette.primaryText),
            )
        }
    }
}
