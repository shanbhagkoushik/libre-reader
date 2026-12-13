package com.reader.app.features.library.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.reader.app.features.library.model.ContentTypeFilter
import com.reader.app.features.library.model.LibraryFilter
import com.reader.app.features.library.model.LibraryFilterState
import com.reader.app.features.library.model.LibrarySortOption
import com.reader.app.features.library.model.LibraryViewMode
import com.reader.app.features.library.model.ReadingStatusFilter
import com.reader.app.features.library.theme.LibraryTypography
import com.reader.app.features.library.theme.getLibraryColors

@Composable
fun FilterChipRow(
    filterState: LibraryFilterState,
    onFilterChange: (LibraryFilter) -> Unit,
    onContentTypeChange: (ContentTypeFilter) -> Unit,
    onReadingStatusChange: (ReadingStatusFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(LibraryFilter.values().toList()) { filter ->
            FilterChip(
                selected = filterState.filter == filter,
                onClick = { onFilterChange(filter) },
                label = {
                    Text(
                        text = filter.displayName,
                        style = LibraryTypography.labelLarge.copy(
                            color = if (filterState.filter == filter) {
                                colors.chipSelectedText
                            } else {
                                colors.chipText
                            }
                        ),
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.chipSelectedBackground,
                    containerColor = colors.chipBackground,
                ),
            )
        }
        items(ContentTypeFilter.values().toList()) { filter ->
            FilterChip(
                selected = filterState.contentTypeFilter == filter,
                onClick = { onContentTypeChange(filter) },
                label = { Text(filter.displayName, style = LibraryTypography.labelLarge) },
            )
        }
        items(ReadingStatusFilter.values().toList()) { status ->
            FilterChip(
                selected = filterState.readingStatusFilter == status,
                onClick = { onReadingStatusChange(status) },
                label = { Text(status.displayName, style = LibraryTypography.labelLarge) },
            )
        }
    }
}

@Composable
fun SearchFilterRow(
    contentTypeFilter: ContentTypeFilter?,
    readingStatusFilter: ReadingStatusFilter?,
    onContentTypeClick: () -> Unit,
    onReadingStatusClick: () -> Unit,
    onClearFilters: () -> Unit,
    hasActiveFilters: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = contentTypeFilter != null,
            onClick = onContentTypeClick,
            label = {
                Text(
                    text = contentTypeFilter?.displayName ?: "Type",
                    style = LibraryTypography.labelLarge,
                )
            },
            trailingIcon = {
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
            },
        )
        FilterChip(
            selected = readingStatusFilter != null,
            onClick = onReadingStatusClick,
            label = {
                Text(
                    text = readingStatusFilter?.displayName ?: "Status",
                    style = LibraryTypography.labelLarge,
                )
            },
            trailingIcon = {
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
            },
        )
        if (hasActiveFilters) {
            FilterChip(
                selected = false,
                onClick = onClearFilters,
                label = {
                    Text(
                        text = "Clear",
                        style = LibraryTypography.labelLarge.copy(color = colors.primary),
                    )
                },
                leadingIcon = {
                    Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )
        }
    }
}

@Composable
fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    androidx.compose.material3.FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        label = {
            Text(
                text = label,
                style = LibraryTypography.labelLarge.copy(
                    color = if (selected) colors.chipSelectedText else colors.chipText
                ),
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.chipSelectedBackground,
            containerColor = colors.chipBackground,
        ),
    )
}

@Composable
fun SortMenu(
    currentSort: LibrarySortOption,
    onSortChange: (LibrarySortOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = getLibraryColors()
    Box(modifier = modifier) {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Filled.Sort,
                contentDescription = "Sort",
                tint = colors.onSurface,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            LibrarySortOption.values().forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.displayName,
                            style = LibraryTypography.bodyMedium.copy(
                                color = if (option == currentSort) colors.primary else colors.onSurface
                            ),
                        )
                    },
                    onClick = {
                        expanded = false
                        onSortChange(option)
                    },
                )
            }
        }
    }
}

@Composable
fun ViewModeToggle(
    currentMode: LibraryViewMode,
    onModeChange: (LibraryViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onModeChange(LibraryViewMode.GRID) }) {
            Icon(
                imageVector = Icons.Filled.GridView,
                contentDescription = "Grid",
                tint = if (currentMode == LibraryViewMode.GRID) colors.primary else colors.onSurfaceVariant,
            )
        }
        IconButton(onClick = { onModeChange(LibraryViewMode.LIST) }) {
            Icon(
                imageVector = Icons.Filled.ViewList,
                contentDescription = "List",
                tint = if (currentMode == LibraryViewMode.LIST) colors.primary else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSearchClick: (() -> Unit)? = null,
) {
    val colors = getLibraryColors()
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        singleLine = true,
        placeholder = {
            Text(
                text = "Search books, authors, series",
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
            )
        },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = "Clear")
                }
            } else if (onSearchClick != null) {
                IconButton(onClick = onSearchClick) {
                    Icon(Icons.Filled.Search, contentDescription = "Search")
                }
            }
        },
    )
}
