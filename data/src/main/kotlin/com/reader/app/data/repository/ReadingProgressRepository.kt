package com.reader.app.data.repository

import com.reader.app.core.model.ReadingProgressEntity
import kotlinx.coroutines.flow.Flow

interface ReadingProgressRepository {

    suspend fun insert(progress: ReadingProgressEntity): Long

    suspend fun update(progress: ReadingProgressEntity): Int

    suspend fun deleteByAssetId(assetId: String): Int

    suspend fun getByAssetId(assetId: String): ReadingProgressEntity?

    fun observeByAssetId(assetId: String): Flow<ReadingProgressEntity?>

    suspend fun getRecentlyRead(limit: Int): List<ReadingProgressEntity>

    suspend fun getInProgress(): List<ReadingProgressEntity>

    suspend fun getCompleted(): List<ReadingProgressEntity>

    suspend fun getTotalReadingTime(): Long

    suspend fun getTotalSessions(): Int

    suspend fun getReadSince(since: Long): List<ReadingProgressEntity>

    suspend fun updatePosition(
        assetId: String,
        cfi: String,
        chapter: Int,
        chapterProgress: Float,
        completion: Int,
        sessionTime: Long
    ): Int

    suspend fun updatePdfPosition(
        assetId: String,
        page: Int,
        totalPages: Int,
        completion: Int,
        sessionTime: Long
    ): Int

    suspend fun incrementSessionCount(assetId: String): Int

    suspend fun updateReadingPreferences(
        assetId: String,
        mode: Int,
        fontScale: Float,
        theme: Int,
        lineSpacing: Float,
        margin: Int
    ): Int

    suspend fun getByDeviceId(deviceId: String): List<ReadingProgressEntity>

    // Reading Goals methods
    suspend fun updateDailyGoal(assetId: String, goalMinutes: Int): Int

    suspend fun updateStreak(assetId: String, streakCount: Int, lastGoalMetDate: Long): Int

    suspend fun updateReminderTime(assetId: String, reminderTime: Int): Int

    suspend fun getGoalData(assetId: String): GoalData?

    suspend fun getBooksWithGoals(): List<ReadingProgressEntity>

    // Daily reading time tracking
    suspend fun getTodayReadingMinutes(assetId: String): Int
}

data class GoalData(
    val dailyGoalMinutes: Int,
    val streakCount: Int,
    val lastGoalMetDate: Long,
    val reminderTimeMinutes: Int
)