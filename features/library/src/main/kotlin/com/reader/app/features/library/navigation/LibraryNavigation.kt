package com.reader.app.features.library.navigation

import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.reader.app.features.library.importer.BookImportViewModel
import com.reader.app.features.library.stats.StatsScreen
import com.reader.app.features.library.stats.StatsViewModel
import com.reader.app.features.library.ui.screen.BookDetailScreen
import com.reader.app.features.library.ui.screen.CollectionScreen
import com.reader.app.features.library.ui.screen.HomeScreen
import com.reader.app.features.library.ui.screen.LibraryScreen
import com.reader.app.features.library.ui.screen.SearchScreen
import com.reader.app.features.library.ui.screen.SeriesDetailScreen
import com.reader.app.features.library.ui.screen.SeriesScreen
import com.reader.app.features.library.ui.screen.SplashScreen
import com.reader.app.features.library.viewmodel.BookDetailViewModel
import com.reader.app.features.library.viewmodel.CollectionViewModel
import com.reader.app.features.library.viewmodel.LibraryViewModel
import com.reader.app.features.library.viewmodel.SearchViewModel
import com.reader.app.features.library.viewmodel.SeriesViewModel
import com.reader.app.ui.components.LibreNavTab

/**
 * Library & top-level Libre Reader navigation graph.
 */
fun NavGraphBuilder.libraryGraph(
    libraryViewModel: LibraryViewModel? = null,
    collectionViewModel: CollectionViewModel? = null,
    importViewModel: BookImportViewModel? = null,
    onBookClick: (String) -> Unit = {},
    onCollectionClick: (String) -> Unit = {},
    onSeriesClick: (String) -> Unit = {},
    onSearchClick: () -> Unit = {},
    onClose: () -> Unit = {},
    onReadBook: (String) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onStatsClick: () -> Unit = {},
    onManageCollections: () -> Unit = {},
    onSplashFinished: () -> Unit = {},
    onSelectTab: (LibreNavTab) -> Unit = {},
) {
    composable(route = LibraryRoutes.SPLASH) {
        SplashScreen(
            onFinished = onSplashFinished,
        )
    }

    composable(route = LibraryRoutes.HOME) {
        HomeScreen(
            viewModel = libraryViewModel ?: hiltViewModel<LibraryViewModel>(),
            importViewModel = importViewModel ?: hiltViewModel<BookImportViewModel>(),
            onReadBook = onReadBook,
            onSelectTab = onSelectTab,
            onSettingsClick = onSettingsClick,
        )
    }

    composable(route = LibraryRoutes.LIBRARY) {
        LibraryScreen(
            viewModel = libraryViewModel ?: hiltViewModel<LibraryViewModel>(),
            importViewModel = importViewModel ?: hiltViewModel<BookImportViewModel>(),
            onBookClick = onBookClick,
            onCollectionClick = onCollectionClick,
            onSeriesClick = onSeriesClick,
            onSearchClick = onSearchClick,
            onReadBook = onReadBook,
            onSelectTab = onSelectTab,
            onSettingsClick = onSettingsClick,
            onStatsClick = onStatsClick,
        )
    }

    composable(
        route = LibraryRoutes.BOOK_DETAIL,
        arguments = listOf(navArgument("assetId") { type = NavType.StringType }),
    ) { backStackEntry ->
        val assetId = backStackEntry.arguments?.getString("assetId") ?: ""
        BookDetailScreen(
            assetId = assetId,
            viewModel = hiltViewModel<BookDetailViewModel>(),
            onClose = onClose,
            onRead = { onReadBook(assetId) },
            onManageCollections = onManageCollections,
        )
    }

    composable(route = LibraryRoutes.COLLECTIONS) {
        CollectionScreen(
            viewModel = collectionViewModel ?: hiltViewModel<CollectionViewModel>(),
            libraryViewModel = libraryViewModel ?: hiltViewModel<LibraryViewModel>(),
            onCollectionClick = onCollectionClick,
            onCreateCollection = { /* Handled internally */ },
            onClose = onClose,
            onReadBook = onReadBook,
            onSelectTab = onSelectTab,
        )
    }

    composable(route = LibraryRoutes.SERIES) {
        SeriesScreen(
            viewModel = hiltViewModel<SeriesViewModel>(),
            onSeriesClick = onSeriesClick,
            onClose = onClose,
        )
    }

    composable(
        route = LibraryRoutes.SERIES_DETAIL,
        arguments = listOf(navArgument("seriesId") { type = NavType.StringType }),
    ) { backStackEntry ->
        val seriesId = backStackEntry.arguments?.getString("seriesId") ?: ""
        SeriesDetailScreen(
            seriesId = seriesId,
            viewModel = hiltViewModel<SeriesViewModel>(),
            onBookClick = onBookClick,
            onClose = onClose,
        )
    }

    composable(route = LibraryRoutes.SEARCH) {
        SearchScreen(
            viewModel = hiltViewModel<SearchViewModel>(),
            onBookClick = onBookClick,
            onCollectionClick = onCollectionClick,
            onSeriesClick = onSeriesClick,
            onClose = onClose,
        )
    }

    composable(route = LibraryRoutes.STATS) {
        StatsScreen(
            viewModel = hiltViewModel<StatsViewModel>(),
            onBackClick = onClose,
        )
    }
}

object LibraryRoutes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val LIBRARY = "library"
    const val BOOK_DETAIL = "book_detail/{assetId}"
    const val COLLECTIONS = "collections"
    const val SERIES = "series"
    const val SERIES_DETAIL = "series_detail/{seriesId}"
    const val SEARCH = "search"
    const val STATS = "stats"

    fun bookDetail(assetId: String) = "book_detail/$assetId"
    fun seriesDetail(seriesId: String) = "series_detail/$seriesId"
}
