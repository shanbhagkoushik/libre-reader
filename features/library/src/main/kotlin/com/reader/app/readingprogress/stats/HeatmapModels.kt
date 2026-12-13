package com.reader.app.readingprogress.stats

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.util.Calendar
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size

/**
 * A single cell in the heatmap grid.
 */
data class HeatmapDay(
    val date: LocalDate,
    val minutes: Int = 0,
    val pages: Int = 0,
    val booksCompleted: Int = 0,
    val sessions: Int = 0,
    val wpm: Double = 0.0,
    val intensity: Int = 0,
    val isToday: Boolean = false,
    val hasReading: Boolean = false,
)

/**
 * One row of seven cells in a month grid.
 */
data class HeatmapWeek(
    val weekNumber: Int,
    val days: List<HeatmapDay> = emptyList(),
)

/**
 * A month worth of heatmap cells.
 */
data class HeatmapMonth(
    val month: Int,
    val name: String,
    val shortMonthName: String,
    val weeks: List<HeatmapWeek> = emptyList(),
)

/**
 * A year worth of heatmap months.
 */
data class HeatmapYear(
    val year: Int,
    val months: List<HeatmapMonth> = emptyList(),
)

/**
 * Complete data set rendered by the heatmap calendar.
 */
data class HeatmapCalendarData(
    val years: List<HeatmapYear> = emptyList(),
    val currentYear: HeatmapYear? = null,
    val selectedDate: LocalDate? = null,
)

/**
 * Converts the flat daily reading list produced by
 * [ReadingStatsRepository] into the hierarchical structure consumed by the
 * heatmap composables.
 */
object HeatmapDataConverter {

    private val MONTH_NAMES = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )

    private val SHORT_MONTH_NAMES = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )

    // GitHub-style palette: index 0 = no reading, 1..4 = increasing activity.
    private val LIGHT_PALETTE = intArrayOf(
        0xFFEBEDF0.toInt(),
        0xFFC6E48B.toInt(),
        0xFF7BC96F.toInt(),
        0xFF239A3B.toInt(),
        0xFF196127.toInt(),
    )

    private val DARK_PALETTE = intArrayOf(
        0xFF2D333B.toInt(),
        0xFF0E4429.toInt(),
        0xFF006D32.toInt(),
        0xFF26A641.toInt(),
        0xFF39D353.toInt(),
    )

    /**
     * Groups [days] into years, months, weeks and days.
     */
    fun convert(days: List<DailyReading>): HeatmapCalendarData {
        if (days.isEmpty()) {
            return HeatmapCalendarData()
        }

        val byDate = days.associateBy { it.date }
        val yearNumbers = byDate.keys.map { it.year }.distinct().sortedDescending()
        val years = yearNumbers.map { year ->
            HeatmapYear(
                year = year,
                months = buildMonths(year, byDate),
            )
        }

        val selected = byDate.keys.maxOrNull()
        val currentYear = years.firstOrNull { it.year == selected?.year } ?: years.firstOrNull()

        return HeatmapCalendarData(
            years = years,
            currentYear = currentYear,
            selectedDate = selected,
        )
    }

    /**
     * Returns an ARGB color for a 0..4 intensity bucket.
     */
    fun getIntensityColor(intensity: Int, isDark: Boolean): Int {
        val palette = if (isDark) DARK_PALETTE else LIGHT_PALETTE
        return palette[intensity.coerceIn(0, palette.lastIndex)]
    }

    private fun buildMonths(
        year: Int,
        byDate: Map<LocalDate, DailyReading>,
    ): List<HeatmapMonth> {
        val monthsWithData = byDate.keys
            .filter { it.year == year }
            .map { it.monthNumber }
            .distinct()
            .sorted()

        if (monthsWithData.isEmpty()) {
            return emptyList()
        }

        val today = todayLocalDate()
        return monthsWithData.map { month ->
            buildMonth(year, month, byDate, today)
        }
    }

    private fun buildMonth(
        year: Int,
        month: Int,
        byDate: Map<LocalDate, DailyReading>,
        today: LocalDate,
    ): HeatmapMonth {
        val firstDate = LocalDate(year, month, 1)
        // Monday == 0 in kotlinx-datetime's DayOfWeek enum.
        val leadingCells = firstDate.dayOfWeek.ordinal

        val cells = ArrayList<HeatmapDay>()
        for (index in 0 until leadingCells) {
            val offset = leadingCells - index
            cells.add(emptyDay(firstDate.plus(-offset, DateTimeUnit.DAY), today))
        }

        var date = firstDate
        while (date.monthNumber == month && date.year == year) {
            cells.add(toHeatmapDay(date, byDate[date], today))
            date = date.plus(1, DateTimeUnit.DAY)
        }

        // Pad the final row so every week has exactly seven cells.
        while (cells.size % 7 != 0) {
            cells.add(emptyDay(date, today))
            date = date.plus(1, DateTimeUnit.DAY)
        }

        val weeks = cells
            .chunked(7)
            .mapIndexed { index, weekDays -> HeatmapWeek(index + 1, weekDays) }

        return HeatmapMonth(
            month = month,
            name = MONTH_NAMES[month - 1],
            shortMonthName = SHORT_MONTH_NAMES[month - 1],
            weeks = weeks,
        )
    }

    private fun toHeatmapDay(
        date: LocalDate,
        reading: DailyReading?,
        today: LocalDate,
    ): HeatmapDay {
        val minutes = reading?.minutes ?: 0
        val sessions = reading?.sessions ?: 0
        val pages = reading?.pages ?: 0
        return HeatmapDay(
            date = date,
            minutes = minutes,
            pages = pages,
            booksCompleted = reading?.booksCompleted ?: 0,
            sessions = sessions,
            wpm = reading?.wpm ?: 0.0,
            intensity = reading?.intensity ?: 0,
            isToday = date == today,
            hasReading = minutes > 0 || sessions > 0 || pages > 0,
        )
    }

    private fun emptyDay(date: LocalDate, today: LocalDate): HeatmapDay {
        return HeatmapDay(
            date = date,
            isToday = date == today,
        )
    }

    /**
     * kotlinx-datetime 0.5.0 has no `LocalDate.now()`, so build today's date
     * from the (always available) java.util.Calendar instead.
     */
    private fun todayLocalDate(): LocalDate {
        val calendar = Calendar.getInstance()
        return LocalDate(
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )
    }
}
