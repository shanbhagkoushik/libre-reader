package com.reader.app.features.library.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reader.app.features.library.model.BookDetailUiState
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.model.CollectionDisplayModel
import com.reader.app.features.library.theme.LibraryTypography
import com.reader.app.features.library.theme.getLibraryColors
import com.reader.app.features.library.ui.components.BookCover
import com.reader.app.features.library.ui.components.RatingStars
import com.reader.app.features.library.ui.components.ReadingProgressBar
import com.reader.app.features.library.viewmodel.BookDetailViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailScreen(
    assetId: String,
    viewModel: BookDetailViewModel = viewModel(),
    onClose: () -> Unit,
    onRead: () -> Unit,
    onManageCollections: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(assetId) {
        viewModel.loadBook(assetId)
    }

    DisposableEffect(assetId, lifecycleOwner) {
        var firstResume = true
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (firstResume) firstResume = false else viewModel.loadBook(assetId)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    when (val state = uiState) {
        is BookDetailUiState.Loading -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        is BookDetailUiState.Error -> {
            BookDetailErrorState(
                message = state.message,
                onClose = onClose,
                modifier = modifier,
            )
        }
        BookDetailUiState.NotFound -> {
            BookDetailNotFound(onClose = onClose, modifier = modifier)
        }
        is BookDetailUiState.Success -> {
            BookDetailContent(
                state = state,
                onRead = onRead,
                onManageCollections = onManageCollections,
                onClose = onClose,
                onRate = { rating -> scope.launch { viewModel.updateRating(rating) } },
                onAddBookToCollection = { collectionId ->
                    scope.launch { viewModel.addToCollection(collectionId) }
                },
                onRemoveBookFromCollection = { collectionId ->
                    scope.launch { viewModel.removeFromCollection(collectionId) }
                },
                modifier = modifier,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailContent(
    state: BookDetailUiState.Success,
    onRead: () -> Unit,
    onManageCollections: () -> Unit,
    onClose: () -> Unit,
    onRate: (Int) -> Unit,
    onAddBookToCollection: (String) -> Unit,
    onRemoveBookFromCollection: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    val book = state.book
    var showCollectionDialog by androidx.compose.runtime.remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Book Details",
                        style = LibraryTypography.titleLarge.copy(color = colors.onSurface),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.onSurface,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceElevated),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    BookCover(
                        model = book,
                        modifier = Modifier.width(120.dp),
                        showProgressBadge = false,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = book.book.title,
                            style = LibraryTypography.headlineSmall.copy(color = colors.onSurface),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = book.book.author.ifBlank { "Unknown author" },
                            style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
                        )
                        Text(
                            text = book.contentTypeLabel,
                            style = LibraryTypography.labelMedium.copy(color = colors.primary),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        RatingStars(
                            rating = book.book.rating,
                            interactive = true,
                            onRatingChange = { rating -> onRate(rating) },
                            size = 22.dp,
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onRead, modifier = Modifier.weight(1f)) {
                        Text("Read")
                    }
                    OutlinedButton(
                        onClick = { showCollectionDialog = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Add to Collection")
                    }
                }
            }

            if (book.hasProgress) {
                item {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Reading progress",
                                style = LibraryTypography.titleSmall.copy(color = colors.onSurface),
                            )
                            Text(
                                text = book.formattedProgress,
                                style = LibraryTypography.labelMedium.copy(color = colors.primary),
                            )
                        }
                        ReadingProgressBar(
                            progress = book.displayProgress,
                            color = colors.progressFill,
                            trackColor = colors.progressBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            height = 6.dp,
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MetadataRow("Original format", book.contentTypeLabel)
                        MetadataRow("Pages", book.book.pageCount.toString())
                        if (book.book.genre.isNotBlank()) MetadataRow("Genre", book.book.genre)
                        if (book.book.seriesId.isNotBlank()) {
                            MetadataRow(
                                "Series",
                                book.book.sequenceDisplayName.ifBlank { book.book.seriesId },
                            )
                        }
                        if (book.readingTimeDisplay.isNotBlank()) {
                            MetadataRow("Reading time", book.readingTimeDisplay)
                        }
                        if (book.collectionNames.isNotEmpty()) {
                            MetadataRow("Collections", book.collectionNames.joinToString(", "))
                        }
                    }
                }
            }

            if (state.collections.isNotEmpty()) {
                item {
                    Text(
                        text = "Collections",
                        style = LibraryTypography.titleMedium.copy(color = colors.onSurface),
                    )
                }
                items(state.collections, key = { it.collection.collectionId }) { collection ->
                    CollectionRow(
                        collection = collection,
                        isMember = collection.collection.collectionId in state.collectionIds,
                        onClick = {
                            val collectionId = collection.collection.collectionId
                            if (collectionId in state.collectionIds) {
                                onRemoveBookFromCollection(collectionId)
                            } else {
                                onAddBookToCollection(collectionId)
                            }
                        },
                    )
                }
            }

            val series = state.series
            if (series != null) {
                item {
                    Text(
                        text = "More in ${series.seriesName}",
                        style = LibraryTypography.titleMedium.copy(color = colors.onSurface),
                    )
                }
                items(
                    series.sortedBooks.filter { it.book.assetId != book.book.assetId },
                    key = { it.book.assetId },
                ) { seriesBook ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BookCover(
                            model = seriesBook,
                            modifier = Modifier.width(40.dp),
                            showContentTypeBadge = false,
                            showProgressBadge = false,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = seriesBook.book.title,
                                style = LibraryTypography.bodyMedium.copy(color = colors.onSurface),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = seriesBook.book.sequenceDisplayName,
                                style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
                            )
                        }
                    }

                }
            }
        }
    }

    if (showCollectionDialog) {
        AlertDialog(
            onDismissRequest = { showCollectionDialog = false },
            title = { Text("Add to Collection") },
            text = {
                if (state.collections.isEmpty()) {
                    Text("No user collections yet. Create one to organize this book.")
                } else {
                    LazyColumn {
                        items(state.collections, key = { it.collection.collectionId }) { collection ->
                            val collectionId = collection.collection.collectionId
                            TextButton(
                                onClick = {
                                    if (collectionId in state.collectionIds) {
                                        onRemoveBookFromCollection(collectionId)
                                    } else {
                                        onAddBookToCollection(collectionId)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    "${collection.collection.name} · " +
                                        if (collectionId in state.collectionIds) "Remove" else "Add",
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (state.collections.isEmpty()) {
                    TextButton(
                        onClick = {
                            showCollectionDialog = false
                            onManageCollections()
                        },
                    ) { Text("Manage Collections") }
                } else {
                    TextButton(onClick = { showCollectionDialog = false }) { Text("Done") }
                }
            },
        )
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    val colors = getLibraryColors()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
        )
        Text(
            text = value,
            style = LibraryTypography.bodySmall.copy(color = colors.onSurface),
        )
    }
}

@Composable
private fun CollectionRow(
    collection: CollectionDisplayModel,
    isMember: Boolean,
    onClick: () -> Unit,
) {
    val colors = getLibraryColors()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = collection.collection.name,
                    style = LibraryTypography.titleSmall.copy(color = colors.onSurface),
                )
                Text(
                    text = "${collection.bookCount} books",
                    style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
                )
            }
            OutlinedButton(onClick = onClick) { Text(if (isMember) "Remove" else "Add") }
        }
    }
}

@Composable
fun BookDetailErrorState(
    message: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                style = LibraryTypography.bodyMedium.copy(color = colors.error),
            )
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier.padding(top = 12.dp),
            ) {
                Text("Go back")
            }
        }
    }
}

@Composable
fun BookDetailNotFound(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Book not found",
                style = LibraryTypography.titleMedium.copy(color = colors.onSurface),
            )
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier.padding(top = 12.dp),
            ) {
                Text("Go back")
            }
        }
    }
}
