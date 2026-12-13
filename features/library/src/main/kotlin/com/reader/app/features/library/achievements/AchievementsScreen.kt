package com.reader.app.features.library.achievements

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reader.app.features.library.theme.LibraryTypography
import com.reader.app.features.library.theme.getLibraryColors
import com.reader.app.readingprogress.achievements.AchievementManager
import com.reader.app.readingprogress.model.Achievement
import com.reader.app.readingprogress.model.AchievementTier
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AchievementsScreen(
    viewModel: AchievementsViewModel = viewModel(),
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(AchievementFilter.ALL) }

    Scaffold(
        modifier = modifier,
        topBar = {
            AchievementsTopAppBar(
                onBackClick = onBackClick,
                totalAchievements = viewModel.totalCount,
                unlockedCount = viewModel.unlockedCount,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            AchievementFilterTabs(
                currentFilter = filter,
                onFilterChange = { filter = it },
            )

            when (val state = uiState) {
                is AchievementsUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is AchievementsUiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = state.message,
                            style = LibraryTypography.bodyMedium.copy(color = getLibraryColors().error),
                        )
                    }
                }
                is AchievementsUiState.Success -> {
                    AchievementStatsSummary(
                        total = state.achievements.size,
                        unlocked = state.achievements.count { it.isUnlocked },
                        completionPercent = if (state.achievements.isEmpty()) 0 else {
                            state.achievements.count { it.isUnlocked } * 100 / state.achievements.size
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )

                    val filtered = state.achievements.filter { achievement ->
                        when (filter) {
                            AchievementFilter.ALL -> true
                            AchievementFilter.UNLOCKED -> achievement.isUnlocked
                            AchievementFilter.LOCKED -> !achievement.isUnlocked
                            AchievementFilter.BRONZE -> achievement.tier == AchievementTier.BRONZE
                            AchievementFilter.SILVER -> achievement.tier == AchievementTier.SILVER
                            AchievementFilter.GOLD -> achievement.tier == AchievementTier.GOLD
                            AchievementFilter.PLATINUM -> achievement.tier == AchievementTier.PLATINUM
                        }
                    }

                    if (filtered.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No achievements in this category",
                                style = LibraryTypography.bodyMedium.copy(
                                    color = getLibraryColors().onSurfaceVariant
                                ),
                            )
                        }
                    } else {
                        AchievementsGrid(
                            achievements = filtered,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AchievementsTopAppBar(
    onBackClick: () -> Unit,
    totalAchievements: Int,
    unlockedCount: Int,
) {
    val colors = getLibraryColors()
    TopAppBar(
        title = {
            Text(
                text = "Achievements",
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
        actions = {
            Text(
                text = "$unlockedCount / $totalAchievements",
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
                modifier = Modifier.padding(end = 16.dp),
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceElevated),
    )
}

@Composable
fun AchievementFilterTabs(
    currentFilter: AchievementFilter,
    onFilterChange: (AchievementFilter) -> Unit,
) {
    val colors = getLibraryColors()
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(AchievementFilter.values().toList()) { filter ->
            FilterChip(
                selected = filter == currentFilter,
                onClick = { onFilterChange(filter) },
                label = {
                    Text(
                        text = filter.displayName,
                        style = LibraryTypography.labelLarge.copy(
                            color = if (filter == currentFilter) {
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
    }
}

@Composable
fun AchievementStatsSummary(
    total: Int,
    unlocked: Int,
    completionPercent: Int,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Progress",
                style = LibraryTypography.labelMedium.copy(color = colors.onSurfaceVariant),
            )
            Text(
                text = "$completionPercent% Complete",
                style = LibraryTypography.headlineSmall.copy(color = colors.onSurface),
            )
            Text(
                text = "$unlocked of $total achievements unlocked",
                style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
            )
        }
    }
}

@Composable
fun AchievementsGrid(
    achievements: List<Achievement>,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(achievements, key = { it.id }) { achievement ->
            AchievementCard(achievement)
        }
    }
}

@Composable
fun AchievementCard(achievement: Achievement) {
    val colors = getLibraryColors()
    val tierColor = Color(achievement.tier.color)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (achievement.isUnlocked) 1f else 0.6f),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(tierColor.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (achievement.isUnlocked) {
                            Icons.Filled.EmojiEvents
                        } else {
                            Icons.Filled.Lock
                        },
                        contentDescription = null,
                        tint = tierColor,
                    )
                }
                if (achievement.isUnlocked) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Unlocked",
                        tint = colors.secondary,
                    )
                }
            }
            Text(
                text = achievement.name,
                style = LibraryTypography.titleSmall.copy(color = colors.onSurface),
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = achievement.description,
                style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = achievement.tier.displayName,
                style = LibraryTypography.labelSmall.copy(color = tierColor),
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                text = "${achievement.criteria.current} / ${achievement.criteria.target}",
                style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
            )
        }
    }
}

enum class AchievementFilter(val displayName: String) {
    ALL("All"),
    UNLOCKED("Unlocked"),
    LOCKED("Locked"),
    BRONZE("Bronze"),
    SILVER("Silver"),
    GOLD("Gold"),
    PLATINUM("Platinum"),
}

sealed interface AchievementsUiState {
    object Loading : AchievementsUiState
    data class Error(val message: String) : AchievementsUiState
    data class Success(val achievements: List<Achievement>) : AchievementsUiState
}

@HiltViewModel
class AchievementsViewModel @Inject constructor(
    private val achievementManager: AchievementManager,
) : androidx.lifecycle.ViewModel() {

    private val _uiState = MutableStateFlow<AchievementsUiState>(AchievementsUiState.Loading)
    val uiState: StateFlow<AchievementsUiState> = _uiState

    var totalCount: Int = 0
        private set
    var unlockedCount: Int = 0
        private set
    var completionPercent: Int = 0
        private set

    init {
        loadAchievements()
    }

    private fun loadAchievements() {
        viewModelScope.launch {
            _uiState.value = AchievementsUiState.Loading
            try {
                val achievements = achievementManager.getAllAchievementsWithProgress()
                totalCount = achievements.size
                unlockedCount = achievements.count { it.isUnlocked }
                completionPercent = if (totalCount > 0) unlockedCount * 100 / totalCount else 0
                _uiState.value = AchievementsUiState.Success(achievements)
            } catch (e: Exception) {
                _uiState.value = AchievementsUiState.Error(e.message ?: "Unknown error")
            }
        }
    }

    fun refresh() {
        loadAchievements()
    }
}
