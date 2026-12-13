package com.reader.app.features.library.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.model.CollectionDisplayModel
import com.reader.app.features.library.model.ContentTypeFilter
import com.reader.app.features.library.model.ReadingStatusFilter
import com.reader.app.features.library.model.SearchResult
import com.reader.app.features.library.model.SearchSuggestion
import com.reader.app.features.library.model.SearchUiState
import com.reader.app.features.library.model.SeriesModel
import com.reader.app.features.library.theme.LibraryTypography
import com.reader.app.features.library.theme.getLibraryColors
import com.reader.app.features.library.ui.components.BookCover
import com.reader.app.features.library.ui.components.SearchFilterRow
import com.reader.app.features.library.viewmodel.SearchViewModel

@Composable
fun SearchScreen(
    viewModel: SearchViewModel = viewModel(),
    onBookClick: (String) -> Unit,
    onCollectionClick: (String) -> Unit,
    onSeriesClick: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val contentTypeFilter by viewModel.contentTypeFilter.collectAsStateWithLifecycle()
    val readingStatusFilter by viewModel.readingStatusFilter.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()

    var showContentTypeMenu by remember { mutableStateOf(false) }
    var showReadingStatusMenu by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            SearchTopAppBar(
                query = query,
                onQueryChange = viewModel::setQuery,
                onSearchClick = viewModel::performSearch,
                onClearClick = {
                    viewModel.setQuery("")
                    viewModel.performSearch()
                },
                onClose = onClose,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Box {
                SearchFilterRow(
                    contentTypeFilter = contentTypeFilter,
                    readingStatusFilter = readingStatusFilter,
                    onContentTypeClick = { showContentTypeMenu = true },
                    onReadingStatusClick = { showReadingStatusMenu = true },
                    onClearFilters = viewModel::clearFilters,
                    hasActiveFilters = contentTypeFilter != null || readingStatusFilter != null,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                DropdownMenu(
                    expanded = showContentTypeMenu,
                    onDismissRequest = { showContentTypeMenu = false },
                ) {
                    ContentTypeFilter.values().forEach { filter ->
                        DropdownMenuItem(
                            text = { Text(filter.displayName) },
                            onClick = {
                                showContentTypeMenu = false
                                viewModel.setContentTypeFilter(filter)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("All types") },
                        onClick = {
                            showContentTypeMenu = false
                            viewModel.setContentTypeFilter(null)
                        },
                    )
                }
                DropdownMenu(
                    expanded = showReadingStatusMenu,
                    onDismissRequest = { showReadingStatusMenu = false },
                ) {
                    ReadingStatusFilter.values().forEach { filter ->
                        DropdownMenuItem(
                            text = { Text(filter.displayName) },
                            onClick = {
                                showReadingStatusMenu = false
                                viewModel.setReadingStatusFilter(filter)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("All statuses") },
                        onClick = {
                            showReadingStatusMenu = false
                            viewModel.setReadingStatusFilter(null)
                        },
                    )
                }
            }

            when (val state = uiState) {
                SearchUiState.Initial -> {
                    SearchInitialState(
                        suggestions = suggestions,
                        onSuggestionClick = { text ->
                            viewModel.setQuery(text)
                            viewModel.performSearch()
                        },
                    )
                }
                is SearchUiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                is SearchUiState.Error -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = state.message,
                                style = LibraryTypography.bodyMedium.copy(
                                    color = getLibraryColors().error
                                ),
                            )
                            TextButton(onClick = viewModel::performSearch) { Text("Retry") }
                        }
                    }
                }
                is SearchUiState.Success -> {
                    if (query.isBlank() && suggestions.isNotEmpty()) {
                        SearchInitialState(
                            suggestions = suggestions,
                            onSuggestionClick = { text ->
                                viewModel.setQuery(text)
                                viewModel.performSearch()
                            },
                        )
                    } else {
                        SearchResultsContent(
                            result = state.result,
                            onBookClick = onBookClick,
                            onCollectionClick = onCollectionClick,
                            onSeriesClick = onSeriesClick,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchTopAppBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchClick: () -> Unit,
    onClearClick: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = getLibraryColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Filled.ArrowBack,
                contentDescription = "Back",
                tint = colors.onSurface,
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            placeholder = { Text("Search") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = onClearClick) {
                        Icon(Icons.Filled.Clear, contentDescription = "Clear")
                    }
                } else {
                    IconButton(onClick = onSearchClick) {
                        Icon(Icons.Filled.Search, contentDescription = "Search")
                    }
                }
            },
        )
    }
}

@Composable
fun SearchInitialState(
    suggestions: List<SearchSuggestion>,
    onSuggestionClick: (String) -> Unit,
) {
    val colors = getLibraryColors()
    if (suggestions.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Search your library",
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                text = "Suggestions",
                style = LibraryTypography.titleSmall.copy(color = colors.onSurface),
            )
        }
        items(suggestions, key = { it.text + it.type.name }) { suggestion ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSuggestionClick(suggestion.text) }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                )
                Column {
                    Text(
                        text = suggestion.text,
                        style = LibraryTypography.bodyMedium.copy(color = colors.onSurface),
                    )
                    Text(
                        text = suggestion.type.name.lowercase().replace('_', ' '),
                        style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
                    )
                }
            }
        }
    }
}

@Composable
fun SearchResultsContent(
    result: SearchResult,
    onBookClick: (String) -> Unit,
    onCollectionClick: (String) -> Unit,
    onSeriesClick: (String) -> Unit,
) {
    val colors = getLibraryColors()
    val isEmpty = result.books.isEmpty() &&
        result.collections.isEmpty() &&
        result.series.isEmpty()

    if (isEmpty) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No results for \"${result.query}\"",
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (result.books.isNotEmpty()) {
            item {
                Text(
                    text = "Books",
                    style = LibraryTypography.titleSmall.copy(color = colors.onSurface),
                )
            }
            items(result.books, key = { "book_" + it.book.assetId }) { book ->
                SearchBookRow(book = book, onClick = { onBookClick(book.book.assetId) })
            }
        }

        if (result.collections.isNotEmpty()) {
            item {
                Text(
                    text = "Collections",
                    style = LibraryTypography.titleSmall.copy(color = colors.onSurface),
                )
            }
            items(result.collections, key = { "collection_" + it.collection.collectionId }) { collection ->
                SearchCollectionRow(
                    collection = collection,
                    onClick = { onCollectionClick(collection.collection.collectionId) },
                )
            }
        }

        if (result.series.isNotEmpty()) {
            item {
                Text(
                    text = "Series",
                    style = LibraryTypography.titleSmall.copy(color = colors.onSurface),
                )
            }
            items(result.series, key = { "series_" + it.seriesId }) { series ->
                SearchSeriesRow(
                    series = series,
                    onClick = { onSeriesClick(series.seriesId) },
                )
            }
        }
    }
}

@Composable
private fun SearchBookRow(book: BookDisplayModel, onClick: () -> Unit) {
    val colors = getLibraryColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(
            model = book,
            modifier = Modifier.width(44.dp),
            showContentTypeBadge = false,
            showProgressBadge = false,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = book.book.title,
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = book.book.author,
                style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SearchCollectionRow(collection: CollectionDisplayModel, onClick: () -> Unit) {
    val colors = getLibraryColors()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = collection.collection.name,
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurface),
            )
            Text(
                text = "${collection.bookCount} books",
                style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
            )
        }
    }
}

@Composable
private fun SearchSeriesRow(series: SeriesModel, onClick: () -> Unit) {
    val colors = getLibraryColors()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = series.seriesName,
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurface),
            )
            Text(
                text = "${series.totalBooks} books",
                style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
            )
        }
    }
}
