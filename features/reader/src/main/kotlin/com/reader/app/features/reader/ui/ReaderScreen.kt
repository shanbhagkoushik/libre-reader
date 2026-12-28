package com.reader.app.features.reader.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.ReadingProgressEntity
import com.reader.app.data.pdf.PdfTextExtractionScheduler
import com.reader.app.data.repository.BookRepository
import com.reader.app.data.repository.ReadingProgressRepository
import com.reader.app.features.reader.epub.ReaderFileResolver
import com.reader.app.ui.theme.LibreAppearanceMode
import com.reader.app.ui.theme.LibrePageTheme
import com.reader.app.ui.theme.LibrePalette
import com.reader.app.ui.theme.LibreTextStyles
import com.reader.app.ui.theme.LibreThemeController
import com.reader.app.ui.theme.LocalLibrePalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import com.reader.app.core.dao.PdfPageDao
import com.reader.app.core.dao.pdfSearchQuery
import com.reader.app.core.model.PdfExtractionState
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import javax.inject.Inject

data class ReaderTextSelection(
    val cfiRange: String,
    val cfiStart: String,
    val cfiEnd: String,
    val selectedText: String,
    val chapterIndex: Int,
)

internal fun buildEpubCfiRange(start: String, end: String): String? {
    fun unwrap(value: String): String? {
        val trimmed = value.trim()
        return if (trimmed.startsWith("epubcfi(") && trimmed.endsWith(")")) {
            trimmed.substring("epubcfi(".length, trimmed.length - 1)
                .takeIf { it.contains('!') && it.contains('/') }
        } else {
            null
        }
    }

    val startPath = unwrap(start) ?: return null
    val endPath = unwrap(end) ?: return null
    if (startPath.substringBefore('!') != endPath.substringBefore('!')) return null
    return "epubcfi($startPath,$endPath)"
}

data class ReaderAnnotationMark(
    val id: String,
    val cfiRange: String,
    val color: String,
    val underline: Boolean,
)

enum class ReaderAnnotationKind {
    HIGHLIGHT,
    NOTE,
    UNDERLINE,
}

data class ReaderAnnotationDraft(
    val kind: ReaderAnnotationKind,
    val colorValue: Int,
    val noteText: String,
)

data class ReaderState(
    val book: BookEntity? = null,
    val progress: ReadingProgressEntity? = null,
    val error: String? = null,
)

internal data class EpubPosition(
    val chapterIndex: Int,
    val chapterProgress: Float,
    val chapterCount: Int,
    val currentCfi: String,
    val pageIndex: Int = 0,
    val pageCount: Int = 1,
    val visibleSnippet: String = "",
) {
    val overallProgress: Float
        get() = overallEpubProgress(chapterIndex, chapterProgress, chapterCount)
}

internal fun overallEpubProgress(
    chapterIndex: Int,
    chapterProgress: Float,
    chapterCount: Int,
): Float {
    if (chapterCount <= 0) return 0f
    val safeChapter = chapterIndex.coerceIn(0, chapterCount - 1)
    val safeProgress = chapterProgress.coerceIn(0f, 1f)
    return ((safeChapter + safeProgress) / chapterCount).coerceIn(0f, 1f)
}

internal fun restoredEpubPageIndex(progress: Float, pageCount: Int): Int {
    val safePageCount = pageCount.coerceAtLeast(1)
    return (progress.coerceIn(0f, 1f) * (safePageCount - 1)).toInt()
}

internal fun readerThemeFromStored(value: Int): String = when (value) {
    1 -> "Quiet"
    2 -> "Paper"
    3 -> "Parchment"
    4 -> "Midnight"
    5 -> "Sage"
    6 -> "Slate"
    7 -> "Sepia"
    8 -> "Chalk"
    else -> "Original"
}

internal fun storedReaderTheme(value: String): Int = when (value) {
    "Quiet" -> 1
    "Paper" -> 2
    "Parchment" -> 3
    "Midnight" -> 4
    "Sage" -> 5
    "Slate" -> 6
    "Sepia" -> 7
    "Chalk" -> 8
    else -> 0
}

internal fun readerFontSizeFromScale(scale: Float): Float =
    (scale.coerceIn(0.75f, 1.5f) * 16f).coerceIn(12f, 24f)

internal fun readerFontScaleFromSize(size: Float): Float =
    size.coerceIn(12f, 24f) / 16f

internal fun clampReaderZoomScale(scale: Float): Float =
    scale.coerceIn(0.75f, 4.0f)

internal fun computePaginatedPageCount(contentSpanPx: Float, viewportWidthPx: Float): Int {
    val safeViewport = viewportWidthPx.coerceAtLeast(1f)
    val adjusted = (contentSpanPx - 2f).coerceAtLeast(1f)
    return ceil((adjusted / safeViewport).toDouble()).toInt().coerceAtLeast(1)
}

internal fun buildInitialEpubPaginationCss(settings: ReaderTypographySettings): String {
    val isScroll = settings.pageTurnStyle == "Scroll"
    val theme = settings.pageTheme
    val textAlign = if (settings.justifyText) "justify" else "left"
    val fontWeight = if (settings.boldText) "600" else "400"
    val marginPx = settings.pageMarginsDp.roundToInt().coerceIn(16, 64)
    val overflowCss = if (isScroll) {
        "height: auto !important; overflow-x: hidden !important; overflow-y: auto !important;"
    } else {
        "height: 100vh !important; width: 100vw !important; overflow: hidden !important; touch-action: none !important;"
    }
    return """
        html {
          margin: 0 !important;
          padding: 0 !important;
          background: ${theme.pageBackgroundHex} !important;
          color: ${theme.primaryTextHex} !important;
          $overflowCss
        }
        body {
          margin: 0 !important;
          padding: 40px ${marginPx}px 38px ${marginPx}px !important;
          box-sizing: border-box !important;
          background: ${theme.pageBackgroundHex} !important;
          color: ${theme.primaryTextHex} !important;
          font-family: ${settings.fontChoice.cssStack} !important;
          font-size: ${settings.fontSize.roundToInt()}px !important;
          font-weight: $fontWeight !important;
          line-height: ${settings.lineSpacing} !important;
          letter-spacing: ${settings.letterSpacingPx}px !important;
          word-spacing: ${settings.wordSpacingPx}px !important;
          text-align: $textAlign !important;
        }
    """.trimIndent()
}

/**
 * Prepares raw EPUB XHTML/HTML so WebView renders in Standards Mode with a mobile
 * `device-width` viewport and initial pagination CSS, while keeping `<body>` DOM
 * child indices untouched for full EPUB CFI compatibility.
 */
internal fun prepareEpubChapterHtml(rawHtml: String, initialCss: String = ""): String {
    val withoutXmlDecl = rawHtml.replaceFirst(
        Regex("""^\s*<\?xml[^>]*\?>""", RegexOption.IGNORE_CASE),
        "",
    ).trimStart()
    val withDoctype = if (withoutXmlDecl.startsWith("<!DOCTYPE", ignoreCase = true)) {
        withoutXmlDecl
    } else {
        "<!DOCTYPE html>\n$withoutXmlDecl"
    }
    val withoutOldViewport = withDoctype.replace(
        Regex("""<meta\b[^>]*name\s*=\s*["']viewport["'][^>]*/?>""", RegexOption.IGNORE_CASE),
        "",
    )
    val viewportTag =
        """<meta id="__libre_viewport" name="viewport" content="width=device-width, initial-scale=1.0, minimum-scale=1.0, maximum-scale=1.0, user-scalable=no" />"""
    val styleTag = if (initialCss.isNotBlank()) {
        """<style id="__libre_reader_layout">$initialCss</style>"""
    } else {
        ""
    }
    val headInjection = "$viewportTag$styleTag"

    val headRegex = Regex("""<head(\s[^>]*)?>""", RegexOption.IGNORE_CASE)
    val headMatch = headRegex.find(withoutOldViewport)
    if (headMatch != null) {
        return withoutOldViewport.replaceRange(headMatch.range, "${headMatch.value}$headInjection")
    }

    val htmlRegex = Regex("""<html(\s[^>]*)?>""", RegexOption.IGNORE_CASE)
    val htmlMatch = htmlRegex.find(withoutOldViewport)
    if (htmlMatch != null) {
        return withoutOldViewport.replaceRange(htmlMatch.range, "${htmlMatch.value}<head>$headInjection</head>")
    }

    return "<!DOCTYPE html><html><head>$headInjection</head><body>$withoutOldViewport</body></html>"
}

@HiltViewModel
class ReaderViewModel @Inject constructor(
    private val bookRepository: BookRepository,
    private val progressRepository: ReadingProgressRepository,
    private val pdfTextExtractionScheduler: PdfTextExtractionScheduler,
    private val pdfPageDao: PdfPageDao,
) : ViewModel() {
    internal fun retryPdfExtraction(assetId: String) = pdfTextExtractionScheduler.enqueue(assetId)

    internal fun pdfSearch(assetId: String, input: String) = flow {
        val query = pdfSearchQuery(input)
        if (query != null) delay(250)
        var lastCount = -1
        var nextRefresh = 0L
        var hits = emptyList<PdfSearchResult>()
        pdfPageDao.observeIndexProgress(assetId).distinctUntilChanged().conflate().collect { progress ->
            val indexing = PdfExtractionState.shouldSchedule(progress.status)
            if (query != null && (indexing || progress.status == PdfExtractionState.COMPLETE) &&
                (progress.indexedPages != lastCount || !indexing)
            ) {
                if (indexing) delay(nextRefresh - android.os.SystemClock.elapsedRealtime())
                nextRefresh = android.os.SystemClock.elapsedRealtime() + 1000
                hits = pdfPageDao.searchInBook(assetId, query, limit = PDF_SEARCH_LIMIT).map { it.toSearchResult() }
                lastCount = progress.indexedPages
            }
            emit(PdfSearchState(progress, query != null, hits))
        }
    }

    private val _state = MutableStateFlow(ReaderState())
    val state: StateFlow<ReaderState> = _state

    fun load(assetId: String) {
        if (_state.value.book?.assetId == assetId) return
        viewModelScope.launch {
            val book = bookRepository.getByAssetId(assetId)
            if (book == null) {
                _state.value = ReaderState(error = "Book not found")
                return@launch
            }
            val progress = progressRepository.getByAssetId(assetId)
                ?: ReadingProgressEntity.create(assetId).also { progressRepository.insert(it) }
            val repairedProgress = if (
                !book.isPdf &&
                progress.completionPercentage > 0 &&
                progress.currentCfi.isBlank() &&
                progress.currentChapter == 0 &&
                progress.chapterProgress <= 0f
            ) {
                progressRepository.updatePosition(
                    assetId = assetId,
                    cfi = "",
                    chapter = 0,
                    chapterProgress = 0f,
                    completion = 0,
                    sessionTime = 0,
                )
                progress.copy(completionPercentage = 0)
            } else {
                progress
            }
            _state.value = ReaderState(book = book, progress = repairedProgress)
            pdfTextExtractionScheduler.enqueueIfNeeded(book)
            progressRepository.incrementSessionCount(assetId)
        }
    }

    fun saveEpubProgress(
        assetId: String,
        chapterIndex: Int,
        chapterProgress: Float,
        chapterCount: Int,
        currentCfi: String,
        sessionSeconds: Long,
    ) {
        viewModelScope.launch {
            val safeChapterCount = chapterCount.coerceAtLeast(1)
            val safeChapter = chapterIndex.coerceIn(0, safeChapterCount - 1)
            val safeChapterProgress = chapterProgress.coerceIn(0f, 1f)
            val fraction = overallEpubProgress(safeChapter, safeChapterProgress, safeChapterCount)
            val completion = if (fraction >= 1f) 100 else floor(fraction * 100f).toInt().coerceAtMost(99)
            progressRepository.updatePosition(
                assetId = assetId,
                cfi = currentCfi,
                chapter = safeChapter,
                chapterProgress = safeChapterProgress,
                completion = completion,
                sessionTime = sessionSeconds,
            )
            bookRepository.updateReadingProgress(assetId, completion / 100f)
        }
    }

    fun savePdfProgress(assetId: String, page: Int, totalPages: Int, sessionSeconds: Long) {
        viewModelScope.launch {
            val safeTotal = totalPages.coerceAtLeast(1)
            val safePage = page.coerceIn(0, safeTotal - 1)
            val completion = if (safeTotal <= 1) 100 else ((safePage + 1) * 100 / safeTotal)
            progressRepository.updatePdfPosition(assetId, safePage, safeTotal, completion, sessionSeconds)
            bookRepository.updateReadingProgress(assetId, completion / 100f)
        }
    }

    fun saveReaderPreferences(
        assetId: String,
        fontSize: Float,
        theme: String,
        lineSpacing: Float,
        marginDp: Int = 28,
        scrollMode: Boolean = false,
    ) {
        viewModelScope.launch {
            progressRepository.updateReadingPreferences(
                assetId = assetId,
                mode = if (scrollMode) ReadingProgressEntity.MODE_SCROLL else ReadingProgressEntity.MODE_PAGINATED,
                fontScale = readerFontScaleFromSize(fontSize),
                theme = storedReaderTheme(theme),
                lineSpacing = lineSpacing.coerceIn(1f, 2.5f),
                margin = marginDp,
            )
        }
    }
}

@Composable
fun ReaderScreen(
    assetId: String,
    onClose: () -> Unit,
    onAnnotationsClick: () -> Unit = {},
    onCreateAnnotation: suspend (ReaderTextSelection, ReaderAnnotationDraft) -> Unit = { _, _ -> },
    onCreatePdfAnnotation: suspend (Int, String?) -> Unit = { _, _ -> },
    onCreateEpubBookmark: suspend (Int, String, String) -> Unit = { _, _, _ -> },
    onDeleteAnnotation: suspend (String) -> Unit = {},
    bookmarks: List<ReaderBookmarkItem> = emptyList(),
    highlights: List<ReaderHighlightItem> = emptyList(),
    annotationJumpRequest: String = "",
    onAnnotationJumpHandled: () -> Unit = {},
    annotationMarks: List<ReaderAnnotationMark> = emptyList(),
    viewModel: ReaderViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val globalPalette = LocalLibrePalette.current
    val appearanceMode by LibreThemeController.appearanceMode.collectAsState()
    val readerPreferences = remember(context) {
        context.getSharedPreferences("reader_preferences", Context.MODE_PRIVATE)
    }
    val coroutineScope = rememberCoroutineScope()

    var paper by remember(readerPreferences) { mutableStateOf(PaperSettings.read(readerPreferences)) }
    val updatePaper: (PaperSettings) -> Unit = {
        paper = it
        it.save(readerPreferences)
    }
    val feedback = rememberTurnFeedback(context, paper)

    var settings by remember {
        mutableStateOf(
            ReaderTypographySettings(
                pageTheme = if (globalPalette.isDark) LibrePageTheme.MIDNIGHT else LibrePageTheme.PARCHMENT
            )
        )
    }
    var preferencesLoaded by remember { mutableStateOf(false) }

    // Reading position states
    var pdfPage by remember { mutableIntStateOf(0) }
    var epubProgress by remember { mutableFloatStateOf(0f) }
    var epubChapterIndex by remember { mutableIntStateOf(0) }
    var epubPageInChapter by remember { mutableIntStateOf(0) }
    var epubPagesInChapter by remember { mutableIntStateOf(1) }
    var currentEpubCfi by remember { mutableStateOf("") }
    var currentVisibleSnippet by remember { mutableStateOf("") }
    var chapterTitles by remember { mutableStateOf<List<String>>(emptyList()) }

    // Navigation & jump requests
    var requestedChapter by remember { mutableIntStateOf(-1) }
    var chapterNavigationRequest by remember { mutableIntStateOf(0) }
    var localJumpRequest by remember { mutableStateOf("") }
    var searchText by remember { mutableStateOf("") }
    var searchRequest by remember { mutableIntStateOf(0) }

    // Zoom state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var targetZoomCommand by remember { mutableFloatStateOf(1f) }
    var zoomCommandToken by remember { mutableIntStateOf(0) }

    // Overlays & sheets
    var showDock by remember { mutableStateOf(false) }
    var showInsideBookSheet by remember { mutableStateOf(false) }
    var insideBookInitialTab by remember { mutableIntStateOf(0) }
    var insideBookInitialQuery by remember { mutableStateOf("") }
    var showReadingSettingsSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var spotlightIntensity by remember { mutableStateOf(SpotlightIntensity.OFF) }
    var spotlightCenterFraction by remember { mutableFloatStateOf(0.40f) }

    // Annotation dialogs
    var pendingSelection by remember { mutableStateOf<ReaderTextSelection?>(null) }
    var showPdfNoteDialog by remember { mutableStateOf(false) }
    var pdfNoteText by remember { mutableStateOf("") }

    val lastProgressSavedAt = remember { mutableLongStateOf(System.currentTimeMillis()) }
    var latestEpubPosition by remember { mutableStateOf<EpubPosition?>(null) }
    var epubPositionDirty by remember { mutableStateOf(false) }
    var pdfPositionDirty by remember { mutableStateOf(false) }

    LaunchedEffect(assetId) {
        viewModel.load(assetId)
    }

    // Restore persisted reader preferences
    LaunchedEffect(assetId, state.book?.assetId, state.progress?.assetId) {
        val progress = state.progress ?: return@LaunchedEffect
        if (state.book?.assetId != assetId || progress.assetId != assetId) return@LaunchedEffect

        val storedThemeName = readerPreferences.getString("libre_page_theme", null)
            ?: readerThemeFromStored(progress.theme)
        val resolvedTheme = when {
            storedThemeName == "Original" && globalPalette.isDark -> LibrePageTheme.MIDNIGHT
            storedThemeName == "Original" -> LibrePageTheme.PARCHMENT
            else -> LibrePageTheme.fromName(storedThemeName)
        }
        val storedTurn = readerPreferences.getString("page_turn", "Flip")?.let { raw ->
            if (raw == "Curl") "Flip" else raw
        }?.takeIf { it in listOf("Slide", "Flip", "Fade", "Scroll") } ?: "Flip"

        val storedFontSize = readerPreferences.getFloat(
            "libre_font_size",
            readerFontSizeFromScale(progress.fontScale),
        ).coerceIn(12f, 28f)

        settings = ReaderTypographySettings(
            fontChoice = LibreFontChoice.fromId(readerPreferences.getString("libre_font_family", null)),
            fontSize = storedFontSize,
            boldText = readerPreferences.getBoolean("libre_bold_text", false),
            lineSpacing = readerPreferences.getFloat("libre_line_spacing", progress.lineSpacing.coerceIn(1.2f, 2.2f)),
            letterSpacingPx = readerPreferences.getFloat("libre_letter_spacing", 0f),
            wordSpacingPx = readerPreferences.getFloat("libre_word_spacing", 0f),
            pageMarginsDp = readerPreferences.getFloat(
                "libre_page_margins",
                if (progress.margin in 16..64) progress.margin.toFloat() else 28f,
            ),
            columnsMode = readerPreferences.getString("libre_columns_mode", "Auto") ?: "Auto",
            justifyText = readerPreferences.getBoolean("libre_justify_text", false),
            pageTurnStyle = storedTurn,
            pageTheme = resolvedTheme,
            brightness = readerPreferences.getFloat("libre_brightness", 0.78f).coerceIn(0.05f, 1f),
        )
        epubChapterIndex = progress.currentChapter
        epubProgress = progress.completionPercentage / 100f
        preferencesLoaded = true
    }

    // Apply window brightness when user adjusts brightness slider in Theme settings
    LaunchedEffect(settings.brightness, preferencesLoaded) {
        if (!preferencesLoaded) return@LaunchedEffect
        val activity = context as? Activity ?: return@LaunchedEffect
        val attrs = activity.window.attributes
        attrs.screenBrightness = settings.brightness.coerceIn(0.05f, 1f)
        activity.window.attributes = attrs
    }

    // Restore default system window brightness when leaving ReaderScreen
    DisposableEffect(context) {
        onDispose {
            val activity = context as? Activity
            if (activity != null) {
                val attrs = activity.window.attributes
                attrs.screenBrightness = -1f
                activity.window.attributes = attrs
            }
        }
    }

    // Debounced persistence of reader settings
    LaunchedEffect(assetId, settings, preferencesLoaded) {
        if (!preferencesLoaded || state.book?.assetId != assetId) return@LaunchedEffect
        delay(300L)
        readerPreferences.edit()
            .putString("page_turn", settings.pageTurnStyle)
            .putString("libre_page_theme", settings.pageTheme.id)
            .putString("libre_font_family", settings.fontChoice.id)
            .putFloat("libre_font_size", settings.fontSize)
            .putBoolean("libre_bold_text", settings.boldText)
            .putFloat("libre_line_spacing", settings.lineSpacing)
            .putFloat("libre_letter_spacing", settings.letterSpacingPx)
            .putFloat("libre_word_spacing", settings.wordSpacingPx)
            .putFloat("libre_page_margins", settings.pageMarginsDp)
            .putString("libre_columns_mode", settings.columnsMode)
            .putBoolean("libre_justify_text", settings.justifyText)
            .putFloat("libre_brightness", settings.brightness)
            .apply()

        viewModel.saveReaderPreferences(
            assetId = assetId,
            fontSize = settings.fontSize,
            theme = settings.pageTheme.id,
            lineSpacing = settings.lineSpacing,
            marginDp = settings.pageMarginsDp.roundToInt(),
            scrollMode = settings.pageTurnStyle == "Scroll",
        )
    }

    LaunchedEffect(assetId, state.progress?.lastPage, state.book?.isPdf) {
        if (state.book?.isPdf == true) {
            pdfPage = state.progress?.lastPage ?: 0
            pdfPositionDirty = false
        }
    }

    // Debounced EPUB reading progress DB write
    LaunchedEffect(assetId, state.book?.assetId, latestEpubPosition) {
        val currentBook = state.book ?: return@LaunchedEffect
        val position = latestEpubPosition ?: return@LaunchedEffect
        if (currentBook.assetId != assetId || currentBook.isPdf || !epubPositionDirty) return@LaunchedEffect
        delay(350L)
        val now = System.currentTimeMillis()
        val seconds = ((now - lastProgressSavedAt.longValue) / 1000L).coerceAtLeast(0L)
        lastProgressSavedAt.longValue += seconds * 1000L
        epubPositionDirty = false
        viewModel.saveEpubProgress(
            assetId = currentBook.assetId,
            chapterIndex = position.chapterIndex,
            chapterProgress = position.chapterProgress,
            chapterCount = position.chapterCount,
            currentCfi = position.currentCfi,
            sessionSeconds = seconds,
        )
    }

    // Debounced PDF reading progress DB write
    LaunchedEffect(assetId, state.book?.assetId, pdfPage) {
        val currentBook = state.book ?: return@LaunchedEffect
        if (currentBook.assetId != assetId || !currentBook.isPdf || !pdfPositionDirty) return@LaunchedEffect
        delay(300L)
        val now = System.currentTimeMillis()
        val seconds = ((now - lastProgressSavedAt.longValue) / 1000L).coerceAtLeast(0L)
        lastProgressSavedAt.longValue += seconds * 1000L
        pdfPositionDirty = false
        viewModel.savePdfProgress(currentBook.assetId, pdfPage, currentBook.pageCount, seconds)
    }

    DisposableEffect(assetId, state.book?.assetId) {
        onDispose {
            state.book?.let { book ->
                val now = System.currentTimeMillis()
                val seconds = ((now - lastProgressSavedAt.longValue) / 1000L).coerceAtLeast(0L)
                lastProgressSavedAt.longValue += seconds * 1000L
                if (book.isPdf) {
                    if (pdfPositionDirty) {
                        pdfPositionDirty = false
                        viewModel.savePdfProgress(book.assetId, pdfPage, book.pageCount, seconds)
                    }
                } else if (epubPositionDirty) {
                    latestEpubPosition?.let { position ->
                        epubPositionDirty = false
                        viewModel.saveEpubProgress(
                            assetId = book.assetId,
                            chapterIndex = position.chapterIndex,
                            chapterProgress = position.chapterProgress,
                            chapterCount = position.chapterCount,
                            currentCfi = position.currentCfi,
                            sessionSeconds = seconds,
                        )
                    }
                }
            }
        }
    }

    val activePalette = remember(settings.pageTheme) {
        LibrePalette.fromPageTheme(settings.pageTheme)
    }
    val effectiveJumpRequest = if (localJumpRequest.isNotBlank()) localJumpRequest else annotationJumpRequest

    val book = state.book
    val hasFloatingOverlay = showDock ||
        spotlightIntensity != SpotlightIntensity.OFF ||
        showInsideBookSheet ||
        showReadingSettingsSheet ||
        showMoreSheet ||
        pendingSelection != null ||
        showPdfNoteDialog
    val overallBookProgress = when {
        book == null -> 0f
        book.isPdf -> pdfReadingFraction(pdfPage, book.pageCount)
        else -> epubProgress.coerceIn(0f, 1f)
    }

    val activeBookmarkMatch = remember(bookmarks, book?.isPdf, pdfPage, epubChapterIndex, currentEpubCfi) {
        if (book?.isPdf == true) {
            bookmarks.firstOrNull { it.chapterIndex == pdfPage || it.cfi == "pdfpage:$pdfPage" }
        } else {
            bookmarks.firstOrNull { bm ->
                bm.chapterIndex == epubChapterIndex &&
                    (bm.cfi == currentEpubCfi || currentEpubCfi.isBlank())
            }
        }
    }

    val styledAnnotationMarks = remember(annotationMarks) {
        annotationMarks.map { mark ->
            mark.copy(color = resolveLibreHighlightCssHex(mark.color))
        }
    }

    CompositionLocalProvider(LocalLibrePalette provides activePalette) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(activePalette.pageBackground),
        ) {
            when {
                state.error != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = state.error ?: "Unable to open book",
                            style = LibreTextStyles.Body16.copy(color = activePalette.accent),
                        )
                        TextButton(onClick = onClose) {
                            Text("Back to library", color = activePalette.primaryText)
                        }
                    }
                }

                book == null -> {
                    CircularProgressIndicator(
                        color = activePalette.accent,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                book.isPdf -> {
                    PdfReader(
                        book = book,
                        feedback = feedback,
                        initialPage = state.progress?.lastPage ?: 0,
                        pageTurn = settings.pageTurnStyle,
                        palette = activePalette,
                        hasFloatingOverlay = hasFloatingOverlay,
                        annotationJumpRequest = effectiveJumpRequest,
                        onAnnotationJumpHandled = {
                            if (localJumpRequest.isNotBlank()) localJumpRequest = ""
                            else onAnnotationJumpHandled()
                        },
                        zoomCommandScale = targetZoomCommand,
                        zoomCommandToken = zoomCommandToken,
                        onZoomChanged = { zoomScale = it },
                        onCenterTap = {
                            if (spotlightIntensity != SpotlightIntensity.OFF) {
                                spotlightIntensity = SpotlightIntensity.OFF
                            } else {
                                showDock = !showDock
                            }
                        },
                        onPageChanged = { page ->
                            if (pdfPage != page) {
                                pdfPage = page
                                pdfPositionDirty = true
                            }
                        },
                    )
                }

                else -> {
                    EpubReader(
                        book = book,
                        initialChapter = state.progress?.currentChapter ?: 0,
                        initialChapterProgress = state.progress?.chapterProgress ?: 0f,
                        feedback = feedback,
                        initialCfi = state.progress?.currentCfi.orEmpty(),
                        settings = settings,
                        palette = activePalette,
                        hasFloatingOverlay = hasFloatingOverlay,
                        searchText = searchText,
                        searchRequest = searchRequest,
                        annotationJumpRequest = effectiveJumpRequest,
                        onAnnotationJumpHandled = {
                            if (localJumpRequest.isNotBlank()) localJumpRequest = ""
                            else onAnnotationJumpHandled()
                        },
                        annotationMarks = styledAnnotationMarks,
                        chapterNavigationRequest = chapterNavigationRequest,
                        requestedChapter = requestedChapter,
                        onChapterNavigationHandled = { requestedChapter = -1 },
                        onChaptersLoaded = { chapterTitles = it },
                        zoomCommandScale = targetZoomCommand,
                        zoomCommandToken = zoomCommandToken,
                        onZoomChanged = { zoomScale = it },
                        onCenterTap = {
                            if (spotlightIntensity != SpotlightIntensity.OFF) {
                                spotlightIntensity = SpotlightIntensity.OFF
                            } else {
                                showDock = !showDock
                            }
                        },
                        onTextSelected = { selection ->
                            pendingSelection = selection
                        },
                        onProgress = { position ->
                            epubProgress = position.overallProgress
                            epubChapterIndex = position.chapterIndex
                            epubPageInChapter = position.pageIndex
                            epubPagesInChapter = position.pageCount
                            if (position.currentCfi.isNotBlank()) {
                                currentEpubCfi = position.currentCfi
                            }
                            if (position.visibleSnippet.isNotBlank()) {
                                currentVisibleSnippet = position.visibleSnippet
                            }
                            latestEpubPosition = if (position.currentCfi.isBlank() && currentEpubCfi.isNotBlank()) {
                                position.copy(currentCfi = currentEpubCfi)
                            } else {
                                position
                            }
                            epubPositionDirty = true
                        },
                    )
                }
            }

            if (book != null && preferencesLoaded && state.error == null &&
                paper.edges && settings.pageTurnStyle != "Scroll" && !hasFloatingOverlay &&
                (!book.isPdf || book.pageCount > 1)
            ) {
                PageStackEdges(
                    progress = overallBookProgress,
                    palette = activePalette,
                    modifier = Modifier.matchParentSize().statusBarsPadding().navigationBarsPadding(),
                )
            }

            // Top 2dp quiet book-wide progress bar
            if (book != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(activePalette.container),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(overallBookProgress.coerceIn(0f, 1f))
                            .background(activePalette.accent),
                    )
                }

                // Bottom distraction-free chapter & page footer
                val footerLeft = if (book.isPdf) {
                    book.title
                } else {
                    chapterTitles.getOrNull(epubChapterIndex) ?: book.title
                }
                val footerRight = if (book.isPdf) {
                    "Page ${pdfPage + 1} of ${max(1, book.pageCount)}"
                } else {
                    "Page ${epubPageInChapter + 1} of ${max(1, epubPagesInChapter)}"
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = footerLeft,
                        style = LibreTextStyles.Micro10.copy(color = activePalette.secondaryText),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = footerRight,
                        style = LibreTextStyles.Micro10.copy(color = activePalette.secondaryText),
                    )
                }
            }

            // Floating zoom indicator & 1-tap reset pill whenever zoomed in or out
            if (abs(zoomScale - 1f) > 0.025f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = if (showDock) 68.dp else 14.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(activePalette.surface)
                        .clickable {
                            targetZoomCommand = 1f
                            zoomCommandToken++
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "${(zoomScale * 100f).roundToInt()}% · Reset zoom",
                        style = LibreTextStyles.Caption12Medium.copy(color = activePalette.accent),
                    )
                }
            }

            // Spotlight Focus Overlay
            if (spotlightIntensity != SpotlightIntensity.OFF) {
                SpotlightFocusOverlay(
                    intensity = spotlightIntensity,
                    focusCenterFraction = spotlightCenterFraction,
                    palette = activePalette,
                    onFocusCenterChanged = { spotlightCenterFraction = it },
                    onSelectIntensity = { spotlightIntensity = it },
                    onClose = { spotlightIntensity = SpotlightIntensity.OFF },
                )
            }

            // Floating Reading Dock + Top Bar + Scrubber
            AnimatedVisibility(
                visible = showDock && book != null && spotlightIntensity == SpotlightIntensity.OFF,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                if (book != null) {
                    val chapterCount = if (book.isPdf) {
                        book.pageCount.coerceAtLeast(1)
                    } else {
                        chapterTitles.size.coerceAtLeast(1)
                    }
                    val dockChapterLabel = if (book.isPdf) {
                        "Page ${pdfPage + 1} of $chapterCount"
                    } else {
                        "Chapter ${epubChapterIndex + 1} of $chapterCount"
                    }
                    val estTotalPages = when {
                        book.pageCount > 0 -> book.pageCount
                        else -> max(chapterTitles.size * 16, 120)
                    }
                    val minsLeft = ((1f - overallBookProgress) * estTotalPages * 1.35f).roundToInt()
                    val remainingLabel = when {
                        minsLeft <= 1 -> "Almost finished"
                        minsLeft >= 60 -> "${minsLeft / 60}h ${minsLeft % 60}m left"
                        else -> "${minsLeft}m left"
                    }

                    LibreReadingDockOverlay(
                        bookTitle = book.title,
                        chapterLabel = dockChapterLabel,
                        remainingTimeLabel = remainingLabel,
                        overallProgress = overallBookProgress,
                        chapterCount = chapterCount,
                        isBookmarked = activeBookmarkMatch != null,
                        palette = activePalette,
                        onBack = onClose,
                        onActivateSpotlight = {
                            showDock = false
                            spotlightIntensity = SpotlightIntensity.MEDIUM
                        },
                        onScrubToProgress = { targetFraction ->
                            if (book.isPdf) {
                                val targetPage = (targetFraction * (chapterCount - 1)).roundToInt()
                                    .coerceIn(0, chapterCount - 1)
                                localJumpRequest = "$targetPage|pdfpage:$targetPage"
                            } else {
                                val targetChapter = (targetFraction * (chapterCount - 1)).roundToInt()
                                    .coerceIn(0, chapterCount - 1)
                                if (targetChapter != epubChapterIndex) {
                                    requestedChapter = targetChapter
                                    chapterNavigationRequest++
                                }
                            }
                        },
                        onOpenContents = {
                            insideBookInitialTab = 0
                            insideBookInitialQuery = ""
                            showInsideBookSheet = true
                        },
                        onOpenSearch = {
                            insideBookInitialTab = 0
                            insideBookInitialQuery = searchText
                            showInsideBookSheet = true
                        },
                        onToggleBookmark = {
                            coroutineScope.launch {
                                val existing = activeBookmarkMatch
                                if (existing != null) {
                                    onDeleteAnnotation(existing.id)
                                } else if (book.isPdf) {
                                    onCreatePdfAnnotation(pdfPage, null)
                                } else {
                                    val cfi = currentEpubCfi.ifBlank {
                                        "epubcfi(/6/${(epubChapterIndex + 1) * 2 + 4}!/4/2/1:0)"
                                    }
                                    onCreateEpubBookmark(
                                        epubChapterIndex,
                                        cfi,
                                        currentVisibleSnippet,
                                    )
                                }
                            }
                        },
                        onOpenSettings = {
                            showReadingSettingsSheet = true
                        },
                        onOpenMore = {
                            showMoreSheet = true
                        },
                    )
                }
            }
        }

        // "Inside this book" Sheet (Chapters / Bookmarks / Highlights)
        if (showInsideBookSheet && book != null) {
            InsideThisBookSheet(
                bookTitle = book.title,
                isPdf = book.isPdf,
                pdfPageCount = book.pageCount,
                currentChapterIndex = if (book.isPdf) pdfPage else epubChapterIndex,
                chapterTitles = chapterTitles,
                bookmarks = bookmarks,
                highlights = highlights,
                initialTab = insideBookInitialTab,
                initialSearchQuery = insideBookInitialQuery,
                pdfSearch = { viewModel.pdfSearch(book.assetId, it) },
                onRetryExtraction = { viewModel.retryPdfExtraction(book.assetId) },
                palette = activePalette,
                onDismiss = { showInsideBookSheet = false },
                onSelectChapter = { targetIndex ->
                    if (book.isPdf) {
                        localJumpRequest = "$targetIndex|pdfpage:$targetIndex"
                    } else {
                        requestedChapter = targetIndex
                        chapterNavigationRequest++
                    }
                    showDock = false
                },
                onJumpToAnnotation = { chapter, cfi ->
                    val resolvedCfi = if (book.isPdf && !cfi.startsWith("pdfpage:")) {
                        "pdfpage:$chapter"
                    } else {
                        cfi
                    }
                    localJumpRequest = "$chapter|$resolvedCfi"
                    showDock = false
                },
                onAddBookmarkNow = {
                    coroutineScope.launch {
                        if (book.isPdf) {
                            onCreatePdfAnnotation(pdfPage, null)
                        } else {
                            val cfi = currentEpubCfi.ifBlank {
                                "epubcfi(/6/${(epubChapterIndex + 1) * 2 + 4}!/4/2/1:0)"
                            }
                            onCreateEpubBookmark(epubChapterIndex, cfi, currentVisibleSnippet)
                        }
                    }
                },
                onDeleteAnnotation = { id ->
                    coroutineScope.launch { onDeleteAnnotation(id) }
                },
                onSearchInChapter = { query ->
                    searchText = query
                    searchRequest++
                    showDock = false
                },
            )
        }

        // 3-tab Reading Settings Sheet (Text / Page / Theme)
        if (showReadingSettingsSheet) {
            ReadingSettingsSheet(
                settings = settings,
                paper = paper,
                onPaperChange = updatePaper,
                appearanceMode = appearanceMode,
                palette = activePalette,
                onDismiss = { showReadingSettingsSheet = false },
                onUpdateSettings = { updated -> settings = updated },
                onSelectAppearanceMode = { mode ->
                    LibreThemeController.setAppearanceMode(context, mode)
                    when (mode) {
                        LibreAppearanceMode.DARK -> {
                            if (!settings.pageTheme.isDark) {
                                settings = settings.copy(pageTheme = LibrePageTheme.MIDNIGHT)
                            }
                        }
                        LibreAppearanceMode.LIGHT -> {
                            if (settings.pageTheme.isDark) {
                                settings = settings.copy(pageTheme = LibrePageTheme.PARCHMENT)
                            }
                        }
                        else -> Unit
                    }
                },
                onResetDefaults = {
                    updatePaper(PaperSettings())
                    val defaultTheme = if (appearanceMode == LibreAppearanceMode.DARK) {
                        LibrePageTheme.MIDNIGHT
                    } else {
                        LibrePageTheme.PARCHMENT
                    }
                    settings = ReaderTypographySettings(pageTheme = defaultTheme)
                },
            )
        }

        // More Reading Tools Sheet (Zoom controls, Saved places, Highlights, PDF note)
        if (showMoreSheet && book != null) {
            LibreReaderMoreSheet(
                isPdf = book.isPdf,
                zoomScale = zoomScale,
                palette = activePalette,
                onDismiss = { showMoreSheet = false },
                onZoomIn = {
                    targetZoomCommand = clampReaderZoomScale(zoomScale + 0.25f)
                    zoomCommandToken++
                },
                onZoomOut = {
                    targetZoomCommand = clampReaderZoomScale(zoomScale - 0.25f)
                    zoomCommandToken++
                },
                onResetZoom = {
                    targetZoomCommand = 1f
                    zoomCommandToken++
                },
                onOpenBookmarks = {
                    insideBookInitialTab = 1
                    insideBookInitialQuery = ""
                    showInsideBookSheet = true
                },
                onOpenHighlights = {
                    insideBookInitialTab = 2
                    insideBookInitialQuery = ""
                    showInsideBookSheet = true
                },
                onAddPdfNote = {
                    pdfNoteText = ""
                    showPdfNoteDialog = true
                },
                onOpenFullAnnotationsScreen = onAnnotationsClick,
            )
        }

        // Highlight / Note Selection Dialog
        val selection = pendingSelection
        if (selection != null) {
            LibreAnnotateSelectionDialog(
                selection = selection,
                palette = activePalette,
                onDismiss = { pendingSelection = null },
                onSave = { draft ->
                    coroutineScope.launch {
                        runCatching { onCreateAnnotation(selection, draft) }
                        pendingSelection = null
                    }
                },
            )
        }

        // PDF Page Note Dialog
        if (showPdfNoteDialog) {
            AlertDialog(
                onDismissRequest = { showPdfNoteDialog = false },
                containerColor = activePalette.surface,
                title = {
                    Text(
                        text = "Note on page ${pdfPage + 1}",
                        style = LibreTextStyles.Title22.copy(color = activePalette.primaryText),
                    )
                },
                text = {
                    OutlinedTextField(
                        value = pdfNoteText,
                        onValueChange = { pdfNoteText = it },
                        label = { Text("Write a note") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = pdfNoteText.isNotBlank(),
                        onClick = {
                            coroutineScope.launch {
                                runCatching { onCreatePdfAnnotation(pdfPage, pdfNoteText.trim()) }
                                showPdfNoteDialog = false
                            }
                        },
                    ) {
                        Text("Save", color = activePalette.accent)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPdfNoteDialog = false }) {
                        Text("Cancel", color = activePalette.secondaryText)
                    }
                },
            )
        }
    }
}

// ============================================================================
// EPUB Reader Composable & WebView Pagination Engine
// ============================================================================

@Composable
private fun EpubReader(
    book: BookEntity,
    feedback: PageTurnFeedback?,
    initialChapter: Int,
    initialChapterProgress: Float,
    initialCfi: String,
    settings: ReaderTypographySettings,
    palette: LibrePalette,
    hasFloatingOverlay: Boolean,
    searchText: String,
    searchRequest: Int,
    annotationJumpRequest: String,
    onAnnotationJumpHandled: () -> Unit,
    annotationMarks: List<ReaderAnnotationMark>,
    chapterNavigationRequest: Int,
    requestedChapter: Int,
    onChapterNavigationHandled: () -> Unit,
    onChaptersLoaded: (List<String>) -> Unit,
    zoomCommandScale: Float,
    zoomCommandToken: Int,
    onZoomChanged: (Float) -> Unit,
    onCenterTap: () -> Unit,
    onTextSelected: (ReaderTextSelection) -> Unit,
    onProgress: (EpubPosition) -> Unit,
) {
    var error by remember(book.path, book.assetId) { mutableStateOf<String?>(null) }
    var chapters by remember(book.path, book.assetId) {
        mutableStateOf<List<ReaderFileResolver.EpubChapter>?>(null)
    }
    val context = LocalContext.current

    LaunchedEffect(book.path, book.assetId) {
        error = null
        val resolved = withContext(Dispatchers.IO) {
            runCatching {
                ReaderFileResolver.resolveEpubChapters(context, book.path, book.assetId)
            }
        }
        resolved.onSuccess { list ->
            chapters = list
            onChaptersLoaded(list.map { it.title })
        }.onFailure { err ->
            error = err.message ?: "Unable to parse EPUB"
            chapters = emptyList()
        }
    }

    val loadedChapters = chapters
    if (loadedChapters == null && error == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.pageBackground),
        )
        return
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val view = EpubReaderView(
                context = ctx,
                chapters = loadedChapters.orEmpty(),
                onProgress = onProgress,
                initialChapter = initialChapter,
                initialChapterProgress = initialChapterProgress,
                initialCfi = initialCfi,
                onTextSelected = onTextSelected,
                currentSettings = settings,
            )
            EpubPageCurlHost(
                context = ctx,
                reader = view,
                mode = settings.pageTurnStyle,
                onCenterTap = onCenterTap,
                onZoomChanged = onZoomChanged,
            )
        },
        update = { host ->
            host.hasFloatingOverlay = hasFloatingOverlay
            host.feedback = feedback
            host.onCenterTapCallback = onCenterTap
            host.onZoomChangedCallback = onZoomChanged
            host.setThemeColors(
                backgroundArgb = palette.pageBackground.toArgb(),
                paperSurfaceArgb = palette.pageBackground.toArgb(),
            )
            host.applyZoomCommand(zoomCommandScale, zoomCommandToken)

            val loadError = error
            if (loadError != null) {
                host.epubReader.loadData(loadError, "text/plain", "UTF-8")
            } else {
                host.updateSettings(settings)
                host.updateSearch(searchText, searchRequest)
                host.updateAnnotationJump(annotationJumpRequest, onAnnotationJumpHandled)
                host.updateAnnotations(annotationMarks)
                host.updateChapterNavigation(
                    requestedChapter,
                    chapterNavigationRequest,
                    onChapterNavigationHandled,
                )
            }
        },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Shared gesture, pinch-to-zoom (zoom in & zoom out `0.75f..4.0f` + pan + double-tap),
 * and OpenGL ES 2.0 page-curl host for both EPUB and PDF readers.
 */
open class ReaderPageCurlHost(
    context: Context,
    val reader: View,
    initialMode: String,
    private val canTurn: (Int) -> Boolean = { true },
    var onCenterTapCallback: () -> Unit = {},
    var onZoomChangedCallback: (Float) -> Unit = {},
    private val onTurnImmediate: (Int) -> Unit,
) : FrameLayout(context) {

    var hasFloatingOverlay: Boolean = false

    private var curlView = OpenGLPageCurlTextureView(context)
    private var spare: OpenGLPageCurlTextureView? = null
    private var outgoing: CurlTurn? = null
    private var paperSurface = Color.WHITE
    private var previousRate: Float? = null
    private var requestedRate = 0f

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateRefreshRate()
    }

    private fun updateRefreshRate() {
        if (!isAttachedToWindow) return
        val window = context.findActivity()?.window ?: return
        val attrs = window.attributes
        if (turnMode == "Flip" && previousRate == null) {
            val screen = display ?: return
            val mode = screen.mode
            val hz = screen.supportedModes.filter {
                it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight
            }.maxOfOrNull { it.refreshRate } ?: return
            if (hz <= 60f || attrs.preferredDisplayModeId != 0 || attrs.preferredRefreshRate != 0f) return
            previousRate = attrs.preferredRefreshRate
            requestedRate = hz
            attrs.preferredRefreshRate = hz
            window.attributes = attrs
        } else if (turnMode != "Flip") restoreRate()
    }

    private fun restoreRate() {
        val rate = previousRate ?: return
        previousRate = null
        val window = context.findActivity()?.window ?: return
        val attrs = window.attributes
        if (attrs.preferredRefreshRate == requestedRate) {
            attrs.preferredRefreshRate = rate
            window.attributes = attrs
        }
    }

    private var turnMode: String = normalizeMode(initialMode)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val locationInWindow = IntArray(2)
    private var backgroundColorArgb: Int = Color.parseColor("#F7F2E7")

    // Zoom & pan state
    private var zoomScale = 1f
    private var panX = 0f
    private var panY = 0f
    private var lastAppliedZoomToken = 0
    private var zoomAnimator: ValueAnimator? = null
    private var snapshotBitmap: Bitmap? = null
    private var snapshotCanvas: Canvas? = null

    // Single-finger gesture & curl pipeline tracking
    private var downX = 0f
    private var downY = 0f
    private var lastMoveX = 0f
    private var lastMoveY = 0f
    private var followingGesture = false
    private var followX = 0f
    private var followY = 0f
    private var downTimeMs = 0L
    private var multiTouchSeen = false
    private var isPanningZoom = false
    private var isBlockingVerticalScroll = false
    private var isHorizontalSwipe = false
    private var isSlideDragging = false
    private var isInteractiveCurlDragging = false
    private var turn: CurlTurn? = null
    internal var feedback: PageTurnFeedback? = null
    private var motion: TurnMotion? = null
    private var samplingFold = false
    private val sampleTurn = object : Runnable {
        override fun run() {
            val active = motion ?: return
            val position = if (samplingFold) curlView.currentProgress
                else abs(reader.translationX - panX) / width.coerceAtLeast(1)
            active.sample(position, SystemClock.uptimeMillis())
            postOnAnimation(this)
        }
    }

    private fun startFeedback(delta: Int, fold: Boolean = false) {
        val listener = feedback ?: return
        stopFeedback(false)
        motion = TurnMotion(delta, fold, listener, SystemClock.uptimeMillis())
        samplingFold = fold
        if (fold || turnMode == "Slide") postOnAnimation(sampleTurn)
    }

    private fun stopFeedback(completed: Boolean) {
        removeCallbacks(sampleTurn)
        motion?.end(completed)
        motion = null
    }
    private val isCaptureInFlight get() = turn?.phase == CurlTurn.Phase.CAPTURING
    private var fingerX = 0f
    private var lastInteractiveProgress = 0f
    private var dragSpeed = 0f
    private var lastSampleMs = 0L
    private val lowMemory = context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true

    private fun sampleDrag(progress: Float, time: Long) {
        dragSpeed = smoothVelocity(dragSpeed, progress - lastInteractiveProgress, time - lastSampleMs)
        lastSampleMs = time
        lastInteractiveProgress = progress
    }

    private var currentTouchYFraction = 0.58f
    private var activeSlideDelta = 0
    private var lastSlideDx = 0f

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                zoomAnimator?.cancel()
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val prevScale = zoomScale
                val nextScale = clampReaderZoomScale(prevScale * detector.scaleFactor)
                if (abs(nextScale - prevScale) > 0.0005f) {
                    val cx = width / 2f
                    val cy = height / 2f
                    val focusDx = detector.focusX - cx - panX
                    val focusDy = detector.focusY - cy - panY
                    val ratio = nextScale / prevScale
                    zoomScale = nextScale
                    panX -= focusDx * (ratio - 1f)
                    panY -= focusDy * (ratio - 1f)
                    clampPanBounds()
                    applyZoomTransform()
                    onZoomChangedCallback(zoomScale)
                }
                return true
            }
        },
    )

    private val tapDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (curlView.isCurling) return true
                val w = width.coerceAtLeast(1).toFloat()
                val zoomed = zoomScale > 1.04f
                // Edge taps are handled immediately in ACTION_UP when unzoomed & paginated;
                // center 40% zone (or anywhere while zoomed/scrolling) toggles the Reading Dock.
                if (zoomed || turnMode == "Scroll" || e.x in (w * 0.30f)..(w * 0.70f)) {
                    onCenterTapCallback()
                }
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (curlView.isCurling) return true
                val targetScale = if (abs(zoomScale - 1f) > 0.04f) 1f else 2.0f
                val cx = width / 2f
                val cy = height / 2f
                val targetPanX = if (targetScale == 1f) 0f else (cx - e.x) * 0.65f
                val targetPanY = if (targetScale == 1f) 0f else (cy - e.y) * 0.65f
                animateZoomTo(targetScale, targetPanX, targetPanY)
                return true
            }
        },
    )

    init {
        clipChildren = true
        isFocusable = true
        isFocusableInTouchMode = true
        addView(
            reader,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        addView(
            curlView,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
    }

    fun setThemeColors(backgroundArgb: Int, paperSurfaceArgb: Int) {
        backgroundColorArgb = backgroundArgb
        setBackgroundColor(backgroundArgb)
        paperSurface = paperSurfaceArgb
        curlView.setPaperSurfaceColor(paperSurfaceArgb)
        spare?.setPaperSurfaceColor(paperSurfaceArgb)
    }

    fun updateMode(mode: String) {
        if (turnMode == normalizeMode(mode)) return
        turnMode = normalizeMode(mode)
        updateRefreshRate()
    }

    fun applyZoomCommand(targetScale: Float, token: Int) {
        if (token == 0 || token == lastAppliedZoomToken) return
        lastAppliedZoomToken = token
        val clamped = clampReaderZoomScale(targetScale)
        val targetPanX = if (abs(clamped - 1f) < 0.02f) 0f else panX
        val targetPanY = if (abs(clamped - 1f) < 0.02f) 0f else panY
        animateZoomTo(clamped, targetPanX, targetPanY)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && turnMode != "Scroll" && zoomScale <= 1.04f) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_PAGE_DOWN -> {
                    triggerAnimatedTurn(1)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_PAGE_UP -> {
                    triggerAnimatedTurn(-1)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && turn?.canOverlap == true &&
            !hasFloatingOverlay && turnMode == "Flip" && outgoing == null && turn?.hasNext == false
        ) {
            handOffSheet(checkNotNull(turn))
        }
        // A second gesture can span the previous turn's clear callback.
        if (turn != null && !isInteractiveCurlDragging || followingGesture) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    followingGesture = true
                    followX = event.x
                    followY = event.y
                }
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> followingGesture = false
                MotionEvent.ACTION_UP -> {
                    if (followingGesture && zoomScale <= 1.04f && turnMode == "Flip" && !hasFloatingOverlay) {
                        val delta = followUpTurn(event.x, event.x - followX, event.y - followY,
                            width.coerceAtLeast(1).toFloat(), touchSlop.toFloat(), event.eventTime - event.downTime)
                        if (delta != 0) {
                            val active = turn
                            currentTouchYFraction = (event.y / height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            if (active == null) triggerAnimatedTurn(delta)
                            else active.queueNext(delta, curlView.currentProgress, explicitGesture = true)
                        }
                    }
                    followingGesture = false
                }
            }
            return true
        }

        scaleDetector.onTouchEvent(event)
        tapDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastMoveX = event.x
                lastMoveY = event.y
                downTimeMs = SystemClock.uptimeMillis()
                currentTouchYFraction = (event.y / height.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                multiTouchSeen = false
                isPanningZoom = false
                isBlockingVerticalScroll = false
                isHorizontalSwipe = false
                isSlideDragging = false
                isInteractiveCurlDragging = false
                lastInteractiveProgress = 0f
                lastSampleMs = event.eventTime
                dragSpeed = 0f
                activeSlideDelta = 0
                lastSlideDx = 0f
                super.dispatchTouchEvent(event)
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (!multiTouchSeen) {
                    multiTouchSeen = true
                    cancelChildTouch(event)
                }
                if (isInteractiveCurlDragging) {
                    isInteractiveCurlDragging = false
                    releaseCurl(false)
                }
                if (isSlideDragging) {
                    stopFeedback(false)
                    isSlideDragging = false
                    activeSlideDelta = 0
                    reader.animate().translationX(panX).alpha(1f).setDuration(140L).start()
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (multiTouchSeen || event.pointerCount > 1 || scaleDetector.isInProgress) {
                    return true
                }

                val totalDx = event.x - downX
                val totalDy = event.y - downY
                val stepDx = event.x - lastMoveX
                val stepDy = event.y - lastMoveY
                lastMoveX = event.x
                lastMoveY = event.y

                // 1) Panning while zoomed in
                if (zoomScale > 1.03f) {
                    if (!isPanningZoom && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                        isPanningZoom = true
                        cancelChildTouch(event)
                    }
                    if (isPanningZoom) {
                        panX += stepDx
                        panY += stepDy
                        clampPanBounds()
                        applyZoomTransform()
                        return true
                    }
                }

                // 2) In paginated modes (Flip / Slide / Fade) at 1x scale, lock out native browser
                // vertical scrolling cleanly and route horizontal drags directly to page turns.
                if (zoomScale <= 1.03f && turnMode != "Scroll") {
                    if (isBlockingVerticalScroll) {
                        return true
                    }

                    if (isInteractiveCurlDragging) {
                        val w = width.coerceAtLeast(1).toFloat()
                        val signedDrag = if (turn?.delta == 1) (downX - event.x) else (event.x - downX)
                        val effectiveDrag = (signedDrag - touchSlop).coerceAtLeast(0f)
                        val p = (effectiveDrag / (w * 0.80f)).coerceIn(0.003f, 0.985f)
                        fingerX = event.x
                        sampleDrag(p, event.eventTime)
                        currentTouchYFraction = (event.y / height.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        if (turn?.phase == CurlTurn.Phase.DRAGGING) {
                            curlView.updateCurlProgress(p, currentTouchYFraction, fingerX / w)
                        }
                        return true
                    }

                    if (isSlideDragging) {
                        val w = width.coerceAtLeast(1).toFloat()
                        lastSlideDx = totalDx
                        val clamped = totalDx.coerceIn(-w * 0.92f, w * 0.92f)
                        reader.translationX = panX + clamped
                        return true
                    }

                    if (isHorizontalSwipe) {
                        return true
                    }

                    if (abs(totalDx) > touchSlop && abs(totalDx) >= abs(totalDy) * 0.85f) {
                        val delta = if (totalDx < 0f) 1 else -1
                        if (!canTurn(delta)) {
                            isHorizontalSwipe = true
                            cancelChildTouch(event)
                            return true
                        }
                        when (turnMode) {
                            "Flip" -> {
                                cancelChildTouch(event)
                                isInteractiveCurlDragging = true
                                val w = width.coerceAtLeast(1).toFloat()
                                val effectiveDrag = (abs(totalDx) - touchSlop).coerceAtLeast(0f)
                                sampleDrag((effectiveDrag / (w * 0.80f)).coerceIn(0.003f, 0.985f), event.eventTime)
                                currentTouchYFraction = (event.y / height.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                                fingerX = event.x
                                startCurl(delta, interactive = true)
                                return true
                            }
                            "Slide" -> {
                                cancelChildTouch(event)
                                isSlideDragging = true
                                startFeedback(delta)
                                activeSlideDelta = delta
                                lastSlideDx = totalDx
                                reader.translationX = panX + totalDx
                                return true
                            }
                            else -> {
                                cancelChildTouch(event)
                                isHorizontalSwipe = true
                                return true
                            }
                        }
                    }

                    // Block vertical drag so paginated chapters never scroll vertically like a webpage
                    if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx) * 1.15f) {
                        isBlockingVerticalScroll = true
                        cancelChildTouch(event)
                        return true
                    }
                }

                super.dispatchTouchEvent(event)
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val canceled = event.actionMasked == MotionEvent.ACTION_CANCEL
                val w = width.coerceAtLeast(1).toFloat()
                val elapsed = (SystemClock.uptimeMillis() - downTimeMs).coerceAtLeast(1L)
                val dx = event.x - downX
                val dy = event.y - downY

                if (isInteractiveCurlDragging) {
                    isInteractiveCurlDragging = false
                    val flickSpeedPxPerSec = abs(dx) * 1000f / elapsed.toFloat()
                    val shouldComplete = !canceled &&
                        (lastInteractiveProgress >= 0.14f || (lastInteractiveProgress >= 0.03f && flickSpeedPxPerSec > 380f))
                    currentTouchYFraction = (event.y / height.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    sampleDrag(lastInteractiveProgress, event.eventTime)
                    releaseCurl(shouldComplete)
                    return true
                }

                if (isSlideDragging) {
                    isSlideDragging = false
                    val delta = if (lastSlideDx < 0f) 1 else -1
                    activeSlideDelta = 0
                    val flickSpeedPxPerSec = abs(lastSlideDx) * 1000f / elapsed.toFloat()
                    val shouldComplete = !canceled && canTurn(delta) &&
                        (abs(lastSlideDx) >= w * 0.14f || (abs(lastSlideDx) >= touchSlop && flickSpeedPxPerSec > 420f))
                    if (shouldComplete) {
                        val exitOffset = if (delta > 0) -w else w
                        reader.animate()
                            .translationX(panX + exitOffset)
                            .setDuration(140L)
                            .setInterpolator(DecelerateInterpolator())
                            .withEndAction {
                                onTurnImmediate(delta)
                                stopFeedback(true)
                                reader.translationX = panX - exitOffset * 0.35f
                                reader.animate()
                                    .translationX(panX)
                                    .setDuration(150L)
                                    .setInterpolator(DecelerateInterpolator())
                                    .start()
                            }
                            .start()
                    } else {
                        stopFeedback(false)
                        reader.animate()
                            .translationX(panX)
                            .setDuration(140L)
                            .setInterpolator(DecelerateInterpolator())
                            .start()
                    }
                    return true
                }

                if (isHorizontalSwipe) {
                    isHorizontalSwipe = false
                    if (!canceled && zoomScale <= 1.03f && turnMode != "Scroll") {
                        currentTouchYFraction = (event.y / height.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        triggerAnimatedTurn(if (dx < 0f) 1 else -1)
                    }
                    return true
                }

                if (isBlockingVerticalScroll) {
                    isBlockingVerticalScroll = false
                    return true
                }

                if (multiTouchSeen || isPanningZoom) {
                    // Gently snap minor zoom-out near 1.0f cleanly to 1.0f if within 2%
                    if (abs(zoomScale - 1f) < 0.02f && (panX != 0f || panY != 0f)) {
                        animateZoomTo(1f, 0f, 0f)
                    }
                    return true
                }

                // Instant KOReader/Moon+ left (30%) and right (30%) edge-tap page turns (0ms delay)
                if (!canceled &&
                    zoomScale <= 1.04f &&
                    turnMode != "Scroll" &&
                    abs(dx) < touchSlop &&
                    abs(dy) < touchSlop &&
                    elapsed < ViewConfiguration.getLongPressTimeout()
                ) {
                    currentTouchYFraction = (event.y / height.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    when {
                        event.x < w * 0.30f -> {
                            cancelChildTouch(event)
                            triggerAnimatedTurn(-1)
                            return true
                        }
                        event.x > w * 0.70f -> {
                            cancelChildTouch(event)
                            triggerAnimatedTurn(1)
                            return true
                        }
                    }
                }

                super.dispatchTouchEvent(event)
                return true
            }
        }

        return super.dispatchTouchEvent(event)
    }

    // The destination is already live under the committed sheet. Keep its
    // texture above the new page until its own final buffer has cleared.
    private fun handOffSheet(current: CurlTurn) {
        check(current.canOverlap && outgoing == null)
        val old = curlView
        val next = spare ?: OpenGLPageCurlTextureView(context).also {
            it.setPaperSurfaceColor(paperSurface)
            addView(it, 1, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        bringChildToFront(old)
        stopFeedback(true)
        outgoing = current
        spare = old
        curlView = next
        turn = null
    }

    private fun outgoingDone(current: CurlTurn) {
        if (outgoing !== current) return
        outgoing = null
        turn?.let { startBufferedTurn(it) }
    }

    private fun startBufferedTurn(current: CurlTurn) {
        if (turn !== current || outgoing != null || !current.canOverlap || !current.hasNext ||
            !isAttachedToWindow || hasFloatingOverlay || turnMode != "Flip") return
        val delta = current.takeNext() ?: return
        if (!canTurn(delta)) return
        handOffSheet(current)
        startCurl(delta, interactive = false, previous = current)
    }

    private fun startCurl(delta: Int, interactive: Boolean, previous: CurlTurn? = null) {
        val current = CurlTurn(delta, interactive)
        previous?.transferPending(current)
        turn = current
        captureReaderAsync { snapshot ->
            if (turn !== current || !isAttachedToWindow) return@captureReaderAsync
            if (!canTurn(delta)) finishCurl() else dispatchCurl(current, current.captured(), snapshot)
        }
    }

    private fun releaseCurl(complete: Boolean) {
        val current = turn ?: return
        dispatchCurl(current, current.release(complete))
    }

    private fun dispatchCurl(current: CurlTurn, action: CurlTurn.Action, snapshot: Bitmap? = null) {
        if (turn !== current || !isAttachedToWindow) return
        when (action) {
            CurlTurn.Action.NONE -> Unit
            CurlTurn.Action.SHOW -> curlView.showSnapshot(
                checkNotNull(snapshot), current.delta > 0, currentTouchYFraction,
                originX = if (current.interactive) downX / width.coerceAtLeast(1) else if (current.delta > 0) 1f else 0f,
                originY = if (current.interactive) (downY / height.coerceAtLeast(1)).coerceIn(0f, 1f) else currentTouchYFraction,
                presented = {
                    afterPresentation(current) { dispatchCurl(current, current.firstFramePresented()) }
                },
                unavailable = {
                    if (outgoing === current) outgoingDone(current)
                    else dispatchCurl(current, current.unavailable())
                },
            )
            CurlTurn.Action.ADVANCE, CurlTurn.Action.RESTORE -> {
                val restoring = action == CurlTurn.Action.RESTORE
                val ready = {
                    afterPresentation(current) {
                        dispatchCurl(current, if (restoring) current.restored() else current.destinationPresented())
                    }
                }
                if (reader is EpubReaderView) reader.onCurlPageApplied = ready
                onTurnImmediate(if (restoring) -current.delta else current.delta)
                if (reader !is EpubReaderView) ready()
            }
            CurlTurn.Action.DRAG -> {
                startFeedback(current.delta, fold = true)
                curlView.beginDrag(lastInteractiveProgress, currentTouchYFraction, fingerX / width.coerceAtLeast(1))
            }
            CurlTurn.Action.COMPLETE, CurlTurn.Action.CANCEL -> {
                val complete = action == CurlTurn.Action.COMPLETE
                if (complete && motion == null) startFeedback(current.delta, fold = true)
                if (!complete) stopFeedback(false)
                val layer = curlView
                layer.settleInteractiveCurl(complete, !current.interactive, if (current.interactive) dragSpeed else 0f) {
                    if (outgoing === current) {
                        current.settled()
                        layer.clearOverlay {
                            current.cleared()
                            outgoingDone(current)
                        }
                    } else if (turn === current) {
                        stopFeedback(complete)
                        dispatchCurl(current, current.settled())
                    }
                }
                if (complete) startBufferedTurn(current)
            }
            CurlTurn.Action.CLEAR -> curlView.clearOverlay {
                afterPresentation(current) { dispatchCurl(current, current.cleared()) }
            }
            CurlTurn.Action.DIRECT -> {
                startFeedback(current.delta)
                onTurnImmediate(current.delta)
                stopFeedback(true)
                finishCurl()
            }
            CurlTurn.Action.FINISH -> finishCurl()
        }
    }

    private fun finishCurl() {
        stopFeedback(false)
        val previous = turn
        val next = previous?.takeIf { it.phase == CurlTurn.Phase.DONE }?.takeNext()
        turn = null
        if (reader is EpubReaderView) reader.onCurlPageApplied = null
        isInteractiveCurlDragging = false
        if (next != null) postOnAnimation {
            if (isAttachedToWindow && turn == null && turnMode == "Flip" && !hasFloatingOverlay && canTurn(next)) {
                startCurl(next, false, previous)
            }
        }
    }

    // A GL swap only submits a buffer. Wait for the containing window's draw too.
    private fun afterPresentation(current: CurlTurn, done: () -> Unit) {
        if (turn !== current || !isAttachedToWindow) return
        val expected = current.phase
        val committed = Runnable {
            if (turn === current && current.phase == expected && isAttachedToWindow) done()
        }
        viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val active = turn === current && current.phase == expected
                if (active && (expected == CurlTurn.Phase.DESTINATION || expected == CurlTurn.Phase.RESTORING) &&
                    reader is PdfPageView
                ) {
                    if (reader.renderFailed) {
                        viewTreeObserver.removeOnPreDrawListener(this)
                        post { if (turn === current) dispatchCurl(current, current.renderFailed()) }
                        return true
                    }
                    if (!reader.hasCurrentBitmap()) return true
                }
                viewTreeObserver.removeOnPreDrawListener(this)
                if (active) {
                    if (Build.VERSION.SDK_INT >= 29 && isHardwareAccelerated) {
                        viewTreeObserver.registerFrameCommitCallback { post(committed) }
                    } else {
                        postOnAnimation(committed)
                    }
                }
                return true
            }
        })
        postInvalidateOnAnimation()
    }

    private fun triggerAnimatedTurn(delta: Int) {
        if (isCaptureInFlight) return
        if (turn != null) {
            if (canTurn(delta)) turn?.queueNext(delta, curlView.currentProgress)
            return
        }
        if (!canTurn(delta)) return
        when (turnMode) {
            "Flip" -> startCurl(delta, interactive = false)
            "Slide" -> {
                startFeedback(delta)
                val offset = if (delta > 0) -width * 0.22f else width * 0.22f
                reader.animate()
                    .translationX(panX + offset)
                    .alpha(0.35f)
                    .setDuration(110L)
                    .setInterpolator(DecelerateInterpolator())
                    .withEndAction {
                        onTurnImmediate(delta)
                        stopFeedback(true)
                        reader.translationX = panX - offset
                        reader.animate()
                            .translationX(panX)
                            .alpha(1f)
                            .setDuration(140L)
                            .setInterpolator(DecelerateInterpolator())
                            .start()
                    }
                    .start()
            }
            "Fade" -> {
                startFeedback(delta)
                reader.animate()
                    .alpha(0.18f)
                    .setDuration(110L)
                    .withEndAction {
                        onTurnImmediate(delta)
                        stopFeedback(true)
                        reader.animate()
                            .alpha(1f)
                            .setDuration(150L)
                            .start()
                    }
                    .start()
            }
            else -> onTurnImmediate(delta)
        }
    }

    private fun cancelChildTouch(source: MotionEvent) {
        val cancel = MotionEvent.obtain(source)
        cancel.action = MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    private fun clampPanBounds() {
        if (zoomScale <= 1f) {
            panX = 0f
            panY = 0f
            return
        }
        val maxX = (width * (zoomScale - 1f)) / 2f
        val maxY = (height * (zoomScale - 1f)) / 2f
        panX = panX.coerceIn(-maxX, maxX)
        panY = panY.coerceIn(-maxY, maxY)
    }

    private fun applyZoomTransform() {
        reader.pivotX = width / 2f
        reader.pivotY = height / 2f
        reader.scaleX = zoomScale
        reader.scaleY = zoomScale
        reader.translationX = panX
        reader.translationY = panY
    }

    private fun animateZoomTo(targetScale: Float, targetPanX: Float, targetPanY: Float) {
        zoomAnimator?.cancel()
        val startScale = zoomScale
        val startX = panX
        val startY = panY
        zoomAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                zoomScale = startScale + (targetScale - startScale) * f
                panX = startX + (targetPanX - startX) * f
                panY = startY + (targetPanY - startY) * f
                clampPanBounds()
                applyZoomTransform()
                onZoomChangedCallback(zoomScale)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    zoomAnimator = null
                }
            })
            start()
        }
    }

    private fun obtainSnapshotBitmap(): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val captureScale = snapshotScale(w, h, lowMemory)
        val targetW = (w * captureScale).roundToInt().coerceAtLeast(1)
        val targetH = (h * captureScale).roundToInt().coerceAtLeast(1)

        val currentBmp = snapshotBitmap
        return if (currentBmp != null &&
            !currentBmp.isRecycled &&
            currentBmp.width == targetW &&
            currentBmp.height == targetH
        ) {
            currentBmp
        } else {
            val fresh = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            snapshotBitmap = fresh
            snapshotCanvas = Canvas(fresh)
            if (currentBmp != null && currentBmp !== fresh) {
                synchronized(currentBmp) {
                    if (!currentBmp.isRecycled) currentBmp.recycle()
                }
            }
            fresh
        }
    }

    private fun captureReaderSoftware(bitmap: Bitmap): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val canvas = snapshotCanvas ?: Canvas(bitmap).also { snapshotCanvas = it }
        synchronized(bitmap) {
            if (!bitmap.isRecycled) {
                bitmap.eraseColor(backgroundColorArgb)
                val saveCount = canvas.save()
                canvas.scale(bitmap.width.toFloat() / w.toFloat(), bitmap.height.toFloat() / h.toFloat())
                background?.draw(canvas)
                reader.draw(canvas)
                canvas.restoreToCount(saveCount)
            }
        }
        return bitmap
    }

    private val captureRect = Rect()

    private fun captureReaderAsync(onCaptured: (Bitmap) -> Unit) {
        val bitmap = obtainSnapshotBitmap()
        val window = context.findActivity()?.window
        val decorView = window?.decorView
        if (outgoing == null && !hasFloatingOverlay &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            window != null &&
            decorView != null &&
            decorView.isAttachedToWindow &&
            width > 0 &&
            height > 0
        ) {
            getLocationInWindow(locationInWindow)
            val decorW = decorView.width
            val decorH = decorView.height
            val left = locationInWindow[0].coerceIn(0, decorW)
            val top = locationInWindow[1].coerceIn(0, decorH)
            val right = (locationInWindow[0] + width).coerceIn(left, decorW)
            val bottom = (locationInWindow[1] + height).coerceIn(top, decorH)
            val srcRect = captureRect.apply { set(left, top, right, bottom) }
            if (!srcRect.isEmpty) {
                try {
                    PixelCopy.request(
                        window,
                        srcRect,
                        bitmap,
                        { copyResult ->
                            if (!isAttachedToWindow || bitmap !== snapshotBitmap || bitmap.isRecycled) return@request
                            if (copyResult == PixelCopy.SUCCESS) {
                                onCaptured(bitmap)
                            } else {
                                onCaptured(captureReaderSoftware(bitmap))
                            }
                        },
                        mainHandler,
                    )
                    return
                } catch (t: Throwable) {
                    Log.w("ReaderPageCurl", "PixelCopy failed, falling back to Canvas capture", t)
                }
            }
        }
        onCaptured(captureReaderSoftware(bitmap))
    }

    override fun onDetachedFromWindow() {
        restoreRate()
        outgoing = null
        stopFeedback(false)
        mainHandler.removeCallbacksAndMessages(null)
        turn = null
        followingGesture = false
        if (reader is EpubReaderView) reader.onCurlPageApplied = null
        isInteractiveCurlDragging = false
        zoomAnimator?.cancel()
        zoomAnimator = null
        // PixelCopy may still own the target until its callback returns.
        snapshotBitmap = null
        snapshotCanvas = null
        super.onDetachedFromWindow()
    }

    private fun normalizeMode(raw: String): String = when (raw) {
        "Curl", "Flip" -> "Flip"
        "Slide" -> "Slide"
        "Fade" -> "Fade"
        "Scroll" -> "Scroll"
        else -> "Flip"
    }
}

private class EpubPageCurlHost(
    context: Context,
    reader: EpubReaderView,
    mode: String,
    onCenterTap: () -> Unit,
    onZoomChanged: (Float) -> Unit,
) : ReaderPageCurlHost(
    context = context,
    reader = reader,
    initialMode = mode,
    canTurn = { delta -> reader.canTurn(delta) },
    onCenterTapCallback = onCenterTap,
    onZoomChangedCallback = onZoomChanged,
    onTurnImmediate = { delta -> reader.turnImmediate(delta) },
) {
    val epubReader: EpubReaderView = reader

    private var lastSearchRequest = 0
    private var lastAnnotationJumpRequest = ""
    private var lastChapterNavigationRequest = 0
    private var lastAnnotationPayload = ""

    fun updateSettings(settings: ReaderTypographySettings) {
        epubReader.updateSettings(settings)
        updateMode(settings.pageTurnStyle)
    }

    fun updateSearch(query: String, request: Int) {
        if (request == 0 || request == lastSearchRequest) return
        lastSearchRequest = request
        epubReader.search(query)
    }

    fun updateAnnotationJump(request: String, onHandled: () -> Unit) {
        if (request.isBlank() || request == lastAnnotationJumpRequest) return
        val parts = request.split('|', limit = 2)
        val chapter = parts.firstOrNull()?.toIntOrNull() ?: return
        val cfi = parts.getOrNull(1).orEmpty()
        lastAnnotationJumpRequest = request
        if (cfi.startsWith("epubcfi(")) {
            epubReader.jumpToCfi(chapter, cfi, onHandled)
        } else {
            epubReader.navigateToChapter(chapter, onHandled)
        }
    }

    fun updateChapterNavigation(chapter: Int, request: Int, onHandled: () -> Unit) {
        if (request == 0 || request == lastChapterNavigationRequest || chapter < 0) return
        lastChapterNavigationRequest = request
        epubReader.navigateToChapter(chapter, onHandled)
    }

    fun updateAnnotations(annotations: List<ReaderAnnotationMark>) {
        val payload = JSONArray().apply {
            annotations.forEach { mark ->
                put(
                    JSONObject()
                        .put("id", mark.id)
                        .put("cfi", mark.cfiRange)
                        .put("color", mark.color)
                        .put("underline", mark.underline),
                )
            }
        }.toString()
        if (payload == lastAnnotationPayload) return
        lastAnnotationPayload = payload
        epubReader.setAnnotations(payload)
    }
}

/**
 * Paginated & Scrollable EPUB WebView using exact CSS multi-column `translate3d` page strides
 * in CSS pixels so every chapter paginates through 100% of its pages with symmetric screen margins.
 */
private class EpubReaderView(
    context: Context,
    private val chapters: List<ReaderFileResolver.EpubChapter>,
    private val onProgress: (EpubPosition) -> Unit,
    private val initialChapter: Int,
    private val initialChapterProgress: Float,
    private val initialCfi: String,
    private val onTextSelected: (ReaderTextSelection) -> Unit,
    private var currentSettings: ReaderTypographySettings,
) : WebView(context) {

    private var chapterIndex = 0
    private var pageIndex = 0
    private var pageCount = 1
    private var requestedEndOfChapter = false
    private var lastSearchQuery = ""
    private var pendingInitialPage = true
    private var loaded = false
    private var started = false
    private var lastSelectionKey = ""
    private var pendingJumpCfi: String? = null
    private var pendingJumpChapter: Int? = null
    private var pendingJumpCallback: (() -> Unit)? = null
    private var pendingChapterNavigation: Int? = null
    private var pendingChapterCallback: (() -> Unit)? = null
    private var progressRequestId = 0
    private var chapterLoadGeneration = 0
    private val chapterLoadExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val deferredCfiRunnable = Runnable { reportCfiAndSnippetAsync() }
    private var annotationPayload = "[]"
    private var lastAppliedSettings: ReaderTypographySettings? = null

    init {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = true
        settings.allowFileAccessFromFileURLs = true
        settings.allowUniversalAccessFromFileURLs = false
        settings.useWideViewPort = false
        settings.loadWithOverviewMode = false
        settings.textZoom = 100
        setBackgroundColor(parseThemeColor(currentSettings.pageTheme.pageBackgroundHex))
        isHorizontalScrollBarEnabled = false
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER

        addJavascriptInterface(
            object {
                @JavascriptInterface
                fun onPagesRemeasured(newPages: Int) {
                    post {
                        if (!loaded || currentSettings.pageTurnStyle == "Scroll") return@post
                        val safePages = newPages.coerceAtLeast(1)
                        if (safePages != pageCount) {
                            pageCount = safePages
                            pageIndex = pageIndex.coerceIn(0, pageCount - 1)
                            goToCssPage(pageIndex)
                        }
                    }
                }
            },
            "LibreBridge",
        )

        webViewClient = object : WebViewClient() {
            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (request?.isForMainFrame == true) {
                    Log.e("EpubReader", "Chapter load failed: ${error?.description}")
                    showLoadError(error?.description?.toString() ?: "Unable to load this chapter.")
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
            ): Boolean {
                Log.e("EpubReader", "WebView render process stopped")
                showLoadError("The EPUB renderer stopped unexpectedly.")
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                loaded = true
                lastAppliedSettings = currentSettings
                applyLayoutAndMeasurePages { measuredPages ->
                    pageCount = measuredPages
                    if (pendingJumpCfi != null) {
                        pendingInitialPage = false
                        requestedEndOfChapter = false
                        restorePendingJump()
                    } else if (pendingChapterNavigation != null) {
                        pendingInitialPage = false
                        requestedEndOfChapter = false
                        pageIndex = 0
                        pendingChapterNavigation = null
                        goToCssPage(pageIndex)
                        pendingChapterCallback?.invoke()
                        pendingChapterCallback = null
                    } else if (pendingInitialPage) {
                        pendingInitialPage = false
                        requestedEndOfChapter = false
                        restorePageFromCfi(initialCfi) { restoredPage ->
                            pageIndex = (restoredPage ?: restoredEpubPageIndex(initialChapterProgress, pageCount))
                                .coerceIn(0, pageCount - 1)
                            goToCssPage(pageIndex)
                        }
                    } else if (requestedEndOfChapter) {
                        requestedEndOfChapter = false
                        pageIndex = (pageCount - 1).coerceAtLeast(0)
                        goToCssPage(pageIndex)
                    } else {
                        pageIndex = pageIndex.coerceIn(0, pageCount - 1)
                        goToCssPage(pageIndex)
                    }
                    if (lastSearchQuery.isNotBlank()) findAllAsync(lastSearchQuery)
                    evaluateJavascript(renderAnnotationsScript(annotationPayload), null)
                }
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage?): Boolean {
                if (message != null && message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    Log.e("EpubReaderJS", "${message.message()} (line ${message.lineNumber()})")
                }
                return true
            }
        }
    }

    override fun scrollTo(x: Int, y: Int) {
        if (currentSettings.pageTurnStyle != "Scroll") {
            super.scrollTo(0, 0)
        } else {
            super.scrollTo(x, y)
        }
    }

    override fun overScrollBy(
        deltaX: Int,
        deltaY: Int,
        scrollX: Int,
        scrollY: Int,
        scrollRangeX: Int,
        scrollRangeY: Int,
        maxOverScrollX: Int,
        maxOverScrollY: Int,
        isTouchEvent: Boolean,
    ): Boolean {
        if (currentSettings.pageTurnStyle != "Scroll") {
            return false
        }
        return super.overScrollBy(
            deltaX,
            deltaY,
            scrollX,
            scrollY,
            scrollRangeX,
            scrollRangeY,
            maxOverScrollX,
            maxOverScrollY,
            isTouchEvent,
        )
    }

    fun canTurn(delta: Int): Boolean {
        if (!loaded || chapters.isEmpty()) return false
        if (currentSettings.pageTurnStyle == "Scroll") {
            return if (delta > 0) chapterIndex < chapters.lastIndex else chapterIndex > 0
        }
        return when {
            delta > 0 -> pageIndex + 1 < pageCount || chapterIndex < chapters.lastIndex
            delta < 0 -> pageIndex - 1 >= 0 || chapterIndex > 0
            else -> false
        }
    }

    fun turnImmediate(delta: Int) {
        if (!loaded || chapters.isEmpty()) return
        if (currentSettings.pageTurnStyle == "Scroll") {
            if (delta > 0 && chapterIndex < chapters.lastIndex) {
                loadChapter(chapterIndex + 1, endOfChapter = false)
            } else if (delta < 0 && chapterIndex > 0) {
                loadChapter(chapterIndex - 1, endOfChapter = false)
            }
            return
        }
        val next = pageIndex + delta
        when {
            next in 0 until pageCount -> {
                pageIndex = next
                goToCssPage(pageIndex)
            }
            delta > 0 && chapterIndex < chapters.lastIndex -> {
                loadChapter(chapterIndex + 1, endOfChapter = false)
            }
            delta < 0 && chapterIndex > 0 -> {
                loadChapter(chapterIndex - 1, endOfChapter = true)
            }
        }
    }

    fun updateSettings(newSettings: ReaderTypographySettings) {
        if (newSettings == lastAppliedSettings) {
            currentSettings = newSettings
            return
        }
        val previousRatio = if (pageCount <= 1) 0f else pageIndex.toFloat() / (pageCount - 1).toFloat()
        currentSettings = newSettings
        lastAppliedSettings = newSettings
        setBackgroundColor(parseThemeColor(newSettings.pageTheme.pageBackgroundHex))
        if (!loaded) return

        applyLayoutAndMeasurePages { measuredPages ->
            pageCount = measuredPages
            pageIndex = restoredEpubPageIndex(previousRatio, pageCount).coerceIn(0, pageCount - 1)
            goToCssPage(pageIndex)
        }
    }

    private fun parseThemeColor(hex: String): Int =
        runCatching { Color.parseColor(hex) }.getOrElse { Color.parseColor("#F7F2E7") }

    companion object {
        init {
            runCatching { WebView.enableSlowWholeDocumentDraw() }
        }
    }

    fun search(query: String) {
        if (query.isBlank()) {
            clearMatches()
            lastSearchQuery = ""
            return
        }
        clearMatches()
        findAllAsync(query)
        lastSearchQuery = query
    }

    fun setAnnotations(payload: String) {
        annotationPayload = payload
        if (loaded) evaluateJavascript(renderAnnotationsScript(annotationPayload), null)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!started && chapters.isNotEmpty()) {
            started = true
            chapterIndex = (pendingJumpChapter ?: pendingChapterNavigation ?: initialChapter)
                .coerceIn(chapters.indices)
            loadChapter(chapterIndex, endOfChapter = false)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (loaded && w > 0 && h > 0 && (w != ow || h != oh)) {
            val ratio = if (pageCount <= 1) 0f else pageIndex.toFloat() / (pageCount - 1).toFloat()
            post {
                applyLayoutAndMeasurePages { measuredPages ->
                    pageCount = measuredPages
                    pageIndex = restoredEpubPageIndex(ratio, pageCount).coerceIn(0, pageCount - 1)
                    goToCssPage(pageIndex)
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(deferredCfiRunnable)
        ++progressRequestId
        ++chapterLoadGeneration
        chapterLoadExecutor.shutdownNow()
        super.onDetachedFromWindow()
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (loaded && currentSettings.pageTurnStyle == "Scroll" && abs(t - oldt) > 12) {
            reportImmediatePosition()
            scheduleDeferredCfiProbe()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            postDelayed({ captureSelection() }, 140L)
        }
        return super.onTouchEvent(event)
    }

    private fun applyLayoutAndMeasurePages(onMeasured: (Int) -> Unit) {
        val s = currentSettings
        val theme = s.pageTheme
        val isScroll = s.pageTurnStyle == "Scroll"
        val marginPx = s.pageMarginsDp.roundToInt().coerceIn(16, 64)

        val configJson = JSONObject()
            .put("bg", theme.pageBackgroundHex)
            .put("fg", theme.primaryTextHex)
            .put("acc", theme.accentHex)
            .put("fontStack", s.fontChoice.cssStack)
            .put("fontSizePx", s.fontSize.roundToInt())
            .put("fontWeight", if (s.boldText) "600" else "400")
            .put("lineSpacing", s.lineSpacing.toDouble())
            .put("letterSpacingPx", s.letterSpacingPx.toDouble())
            .put("wordSpacingPx", s.wordSpacingPx.toDouble())
            .put("textAlign", if (s.justifyText) "justify" else "left")
            .put("marginPx", marginPx)
            .put("colMode", s.columnsMode)
            .put("isScroll", isScroll)
            .toString()

        val script = """
            (function(cfg) {
              var vw = Math.max(240, window.innerWidth || document.documentElement.clientWidth || 360);
              var vh = Math.max(320, window.innerHeight || document.documentElement.clientHeight || 640);
              var twoCols = (cfg.colMode === 'Two') || (cfg.colMode === 'Auto' && vw >= 620);
              var m = twoCols
                ? Math.min(cfg.marginPx, Math.max(16, Math.floor(vw * 0.07)))
                : Math.min(cfg.marginPx, Math.max(16, Math.floor(vw * 0.18)));
              var topPad = 40;
              var botPad = 38;
              var colCount = twoCols ? 2 : 1;
              var colGap = 2 * m;
              var colWidth = twoCols ? Math.floor((vw - 4 * m) / 2) : (vw - 2 * m);

              var styleId = '__libre_reader_layout';
              var styleEl = document.getElementById(styleId);
              if (!styleEl) {
                styleEl = document.createElement('style');
                styleEl.id = styleId;
                (document.head || document.documentElement).appendChild(styleEl);
              }

              var rules = [
                'html {',
                '  margin: 0 !important;',
                '  padding: 0 !important;',
                '  background: ' + cfg.bg + ' !important;',
                '  color: ' + cfg.fg + ' !important;',
                cfg.isScroll
                  ? '  width: 100% !important; position: static !important; height: auto !important; overflow-x: hidden !important; overflow-y: auto !important; touch-action: pan-y !important;'
                  : '  position: fixed !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; width: ' + vw + 'px !important; height: ' + vh + 'px !important; overflow: hidden !important; touch-action: none !important;',
                '}',
                'body {',
                '  margin: 0 !important;',
                '  box-sizing: border-box !important;',
                '  background: ' + cfg.bg + ' !important;',
                '  color: ' + cfg.fg + ' !important;',
                '  font-family: ' + cfg.fontStack + ' !important;',
                '  font-size: ' + cfg.fontSizePx + 'px !important;',
                '  font-weight: ' + cfg.fontWeight + ' !important;',
                '  line-height: ' + cfg.lineSpacing + ' !important;',
                '  letter-spacing: ' + cfg.letterSpacingPx + 'px !important;',
                '  word-spacing: ' + cfg.wordSpacingPx + 'px !important;',
                '  text-align: ' + cfg.textAlign + ' !important;',
                '  overflow-wrap: break-word !important;',
                '  word-break: normal !important;',
                cfg.isScroll
                  ? ('  width: 100% !important; min-height: 100vh !important; height: auto !important;' +
                     '  padding: ' + topPad + 'px ' + m + 'px ' + (botPad + 24) + 'px ' + m + 'px !important;' +
                     '  column-count: auto !important; column-width: auto !important; transform: none !important;')
                  : ('  width: ' + vw + 'px !important; height: ' + vh + 'px !important; min-height: ' + vh + 'px !important; max-height: ' + vh + 'px !important;' +
                     '  padding: ' + topPad + 'px ' + m + 'px ' + botPad + 'px ' + m + 'px !important;' +
                     '  column-fill: auto !important;' +
                     '  column-count: ' + colCount + ' !important;' +
                     '  column-width: ' + colWidth + 'px !important;' +
                     '  column-gap: ' + colGap + 'px !important;' +
                     '  overflow: visible !important;'),
                '}',
                'body > div, body > section, body > article, body > main { height: auto !important; min-height: 0 !important; max-height: none !important; overflow: visible !important; }',
                'body * { max-width: 100% !important; box-sizing: border-box; color: inherit; }',
                'a { color: ' + cfg.acc + ' !important; text-decoration: none; }',
                'p, li, blockquote, dd { line-height: inherit !important; font-size: inherit !important; }',
                'h1, h2, h3, h4, h5, h6 { color: ' + cfg.fg + ' !important; break-after: avoid; line-height: 1.3 !important; }',
                'img, svg, video, canvas, figure {',
                '  max-width: 100% !important;',
                '  max-height: ' + Math.max(180, vh - topPad - botPad - 24) + 'px !important;',
                '  height: auto !important;',
                '  object-fit: contain !important;',
                '  break-inside: avoid !important;',
                '}',
                'pre, table { overflow-x: auto !important; white-space: pre-wrap !important; }'
              ].join('\n');

              styleEl.textContent = rules;
              window.__librePageWidth = vw;
              window.__libreMarginPx = m;
              window.__libreIsScroll = cfg.isScroll;

              if (!window.__libreTouchLockInstalled) {
                window.__libreTouchLockInstalled = true;
                document.addEventListener('touchmove', function(e) {
                  if (!window.__libreIsScroll && e.cancelable) {
                    e.preventDefault();
                  }
                }, { passive: false });
              }

              if (cfg.isScroll) {
                document.body.style.transform = 'none';
                window.__librePageCount = 1;
                return 1;
              }

              window.scrollTo(0, 0);
              document.body.style.transform = 'translateX(0px)';
              void document.body.offsetHeight;

              function measurePagesNow() {
                var savedTransform = document.body.style.transform;
                document.body.style.transform = 'translateX(0px)';
                var range = document.createRange();
                range.selectNodeContents(document.body);
                var contentRect = range.getBoundingClientRect();
                var bodyRect = document.body.getBoundingClientRect();
                var spanRight = Math.max(
                  document.body.scrollWidth || 0,
                  document.documentElement.scrollWidth || 0,
                  contentRect.right - bodyRect.left
                );
                document.body.style.transform = savedTransform || 'translateX(0px)';
                var edgeTolerance = Math.max(4, Math.floor(m * 0.4));
                return Math.max(1, Math.ceil((spanRight - edgeTolerance) / vw));
              }

              var pages = measurePagesNow();
              window.__librePageCount = pages;

              document.querySelectorAll('img').forEach(function(img) {
                if (!img.complete && !img.__libreHooked) {
                  img.__libreHooked = true;
                  img.addEventListener('load', function() {
                    if (window.__libreIsScroll) return;
                    var updated = measurePagesNow();
                    window.__librePageCount = updated;
                    if (window.LibreBridge && window.LibreBridge.onPagesRemeasured) {
                      window.LibreBridge.onPagesRemeasured(updated);
                    }
                  }, { once: true });
                }
              });

              return pages;
            })($configJson);
        """.trimIndent()

        super.scrollTo(0, 0)
        evaluateJavascript(script) { rawResult ->
            val count = rawResult?.trim('"')?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            onMeasured(count)
        }
    }

    var onCurlPageApplied: (() -> Unit)? = null

    private fun goToCssPage(page: Int) {
        val clampedPage = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        pageIndex = clampedPage
        if (currentSettings.pageTurnStyle == "Scroll") {
            reportImmediatePosition()
            scheduleDeferredCfiProbe()
            val applied = onCurlPageApplied
            onCurlPageApplied = null
            applied?.invoke()
            return
        }
        reportImmediatePosition()
        scrollTo(0, 0)
        val applied = onCurlPageApplied
        onCurlPageApplied = null
        evaluateJavascript(
            """
            (function() {
              var vw = Math.max(1, window.__librePageWidth || window.innerWidth || 360);
              var offset = -(${clampedPage} * vw);
              window.__libreCurrentPage = ${clampedPage};
              if (document.body) {
                document.body.style.transform = 'translateX(' + offset + 'px)';
              }
              return true;
            })();
            """.trimIndent(),
        ) {
            invalidate()
            scheduleDeferredCfiProbe()
            if (applied != null) {
                postVisualStateCallback(0L, object : WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) = applied()
                })
            }
        }
    }

    private fun loadChapter(index: Int, endOfChapter: Boolean) {
        removeCallbacks(deferredCfiRunnable)
        ++progressRequestId
        chapterIndex = index.coerceIn(chapters.indices)
        pageIndex = 0
        requestedEndOfChapter = endOfChapter
        loaded = false
        val generation = ++chapterLoadGeneration
        val chapterFile = chapters[chapterIndex].file
        val initialCss = buildInitialEpubPaginationCss(currentSettings)
        if (chapterLoadExecutor.isShutdown) return
        chapterLoadExecutor.execute {
            val rawHtml = runCatching {
                chapterFile.inputStream().bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrElse {
                "<html><body><h3>Unable to render this chapter</h3><p>${it.message.orEmpty()}</p></body></html>"
            }
            val preparedDocument = prepareEpubChapterHtml(
                rawHtml = rawHtml,
                initialCss = initialCss,
            )
            post {
                if (chapterLoadGeneration != generation || !isAttachedToWindow) return@post
                val baseUrl = chapterFile.parentFile?.toURI()?.toString().orEmpty() + "/"
                loadDataWithBaseURL(baseUrl, preparedDocument, "text/html", "UTF-8", null)
            }
        }
    }

    private fun showLoadError(message: String) {
        loaded = false
        val bg = currentSettings.pageTheme.pageBackgroundHex
        val fg = currentSettings.pageTheme.primaryTextHex
        loadData(
            "<html><body style=\"background:$bg;color:$fg;padding:28px;font-family:sans-serif\">" +
                "<h3>Unable to render this chapter</h3><p>${message.escapeHtml()}</p></body></html>",
            "text/html",
            "UTF-8",
        )
    }

    private fun String.escapeHtml(): String = replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun currentChapterProgress(reportedPage: Int, reportedCount: Int): Float =
        if (currentSettings.pageTurnStyle == "Scroll") {
            val maxScroll = (contentHeight * scale - height).coerceAtLeast(1f)
            (scrollY.toFloat() / maxScroll).coerceIn(0f, 1f)
        } else if (reportedPage >= reportedCount - 1) {
            1f
        } else {
            (reportedPage.toFloat() / (reportedCount - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
        }

    private fun reportImmediatePosition() {
        if (chapters.isEmpty()) return
        val reportedChapterIndex = chapterIndex
        val reportedPage = pageIndex
        val reportedCount = pageCount.coerceAtLeast(1)
        onProgress(
            EpubPosition(
                chapterIndex = reportedChapterIndex,
                chapterProgress = currentChapterProgress(reportedPage, reportedCount),
                chapterCount = chapters.size,
                currentCfi = "",
                pageIndex = reportedPage,
                pageCount = reportedCount,
                visibleSnippet = "",
            ),
        )
    }

    private fun scheduleDeferredCfiProbe() {
        removeCallbacks(deferredCfiRunnable)
        postDelayed(deferredCfiRunnable, 220L)
    }

    private fun reportCfiAndSnippetAsync() {
        if (chapters.isEmpty() || !loaded) return
        val requestId = ++progressRequestId
        val reportedChapterIndex = chapterIndex
        val reportedPage = pageIndex
        val reportedCount = pageCount.coerceAtLeast(1)
        val chapterProgress = currentChapterProgress(reportedPage, reportedCount)

        evaluateJavascript(cfiAndSnippetAtVisibleTextScript()) { encodedJson ->
            if (requestId != progressRequestId) return@evaluateJavascript
            var cfi = ""
            var snippet = ""
            runCatching {
                val decoded = JSONTokener(encodedJson).nextValue() as? String
                if (!decoded.isNullOrBlank()) {
                    val obj = JSONObject(decoded)
                    cfi = obj.optString("cfi").takeIf { it.startsWith("epubcfi(") }.orEmpty()
                    snippet = obj.optString("snippet").trim()
                }
            }
            onProgress(
                EpubPosition(
                    chapterIndex = reportedChapterIndex,
                    chapterProgress = chapterProgress,
                    chapterCount = chapters.size,
                    currentCfi = cfi,
                    pageIndex = reportedPage,
                    pageCount = reportedCount,
                    visibleSnippet = snippet,
                ),
            )
        }
    }

    private fun restorePageFromCfi(cfi: String, onPage: (Int?) -> Unit) {
        if (cfi.isBlank()) {
            onPage(null)
            return
        }
        evaluateJavascript(restorePageFromCfiScript(cfi)) { result ->
            onPage(result?.trim('"')?.toIntOrNull())
        }
    }

    fun jumpToCfi(chapter: Int, cfi: String, onHandled: () -> Unit) {
        if (chapter !in chapters.indices || !cfi.startsWith("epubcfi(")) return
        pendingJumpCfi = cfi
        pendingJumpChapter = chapter
        pendingJumpCallback = onHandled
        if (!started) return
        if (chapter != chapterIndex) {
            loadChapter(chapter, endOfChapter = false)
        } else if (loaded) {
            restorePendingJump()
        }
    }

    fun navigateToChapter(chapter: Int, onHandled: () -> Unit) {
        if (chapter !in chapters.indices) return
        if (!started) {
            pendingChapterNavigation = chapter
            pendingChapterCallback = onHandled
            return
        }
        if (chapter == chapterIndex && loaded) {
            pageIndex = 0
            goToCssPage(pageIndex)
            onHandled()
            return
        }
        pendingChapterNavigation = chapter
        pendingChapterCallback = onHandled
        loadChapter(chapter, endOfChapter = false)
    }

    private fun restorePendingJump() {
        if (!loaded) return
        val cfi = pendingJumpCfi ?: return
        restorePageFromCfi(cfi) { restoredPage ->
            pendingJumpCfi = null
            pendingJumpChapter = null
            pageIndex = (restoredPage ?: pageIndex).coerceIn(0, pageCount - 1)
            goToCssPage(pageIndex)
            pendingJumpCallback?.invoke()
            pendingJumpCallback = null
        }
    }

    private fun captureSelection() {
        val selectedChapter = chapterIndex
        evaluateJavascript(selectionCfiScript()) { result ->
            if (result == null || result == "null") {
                lastSelectionKey = ""
                return@evaluateJavascript
            }
            try {
                val serialized = JSONTokener(result).nextValue() as? String ?: return@evaluateJavascript
                val payload = JSONObject(serialized)
                val start = payload.optString("start")
                val end = payload.optString("end")
                val text = payload.optString("text").trim()
                if (start.isBlank() || end.isBlank() || text.isBlank()) return@evaluateJavascript
                val range = buildEpubCfiRange(start, end) ?: return@evaluateJavascript
                val key = "$start|$end|$text"
                if (key == lastSelectionKey) return@evaluateJavascript
                lastSelectionKey = key
                onTextSelected(
                    ReaderTextSelection(
                        cfiRange = range,
                        cfiStart = start,
                        cfiEnd = end,
                        selectedText = text,
                        chapterIndex = selectedChapter,
                    ),
                )
            } catch (error: JSONException) {
                Log.w("EpubReader", "Could not read selected EPUB text", error)
            }
        }
    }

    private fun cfiAndSnippetAtVisibleTextScript(): String {
        val spineStep = (chapters[chapterIndex].spineIndex + 1) * 2 + 4
        return """
            (function() {
              ${cfiPointFunction(spineStep)}
              var vw = Math.max(120, window.innerWidth || 360);
              var vh = Math.max(200, window.innerHeight || 640);
              var m = Math.max(16, window.__libreMarginPx || 24);
              var foundRange = null;
              var snippet = '';
              if (document.caretRangeFromPoint) {
                var pts = [
                  [m + 20, 56],
                  [m + 48, 88],
                  [vw * 0.38, 120],
                  [vw * 0.50, vh * 0.28]
                ];
                for (var p = 0; p < pts.length; p++) {
                  var r = document.caretRangeFromPoint(pts[p][0], pts[p][1]);
                  if (r && r.startContainer && r.startContainer.nodeType === Node.TEXT_NODE &&
                      r.startContainer.nodeValue && r.startContainer.nodeValue.trim()) {
                    foundRange = r;
                    snippet = r.startContainer.nodeValue.replace(/\s+/g, ' ').trim().slice(0, 110);
                    break;
                  }
                }
              }
              if (!foundRange) {
                var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
                var textNode;
                var visited = 0;
                while (visited < 250 && (textNode = walker.nextNode())) {
                  visited++;
                  if (!textNode.nodeValue || !textNode.nodeValue.trim()) continue;
                  var probe = document.createRange();
                  probe.selectNodeContents(textNode);
                  var rects = probe.getClientRects();
                  for (var i = 0; i < rects.length; i++) {
                    if (rects[i].width > 1 && rects[i].height > 1 &&
                        rects[i].right > 4 && rects[i].left < vw - 4 &&
                        rects[i].bottom > 20 && rects[i].top < vh - 20) {
                      foundRange = document.createRange();
                      foundRange.setStart(textNode, 0);
                      foundRange.collapse(true);
                      snippet = textNode.nodeValue.replace(/\s+/g, ' ').trim().slice(0, 110);
                      break;
                    }
                  }
                  if (foundRange) break;
                }
              }
              var cfi = (foundRange && foundRange.startContainer.nodeType === Node.TEXT_NODE)
                ? cfiPoint(foundRange.startContainer, foundRange.startOffset)
                : '';
              return JSON.stringify({cfi: cfi, snippet: snippet});
            })();
        """.trimIndent()
    }

    private fun selectionCfiScript(): String {
        val spineStep = (chapters[chapterIndex].spineIndex + 1) * 2 + 4
        return """
            (function() {
              ${cfiPointFunction(spineStep)}
              var selection = window.getSelection();
              if (!selection || selection.isCollapsed || !selection.toString().trim()) return null;
              var range = selection.getRangeAt(0);
              var start = cfiPoint(range.startContainer, range.startOffset);
              var end = cfiPoint(range.endContainer, range.endOffset);
              if (!start || !end) return null;
              return JSON.stringify({start: start, end: end, text: selection.toString().trim()});
            })();
        """.trimIndent()
    }

    private fun cfiPointFunction(spineStep: Int): String = """
        function cfiPoint(node, offset) {
          var steps = [];
          while (node && node !== document.documentElement) {
            var parent = node.parentNode;
            if (!parent) return '';
            var precedingElements = 0;
            var precedingTexts = 0;
            for (var sibling = parent.firstChild; sibling && sibling !== node; sibling = sibling.nextSibling) {
              if (sibling.nodeType === Node.ELEMENT_NODE) precedingElements++;
              else if (sibling.nodeType === Node.TEXT_NODE) precedingTexts++;
            }
            if (node.nodeType === Node.TEXT_NODE) {
              steps.unshift(String(precedingElements * 2 + precedingTexts * 2 + 1) + ':' + offset);
            } else if (node.nodeType === Node.ELEMENT_NODE) {
              steps.unshift(String(precedingElements * 2 + precedingTexts * 2 + 2));
            } else return '';
            node = parent;
          }
          return 'epubcfi(/6/$spineStep!/4/' + steps.join('/') + ')';
        }
    """.trimIndent()

    private fun restorePageFromCfiScript(cfi: String): String {
        val safeCfi = JSONObject.quote(cfi)
        return """
            (function() {
              var cfi = $safeCfi;
              var marker = cfi.indexOf('!');
              if (marker < 0) return null;
              var path = cfi.substring(marker + 1).replace(/\)+$/, '');
              var steps = path.split('/').filter(Boolean);
              if (steps[0] !== '4') return null;
              var node = document.documentElement;
              var textOffset = 0;
              for (var i = 1; i < steps.length; i++) {
                var match = steps[i].match(/^(\d+)(?::(\d+))?$/);
                if (!match) return null;
                var step = Number(match[1]);
                var targetIndex = step % 2 === 0 ? step / 2 - 1 : (step - 1) / 2;
                var childIndex = 0;
                var candidate = null;
                var sibling = node.firstChild;
                while (sibling) {
                  if (sibling.nodeType === Node.ELEMENT_NODE || sibling.nodeType === Node.TEXT_NODE) {
                    if (childIndex === targetIndex) {
                      candidate = sibling;
                      break;
                    }
                    childIndex++;
                  }
                  sibling = sibling.nextSibling;
                }
                node = candidate;
                if (!node) return null;
                if (step % 2 === 1) {
                  textOffset = match[2] ? Number(match[2]) : 0;
                }
                if (match[2]) break;
              }
              if (node.nodeType !== Node.TEXT_NODE) return null;
              var range = document.createRange();
              range.setStart(node, Math.min(textOffset, node.length));
              range.collapse(true);
              var rect = range.getBoundingClientRect();
              if (!rect || (!rect.width && !rect.height)) return null;
              var bodyRect = document.body.getBoundingClientRect();
              var vw = Math.max(1, window.__librePageWidth || window.innerWidth || 360);
              return Math.max(0, Math.floor((rect.left - bodyRect.left) / vw));
            })();
        """.trimIndent()
    }

    private fun renderAnnotationsScript(payload: String): String {
        val safePayload = JSONObject.quote(payload)
        return """
            (function() {
              if (!window.CSS || !CSS.highlights || typeof Highlight === 'undefined') return false;
              var items = JSON.parse($safePayload);
              var old = window.__readerHighlightNames || [];
              old.forEach(function(name) { CSS.highlights.delete(name); });
              var styleId = '__reader_highlight_styles';
              var oldStyle = document.getElementById(styleId);
              if (oldStyle) oldStyle.remove();
              var style = document.createElement('style');
              style.id = styleId;
              var rules = [];
              var names = [];
              function point(value) {
                var bang = value.indexOf('!');
                if (bang < 0) return null;
                var path = value.substring(bang + 1).replace(/\)+$/, '');
                var steps = path.split('/').filter(Boolean);
                if (steps.shift() !== '4') return null;
                var node = document.documentElement;
                var offset = 0;
                for (var i = 0; i < steps.length; i++) {
                  var match = steps[i].match(/^(\d+)(?::(\d+))?$/);
                  if (!match) return null;
                  var step = Number(match[1]);
                  var index = step % 2 === 0 ? step / 2 - 1 : (step - 1) / 2;
                  var childIndex = 0;
                  var candidate = null;
                  for (var child = node.firstChild; child; child = child.nextSibling) {
                    if (child.nodeType !== Node.ELEMENT_NODE && child.nodeType !== Node.TEXT_NODE) continue;
                    if (childIndex++ === index) { candidate = child; break; }
                  }
                  if (!candidate) return null;
                  node = candidate;
                  if (match[2]) { offset = Number(match[2]); break; }
                }
                return node.nodeType === Node.TEXT_NODE
                  ? {node: node, offset: Math.min(offset, node.length)}
                  : null;
              }
              items.forEach(function(item, index) {
                var body = item.cfi.substring(8, item.cfi.length - 1);
                var endpoints = body.split(',');
                if (endpoints.length !== 2) return;
                var left = point(endpoints[0]);
                var right = point(endpoints[1]);
                if (!left || !right) return;
                try {
                  var range = document.createRange();
                  range.setStart(left.node, left.offset);
                  range.setEnd(right.node, right.offset);
                  var name = 'reader_annotation_' + index;
                  CSS.highlights.set(name, new Highlight(range));
                  names.push(name);
                  var color = /^#[0-9A-Fa-f]{6}$/.test(item.color) ? item.color : '#EED286';
                  rules.push('::highlight(' + name + '){background-color:' +
                    (item.underline ? 'transparent' : color) +
                    ';text-decoration:' + (item.underline ? 'underline' : 'none') +
                    ';text-decoration-color:' + color + '}');
                } catch (error) {
                  console.warn('Could not render annotation ' + item.id, error);
                }
              });
              style.textContent = rules.join('\n');
              document.head.appendChild(style);
              window.__readerHighlightNames = names;
              return true;
            })();
        """.trimIndent()
    }
}

// ============================================================================
// PDF Reader Composable & Aspect-Preserving Fit-Center High-DPI Page View
// ============================================================================

@Composable
private fun PdfReader(
    book: BookEntity,
    feedback: PageTurnFeedback?,
    initialPage: Int,
    pageTurn: String,
    palette: LibrePalette,
    hasFloatingOverlay: Boolean,
    annotationJumpRequest: String,
    onAnnotationJumpHandled: () -> Unit,
    zoomCommandScale: Float,
    zoomCommandToken: Int,
    onZoomChanged: (Float) -> Unit,
    onCenterTap: () -> Unit,
    onPageChanged: (Int) -> Unit,
) {
    val context = LocalContext.current
    val pageView = remember(book.path) { PdfPageView(context) }
    val host = remember(book.path) {
        ReaderPageCurlHost(
            context = context,
            reader = pageView,
            initialMode = pageTurn,
            canTurn = { delta ->
                val next = pageView.pageIndexValue + delta
                next in 0 until pageView.pageCountValue
            },
            onCenterTapCallback = onCenterTap,
            onZoomChangedCallback = onZoomChanged,
            onTurnImmediate = { delta ->
                val next = pageView.pageIndexValue + delta
                if (next in 0 until pageView.pageCountValue) {
                    pageView.turnTo(next)
                }
            },
        )
    }

    LaunchedEffect(book.path, book.assetId) {
        val resolved = withContext(Dispatchers.IO) {
            runCatching {
                ReaderFileResolver.resolve(context, book.path, book.assetId, "source.pdf")
            }.getOrNull()
        }
        pageView.open(resolved?.absolutePath ?: book.path, initialPage)
    }

    LaunchedEffect(annotationJumpRequest, book.path) {
        if (annotationJumpRequest.isBlank()) return@LaunchedEffect
        val target = annotationJumpRequest.substringAfter('|', "")
            .removePrefix("pdfpage:")
            .toIntOrNull()
            ?: annotationJumpRequest.substringBefore('|').toIntOrNull()
        if (target != null) {
            pageView.turnTo(target)
            onAnnotationJumpHandled()
        }
    }

    DisposableEffect(pageView) {
        onDispose { pageView.close() }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { host },
        update = { view ->
            view.hasFloatingOverlay = hasFloatingOverlay
            view.feedback = feedback
            view.onCenterTapCallback = onCenterTap
            view.onZoomChangedCallback = onZoomChanged
            view.updateMode(pageTurn)
            view.setThemeColors(
                backgroundArgb = palette.pageBackground.toArgb(),
                paperSurfaceArgb = palette.pageBackground.toArgb(),
            )
            view.applyZoomCommand(zoomCommandScale, zoomCommandToken)
            pageView.setPageBackgroundColor(palette.pageBackground.toArgb(), palette.outline.toArgb())
            pageView.onPageChanged = onPageChanged
        },
    )
}

private class PdfPageView(context: Context) : View(context) {
    private val pdfLock = Any()
    private val renderExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private var descriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    @Volatile
    private var pageCountCached = 0
    @Volatile
    private var bitmap: Bitmap? = null
    private var pageIndex = 0
    @Volatile private var renderGeneration = 0
    private var bgColor: Int = Color.parseColor("#F7F2E7")
    private var borderColor: Int = Color.parseColor("#C9CEBF")
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
    }
    private val destRect = RectF()
    // Eviction only drops the cache reference. A posted frame may still own the bitmap.
    private val pageCache = LruCache<String, Bitmap>(3)
    private var pendingJump: Int? = null
    private var displayedPage = -1
    private var displayedKey: String? = null
    var renderFailed = false
        private set

    val pageIndexValue: Int get() = pageIndex
    fun hasCurrentBitmap() = bitmap != null && displayedKey == cacheKey(pageIndex, width, height)

    private fun display(page: Int, w: Int, h: Int, image: Bitmap) {
        displayedPage = page
        displayedKey = cacheKey(page, w, h)
        bitmap = image
        invalidate()
    }

    val pageCountValue: Int get() = pageCountCached
    var onPageChanged: (Int) -> Unit = {}

    fun setPageBackgroundColor(backgroundArgb: Int, outlineArgb: Int) {
        if (bgColor != backgroundArgb || borderColor != outlineArgb) {
            bgColor = backgroundArgb
            borderColor = outlineArgb
            borderPaint.color = outlineArgb
            invalidate()
        }
    }

    fun open(path: String, page: Int) {
        val generation = ++renderGeneration
        if (renderExecutor.isShutdown) return
        renderExecutor.execute {
            val count = try {
                synchronized(pdfLock) {
                    closePdfLocked()
                    val fd = ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)
                    descriptor = fd
                    PdfRenderer(fd).also { renderer = it }.pageCount
                }
            } catch (e: Exception) {
                Log.w("PdfReader", "Unable to open PDF", e)
                0
            }
            post {
                if (generation != renderGeneration) return@post
                if (count <= 0) {
                    android.widget.Toast.makeText(context, "Could not open PDF", android.widget.Toast.LENGTH_SHORT).show()
                    return@post
                }
                // Publish count and chosen page together, after layout and any early jump.
                pageCountCached = count
                val target = pendingJump?.takeIf { it in 0 until count } ?: page.coerceIn(0, count - 1)
                pendingJump = null
                turnTo(target)
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && pageCountCached > 0 && (w != oldw || h != oldh)) {
            requestAsyncPageRender(pageIndex)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(bgColor)
        val bmp = bitmap ?: return
        if (bmp.isRecycled || width <= 0 || height <= 0) return

        val density = resources.displayMetrics.density
        val padH = 12f * density
        val padTop = 36f * density
        val padBottom = 34f * density
        val availW = (width - 2f * padH).coerceAtLeast(1f)
        val availH = (height - padTop - padBottom).coerceAtLeast(1f)

        val scale = min(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val left = padH + (availW - drawW) / 2f
        val top = padTop + (availH - drawH) / 2f
        destRect.set(left, top, left + drawW, top + drawH)

        canvas.drawBitmap(bmp, null, destRect, bitmapPaint)
        borderPaint.color = borderColor
        canvas.drawRect(destRect, borderPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = true

    fun turnTo(next: Int) {
        val count = pageCountCached
        if (count == 0) {
            pendingJump = next
            return
        }
        if (next !in 0 until count) return
        renderFailed = false
        pageIndex = next
        val wHint = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val hHint = height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val cached = pageCache.get(cacheKey(next, wHint, hHint))
        if (cached != null && !cached.isRecycled) {
            ++renderGeneration
            display(next, wHint, hHint, cached)
            onPageChanged(pageIndex)
            prefetchNeighbors(next, wHint, hHint, renderGeneration)
            return
        }
        onPageChanged(pageIndex)
        requestAsyncPageRender(next)
    }

    private fun requestAsyncPageRender(targetPage: Int) {
        renderFailed = false
        val generation = ++renderGeneration
        val wHint = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val hHint = height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        if (renderExecutor.isShutdown) return
        renderExecutor.execute {
            if (generation != renderGeneration) return@execute
            val rendered = synchronized(pdfLock) {
                renderPageLocked(targetPage, wHint, hHint)
            }
            post {
                if (generation != renderGeneration || targetPage != pageIndex) return@post
                if (rendered == null) {
                    renderFailed = true
                    if (displayedPage >= 0) {
                        pageIndex = displayedPage
                        onPageChanged(pageIndex)
                    }
                    android.widget.Toast.makeText(context, "Could not render PDF page", android.widget.Toast.LENGTH_SHORT).show()
                    invalidate()
                    return@post
                }
                display(targetPage, wHint, hHint, rendered)
                prefetchNeighbors(targetPage, wHint, hHint, generation)
            }
        }
    }

    private fun prefetchNeighbors(centerPage: Int, wHint: Int, hHint: Int, generation: Int) {
        if (renderExecutor.isShutdown) return
        val count = pageCountCached
        val neighbors = listOf(centerPage + 1, centerPage - 1).filter { it in 0 until count }
        if (neighbors.isEmpty()) return
        renderExecutor.execute {
            synchronized(pdfLock) {
                for (neighbor in neighbors) {
                    if (generation != renderGeneration || renderer == null) break
                    val key = cacheKey(neighbor, wHint, hHint)
                    val existing = pageCache.get(key)
                    if (existing == null || existing.isRecycled) {
                        renderPageLocked(neighbor, wHint, hHint)
                    }
                }
            }
        }
    }

    private fun cacheKey(page: Int, wHint: Int, hHint: Int): String = "$page:${wHint}x$hHint"

    private fun renderPageLocked(targetPage: Int, viewW: Int, viewH: Int): Bitmap? = try {
        renderPage(targetPage, viewW, viewH)
    } catch (e: Exception) {
        Log.w("PdfReader", "Could not render page $targetPage", e)
        null
    }

    private fun renderPage(targetPage: Int, viewW: Int, viewH: Int): Bitmap? {
        val pdfRenderer = renderer ?: return null
        if (targetPage !in 0 until pdfRenderer.pageCount) return null
        val key = cacheKey(targetPage, viewW, viewH)
        val cached = pageCache.get(key)
        if (cached != null && !cached.isRecycled) return cached

        val page = pdfRenderer.openPage(targetPage)
        return try {
            // Render at crisp display resolution (up to 2400px longest edge for sharp pinch-zoom)
            val baseScale = min(
                viewW.toFloat() / page.width.coerceAtLeast(1),
                viewH.toFloat() / page.height.coerceAtLeast(1),
            ) * 1.6f
            val maxEdgeScale = 2400f / max(page.width, page.height).coerceAtLeast(1)
            val renderScale = min(baseScale.coerceAtLeast(1f), maxEdgeScale)

            val targetW = (page.width * renderScale).roundToInt().coerceAtLeast(1)
            val targetH = (page.height * renderScale).roundToInt().coerceAtLeast(1)

            val fresh = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            fresh.eraseColor(Color.WHITE)
            page.render(fresh, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            pageCache.put(key, fresh)
            fresh
        } finally {
            page.close()
        }
    }

    private fun closePdfLocked() {
        bitmap = null
        pageCache.evictAll()
        pageCountCached = 0
        runCatching { renderer?.close() }
        renderer = null
        runCatching { descriptor?.close() }
        descriptor = null
    }

    fun close() {
        ++renderGeneration
        renderExecutor.shutdownNow()
        synchronized(pdfLock) {
            closePdfLocked()
        }
    }
}
