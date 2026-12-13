package com.reader.app.core.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * ReadingProgressEntity stores detailed reading position and progress data.
 * Separate from BookEntity for more granular tracking and history.
 */
@Entity(
    tableName = "reading_progress",
    indices = [
        Index(value = ["asset_id"], unique = true),
        Index(value = ["last_read_date"]),
        Index(value = ["completion_percentage"]),
    ],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["asset_id"],
            childColumns = ["asset_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
@Serializable
data class ReadingProgressEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "asset_id")
    val assetId: String,

    /**
     * Current CFI position in the book
     */
    @ColumnInfo(name = "current_cfi")
    val currentCfi: String = "",

    /**
     * Current chapter/spine index
     */
    @ColumnInfo(name = "current_chapter")
    val currentChapter: Int = 0,

    /**
     * Total chapters in the book
     */
    @ColumnInfo(name = "total_chapters")
    val totalChapters: Int = 0,

    /**
     * Progress within current chapter (0.0 - 1.0)
     */
    @ColumnInfo(name = "chapter_progress")
    val chapterProgress: Float = 0.0f,

    /**
     * Overall book completion percentage (0 - 100)
     */
    @ColumnInfo(name = "completion_percentage")
    val completionPercentage: Int = 0,

    /**
     * Total reading time in seconds for this session
     */
    @ColumnInfo(name = "session_reading_time")
    val sessionReadingTime: Long = 0,

    /**
     * Total reading time in seconds across all sessions
     */
    @ColumnInfo(name = "total_reading_time")
    val totalReadingTime: Long = 0,

    /**
     * Number of reading sessions
     */
    @ColumnInfo(name = "session_count")
    val sessionCount: Int = 0,

    /**
     * Last page/location read (for PDF/fixed layout)
     */
    @ColumnInfo(name = "last_page")
    val lastPage: Int = 0,

    /**
     * Total pages in book (for PDF/fixed layout)
     */
    @ColumnInfo(name = "total_pages")
    val totalPages: Int = 0,

    /**
     * Scroll position percentage within current chapter (0.0 - 1.0)
     */
    @ColumnInfo(name = "scroll_position")
    val scrollPosition: Float = 0.0f,

    /**
     * Reading mode: 0 = paginated, 1 = scroll, 2 = audio
     */
    @ColumnInfo(name = "reading_mode")
    val readingMode: Int = 0,

    /**
     * Font size multiplier
     */
    @ColumnInfo(name = "font_scale")
    val fontScale: Float = 1.0f,

    /**
     * Theme: 0 = system, 1 = light, 2 = dark, 3 = sepia
     */
    @ColumnInfo(name = "theme")
    val theme: Int = 0,

    /**
     * Line spacing multiplier
     */
    @ColumnInfo(name = "line_spacing")
    val lineSpacing: Float = 1.4f,

    /**
     * Margin setting
     */
    @ColumnInfo(name = "margin")
    val margin: Int = 0,

    @ColumnInfo(name = "last_read_date")
    val lastReadDate: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "created_date")
    val createdDate: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "device_id")
    val deviceId: String = "",

    // Reading Goals fields
    /**
     * Daily reading goal in minutes (5-120, default 20)
     */
    @ColumnInfo(name = "daily_goal_minutes")
    val dailyGoalMinutes: Int = 20,

    /**
     * Current streak of consecutive days meeting the goal
     */
    @ColumnInfo(name = "streak_count")
    val streakCount: Int = 0,

    /**
     * Last date when the daily goal was met (epoch day)
     */
    @ColumnInfo(name = "last_goal_met_date")
    val lastGoalMetDate: Long = 0,

    /**
     * Preferred reminder time in minutes from midnight (default 9 PM = 1260)
     */
    @ColumnInfo(name = "reminder_time_minutes")
    val reminderTimeMinutes: Int = 1260
) {
    companion object {
        const val MODE_PAGINATED = 0
        const val MODE_SCROLL = 1
        const val MODE_AUDIO = 2

        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2
        const val THEME_SEPIA = 3

        const val DEFAULT_DAILY_GOAL_MINUTES = 20
        const val MIN_DAILY_GOAL_MINUTES = 5
        const val MAX_DAILY_GOAL_MINUTES = 120
        const val DEFAULT_REMINDER_TIME_MINUTES = 1260 // 9 PM

        fun create(
            assetId: String,
            deviceId: String = ""
        ): ReadingProgressEntity {
            val now = System.currentTimeMillis()
            return ReadingProgressEntity(
                assetId = assetId,
                lastReadDate = now,
                createdDate = now,
                deviceId = deviceId,
                dailyGoalMinutes = DEFAULT_DAILY_GOAL_MINUTES,
                streakCount = 0,
                lastGoalMetDate = 0,
                reminderTimeMinutes = DEFAULT_REMINDER_TIME_MINUTES
            )
        }
    }

    val isFinished: Boolean
        get() = completionPercentage >= 100

    val formattedTotalTime: String
        get() {
            val hours = totalReadingTime / 3600
            val minutes = (totalReadingTime % 3600) / 60
            if (hours > 0) return "${hours}h ${minutes}m"
            return "${minutes}m"
        }
}
