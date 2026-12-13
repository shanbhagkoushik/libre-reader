package com.reader.app.features.library.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reader.app.features.library.data.LibraryRepository
import com.reader.app.features.library.model.ContentTypeFilter
import com.reader.app.features.library.model.ReadingStatusFilter
import com.reader.app.features.library.model.SearchResult
import com.reader.app.features.library.model.SearchSuggestion
import com.reader.app.features.library.model.SearchUiState
import com.reader.app.features.library.model.SuggestionType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: LibraryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<SearchUiState>(SearchUiState.Initial)
    val uiState: StateFlow<SearchUiState> = _uiState

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _contentTypeFilter = MutableStateFlow<ContentTypeFilter?>(null)
    val contentTypeFilter: StateFlow<ContentTypeFilter?> = _contentTypeFilter

    private val _readingStatusFilter = MutableStateFlow<ReadingStatusFilter?>(null)
    val readingStatusFilter: StateFlow<ReadingStatusFilter?> = _readingStatusFilter

    private val _suggestions = MutableStateFlow<List<SearchSuggestion>>(emptyList())
    val suggestions: StateFlow<List<SearchSuggestion>> = _suggestions

    init {
        observeSuggestions()
        loadRecentSearches()
    }

    private fun observeSuggestions() {
        viewModelScope.launch {
            _query.collectLatest { query ->
                if (query.isNotBlank()) {
                    repository.getSearchSuggestions(query).collect { suggestions ->
                        _suggestions.value = suggestions
                    }
                } else {
                    loadRecentSearches()
                }
            }
        }
    }

    fun setQuery(query: String) {
        _query.value = query
    }

    fun setContentTypeFilter(filter: ContentTypeFilter?) {
        _contentTypeFilter.value = filter
        performSearch()
    }

    fun setReadingStatusFilter(filter: ReadingStatusFilter?) {
        _readingStatusFilter.value = filter
        performSearch()
    }

    fun performSearch() {
        val currentQuery = _query.value
        if (currentQuery.isBlank()) {
            _uiState.value = SearchUiState.Initial
            return
        }

        _uiState.value = SearchUiState.Loading(currentQuery)

        viewModelScope.launch {
            try {
                val result = repository.searchBooks(
                    currentQuery,
                    _contentTypeFilter.value?.contentType,
                    _readingStatusFilter.value?.name,
                )
                _uiState.value = SearchUiState.Success(
                    result = result,
                    suggestions = _suggestions.value,
                )
            } catch (e: Exception) {
                _uiState.value = SearchUiState.Error(e.message ?: "Search failed", currentQuery)
            }
        }
    }

    private fun loadRecentSearches() {
        viewModelScope.launch {
            val recent = repository.getRecentSearches(10)
            val suggestions = recent.map { SearchSuggestion(it, SuggestionType.RECENT_SEARCH) }
            _suggestions.value = suggestions
            if (_uiState.value is SearchUiState.Initial) {
                _uiState.value = SearchUiState.Success(
                    result = SearchResult(
                        query = "",
                        books = emptyList(),
                        collections = emptyList(),
                        series = emptyList(),
                        recentSearches = recent,
                    ),
                    suggestions = suggestions,
                )
            }
        }
    }

    suspend fun saveRecentSearch(query: String) {
        repository.saveRecentSearch(query)
    }

    suspend fun clearRecentSearches() {
        repository.clearRecentSearches()
        loadRecentSearches()
    }

    fun clearFilters() {
        _contentTypeFilter.value = null
        _readingStatusFilter.value = null
        performSearch()
    }
}
