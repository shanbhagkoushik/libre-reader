package com.reader.app.readingprogress.achievements

import com.reader.app.core.dao.BookDao
import com.reader.app.core.dao.ReadingProgressDao
import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.ReadingProgressEntity
import com.reader.app.readingprogress.model.Achievement
import com.reader.app.readingprogress.model.PredefinedAchievements
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import androidx.compose.foundation.layout.size

/**
 * Computes live progress for the static achievements catalogue using the
 * locally stored book and reading-progress data.
 */
@Singleton
class AchievementManager @Inject constructor(
    private val bookDao: BookDao,
    private val readingProgressDao: ReadingProgressDao,
) {

    /**
     * Returns every predefined achievement with progress and unlock state
     * derived from the Room database.
     */
    suspend fun getAllAchievementsWithProgress(): List<Achievement> =
        withContext(Dispatchers.IO) { buildAchievements() }

    private suspend fun buildAchievements(): List<Achievement> {
        val books = bookDao.getAllSortedByTitle().first()
        val progressRows = readingProgressDao.getReadSince(0L)

        val totalBooks = bookDao.getTotalCount()
        val finishedBooks = bookDao.getFinishedCount()
        val genres = bookDao.getAllGenres()
        val totalMinutes = (readingProgressDao.getTotalReadingTime() / 60L).coerceAtLeast(0L)

        val currentStreak = currentStreakDays(progressRows)
        val nightSessions = progressRows.count { isNightReading(it.lastReadDate) }
        val weekendDays = progressRows
            .map { it.lastReadDate }
            .filter { it > 0L }
            .map { toLocalDate(it) }
            .distinct()
            .count { isWeekend(it) }
        val averageWpm = estimateAverageWpm(books, totalMinutes)

        val lastActivity = progressRows
            .map { it.lastReadDate }
            .filter { it > 0L }
            .maxOrNull()
            ?: System.currentTimeMillis()

        return PredefinedAchievements.all.map { achievement ->
            val currentValue = when (achievement.id) {
                "first_book", "bookworm", "library_legend", "marathon" -> finishedBooks
                "collector" -> totalBooks
                "streak_3", "streak_30" -> currentStreak
                "night_owl" -> nightSessions
                "weekend_reader" -> weekendDays
                "genre_explorer" -> genres.size
                "speed_reader" -> averageWpm.toInt()
                else -> 0
            }

            val target = achievement.criteria.target.coerceAtLeast(1)
            val unlocked = currentValue >= target
            val progress = ((currentValue.toDouble() / target) * 100.0)
                .toInt()
                .coerceIn(0, 100)

            achievement.copy(
                progress = progress,
                criteria = achievement.criteria.copy(
                    current = currentValue.coerceAtMost(target),
                ),
                isUnlocked = unlocked,
                unlockedDate = if (unlocked) lastActivity else 0L,
            )
        }
    }

    private fun currentStreakDays(rows: List<ReadingProgressEntity>): Int {
        val days = rows
            .map { it.lastReadDate }
            .filter { it > 0L }
            .map { toLocalDate(it).toEpochDays() }
            .toSet()

        if (days.isEmpty()) return 0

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

    private fun estimateAverageWpm(books: List<BookEntity>, totalMinutes: Long): Double {
        if (totalMinutes <= 0L) return 0.0
        val pagesRead = books.sumOf {
            (it.pageCount * it.readingProgress.coerceIn(0f, 1f)).toDouble()
        }
        if (pagesRead <= 0.0) return 0.0
        return ((pagesRead * 275.0) / totalMinutes.toDouble()).coerceIn(0.0, 1000.0)
    }

    private fun isNightReading(epochMillis: Long): Boolean {
        if (epochMillis <= 0L) return false
        val hour = Calendar.getInstance()
            .apply { timeInMillis = epochMillis }
            .get(Calendar.HOUR_OF_DAY)
        return hour >= 21 || hour < 5
    }

    private fun isWeekend(date: LocalDate): Boolean {
        // Monday == 0 in kotlinx-datetime's DayOfWeek enum, so 5/6 are weekends.
        return date.dayOfWeek.ordinal >= 5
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
}
