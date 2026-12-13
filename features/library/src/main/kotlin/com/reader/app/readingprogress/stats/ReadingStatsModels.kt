package com.reader.app.readingprogress.stats

import kotlinx.datetime.LocalDate

/**
 * Aggregate reading statistics displayed on the dashboard header.
 */
data class ReadingStats(
    val totalBooks: Int = 0,
    val totalBooksCompleted: Int = 0,
    val totalPages: Int = 0,
    val formattedTotalTime: String = "0m",
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val averageWpmFormatted: String = "0 WPM",
    val totalSessions: Int = 0,
)

/**
 * Statistics for a single calendar year.
 */
data class YearlyStats(
    val year: Int,
    val totalBooks: Int = 0,
    val booksCompleted: Int = 0,
    val totalPages: Int = 0,
    val formattedTotalTime: String = "0m",
    val longestStreakDays: Int = 0,
    val averageWpm: Double = 0.0,
)

/**
 * Reading time grouped by genre.
 */
data class GenreStats(
    val genre: String,
    val totalMinutes: Long = 0L,
    val percentageOfTotal: Double = 0.0,
)

/**
 * A single point in the reading pace trend chart.
 *
 * Consumers only use [wpm], but [label] makes exported/debug output friendlier.
 */
data class PaceDataPoint(
    val wpm: Double = 0.0,
    val label: String = "",
)

/**
 * A recently read book shown in the "Recent Books" section.
 */
data class RecentBookStat(
    val title: String,
    val author: String = "",
    val coverUrl: String? = null,
    val isFinished: Boolean = false,
    val completionPercentage: Int = 0,
    val minutesRead: Int = 0,
)

/**
 * Reading activity for a single calendar day.
 *
 * Used both as the source data for the heatmap and as the payload passed to
 * `onDayClick` callbacks.
 */
data class DailyReading(
    val date: LocalDate,
    val minutes: Int = 0,
    val pages: Int = 0,
    val booksCompleted: Int = 0,
    val sessions: Int = 0,
    val wpm: Double = 0.0,
) {
    /** Alias kept for callers that prefer the more explicit name. */
    val minutesRead: Int
        get() = minutes

    /** Heatmap intensity bucket in the range 0..4. */
    val intensity: Int
        get() = when {
            minutes <= 0 -> 0
            minutes < 15 -> 1
            minutes < 30 -> 2
            minutes < 60 -> 3
            else -> 4
        }

    val hasReading: Boolean
        get() = minutes > 0 || sessions > 0 || pages > 0
}

/**
 * Everything the statistics dashboard needs for one render pass.
 */
data class DashboardStats(
    val overall: ReadingStats = ReadingStats(),
    val heatmapData: List<DailyReading> = emptyList(),
    val yearlyStats: List<YearlyStats> = emptyList(),
    val topGenres: List<GenreStats> = emptyList(),
    val paceTrend: List<PaceDataPoint> = emptyList(),
    val recentBooks: List<RecentBookStat> = emptyList(),
)
