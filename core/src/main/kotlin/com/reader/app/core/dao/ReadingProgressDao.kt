package com.reader.app.core.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.reader.app.core.model.ReadingProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadingProgressDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(progress: ReadingProgressEntity): Long

    @Update
    suspend fun update(progress: ReadingProgressEntity): Int

    @Query("DELETE FROM reading_progress WHERE asset_id = :assetId")
    suspend fun deleteByAssetId(assetId: String): Int

    @Query("SELECT * FROM reading_progress WHERE asset_id = :assetId")
    suspend fun getByAssetId(assetId: String): ReadingProgressEntity?

    @Query("SELECT * FROM reading_progress WHERE asset_id = :assetId")
    fun observeByAssetId(assetId: String): Flow<ReadingProgressEntity?>

    @Query("SELECT * FROM reading_progress ORDER BY last_read_date DESC LIMIT :limit")
    suspend fun getRecentlyRead(limit: Int): List<ReadingProgressEntity>

    @Query("SELECT * FROM reading_progress WHERE completion_percentage > 0 AND completion_percentage < 100 ORDER BY last_read_date DESC")
    suspend fun getInProgress(): List<ReadingProgressEntity>

    @Query("SELECT * FROM reading_progress WHERE completion_percentage = 100 ORDER BY last_read_date DESC")
    suspend fun getCompleted(): List<ReadingProgressEntity>

    @Query("SELECT SUM(total_reading_time) FROM reading_progress")
    suspend fun getTotalReadingTime(): Long

    @Query("SELECT SUM(session_count) FROM reading_progress")
    suspend fun getTotalSessions(): Int

    @Query("SELECT * FROM reading_progress WHERE last_read_date > :since ORDER BY last_read_date DESC")
    suspend fun getReadSince(since: Long): List<ReadingProgressEntity>

    @Query("UPDATE reading_progress SET current_cfi = :cfi, current_chapter = :chapter, chapter_progress = :chapterProgress, completion_percentage = :completion, last_read_date = :timestamp, session_reading_time = session_reading_time + :sessionTime, total_reading_time = total_reading_time + :sessionTime WHERE asset_id = :assetId")
    suspend fun updatePosition(
        assetId: String,
        cfi: String,
        chapter: Int,
        chapterProgress: Float,
        completion: Int,
        sessionTime: Long,
        timestamp: Long
    ): Int

    @Query("UPDATE reading_progress SET last_page = :page, total_pages = :totalPages, completion_percentage = :completion, last_read_date = :timestamp, session_reading_time = session_reading_time + :sessionTime, total_reading_time = total_reading_time + :sessionTime WHERE asset_id = :assetId")
    suspend fun updatePdfPosition(
        assetId: String,
        page: Int,
        totalPages: Int,
        completion: Int,
        sessionTime: Long,
        timestamp: Long
    ): Int

    @Query("UPDATE reading_progress SET session_count = session_count + 1, last_read_date = :timestamp WHERE asset_id = :assetId")
    suspend fun incrementSessionCount(assetId: String, timestamp: Long): Int

    @Query("UPDATE reading_progress SET reading_mode = :mode, font_scale = :fontScale, theme = :theme, line_spacing = :lineSpacing, margin = :margin WHERE asset_id = :assetId")
    suspend fun updateReadingPreferences(
        assetId: String,
        mode: Int,
        fontScale: Float,
        theme: Int,
        lineSpacing: Float,
        margin: Int
    ): Int

    @Query("SELECT * FROM reading_progress WHERE device_id = :deviceId ORDER BY last_read_date DESC")
    suspend fun getByDeviceId(deviceId: String): List<ReadingProgressEntity>

    // Reading Goals methods
    @Query("UPDATE reading_progress SET daily_goal_minutes = :goalMinutes WHERE asset_id = :assetId")
    suspend fun updateDailyGoal(assetId: String, goalMinutes: Int): Int

    @Query("UPDATE reading_progress SET streak_count = :streakCount, last_goal_met_date = :lastGoalMetDate WHERE asset_id = :assetId")
    suspend fun updateStreak(assetId: String, streakCount: Int, lastGoalMetDate: Long): Int

    @Query("UPDATE reading_progress SET reminder_time_minutes = :reminderTime WHERE asset_id = :assetId")
    suspend fun updateReminderTime(assetId: String, reminderTime: Int): Int

    @Query("SELECT daily_goal_minutes AS dailyGoalMinutes, streak_count AS streakCount, last_goal_met_date AS lastGoalMetDate, reminder_time_minutes AS reminderTimeMinutes FROM reading_progress WHERE asset_id = :assetId")
    suspend fun getGoalData(assetId: String): GoalData?

    @Query("SELECT * FROM reading_progress WHERE daily_goal_minutes > 0 ORDER BY last_read_date DESC")
    suspend fun getBooksWithGoals(): List<ReadingProgressEntity>

    // Daily reading time tracking
    @Query("SELECT CASE WHEN last_read_date >= :todayStart THEN session_reading_time / 60 ELSE 0 END FROM reading_progress WHERE asset_id = :assetId")
    suspend fun getTodayReadingMinutes(assetId: String, todayStart: Long): Int
}

data class GoalData(
    val dailyGoalMinutes: Int,
    val streakCount: Int,
    val lastGoalMetDate: Long,
    val reminderTimeMinutes: Int
)
