package com.reader.app.features.library.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reader.app.data.goal.GoalManager
import com.reader.app.data.goal.GoalProgress
import com.reader.app.data.repository.ReadingProgressRepository
import com.reader.app.features.library.data.LibraryRepository
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.model.ContentTypeFilter
import com.reader.app.features.library.model.LibraryFilter
import com.reader.app.features.library.model.LibraryFilterState
import com.reader.app.features.library.model.LibrarySortOption
import com.reader.app.features.library.model.LibraryUiState
import com.reader.app.features.library.model.LibraryViewMode
import com.reader.app.features.library.model.ReadingStatusFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: LibraryRepository,
    private val readingProgressRepository: ReadingProgressRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _filterState = MutableStateFlow(LibraryFilterState())
    val filterState: StateFlow<LibraryFilterState> = _filterState.asStateFlow()

    private val _allBooks = MutableStateFlow<List<BookDisplayModel>>(emptyList())
    val allBooks: StateFlow<List<BookDisplayModel>> = _allBooks.asStateFlow()

    private val _uiState = MutableStateFlow<LibraryUiState>(LibraryUiState.Loading(LibraryFilterState()))
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    // Goal state for the currently selected/primary book
    private val _goalProgress = MutableStateFlow<GoalProgress?>(null)
    val goalProgress: StateFlow<GoalProgress?> = _goalProgress.asStateFlow()

    private val goalManager = GoalManager.getInstance(
        context = context,
        repository = readingProgressRepository,
    )

    init {
        observeBooks()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeBooks() {
        viewModelScope.launch {
            val filteredBooksFlow = _filterState.flatMapLatest { activeFilter ->
                repository.getBooks(activeFilter)
            }
            val unfilteredBooksFlow = repository.getBooks(LibraryFilterState())

            combine(
                _filterState,
                filteredBooksFlow,
                unfilteredBooksFlow,
                repository.getAllCollections(),
            ) { activeFilter, filteredBooks, unfilteredBooks, collections ->
                _allBooks.value = unfilteredBooks
                LibraryUiState.Success(
                    books = filteredBooks,
                    filterState = activeFilter,
                    collections = collections,
                    series = emptyList(),
                    totalCount = unfilteredBooks.size,
                    filteredCount = filteredBooks.size,
                )
            }
                .distinctUntilChanged()
                .collect { state ->
                    _uiState.value = state
                }
        }
    }

    fun resetFilters() {
        _filterState.value = LibraryFilterState(
            viewMode = _filterState.value.viewMode,
            searchQuery = _filterState.value.searchQuery,
        )
    }

    fun setFilter(filter: LibraryFilter) {
        _filterState.value = _filterState.value.copy(filter = filter)
    }

    fun setContentTypeFilter(filter: ContentTypeFilter) {
        _filterState.value = _filterState.value.copy(contentTypeFilter = filter)
    }

    fun setReadingStatusFilter(filter: ReadingStatusFilter) {
        _filterState.value = _filterState.value.copy(readingStatusFilter = filter)
    }

    fun setSortOption(option: LibrarySortOption) {
        _filterState.value = _filterState.value.copy(sortOption = option)
    }

    fun setViewMode(mode: LibraryViewMode) {
        _filterState.value = _filterState.value.copy(viewMode = mode)
    }

    fun setSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(searchQuery = query)
    }

    fun clearSearch() {
        _filterState.value = _filterState.value.copy(searchQuery = "")
    }

    fun toggleViewMode() {
        val newMode = if (_filterState.value.viewMode == LibraryViewMode.GRID) {
            LibraryViewMode.LIST
        } else {
            LibraryViewMode.GRID
        }
        setViewMode(newMode)
    }

    suspend fun updateReadingProgress(assetId: String, progress: Float) {
        repository.updateReadingProgress(assetId, progress)
    }

    suspend fun markAsFinished(assetId: String) {
        repository.markAsFinished(assetId)
    }

    suspend fun updateRating(assetId: String, rating: Int) {
        repository.updateRating(assetId, rating)
    }

    suspend fun deleteBook(assetId: String) {
        repository.deleteBook(assetId)
    }

    suspend fun addToCollection(assetId: String, collectionId: String) {
        repository.addToCollection(assetId, collectionId)
    }

    suspend fun removeFromCollection(assetId: String, collectionId: String) {
        repository.removeFromCollection(assetId, collectionId)
    }

    suspend fun loadGoalProgress(assetId: String, minutesReadToday: Int = 0) {
        val progress = goalManager.getGoalProgress(assetId, minutesReadToday)
        _goalProgress.value = progress
    }

    suspend fun updateDailyGoal(assetId: String, goalMinutes: Int): Boolean {
        return goalManager.updateDailyGoal(assetId, goalMinutes)
    }

    suspend fun updateReminderTime(assetId: String, reminderTimeMinutes: Int): Boolean {
        return goalManager.updateReminderTime(assetId, reminderTimeMinutes)
    }

    suspend fun recordReadingTime(assetId: String, minutesReadToday: Int): Boolean {
        val goalReached = goalManager.recordReadingTime(assetId, minutesReadToday)
        if (goalReached) {
            val progress = goalManager.getGoalProgress(assetId, minutesReadToday)
            _goalProgress.value = progress
        }
        return goalReached
    }

    fun scheduleDailyReminder(assetId: String) {
        viewModelScope.launch {
            goalManager.scheduleDailyReminder(assetId)
        }
    }

    fun cancelDailyReminder(assetId: String) {
        goalManager.cancelDailyReminder(assetId)
    }

    suspend fun getBooksWithGoals(): List<com.reader.app.core.model.ReadingProgressEntity> {
        return goalManager.getBooksWithGoals()
    }

    fun updateGoalProgress(assetId: String, minutesReadToday: Int) {
        viewModelScope.launch {
            val progress = goalManager.getGoalProgress(assetId, minutesReadToday)
            _goalProgress.value = progress
        }
    }
}
