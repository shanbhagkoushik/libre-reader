package com.reader.app.features.library.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reader.app.features.library.data.LibraryRepository
import com.reader.app.features.library.model.SeriesDetailUiState
import com.reader.app.features.library.model.SeriesModel
import com.reader.app.features.library.model.SeriesUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SeriesViewModel @Inject constructor(
    private val repository: LibraryRepository,
) : ViewModel() {

    private val _seriesUiState = MutableStateFlow<SeriesUiState>(SeriesUiState.Loading)
    val seriesUiState: StateFlow<SeriesUiState> = _seriesUiState

    private val _detailUiStateMap = mutableMapOf<String, MutableStateFlow<SeriesDetailUiState>>()

    init {
        observeSeries()
    }

    private fun observeSeries() {
        viewModelScope.launch {
            repository.getAllSeries()
                .collect { series ->
                    _seriesUiState.value = SeriesUiState.Success(series)
                }
        }
    }

    fun getSeriesDetailState(seriesId: String): StateFlow<SeriesDetailUiState> {
        return _detailUiStateMap.getOrPut(seriesId) {
            MutableStateFlow<SeriesDetailUiState>(SeriesDetailUiState.Loading(seriesId)).also { flow ->
                viewModelScope.launch {
                    repository.getSeriesBooks(seriesId)
                        .collect { books ->
                            if (books.isEmpty()) {
                                flow.value = SeriesDetailUiState.Error("No books in series", seriesId)
                            } else {
                                val firstBook = books.first()
                                val seriesName = if (firstBook.book.sequenceDisplayName.isNotBlank()) {
                                    firstBook.book.sequenceDisplayName
                                } else {
                                    firstBook.book.title
                                }
                                val seriesModel = SeriesModel(
                                    seriesId = seriesId,
                                    seriesName = seriesName,
                                    books = books,
                                    totalBooks = books.size,
                                    readBooks = books.count { it.isFinished },
                                    inProgressBooks = books.count { it.hasProgress && !it.isFinished },
                                    unreadBooks = books.count { !it.hasProgress },
                                )
                                flow.value = SeriesDetailUiState.Success(seriesModel)
                            }
                        }
                }
            }
        }
    }

    suspend fun getSeriesById(seriesId: String): SeriesModel? {
        return repository.getSeriesById(seriesId)
    }
}
