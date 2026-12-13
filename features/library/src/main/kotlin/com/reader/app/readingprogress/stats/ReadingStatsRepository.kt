package com.reader.app.readingprogress.stats

import com.reader.app.core.dao.BookDao
import com.reader.app.core.dao.ReadingProgressDao
import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.ReadingProgressEntity
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import androidx.compose.foundation.layout.size

/**
 * Repository contract used by the statistics dashboard.
 */
interface ReadingStatsRepository {

    /** Computes the complete dashboard snapshot from the local database. */
    suspend fun calculateDashboardStats(): DashboardStats

    /** Returns a freshly computed dashboard snapshot. */
    suspend fun invalidateAndRefresh(): DashboardStats

    /** Serializes the computed statistics as a JSON document. */
    suspend fun exportAsJson(): String

    /** Serializes the computed statistics as CSV. */
    suspend fun exportAsCsv(): String
}

/**
 * Room-backed implementation of [ReadingStatsRepository].
 *
 * The statistics are intentionally computed with simple, cheap heuristics:
 * reading time comes from [ReadingProgressDao], while per-book figures come
 * from [BookDao]. No network access is required.
 */
@Singleton
class ReadingStatsRepositoryImpl @Inject constructor(
    private val bookDao: BookDao,
    private val readingProgressDao: ReadingProgressDao,
) : ReadingStatsRepository {

    override suspend fun calculateDashboardStats(): DashboardStats =
        withContext(Dispatchers.IO) { buildStats() }

    override suspend fun invalidateAndRefresh(): DashboardStats =
        withContext(Dispatchers.IO) { buildStats() }

    override suspend fun exportAsJson(): String =
        withContext(Dispatchers.IO) { buildJson(buildStats()) }

    override suspend fun exportAsCsv(): String =
        withContext(Dispatchers.IO) { buildCsv(buildStats()) }

    private suspend fun buildStats(): DashboardStats {
        val books = bookDao.getAllSortedByTitle().first()
        val progressRows = readingProgressDao.getReadSince(0L)

        val totalBooks = bookDao.getTotalCount()
        val finishedBooks = bookDao.getFinishedCount()
        val totalReadingSeconds = readingProgressDao.getTotalReadingTime()
        val totalSessions = readingProgressDao.getTotalSessions()

        val totalPages = books.sumOf { it.pageCount }
            .takeIf { it > 0 }
            ?: progressRows.sumOf { it.totalPages }

        val totalMinutes = (totalReadingSeconds / 60L).coerceAtLeast(0L)
        val heatmapData = buildDailyReadings(progressRows)
        val readingDays = heatmapData.map { it.date }

        val averageWpm = estimateAverageWpm(books, totalMinutes)
        val overall = ReadingStats(
            totalBooks = totalBooks,
            totalBooksCompleted = finishedBooks,
            totalPages = totalPages,
            formattedTotalTime = formatDuration(totalReadingSeconds),
            currentStreakDays = currentStreakDays(readingDays),
            longestStreakDays = longestStreakDays(readingDays),
            averageWpmFormatted = formatWpm(averageWpm),
            totalSessions = totalSessions,
        )

        return DashboardStats(
            overall = overall,
            heatmapData = heatmapData,
            yearlyStats = buildYearlyStats(books, heatmapData, totalReadingSeconds),
            topGenres = buildGenreStats(books, totalReadingSeconds),
            paceTrend = buildPaceTrend(heatmapData),
            recentBooks = buildRecentBooks(books, progressRows),
        )
    }

    // ---------------------------------------------------------------------
    // Daily activity / heatmap
    // ---------------------------------------------------------------------

    private fun buildDailyReadings(rows: List<ReadingProgressEntity>): List<DailyReading> {
        val minutesByDate = linkedMapOf<LocalDate, Int>()
        val pagesByDate = linkedMapOf<LocalDate, Int>()
        val booksByDate = linkedMapOf<LocalDate, Int>()
        val sessionsByDate = linkedMapOf<LocalDate, Int>()

        rows.forEach { row ->
            if (row.lastReadDate <= 0L) return@forEach

            val date = toLocalDate(row.lastReadDate)
            val seconds = if (row.totalReadingTime > 0L) {
                row.totalReadingTime
            } else {
                row.sessionReadingTime
            }
            val minutes = (seconds / 60L).toInt().coerceAtLeast(0)
            val completion = row.completionPercentage.coerceIn(0, 100)
            val pages = if (row.totalPages > 0) {
                (row.totalPages.toDouble() * completion / 100.0).toInt()
            } else {
                0
            }
            val completed = if (completion >= 100) 1 else 0

            minutesByDate[date] = (minutesByDate[date] ?: 0) + minutes
            pagesByDate[date] = (pagesByDate[date] ?: 0) + pages
            booksByDate[date] = (booksByDate[date] ?: 0) + completed
            sessionsByDate[date] = (sessionsByDate[date] ?: 0) + row.sessionCount.coerceAtLeast(0)
        }

        return minutesByDate.keys.sorted().map { date ->
            val minutes = minutesByDate[date] ?: 0
            val pages = pagesByDate[date] ?: 0
            DailyReading(
                date = date,
                minutes = minutes,
                pages = pages,
                booksCompleted = booksByDate[date] ?: 0,
                sessions = sessionsByDate[date] ?: 0,
                wpm = if (minutes > 0) (pages * 275.0) / minutes else 0.0,
            )
        }
    }

    // ---------------------------------------------------------------------
    // Yearly breakdown
    // ---------------------------------------------------------------------

    private fun buildYearlyStats(
        books: List<BookEntity>,
        heatmapData: List<DailyReading>,
        totalReadingSeconds: Long,
    ): List<YearlyStats> {
        val years = linkedSetOf<Int>()
        books.forEach { years.add(yearOf(it)) }
        heatmapData.forEach { years.add(it.date.year) }
        if (years.isEmpty()) {
            years.add(Calendar.getInstance().get(Calendar.YEAR))
        }

        val totalMinutes = (totalReadingSeconds / 60L).coerceAtLeast(0L)
        val totalPagesAll = books.sumOf { it.pageCount }.coerceAtLeast(0)

        return years.sortedDescending().map { year ->
            val yearBooks = books.filter { yearOf(it) == year }
            val yearDays = heatmapData.filter { it.date.year == year }
            val pages = yearBooks.sumOf { it.pageCount }

            val minutes = when {
                yearDays.isNotEmpty() -> yearDays.sumOf { it.minutes }.toLong()
                totalPagesAll > 0 -> (totalMinutes.toDouble() * pages / totalPagesAll).toLong()
                else -> 0L
            }

            val wpmSamples = yearDays.map { it.wpm }.filter { it > 0.0 }
            val averageWpm = if (wpmSamples.isNotEmpty()) {
                wpmSamples.average()
            } else {
                estimateAverageWpm(yearBooks, minutes)
            }

            YearlyStats(
                year = year,
                totalBooks = yearBooks.size,
                booksCompleted = yearBooks.count { it.isFinished },
                totalPages = pages,
                formattedTotalTime = formatDuration(minutes * 60L),
                longestStreakDays = longestStreakDays(yearDays.map { it.date }),
                averageWpm = averageWpm,
            )
        }
    }

    // ---------------------------------------------------------------------
    // Genre breakdown
    // ---------------------------------------------------------------------

    private fun buildGenreStats(
        books: List<BookEntity>,
        totalReadingSeconds: Long,
    ): List<GenreStats> {
        val grouped = books
            .filter { it.genre.isNotBlank() }
            .groupBy { it.genre.trim() }

        if (grouped.isEmpty()) return emptyList()

        val totalMinutes = (totalReadingSeconds / 60L).coerceAtLeast(0L)
        val totalPagesRead = books.sumOf {
            (it.pageCount * it.readingProgress.coerceIn(0f, 1f)).toDouble()
        }

        var raw: List<Pair<String, Long>> = grouped.map { (genre, genreBooks) ->
            val pagesRead = genreBooks.sumOf {
                (it.pageCount * it.readingProgress.coerceIn(0f, 1f)).toDouble()
            }
            val minutes = when {
                totalMinutes > 0L && totalPagesRead > 0.0 ->
                    (totalMinutes.toDouble() * pagesRead / totalPagesRead).toLong()
                totalMinutes > 0L -> totalMinutes / grouped.size
                else -> 0L
            }
            genre to minutes
        }

        if (raw.sumOf { it.second } == 0L) {
            raw = grouped.map { (genre, genreBooks) ->
                genre to genreBooks.size.toLong()
            }
        }

        val total = raw.sumOf { it.second }
        return raw
            .map { (genre, minutes) ->
                GenreStats(
                    genre = genre,
                    totalMinutes = minutes,
                    percentageOfTotal = if (total > 0L) minutes * 100.0 / total else 0.0,
                )
            }
            .sortedByDescending { it.totalMinutes }
            .take(8)
    }

    // ---------------------------------------------------------------------
    // Pace trend / recent books
    // ---------------------------------------------------------------------

    private fun buildPaceTrend(heatmapData: List<DailyReading>): List<PaceDataPoint> {
        return heatmapData
            .filter { it.minutes > 0 }
            .sortedBy { it.date }
            .takeLast(30)
            .map { PaceDataPoint(wpm = it.wpm, label = it.date.toString()) }
    }

    private fun buildRecentBooks(
        books: List<BookEntity>,
        progressRows: List<ReadingProgressEntity>,
    ): List<RecentBookStat> {
        val progressByAsset = progressRows.associateBy { it.assetId }
        return books
            .filter {
                it.lastEngagedDate > 0L ||
                    it.lastOpenDate > 0L ||
                    it.isFinished
            }
            .sortedByDescending { maxOf(it.lastEngagedDate, it.lastOpenDate) }
            .take(8)
            .map { book ->
                val progress = progressByAsset[book.assetId]
                RecentBookStat(
                    title = book.title,
                    author = book.author,
                    coverUrl = book.coverUrl.takeIf { it.isNotBlank() },
                    isFinished = book.isFinished || progress?.isFinished == true,
                    completionPercentage = progress?.completionPercentage
                        ?: (book.readingProgress * 100f).toInt().coerceIn(0, 100),
                    minutesRead = ((progress?.totalReadingTime ?: 0L) / 60L).toInt(),
                )
            }
    }

    // ---------------------------------------------------------------------
    // Shared helpers
    // ---------------------------------------------------------------------

    private fun estimateAverageWpm(books: List<BookEntity>, totalMinutes: Long): Double {
        if (totalMinutes <= 0L) return 0.0
        val pagesRead = books.sumOf {
            (it.pageCount * it.readingProgress.coerceIn(0f, 1f)).toDouble()
        }
        if (pagesRead <= 0.0) return 0.0
        return ((pagesRead * 275.0) / totalMinutes.toDouble()).coerceIn(0.0, 1000.0)
    }

    private fun currentStreakDays(dates: List<LocalDate>): Int {
        if (dates.isEmpty()) return 0
        val days = dates.map { it.toEpochDays() }.toSet()
        val today = todayLocalDate().toEpochDays()
        var cursor = if (days.contains(today)) today else today - 1
        if (!days.contains(cursor)) return 0

        var streak = 0
        while (days.contains(cursor)) {
            streak++
            cursor--
        }
        return streak
    }

    private fun longestStreakDays(dates: List<LocalDate>): Int {
        if (dates.isEmpty()) return 0
        val sorted = dates.map { it.toEpochDays() }.distinct().sorted()
        var longest = 1
        var current = 1
        for (index in 1 until sorted.size) {
            current = if (sorted[index] == sorted[index - 1] + 1) current + 1 else 1
            if (current > longest) longest = current
        }
        return longest
    }

    private fun yearOf(book: BookEntity): Int {
        val timestamp = when {
            book.dateFinished > 0L -> book.dateFinished
            book.lastEngagedDate > 0L -> book.lastEngagedDate
            book.lastOpenDate > 0L -> book.lastOpenDate
            book.creationDate > 0L -> book.creationDate
            else -> System.currentTimeMillis()
        }
        return Calendar.getInstance().apply { timeInMillis = timestamp }.get(Calendar.YEAR)
    }

    private fun toLocalDate(epochMillis: Long): LocalDate {
        val calendar = Calendar.getInstance().apply { timeInMillis = epochMillis }
        return LocalDate(
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )
    }

    private fun todayLocalDate(): LocalDate {
        val calendar = Calendar.getInstance()
        return LocalDate(
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )
    }

    private fun formatDuration(totalSeconds: Long): String {
        val safeSeconds = totalSeconds.coerceAtLeast(0L)
        val hours = safeSeconds / 3600L
        val minutes = (safeSeconds % 3600L) / 60L
        return when {
            hours > 0L -> "${hours}h ${minutes}m"
            minutes > 0L -> "${minutes}m"
            else -> "0m"
        }
    }

    private fun formatWpm(wpm: Double): String {
        return if (wpm > 0.0) {
            String.format(Locale.US, "%.0f WPM", wpm)
        } else {
            "0 WPM"
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ReadingStatsModule {

    @Binds
    @Singleton
    abstract fun bindReadingStatsRepository(
        impl: ReadingStatsRepositoryImpl,
    ): ReadingStatsRepository
}

// -------------------------------------------------------------------------
// Export helpers (JSON / CSV)
// -------------------------------------------------------------------------

private fun buildJson(stats: DashboardStats): String {
    val overall = stats.overall

    val heatmapJson = stats.heatmapData.joinToString(",\n") { day ->
        "    {\"date\": \"${day.date}\", \"minutes\": ${day.minutes}, " +
            "\"pages\": ${day.pages}, \"booksCompleted\": ${day.booksCompleted}, " +
            "\"sessions\": ${day.sessions}, \"wpm\": ${jsonNumber(day.wpm)}}"
    }

    val yearlyJson = stats.yearlyStats.joinToString(",\n") { yearly ->
        "    {\"year\": ${yearly.year}, \"totalBooks\": ${yearly.totalBooks}, " +
            "\"booksCompleted\": ${yearly.booksCompleted}, \"totalPages\": ${yearly.totalPages}, " +
            "\"formattedTotalTime\": \"${yearly.formattedTotalTime.jsonEscaped()}\", " +
            "\"longestStreakDays\": ${yearly.longestStreakDays}, " +
            "\"averageWpm\": ${jsonNumber(yearly.averageWpm)}}"
    }

    val genresJson = stats.topGenres.joinToString(",\n") { genre ->
        "    {\"genre\": \"${genre.genre.jsonEscaped()}\", " +
            "\"totalMinutes\": ${genre.totalMinutes}, " +
            "\"percentageOfTotal\": ${jsonNumber(genre.percentageOfTotal)}}"
    }

    val paceJson = stats.paceTrend.joinToString(",\n") { point ->
        "    {\"wpm\": ${jsonNumber(point.wpm)}, \"label\": \"${point.label.jsonEscaped()}\"}"
    }

    val recentJson = stats.recentBooks.joinToString(",\n") { book ->
        val cover = book.coverUrl?.let { "\"${it.jsonEscaped()}\"" } ?: "null"
        "    {\"title\": \"${book.title.jsonEscaped()}\", " +
            "\"author\": \"${book.author.jsonEscaped()}\", \"coverUrl\": $cover, " +
            "\"isFinished\": ${book.isFinished}, " +
            "\"completionPercentage\": ${book.completionPercentage}, " +
            "\"minutesRead\": ${book.minutesRead}}"
    }

    return buildString {
        append("{\n")
        append("  \"overall\": {\n")
        append("    \"totalBooks\": ").append(overall.totalBooks).append(",\n")
        append("    \"totalBooksCompleted\": ").append(overall.totalBooksCompleted).append(",\n")
        append("    \"totalPages\": ").append(overall.totalPages).append(",\n")
        append("    \"formattedTotalTime\": \"")
            .append(overall.formattedTotalTime.jsonEscaped()).append("\",\n")
        append("    \"currentStreakDays\": ").append(overall.currentStreakDays).append(",\n")
        append("    \"longestStreakDays\": ").append(overall.longestStreakDays).append(",\n")
        append("    \"averageWpmFormatted\": \"")
            .append(overall.averageWpmFormatted.jsonEscaped()).append("\",\n")
        append("    \"totalSessions\": ").append(overall.totalSessions).append("\n")
        append("  },\n")

        append("  \"heatmapData\": [")
        if (heatmapJson.isNotEmpty()) append("\n").append(heatmapJson).append("\n  ")
        append("],\n")

        append("  \"yearlyStats\": [")
        if (yearlyJson.isNotEmpty()) append("\n").append(yearlyJson).append("\n  ")
        append("],\n")

        append("  \"topGenres\": [")
        if (genresJson.isNotEmpty()) append("\n").append(genresJson).append("\n  ")
        append("],\n")

        append("  \"paceTrend\": [")
        if (paceJson.isNotEmpty()) append("\n").append(paceJson).append("\n  ")
        append("],\n")

        append("  \"recentBooks\": [")
        if (recentJson.isNotEmpty()) append("\n").append(recentJson).append("\n  ")
        append("]\n")
        append("}\n")
    }
}

private fun buildCsv(stats: DashboardStats): String {
    val overall = stats.overall
    return buildString {
        appendLine("section,year,genre,title,author,metric,value")
        appendLine("overall,,,,,totalBooks,${overall.totalBooks}")
        appendLine("overall,,,,,totalBooksCompleted,${overall.totalBooksCompleted}")
        appendLine("overall,,,,,totalPages,${overall.totalPages}")
        appendLine("overall,,,,,formattedTotalTime,${overall.formattedTotalTime.csvEscaped()}")
        appendLine("overall,,,,,currentStreakDays,${overall.currentStreakDays}")
        appendLine("overall,,,,,longestStreakDays,${overall.longestStreakDays}")
        appendLine("overall,,,,,averageWpmFormatted,${overall.averageWpmFormatted.csvEscaped()}")
        appendLine("overall,,,,,totalSessions,${overall.totalSessions}")

        stats.yearlyStats.forEach { yearly ->
            appendLine("year,${yearly.year},,,,totalBooks,${yearly.totalBooks}")
            appendLine("year,${yearly.year},,,,booksCompleted,${yearly.booksCompleted}")
            appendLine("year,${yearly.year},,,,totalPages,${yearly.totalPages}")
            appendLine("year,${yearly.year},,,,formattedTotalTime,${yearly.formattedTotalTime.csvEscaped()}")
            appendLine("year,${yearly.year},,,,longestStreakDays,${yearly.longestStreakDays}")
            appendLine("year,${yearly.year},,,,averageWpm,${yearly.averageWpm}")
        }

        stats.topGenres.forEach { genre ->
            appendLine("genre,,${genre.genre.csvEscaped()},,,totalMinutes,${genre.totalMinutes}")
            appendLine("genre,,${genre.genre.csvEscaped()},,,percentageOfTotal,${genre.percentageOfTotal}")
        }

        stats.recentBooks.forEach { book ->
            appendLine(
                "recent_book,,,${book.title.csvEscaped()},${book.author.csvEscaped()}," +
                    "isFinished,${book.isFinished}",
            )
            appendLine(
                "recent_book,,,${book.title.csvEscaped()},${book.author.csvEscaped()}," +
                    "completionPercentage,${book.completionPercentage}",
            )
            appendLine(
                "recent_book,,,${book.title.csvEscaped()},${book.author.csvEscaped()}," +
                    "minutesRead,${book.minutesRead}",
            )
        }
    }
}

private fun jsonNumber(value: Double): String {
    return if (value.isFinite()) String.format(Locale.US, "%.2f", value) else "0.00"
}

private fun String.jsonEscaped(): String {
    return buildString {
        this@jsonEscaped.forEach { character ->
            when (character) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (character.code < 0x20) {
                        append(String.format(Locale.US, "\\u%04x", character.code))
                    } else {
                        append(character)
                    }
                }
            }
        }
    }
}

private fun String.csvEscaped(): String {
    return if (contains(',') || contains('"') || contains('\n') || contains('\r')) {
        "\"" + replace("\"", "\"\"") + "\""
    } else {
        this
    }
}
