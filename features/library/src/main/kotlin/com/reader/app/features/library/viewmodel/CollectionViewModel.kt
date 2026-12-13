package com.reader.app.features.library.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reader.app.features.library.data.CollectionAction
import com.reader.app.features.library.data.LibraryRepository
import com.reader.app.features.library.model.CollectionDisplayModel
import com.reader.app.features.library.model.CollectionUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import dagger.hilt.android.lifecycle.HiltViewModel

@HiltViewModel
class CollectionViewModel @Inject constructor(
    private val repository: LibraryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<CollectionUiState>(CollectionUiState.Loading)
    val uiState: StateFlow<CollectionUiState> = _uiState

    init {
        observeCollections()
    }

    private fun observeCollections() {
        viewModelScope.launch {
            combine(
                repository.getUserCollections(),
                repository.getSmartCollections(),
                repository.getSystemCollections()
            ) { userCollections, smartCollections, systemCollections ->
                CollectionUiState.Success(
                    collections = userCollections,
                    smartCollections = smartCollections,
                    systemCollections = systemCollections,
                )
            }
            .collect { state ->
                _uiState.value = state
            }
        }
    }

    suspend fun createCollection(action: CollectionAction): Long {
        return repository.createCollection(action)
    }

    suspend fun updateCollection(collectionId: String, action: CollectionAction): Int {
        return repository.updateCollection(collectionId, action)
    }

    suspend fun deleteCollection(collectionId: String): Int {
        return repository.deleteCollection(collectionId)
    }

    suspend fun reorderCollections(collectionIds: List<String>): Int {
        return repository.reorderCollections(collectionIds)
    }

    suspend fun addBookToCollection(collectionId: String, assetId: String): Long {
        return repository.addToCollection(assetId, collectionId)
    }

    suspend fun removeBookFromCollection(collectionId: String, assetId: String): Int {
        return repository.removeFromCollection(assetId, collectionId)
    }
}
