package com.reader.app.features.library.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reader.app.features.library.theme.LibraryTypography
import com.reader.app.features.library.theme.getLibraryColors
import com.reader.app.readingprogress.stats.DashboardStats
import com.reader.app.readingprogress.stats.HeatmapDataConverter
import com.reader.app.readingprogress.stats.ReadingStats
import com.reader.app.readingprogress.stats.YearlyStats

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    viewModel: StatsViewModel = viewModel(),
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            StatsTopAppBar(onBackClick = onBackClick)
        },
    ) { innerPadding ->
        when (val state = uiState) {
            StatsUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            is StatsUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = state.message,
                        style = LibraryTypography.bodyMedium.copy(color = getLibraryColors().error),
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            is StatsUiState.Success -> {
                StatsContent(
                    stats = state.stats,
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
fun StatsTopAppBar(onBackClick: () -> Unit) {
    val colors = getLibraryColors()
    TopAppBar(
        title = {
            Text(
                text = "Reading Statistics",
                style = LibraryTypography.headlineMedium.copy(color = colors.onSurface),
            )
        },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.onSurface,
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceElevated),
    )
}

@Composable
fun StatsContent(
    stats: DashboardStats,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            OverallStatsCard(stats.overall)
        }

        item {
            StatsSectionCard(title = "Reading Activity") {
                com.reader.app.features.library.stats.HeatmapCalendar(
                    heatmapData = HeatmapDataConverter.convert(stats.heatmapData),
                )
            }
        }

        if (stats.yearlyStats.isNotEmpty()) {
            item {
                StatsSectionCard(title = "Yearly Breakdown") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        stats.yearlyStats.forEach { year ->
                            YearlyStatRow(year)
                        }
                    }
                }
            }
        }

        if (stats.topGenres.isNotEmpty()) {
            item {
                StatsSectionCard(title = "Genres") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        stats.topGenres.forEach { genre ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = genre.genre,
                                    style = LibraryTypography.bodyMedium.copy(color = colors.onSurface),
                                )
                                Text(
                                    text = "${genre.totalMinutes} min",
                                    style = LibraryTypography.labelMedium.copy(color = colors.onSurfaceVariant),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (stats.paceTrend.isNotEmpty()) {
            item {
                StatsSectionCard(title = "Reading Pace") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        stats.paceTrend.takeLast(7).forEach { point ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = point.label.ifBlank { "Session" },
                                    style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
                                )
                                Text(
                                    text = "${point.wpm.toInt()} WPM",
                                    style = LibraryTypography.labelMedium.copy(color = colors.onSurface),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (stats.recentBooks.isNotEmpty()) {
            item {
                StatsSectionCard(title = "Recent Books") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        stats.recentBooks.forEach { book ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = book.title,
                                        style = LibraryTypography.bodyMedium.copy(color = colors.onSurface),
                                    )
                                    Text(
                                        text = book.author,
                                        style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
                                    )
                                }
                                Text(
                                    text = if (book.isFinished) "Finished" else "${book.completionPercentage}%",
                                    style = LibraryTypography.labelMedium.copy(color = colors.primary),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OverallStatsCard(stats: ReadingStats) {
    val colors = getLibraryColors()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Books", stats.totalBooks.toString(), Modifier.weight(1f))
                StatCard("Completed", stats.totalBooksCompleted.toString(), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Pages", stats.totalPages.toString(), Modifier.weight(1f))
                StatCard("Time", stats.formattedTotalTime, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Streak", "${stats.currentStreakDays} days", Modifier.weight(1f))
                StatCard("Pace", stats.averageWpmFormatted, Modifier.weight(1f))
            }
            Text(
                text = "Longest streak: ${stats.longestStreakDays} days • ${stats.totalSessions} sessions",
                style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
            )
        }
    }
}

@Composable
fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    Column(modifier = modifier) {
        Text(
            text = value,
            style = LibraryTypography.titleLarge.copy(color = colors.onSurface),
        )
        Text(
            text = label,
            style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
        )
    }
}

@Composable
fun StatsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val colors = getLibraryColors()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = LibraryTypography.titleMedium.copy(color = colors.onSurface),
            )
            content()
        }
    }
}

@Composable
fun YearlyStatRow(year: YearlyStats) {
    val colors = getLibraryColors()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = year.year.toString(),
            style = LibraryTypography.titleSmall.copy(color = colors.onSurface),
        )
        Text(
            text = "${year.totalBooks} books • ${year.booksCompleted} completed • ${year.totalPages} pages • ${year.formattedTotalTime}",
            style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
        )
    }
}

@Composable
fun StatsLoadingPlaceholder(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
fun StatsErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                style = LibraryTypography.bodyMedium.copy(color = getLibraryColors().error),
            )
            androidx.compose.material3.TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}
