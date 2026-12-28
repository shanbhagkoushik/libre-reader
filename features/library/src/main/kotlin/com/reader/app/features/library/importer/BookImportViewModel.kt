package com.reader.app.features.library.importer

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reader.app.data.importer.BookImporter
import com.reader.app.data.importer.BookImporter.ImportResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Drives the "Import book" action on the library screen.
 *
 * The importer writes to Room, and the library list is built from Room [Flow]s, so the
 * list updates on its own once an import commits; no explicit refresh call is needed.
 */
@HiltViewModel
class BookImportViewModel @Inject constructor(
    private val bookImporter: BookImporter,
) : ViewModel() {

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    private val _stage = MutableStateFlow("")
    val stage: StateFlow<String> = _stage
    private var job: kotlinx.coroutines.Job? = null

    fun cancel() { job?.cancel() }

    fun import(uri: Uri) {
        if (_isImporting.value) return

        job = viewModelScope.launch {
            _isImporting.value = true
            try {
                val result = try {
                    bookImporter.import(uri) { _stage.value = it }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ImportResult.Failure("Import failed: ${e.message ?: "unknown error"}")
                }
                _message.value = when (result) {
                    is ImportResult.Success -> "Imported \"${result.title}\""
                    is ImportResult.Failure -> result.message
                }
            } finally {
                _isImporting.value = false
                _stage.value = ""
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
