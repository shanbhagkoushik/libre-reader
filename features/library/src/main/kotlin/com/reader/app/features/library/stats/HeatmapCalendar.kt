package com.reader.app.features.library.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.reader.app.features.library.theme.LibraryColors
import com.reader.app.features.library.theme.LibraryTypography
import com.reader.app.features.library.theme.getLibraryColors
import com.reader.app.readingprogress.stats.DailyReading
import com.reader.app.readingprogress.stats.HeatmapCalendarData
import com.reader.app.readingprogress.stats.HeatmapDataConverter
import com.reader.app.readingprogress.stats.HeatmapDay
import com.reader.app.readingprogress.stats.HeatmapMonth

@Composable
fun HeatmapCalendar(
    heatmapData: HeatmapCalendarData,
    modifier: Modifier = Modifier,
    onDayClick: ((DailyReading) -> Unit)? = null,
    onYearChange: ((Int) -> Unit)? = null,
    showTooltip: Boolean = true,
) {
    val colors = getLibraryColors()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5
    val year = heatmapData.currentYear ?: heatmapData.years.firstOrNull()

    Column(modifier = modifier.fillMaxWidth()) {
        if (year == null) {
            Text(
                text = "No reading activity yet",
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
            )
            return@Column
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = year.year.toString(),
                style = LibraryTypography.titleMedium.copy(color = colors.onSurface),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Less",
                    style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
                )
                for (intensity in 0..4) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                Color(HeatmapDataConverter.getIntensityColor(intensity, isDark))
                            ),
                    )
                }
                Text(
                    text = "More",
                    style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
                )
            }
        }

        for (month in year.months) {
            MonthHeatmap(
                month = month,
                isDark = isDark,
                onDayClick = onDayClick,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun MonthHeatmap(
    month: HeatmapMonth,
    isDark: Boolean,
    onDayClick: ((DailyReading) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = getLibraryColors()
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = month.name,
            style = LibraryTypography.labelMedium.copy(color = colors.onSurfaceVariant),
        )
        for (week in month.weeks) {
            Row(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                for (day in week.days) {
                    HeatmapCell(
                        day = day,
                        isDark = isDark,
                        onDayClick = onDayClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeatmapCell(
    day: HeatmapDay,
    isDark: Boolean,
    onDayClick: ((DailyReading) -> Unit)?,
) {
    val cellColor = Color(HeatmapDataConverter.getIntensityColor(day.intensity, isDark))
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(cellColor)
            .then(
                if (day.hasReading && onDayClick != null) {
                    Modifier.clickable {
                        onDayClick(
                            DailyReading(
                                date = day.date,
                                minutes = day.minutes,
                                pages = day.pages,
                                booksCompleted = day.booksCompleted,
                                sessions = day.sessions,
                                wpm = day.wpm,
                            )
                        )
                    }
                } else {
                    Modifier
                }
            ),
    )
}

@Composable
fun CompactHeatmapCalendar(
    heatmapData: List<DailyReading>,
    modifier: Modifier = Modifier,
    colors: LibraryColors,
    cellSize: Dp = 10.dp,
    onDayClick: ((DailyReading) -> Unit)? = null,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5
    val days = heatmapData.takeLast(7)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        days.forEach { day ->
            Box(
                modifier = Modifier
                    .size(cellSize)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(HeatmapDataConverter.getIntensityColor(day.intensity, isDark)))
                    .then(
                        if (onDayClick != null) Modifier.clickable { onDayClick(day) } else Modifier
                    ),
            )
        }
        if (days.isEmpty()) {
            Text(
                text = "No reading activity",
                style = LibraryTypography.labelSmall.copy(color = colors.onSurfaceVariant),
            )
        }
    }
}
