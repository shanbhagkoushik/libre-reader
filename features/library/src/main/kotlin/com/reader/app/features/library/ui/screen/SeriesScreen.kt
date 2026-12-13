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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.model.SeriesDetailUiState
import com.reader.app.features.library.model.SeriesModel
import com.reader.app.features.library.model.SeriesUiState
import com.reader.app.features.library.theme.LibraryTypography
import com.reader.app.features.library.theme.getLibraryColors
import com.reader.app.features.library.ui.components.BookCover
import com.reader.app.features.library.ui.components.ReadingProgressBar
import com.reader.app.features.library.viewmodel.SeriesViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesScreen(
    viewModel: SeriesViewModel = viewModel(),
    onSeriesClick: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.seriesUiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = { SeriesTopAppBar(onClose = onClose) },
    ) { innerPadding ->
        when (val state = uiState) {
            SeriesUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            is SeriesUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = state.message,
                        style = LibraryTypography.bodyMedium.copy(color = getLibraryColors().error),
                    )
                }
            }
            is SeriesUiState.Success -> {
                SeriesContent(
                    series = state.series,
                    onSeriesClick = onSeriesClick,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesTopAppBar(onClose: () -> Unit) {
    val colors = getLibraryColors()
    TopAppBar(
        title = {
            Text(
                text = "Series",
                style = LibraryTypography.headlineMedium.copy(color = colors.onSurface),
            )
        },
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = colors.onSurface,
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceElevated),
    )
}

@Composable
fun SeriesContent(
    series: List<SeriesModel>,
    onSeriesClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (series.isEmpty()) {
        SeriesEmptyState(modifier = modifier)
        return
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(series, key = { it.seriesId }) { item ->
            SeriesCard(series = item, onClick = { onSeriesClick(item.seriesId) })
        }
    }
}

@Composable
fun SeriesCard(
    series: SeriesModel,
    onClick: () -> Unit,
) {
    val colors = getLibraryColors()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = series.seriesName,
                    style = LibraryTypography.titleSmall.copy(color = colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${series.readBooks}/${series.totalBooks}",
                    style = LibraryTypography.labelSmall.copy(color = colors.primary),
                )
            }
            Text(
                text = "${series.totalBooks} books",
                style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
            )
            if (series.books.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    series.sortedBooks.take(3).forEach { book ->
                        BookCover(
                            model = book,
                            modifier = Modifier.weight(1f),
                            showContentTypeBadge = false,
                            showProgressBadge = false,
                        )
                    }
                }
            }
            ReadingProgressBar(
                progress = series.progressPercentage,
                color = colors.progressFill,
                trackColor = colors.progressBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }
    }
}

@Composable
fun SeriesEmptyState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = "No series found",
            style = LibraryTypography.bodyMedium.copy(color = getLibraryColors().onSurfaceVariant),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesDetailScreen(
    seriesId: String,
    viewModel: SeriesViewModel = viewModel(),
    onBookClick: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.getSeriesDetailState(seriesId).collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Series",
                        style = LibraryTypography.titleLarge.copy(color = getLibraryColors().onSurface),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = getLibraryColors().onSurface,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = getLibraryColors().surfaceElevated
                ),
            )
        },
    ) { innerPadding ->
        when (val state = uiState) {
            is SeriesDetailUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            is SeriesDetailUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = state.message,
                        style = LibraryTypography.bodyMedium.copy(color = getLibraryColors().error),
                    )
                }
            }
            is SeriesDetailUiState.Success -> {
                SeriesDetailContent(
                    series = state.series,
                    onBookClick = onBookClick,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }
}

@Composable
fun SeriesDetailContent(
    series: SeriesModel,
    onBookClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(
                    text = series.seriesName,
                    style = LibraryTypography.headlineSmall.copy(color = colors.onSurface),
                )
                Text(
                    text = "${series.readBooks} read • ${series.inProgressBooks} in progress • ${series.unreadBooks} unread",
                    style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
                )
                ReadingProgressBar(
                    progress = series.progressPercentage,
                    color = colors.progressFill,
                    trackColor = colors.progressBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    height = 6.dp,
                )
            }
        }
        items(series.sortedBooks, key = { it.book.assetId }) { book ->
            SeriesDetailBookRow(
                book = book,
                position = series.sortedBooks.indexOf(book) + 1,
                onClick = { onBookClick(book.book.assetId) },
            )
        }
    }
}

@Composable
fun SeriesDetailBookRow(
    book: BookDisplayModel,
    position: Int,
    onClick: () -> Unit,
) {
    val colors = getLibraryColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$position",
            style = LibraryTypography.titleSmall.copy(color = colors.onSurfaceVariant),
        )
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
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = book.formattedProgress,
                style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
            )
        }
    }
}
