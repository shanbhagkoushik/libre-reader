package com.reader.app.features.library.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reader.app.features.library.data.LibraryRepository
import com.reader.app.features.library.model.BookDetailUiState
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.model.CollectionDisplayModel
import com.reader.app.features.library.model.SeriesModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import dagger.hilt.android.lifecycle.HiltViewModel

@HiltViewModel
class BookDetailViewModel @Inject constructor(
    private val repository: LibraryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<BookDetailUiState>(BookDetailUiState.Loading(""))
    val uiState: StateFlow<BookDetailUiState> = _uiState

    private var currentAssetId: String = ""

    fun loadBook(assetId: String) {
        currentAssetId = assetId
        _uiState.value = BookDetailUiState.Loading(assetId)

        viewModelScope.launch {
            val book = repository.getBookByAssetId(assetId)
            if (book == null) {
                _uiState.value = BookDetailUiState.NotFound
                return@launch
            }

            val series = if (book.book.seriesId.isNotBlank()) {
                repository.getSeriesById(book.book.seriesId)
            } else null

            val collections = repository.getUserCollections().first()
            val bookCollectionIds = collections.filter { collection ->
                repository.getCollectionBooks(collection.collection.collectionId)
                    .first().any { it.book.assetId == assetId }
            }.mapTo(mutableSetOf()) { it.collection.collectionId }

            val isInCollection = bookCollectionIds.isNotEmpty()

            _uiState.value = BookDetailUiState.Success(
                book = book,
                series = series,
                collections = collections,
                collectionIds = bookCollectionIds,
                isInCollection = isInCollection,
            )
        }
    }

    suspend fun updateReadingProgress(progress: Float) {
        repository.updateReadingProgress(currentAssetId, progress)
        // Update local state
        _uiState.value = (_uiState.value as? BookDetailUiState.Success)?.let { success ->
            success.copy(
                book = success.book.copy(
                    progress = success.book.progress?.copy(completionPercentage = (progress * 100).toInt())
                )
            )
        } ?: _uiState.value
    }

    suspend fun markAsFinished() {
        repository.markAsFinished(currentAssetId)
        _uiState.value = (_uiState.value as? BookDetailUiState.Success)?.let { success ->
            success.copy(
                book = success.book.copy(
                    book = success.book.book.copy(isFinished = true),
                    progress = success.book.progress?.copy(completionPercentage = 100)
                )
            )
        } ?: _uiState.value
    }

    suspend fun updateRating(rating: Int) {
        repository.updateRating(currentAssetId, rating)
        _uiState.value = (_uiState.value as? BookDetailUiState.Success)?.let { success ->
            success.copy(
                book = success.book.copy(
                    book = success.book.book.copy(rating = rating)
                )
            )
        } ?: _uiState.value
    }

    suspend fun deleteBook(): Boolean {
        val result = repository.deleteBook(currentAssetId)
        return result > 0
    }

    suspend fun addToCollection(collectionId: String) {
        repository.addToCollection(currentAssetId, collectionId)
        loadBook(currentAssetId)
    }

    suspend fun removeFromCollection(collectionId: String) {
        repository.removeFromCollection(currentAssetId, collectionId)
        loadBook(currentAssetId)
    }
}
