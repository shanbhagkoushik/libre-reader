package com.reader.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.reader.app.features.annotations.model.AnnotationColor
import com.reader.app.features.annotations.model.AnnotationType
import com.reader.app.features.annotations.ui.AnnotationsListScreen
import com.reader.app.features.annotations.viewmodel.AnnotationsViewModel
import com.reader.app.features.library.importer.BookImportViewModel
import com.reader.app.features.library.navigation.LibraryRoutes
import com.reader.app.features.library.navigation.libraryGraph
import com.reader.app.features.library.viewmodel.CollectionViewModel
import com.reader.app.features.library.viewmodel.LibraryViewModel
import com.reader.app.features.reader.ui.ReaderAnnotationKind
import com.reader.app.features.reader.ui.ReaderAnnotationMark
import com.reader.app.features.reader.ui.ReaderBookmarkItem
import com.reader.app.features.reader.ui.ReaderHighlightItem
import com.reader.app.features.reader.ui.ReaderScreen
import com.reader.app.features.settings.fonts.CustomFontScreen
import com.reader.app.features.settings.ui.screen.SecuritySettingsScreen
import com.reader.app.settings.SettingsHubScreen
import com.reader.app.ui.components.LibreNavTab
import com.reader.app.ui.theme.ReaderTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val incomingUri = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) incomingUri.value = intent?.importUri()
        enableEdgeToEdge()
        setContent {
            ReaderTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    MainScreen(initialUri = incomingUri.value, onUriConsumed = { incomingUri.value = null })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingUri.value = intent.importUri()
    }
}

private fun Intent.importUri(): Uri? =
    data?.takeIf { action == Intent.ACTION_VIEW && (it.scheme == "content" || it.scheme == "file") }

@Composable
fun MainScreen(initialUri: Uri? = null, onUriConsumed: () -> Unit = {}) {
    val navController = rememberNavController()
    val importViewModel: BookImportViewModel = hiltViewModel()
    val libraryViewModel: LibraryViewModel = hiltViewModel()
    val collectionViewModel: CollectionViewModel = hiltViewModel()

    LaunchedEffect(initialUri) {
        initialUri?.let {
            importViewModel.import(it)
            onUriConsumed()
        }
    }

    val navigateToTopTab: (LibreNavTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = LibraryRoutes.SPLASH,
        enterTransition = { fadeIn(animationSpec = tween(160)) },
        exitTransition = { fadeOut(animationSpec = tween(140)) },
        popEnterTransition = { fadeIn(animationSpec = tween(160)) },
        popExitTransition = { fadeOut(animationSpec = tween(140)) },
    ) {
        libraryGraph(
            libraryViewModel = libraryViewModel,
            collectionViewModel = collectionViewModel,
            importViewModel = importViewModel,
            onSplashFinished = {
                navController.navigate(LibraryRoutes.HOME) {
                    popUpTo(LibraryRoutes.SPLASH) { inclusive = true }
                    launchSingleTop = true
                }
            },
            onSelectTab = navigateToTopTab,
            onBookClick = { assetId ->
                navController.navigate(LibraryRoutes.bookDetail(assetId))
            },
            onCollectionClick = {
                navigateToTopTab(LibreNavTab.COLLECTIONS)
            },
            onSeriesClick = { seriesId ->
                navController.navigate(LibraryRoutes.seriesDetail(seriesId))
            },
            onSearchClick = { navController.navigate(LibraryRoutes.SEARCH) },
            onClose = { navController.popBackStack() },
            onReadBook = { assetId -> navController.navigate("reader/$assetId") },
            onSettingsClick = { navController.navigate("settings") },
            onStatsClick = { navController.navigate(LibraryRoutes.STATS) },
            onManageCollections = { navigateToTopTab(LibreNavTab.COLLECTIONS) },
        )

        composable(
            route = "reader/{assetId}",
            arguments = listOf(navArgument("assetId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val assetId = backStackEntry.arguments?.getString("assetId") ?: ""
            val annotationJumpRequest by backStackEntry.savedStateHandle
                .getStateFlow("annotation_jump", "")
                .collectAsState()
            val annotationsViewModel: AnnotationsViewModel = hiltViewModel()
            LaunchedEffect(assetId) {
                annotationsViewModel.setBook(assetId)
            }
            val annotations by annotationsViewModel.annotations.collectAsStateWithLifecycle()

            val activeAnnotations = remember(annotations) { annotations.filterNot { it.isDeleted } }
            val bookmarks = remember(activeAnnotations) {
                activeAnnotations
                    .filter { it.type == AnnotationType.BOOKMARK }
                    .map { bm ->
                        ReaderBookmarkItem(
                            id = bm.id,
                            chapterIndex = bm.chapterIndex,
                            cfi = bm.cfiRange,
                            snippet = bm.locationContext.ifBlank { bm.selectedText },
                            createdDate = bm.createdDate,
                        )
                    }
            }
            val highlights = remember(activeAnnotations) {
                activeAnnotations
                    .filter {
                        it.type == AnnotationType.HIGHLIGHT ||
                            it.type == AnnotationType.NOTE ||
                            it.type == AnnotationType.UNDERLINE
                    }
                    .map { hl ->
                        ReaderHighlightItem(
                            id = hl.id,
                            chapterIndex = hl.chapterIndex,
                            cfi = hl.cfiStart.ifBlank { hl.cfiRange },
                            selectedText = hl.selectedText,
                            noteText = hl.noteText,
                            colorHex = hl.color.cssColor,
                            createdDate = hl.createdDate,
                        )
                    }
            }
            val annotationMarks = remember(activeAnnotations) {
                activeAnnotations
                    .filterNot { it.cfiRange.startsWith("pdfpage:") }
                    .filter {
                        it.type == AnnotationType.HIGHLIGHT ||
                            it.type == AnnotationType.NOTE ||
                            it.type == AnnotationType.UNDERLINE
                    }
                    .map {
                        ReaderAnnotationMark(
                            id = it.id,
                            cfiRange = it.cfiRange,
                            color = it.color.cssColor,
                            underline = it.type == AnnotationType.UNDERLINE,
                        )
                    }
            }

            ReaderScreen(
                assetId = assetId,
                onClose = { navController.popBackStack() },
                onAnnotationsClick = { navController.navigate("annotations/$assetId") },
                onCreateAnnotation = { selection, draft ->
                    val color = AnnotationColor.fromValue(draft.colorValue)
                    when (draft.kind) {
                        ReaderAnnotationKind.HIGHLIGHT -> annotationsViewModel.createHighlight(
                            assetId = assetId,
                            cfiRange = selection.cfiRange,
                            cfiStart = selection.cfiStart,
                            cfiEnd = selection.cfiEnd,
                            selectedText = selection.selectedText,
                            color = color,
                            chapterIndex = selection.chapterIndex,
                        )
                        ReaderAnnotationKind.NOTE -> annotationsViewModel.createNote(
                            assetId = assetId,
                            cfiRange = selection.cfiRange,
                            cfiStart = selection.cfiStart,
                            cfiEnd = selection.cfiEnd,
                            selectedText = selection.selectedText,
                            noteText = draft.noteText,
                            color = color,
                            chapterIndex = selection.chapterIndex,
                        )
                        ReaderAnnotationKind.UNDERLINE -> annotationsViewModel.createUnderline(
                            assetId = assetId,
                            cfiRange = selection.cfiRange,
                            cfiStart = selection.cfiStart,
                            cfiEnd = selection.cfiEnd,
                            selectedText = selection.selectedText,
                            chapterIndex = selection.chapterIndex,
                        )
                    }
                },
                onCreatePdfAnnotation = { page, note ->
                    val location = "pdfpage:$page"
                    if (note == null) {
                        annotationsViewModel.createBookmark(
                            assetId = assetId,
                            cfiRange = location,
                            chapterIndex = page,
                        )
                    } else {
                        annotationsViewModel.createNote(
                            assetId = assetId,
                            cfiRange = location,
                            cfiStart = location,
                            cfiEnd = location,
                            selectedText = "",
                            noteText = note,
                            chapterIndex = page,
                        )
                    }
                },
                onCreateEpubBookmark = { chapterIndex, cfi, snippet ->
                    annotationsViewModel.createBookmark(
                        assetId = assetId,
                        cfiRange = cfi,
                        chapterIndex = chapterIndex,
                        locationContext = snippet,
                    )
                },
                onDeleteAnnotation = { annotationId ->
                    annotationsViewModel.deleteAnnotation(annotationId)
                },
                bookmarks = bookmarks,
                highlights = highlights,
                annotationJumpRequest = annotationJumpRequest,
                onAnnotationJumpHandled = {
                    backStackEntry.savedStateHandle["annotation_jump"] = ""
                },
                annotationMarks = annotationMarks,
            )
        }

        composable(
            route = "annotations/{assetId}",
            arguments = listOf(navArgument("assetId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val assetId = backStackEntry.arguments?.getString("assetId") ?: ""
            val viewModel: AnnotationsViewModel = hiltViewModel()
            LaunchedEffect(assetId) {
                viewModel.setBook(assetId)
            }
            AnnotationsListScreen(
                viewModel = viewModel,
                onAnnotationClick = { annotation ->
                    val cfi = if (annotation.cfiRange.startsWith("pdfpage:")) {
                        annotation.cfiRange
                    } else {
                        annotation.cfiStart.ifBlank { annotation.cfiRange }
                    }
                    navController.previousBackStackEntry?.savedStateHandle?.set(
                        "annotation_jump",
                        "${annotation.chapterIndex}|$cfi",
                    )
                    navController.popBackStack()
                },
                onClose = { navController.popBackStack() },
            )
        }

        composable(route = "settings") {
            SettingsHubScreen(
                onSecurityClick = { navController.navigate("settings/security") },
                onFontsClick = { navController.navigate("settings/fonts") },
                onBackClick = { navController.popBackStack() },
            )
        }

        composable(route = "settings/security") {
            SecuritySettingsScreen(
                onBackPress = { navController.popBackStack() },
            )
        }

        composable(route = "settings/fonts") {
            CustomFontScreen(
                onBackPress = { navController.popBackStack() },
            )
        }
    }
}
