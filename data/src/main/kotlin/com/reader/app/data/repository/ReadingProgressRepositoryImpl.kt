package com.reader.app.data.repository

import com.reader.app.core.dao.ReadingProgressDao
import com.reader.app.core.model.ReadingProgressEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReadingProgressRepositoryImpl @Inject constructor(
    private val readingProgressDao: ReadingProgressDao
) : ReadingProgressRepository {

    override suspend fun insert(progress: ReadingProgressEntity): Long = readingProgressDao.insert(progress)

    override suspend fun update(progress: ReadingProgressEntity): Int = readingProgressDao.update(progress)

    override suspend fun deleteByAssetId(assetId: String): Int = readingProgressDao.deleteByAssetId(assetId)

    override suspend fun getByAssetId(assetId: String): ReadingProgressEntity? = readingProgressDao.getByAssetId(assetId)

    override fun observeByAssetId(assetId: String): Flow<ReadingProgressEntity?> = readingProgressDao.observeByAssetId(assetId)

    override suspend fun getRecentlyRead(limit: Int): List<ReadingProgressEntity> = readingProgressDao.getRecentlyRead(limit)

    override suspend fun getInProgress(): List<ReadingProgressEntity> = readingProgressDao.getInProgress()

    override suspend fun getCompleted(): List<ReadingProgressEntity> = readingProgressDao.getCompleted()

    override suspend fun getTotalReadingTime(): Long = readingProgressDao.getTotalReadingTime()

    override suspend fun getTotalSessions(): Int = readingProgressDao.getTotalSessions()

    override suspend fun getReadSince(since: Long): List<ReadingProgressEntity> = readingProgressDao.getReadSince(since)

    override suspend fun updatePosition(
        assetId: String,
        cfi: String,
        chapter: Int,
        chapterProgress: Float,
        completion: Int,
        sessionTime: Long
    ): Int = readingProgressDao.updatePosition(
        assetId, cfi, chapter, chapterProgress, completion, sessionTime, System.currentTimeMillis()
    )

    override suspend fun updatePdfPosition(
        assetId: String,
        page: Int,
        totalPages: Int,
        completion: Int,
        sessionTime: Long
    ): Int = readingProgressDao.updatePdfPosition(
        assetId, page, totalPages, completion, sessionTime, System.currentTimeMillis()
    )

    override suspend fun incrementSessionCount(assetId: String): Int = readingProgressDao.incrementSessionCount(assetId, System.currentTimeMillis())

    override suspend fun updateReadingPreferences(
        assetId: String,
        mode: Int,
        fontScale: Float,
        theme: Int,
        lineSpacing: Float,
        margin: Int
    ): Int = readingProgressDao.updateReadingPreferences(assetId, mode, fontScale, theme, lineSpacing, margin)

    override suspend fun getByDeviceId(deviceId: String): List<ReadingProgressEntity> = readingProgressDao.getByDeviceId(deviceId)

    // Reading Goals methods
    override suspend fun updateDailyGoal(assetId: String, goalMinutes: Int): Int = readingProgressDao.updateDailyGoal(assetId, goalMinutes)

    override suspend fun updateStreak(assetId: String, streakCount: Int, lastGoalMetDate: Long): Int = readingProgressDao.updateStreak(assetId, streakCount, lastGoalMetDate)

    override suspend fun updateReminderTime(assetId: String, reminderTime: Int): Int = readingProgressDao.updateReminderTime(assetId, reminderTime)

    override suspend fun getGoalData(assetId: String): GoalData? =
        readingProgressDao.getGoalData(assetId)?.let { data ->
            GoalData(
                dailyGoalMinutes = data.dailyGoalMinutes,
                streakCount = data.streakCount,
                lastGoalMetDate = data.lastGoalMetDate,
                reminderTimeMinutes = data.reminderTimeMinutes
            )
        }

    override suspend fun getBooksWithGoals(): List<ReadingProgressEntity> = readingProgressDao.getBooksWithGoals()

    // Daily reading time tracking
    override suspend fun getTodayReadingMinutes(assetId: String): Int {
        val todayStart = getTodayStart()
        return readingProgressDao.getTodayReadingMinutes(assetId, todayStart)
    }

    private fun getTodayStart(): Long {
        val calendar = java.util.Calendar.getInstance()
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}
