package com.reader.app.features.library.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reader.app.readingprogress.stats.DashboardStats
import com.reader.app.readingprogress.stats.ReadingStatsRepository
import com.reader.app.readingprogress.stats.YearlyStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * ViewModel for the Statistics Dashboard screen
 */
@HiltViewModel
class StatsViewModel @Inject constructor(
    private val statsRepository: ReadingStatsRepository,
) : ViewModel() {

    // UI State
    private val _uiState = MutableStateFlow<StatsUiState>(StatsUiState.Loading)
    val uiState: StateFlow<StatsUiState> = _uiState

    // Selected year for yearly breakdown
    private val _selectedYear = MutableStateFlow<Int>(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR))
    val selectedYear: StateFlow<Int> = _selectedYear

    // Export state
    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState

    init {
        loadStats()
    }

    /**
     * Loads dashboard statistics
     */
    fun loadStats() {
        viewModelScope.launch {
            _uiState.value = StatsUiState.Loading
            try {
                val stats = statsRepository.calculateDashboardStats()
                _uiState.value = StatsUiState.Success(stats)
            } catch (e: Exception) {
                _uiState.value = StatsUiState.Error(e.message ?: "Failed to load statistics")
            }
        }
    }

    /**
     * Refreshes statistics
     */
    fun refreshStats() {
        viewModelScope.launch {
            try {
                val stats = statsRepository.invalidateAndRefresh()
                _uiState.value = StatsUiState.Success(stats)
            } catch (e: Exception) {
                _uiState.value = StatsUiState.Error(e.message ?: "Failed to refresh statistics")
            }
        }
    }

    /**
     * Sets the selected year for yearly breakdown
     */
    fun setSelectedYear(year: Int) {
        _selectedYear.value = year
    }

    /**
     * Gets available years from stats
     */
    fun getAvailableYears(stats: DashboardStats): List<Int> {
        return stats.yearlyStats.map { it.year }.sortedDescending()
    }

    /**
     * Gets yearly stats for the selected year
     */
    fun getYearlyStats(stats: DashboardStats): YearlyStats? {
        return stats.yearlyStats.firstOrNull { it.year == _selectedYear.value }
    }

    /**
     * Exports statistics as JSON
     */
    fun exportAsJson() {
        viewModelScope.launch {
            _exportState.value = ExportState.Exporting
            try {
                val json = statsRepository.exportAsJson()
                _exportState.value = ExportState.Success(json, "reading_stats.json", "application/json")
            } catch (e: Exception) {
                _exportState.value = ExportState.Error(e.message ?: "Export failed")
            }
        }
    }

    /**
     * Exports statistics as CSV
     */
    fun exportAsCsv() {
        viewModelScope.launch {
            _exportState.value = ExportState.Exporting
            try {
                val csv = statsRepository.exportAsCsv()
                _exportState.value = ExportState.Success(csv, "reading_stats.csv", "text/csv")
            } catch (e: Exception) {
                _exportState.value = ExportState.Error(e.message ?: "Export failed")
            }
        }
    }

    /**
     * Resets export state
     */
    fun resetExportState() {
        _exportState.value = ExportState.Idle
    }
}

/**
 * UI State for Stats Screen
 */
sealed interface StatsUiState {
    data class Success(val stats: DashboardStats) : StatsUiState
    object Loading : StatsUiState
    data class Error(val message: String) : StatsUiState
}

/**
 * Export state
 */
sealed interface ExportState {
    object Idle : ExportState
    object Exporting : ExportState
    data class Success(val content: String, val fileName: String, val mimeType: String) : ExportState
    data class Error(val message: String) : ExportState
}
