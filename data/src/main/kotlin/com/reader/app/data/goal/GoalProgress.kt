package com.reader.app.data.goal

import kotlinx.serialization.Serializable

/**
 * GoalProgress represents the current state of a reading goal for display in UI/widgets.
 * This is a simplified view model derived from ReadingProgressEntity.
 */
@Serializable
data class GoalProgress(
    /** The book's unique identifier */
    val assetId: String,

    /** The book's title */
    val bookTitle: String,

    /** The book's author */
    val bookAuthor: String,

    /** The book's cover image URL */
    val coverUrl: String?,

    /** Daily reading goal in minutes */
    val dailyGoalMinutes: Int,

    /** Minutes read today */
    val minutesReadToday: Int,

    /** Progress as a float 0.0 - 1.0 (can exceed 1.0 if over goal) */
    val progress: Float,

    /** Progress as percentage 0-100+ */
    val progressPercent: Int,

    /** Whether the daily goal has been reached */
    val goalReached: Boolean,

    /** Whether the goal was just reached and user hasn't been notified yet */
    val alreadyNotified: Boolean,

    /** Current streak count (consecutive days meeting goal) */
    val streakCount: Int,

    /** Last date when goal was met (epoch day) */
    val lastGoalMetDate: Long,

    /** Preferred reminder time in minutes from midnight */
    val reminderTimeMinutes: Int,

    /** Total reading time across all sessions in seconds */
    val totalReadingTime: Long,

    /** Total reading sessions count */
    val sessionCount: Int
) {
    /** Whether there's an active streak */
    val hasStreak: Boolean
        get() = streakCount > 0

    /** Formatted progress text (e.g., "15 / 20 min") */
    val progressText: String
        get() = "$minutesReadToday / $dailyGoalMinutes min"

    /** Formatted streak text (e.g., "7 day streak") */
    val streakText: String
        get() = "$streakCount day streak"

    /** Completion status text */
    val statusText: String
        get() = when {
            goalReached -> "Goal reached! 🎉"
            streakCount > 0 -> "${streakCount} day streak 🔥"
            else -> "$minutesReadToday min of $dailyGoalMinutes min"
        }
}