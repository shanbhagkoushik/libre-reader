package com.reader.app.features.library.ui.screen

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reader.app.features.library.data.CollectionAction
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.model.CollectionDisplayModel
import com.reader.app.features.library.model.CollectionUiState
import com.reader.app.features.library.ui.components.BookListItem
import com.reader.app.features.library.viewmodel.CollectionViewModel
import com.reader.app.features.library.viewmodel.LibraryViewModel
import com.reader.app.ui.R
import com.reader.app.ui.components.LibreBookCoverArtwork
import com.reader.app.ui.components.LibreBottomNavigation
import com.reader.app.ui.components.LibreIconButton
import com.reader.app.ui.components.LibreNavTab
import com.reader.app.ui.components.LibreSheetHeader
import com.reader.app.ui.theme.LibreDesignTokens
import com.reader.app.ui.theme.LibrePalette
import com.reader.app.ui.theme.LibreTextStyles
import com.reader.app.ui.theme.LocalLibrePalette
import kotlinx.coroutines.launch

/**
 * Collections management screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionScreen(
    viewModel: CollectionViewModel = viewModel(),
    onCollectionClick: (String) -> Unit,
    onCreateCollection: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onReadBook: ((String) -> Unit)? = null,
    onSelectTab: ((LibreNavTab) -> Unit)? = null,
) {
    val palette = LocalLibrePalette.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryViewModel: LibraryViewModel = hiltViewModel()
    val allBooks by libraryViewModel.allBooks.collectAsStateWithLifecycle()

    var showCreateDialog by remember { mutableStateOf(false) }
    var activeCollection by remember { mutableStateOf<CollectionDisplayModel?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.pageBackground,
        bottomBar = {
            if (onSelectTab != null) {
                LibreBottomNavigation(
                    selectedTab = LibreNavTab.COLLECTIONS,
                    onSelectTab = onSelectTab,
                    palette = palette,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.pageBackground)
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Collections",
                        style = LibreTextStyles.Headline30.copy(color = palette.primaryText),
                    )
                    Text(
                        text = "Little worlds, neatly gathered.",
                        style = LibreTextStyles.Label14.copy(color = palette.secondaryText),
                    )
                }

                LibreIconButton(
                    iconRes = R.drawable.ic_libre_plus,
                    contentDescription = "New collection",
                    onClick = {
                        onCreateCollection()
                        showCreateDialog = true
                    },
                    containerColor = palette.container,
                    iconTint = palette.primaryText,
                )
            }

            when (val state = uiState) {
                CollectionUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent)
                    }
                }
                is CollectionUiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = state.message,
                            style = LibreTextStyles.Body16.copy(color = palette.accent),
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
                is CollectionUiState.Success -> {
                    val combinedCollections = remember(
                        state.collections,
                        state.smartCollections,
                        state.systemCollections,
                    ) {
                        buildList {
                            addAll(state.collections)
                            addAll(state.smartCollections)
                            addAll(state.systemCollections.filter { it.bookCount > 0 || state.collections.isEmpty() })
                        }
                    }

                    if (combinedCollections.isEmpty()) {
                        EmptyCollectionsState(
                            palette = palette,
                            onCreateClick = { showCreateDialog = true },
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 24.dp,
                                end = 24.dp,
                                top = 4.dp,
                                bottom = 28.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            itemsIndexed(
                                items = combinedCollections,
                                key = { _, item -> item.collection.collectionId },
                            ) { index, collection ->
                                val cardColor =
                                    palette.collectionSurfaces[index % palette.collectionSurfaces.size]
                                LibreCollectionCard(
                                    collection = collection,
                                    surfaceColor = cardColor,
                                    palette = palette,
                                    onClick = { activeCollection = collection },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateCollectionDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name ->
                scope.launch {
                    viewModel.createCollection(CollectionAction(name = name))
                }
                showCreateDialog = false
            },
        )
    }

    val selected = activeCollection
    if (selected != null) {
        val refreshed = (uiState as? CollectionUiState.Success)?.let { s ->
            (s.collections + s.smartCollections + s.systemCollections)
                .firstOrNull { it.collection.collectionId == selected.collection.collectionId }
        } ?: selected

        CollectionDetailBottomSheet(
            collection = refreshed,
            allBooks = allBooks,
            palette = palette,
            onDismiss = { activeCollection = null },
            onOpenBook = { assetId ->
                activeCollection = null
                onReadBook?.invoke(assetId)
            },
            onToggleBookMembership = { assetId, isMember ->
                scope.launch {
                    if (isMember) {
                        viewModel.removeBookFromCollection(refreshed.collection.collectionId, assetId)
                    } else {
                        viewModel.addBookToCollection(refreshed.collection.collectionId, assetId)
                    }
                }
            },
            onDeleteCollection = if (refreshed.isUserCollection) {
                {
                    scope.launch {
                        viewModel.deleteCollection(refreshed.collection.collectionId)
                    }
                    activeCollection = null
                }
            } else {
                null
            },
        )
    }
}

@Composable
private fun LibreCollectionCard(
    collection: CollectionDisplayModel,
    surfaceColor: Color,
    palette: LibrePalette,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(178.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(surfaceColor)
            .clickable(onClick = onClick)
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = collection.collection.name,
                    style = LibreTextStyles.Title22.copy(color = palette.primaryText),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${collection.bookCount} ${if (collection.bookCount == 1) "book" else "books"}",
                    style = LibreTextStyles.Label14.copy(color = palette.secondaryText),
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_libre_arrow),
                contentDescription = null,
                tint = palette.primaryText,
                modifier = Modifier.size(24.dp),
            )
        }

        if (collection.recentBooks.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                collection.recentBooks.take(4).forEach { book ->
                    LibreBookCoverArtwork(
                        title = book.book.title,
                        author = book.book.author,
                        seed = book.book.assetId,
                        coverPath = book.book.coverUrl,
                        cornerRadius = 8.dp,
                        compactMini = true,
                        palette = palette,
                        modifier = Modifier.size(64.dp),
                    )
                }
            }
        } else {
            Text(
                text = "Tap to gather books into this shelf",
                style = LibreTextStyles.Caption12.copy(
                    color = palette.secondaryText,
                    fontStyle = FontStyle.Italic,
                ),
            )
        }
    }
}

@Composable
private fun EmptyCollectionsState(
    palette: LibrePalette,
    onCreateClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Gather a small shelf.",
            style = LibreTextStyles.SheetTitle26.copy(color = palette.primaryText),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Group quiet reads, travel companions, or weekend favorites.",
            style = LibreTextStyles.Body16.copy(color = palette.secondaryText),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(
            modifier = Modifier
                .height(52.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.accent)
                .clickable(onClick = onCreateClick)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_libre_plus),
                contentDescription = null,
                tint = palette.onAccent,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = "New collection",
                style = LibreTextStyles.Label16Medium.copy(color = palette.onAccent),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CollectionDetailBottomSheet(
    collection: CollectionDisplayModel,
    allBooks: List<BookDisplayModel>,
    palette: LibrePalette,
    onDismiss: () -> Unit,
    onOpenBook: (String) -> Unit,
    onToggleBookMembership: (String, Boolean) -> Unit,
    onDeleteCollection: (() -> Unit)?,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val memberIds = remember(collection.recentBooks, allBooks, collection.collection.name) {
        buildSet {
            collection.recentBooks.forEach { add(it.book.assetId) }
            allBooks.filter { collection.collection.name in it.collectionNames }
                .forEach { add(it.book.assetId) }
        }
    }
    val memberBooks = remember(allBooks, collection.recentBooks, memberIds) {
        if (collection.isSystemCollection) {
            collection.recentBooks.ifEmpty { allBooks }
        } else {
            allBooks.filter { it.book.assetId in memberIds }.ifEmpty { collection.recentBooks }
        }
    }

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
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            LibreSheetHeader(
                title = collection.collection.name,
                onClose = onDismiss,
                closeContainerColor = palette.surface,
                palette = palette,
            )

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (memberBooks.isNotEmpty()) {
                    items(memberBooks, key = { "member_${it.book.assetId}" }) { book ->
                        BookListItem(
                            model = book,
                            onClick = { onOpenBook(book.book.assetId) },
                        )
                    }
                } else {
                    item {
                        Text(
                            text = "No books in this collection yet.",
                            style = LibreTextStyles.Label14.copy(color = palette.secondaryText),
                        )
                    }
                }

                if (collection.isUserCollection && allBooks.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "MANAGE BOOKS",
                            style = LibreTextStyles.Eyebrow.copy(color = palette.secondaryText),
                        )
                    }
                    items(allBooks, key = { "toggle_${it.book.assetId}" }) { book ->
                        val isMember = book.book.assetId in memberIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isMember) palette.container else palette.surface)
                                .clickable { onToggleBookMembership(book.book.assetId, isMember) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = book.book.title,
                                    style = LibreTextStyles.Label14Medium.copy(color = palette.primaryText),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = book.book.author.ifBlank { book.contentTypeLabel },
                                    style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = if (isMember) "Added" else "Add",
                                style = LibreTextStyles.Caption12Medium.copy(
                                    color = if (isMember) palette.accent else palette.primaryText
                                ),
                            )
                        }
                    }
                }

                if (onDeleteCollection != null) {
                    item {
                        TextButton(
                            onClick = onDeleteCollection,
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            Text(
                                text = "Delete collection",
                                style = LibreTextStyles.Label14Medium.copy(color = palette.accent),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreateCollectionDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
    initialName: String = "",
) {
    var name by remember { mutableStateOf(initialName) }
    val palette = LocalLibrePalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = {
            Text(
                text = "New collection",
                style = LibreTextStyles.Title22.copy(color = palette.primaryText),
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Collection name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                enabled = name.isNotBlank(),
            ) {
                Text("Create", color = palette.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.secondaryText)
            }
        },
    )
}
