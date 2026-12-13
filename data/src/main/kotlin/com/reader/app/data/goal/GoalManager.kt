package com.reader.app.data.goal

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.OnLifecycleEvent
import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.ReadingProgressEntity
import com.reader.app.data.repository.ReadingProgressRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * GoalManager handles all reading goal logic including:
 * - Calculating goal progress
 * - Tracking streaks
 * - Scheduling/cancelling daily reminders
 * - Notifying when goals are reached
 */
@Singleton
class GoalManager @Inject constructor(
    private val context: Context,
    private val repository: ReadingProgressRepository,
    private val bookLookupRepository: BookLookupRepository
) : LifecycleObserver {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _goalProgress = MutableStateFlow<GoalProgress?>(null)
    val goalProgress: StateFlow<GoalProgress?> = _goalProgress

    companion object {
        private const val DEFAULT_GOAL_MINUTES = 20
        private const val MIN_GOAL_MINUTES = 5
        private const val MAX_GOAL_MINUTES = 120
        private const val DEFAULT_REMINDER_TIME_MINUTES = 1260 // 9 PM
        private const val REMINDER_REQUEST_CODE = 1001
        private const val GOAL_REACHED_ACTION = "com.reader.app.GOAL_REACHED"
        private const val EXTRA_ASSET_ID = "asset_id"
        private const val EXTRA_MINUTES_READ = "minutes_read"
        private const val EXTRA_STREAK_COUNT = "streak_count"

        // Singleton instance for non-Hilt access (e.g., from widgets)
        @Suppress("UNUSED_PARAMETER")
        @Volatile private var INSTANCE: GoalManager? = null

        fun getInstance(
            context: Context,
            repository: ReadingProgressRepository,
            bookLookupRepository: BookLookupRepository
        ): GoalManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: GoalManager(context.applicationContext, repository, bookLookupRepository).also { INSTANCE = it }
            }
        }

        // Overload for backward compatibility (will use default book lookup repo)
        fun getInstance(context: Context, repository: ReadingProgressRepository): GoalManager {
            return getInstance(context, repository, SimpleBookLookupRepository(context))
        }
    }

    init {
        // Initialize the singleton instance
        if (INSTANCE == null) {
            INSTANCE = this
        }
    }

    /**
     * Gets the current goal progress for a book
     */
    suspend fun getGoalProgress(assetId: String, minutesReadToday: Int = 0): GoalProgress? {
        val progressEntity = repository.getByAssetId(assetId)
            ?: return null

        val todayMinutes = if (minutesReadToday > 0) {
            minutesReadToday
        } else {
            repository.getTodayReadingMinutes(assetId)
        }

        // Fetch book details
        val book = bookLookupRepository.getBookByAssetId(assetId)

        return calculateGoalProgress(progressEntity, todayMinutes, book)
    }

    /**
     * Calculates goal progress from entity and today's minutes
     */
    private fun calculateGoalProgress(
        entity: ReadingProgressEntity,
        minutesReadToday: Int,
        book: BookEntity?
    ): GoalProgress {
        val goalMinutes = entity.dailyGoalMinutes.coerceIn(MIN_GOAL_MINUTES, MAX_GOAL_MINUTES)
        val progress = if (goalMinutes > 0) {
            minutesReadToday.toFloat() / goalMinutes
        } else {
            0f
        }
        val progressPercent = (progress * 100).toInt().coerceAtMost(150) // Cap at 150% for display
        val goalReached = minutesReadToday >= goalMinutes

        val bookTitle = book?.title ?: ""
        val bookAuthor = book?.author ?: ""
        val coverUrl = book?.coverUrl?.takeIf { it.isNotBlank() }

        return GoalProgress(
            assetId = entity.assetId,
            bookTitle = bookTitle,
            bookAuthor = bookAuthor,
            coverUrl = coverUrl,
            dailyGoalMinutes = goalMinutes,
            minutesReadToday = minutesReadToday,
            progress = progress,
            progressPercent = progressPercent,
            goalReached = goalReached,
            alreadyNotified = false, // Would need to track this separately
            streakCount = entity.streakCount,
            lastGoalMetDate = entity.lastGoalMetDate,
            reminderTimeMinutes = entity.reminderTimeMinutes,
            totalReadingTime = entity.totalReadingTime,
            sessionCount = entity.sessionCount
        )
    }

    /**
     * Updates the daily reading goal for a book
     */
    suspend fun updateDailyGoal(assetId: String, goalMinutes: Int): Boolean {
        val clampedMinutes = goalMinutes.coerceIn(MIN_GOAL_MINUTES, MAX_GOAL_MINUTES)
        val result = repository.updateDailyGoal(assetId, clampedMinutes)
        return result > 0
    }

    /**
     * Updates the reminder time for a book
     */
    suspend fun updateReminderTime(assetId: String, reminderTimeMinutes: Int): Boolean {
        val result = repository.updateReminderTime(assetId, reminderTimeMinutes)
        if (result > 0) {
            // Reschedule reminder if goal is active
            val entity = repository.getByAssetId(assetId)
            if (entity != null && entity.dailyGoalMinutes > 0) {
                scheduleDailyReminder(assetId)
            }
        }
        return result > 0
    }

    /**
     * Records reading time and checks if goal is reached
     * Returns true if goal was just reached (streak updated)
     */
    suspend fun recordReadingTime(assetId: String, minutesReadToday: Int): Boolean {
        val entity = repository.getByAssetId(assetId)
            ?: return false

        val goalMinutes = entity.dailyGoalMinutes.coerceIn(MIN_GOAL_MINUTES, MAX_GOAL_MINUTES)
        val wasGoalReached = entity.streakCount > 0 && entity.lastGoalMetDate == getTodayEpochDay()
        val isGoalReached = minutesReadToday >= goalMinutes

        var streakUpdated = false

        if (isGoalReached && !wasGoalReached) {
            // Goal just reached today - update streak
            val newStreakCount = calculateNewStreak(entity)
            val todayEpochDay = getTodayEpochDay()

            repository.updateStreak(assetId, newStreakCount, todayEpochDay)

            // Send goal reached broadcast
            sendGoalReachedBroadcast(assetId, minutesReadToday, newStreakCount)

            streakUpdated = true
        }

        return streakUpdated
    }

    /**
     * Calculates new streak count based on previous streak and last goal met date
     */
    private fun calculateNewStreak(entity: ReadingProgressEntity): Int {
        val todayEpochDay = getTodayEpochDay()
        val lastGoalMetDay = entity.lastGoalMetDate

        if (lastGoalMetDay == 0L) {
            return 1 // First time reaching goal
        }

        if (lastGoalMetDay == todayEpochDay - 1) {
            // Consecutive day
            return entity.streakCount + 1
        }

        // Streak broken
        return 1
    }

    /**
     * Gets today's date as epoch day (days since 1970-01-01)
     */
    private fun getTodayEpochDay(): Long {
        return TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())
    }

    /**
     * Schedules a daily reminder for the reading goal
     */
    suspend fun scheduleDailyReminder(assetId: String) {
        val entity = repository.getByAssetId(assetId)
            ?: return

        val goalMinutes = entity.dailyGoalMinutes
        if (goalMinutes <= 0) return

        val reminderTimeMinutes = entity.reminderTimeMinutes
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val intent = Intent(context, GoalReminderReceiver::class.java).apply {
            putExtra(EXTRA_ASSET_ID, assetId)
            action = GOAL_REACHED_ACTION // Reuse action for reminder
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REMINDER_REQUEST_CODE + assetId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Calculate next trigger time
        val calendar = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, reminderTimeMinutes / 60)
            set(Calendar.MINUTE, reminderTimeMinutes % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)

            // If time has passed today, schedule for tomorrow
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }

        // Use setExactAndAllowWhileIdle for Android 6.0+, fallback for older
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        } else {
            alarmManager.setExact(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        }
    }

    /**
     * Cancels the daily reminder for a book
     */
    fun cancelDailyReminder(assetId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, GoalReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REMINDER_REQUEST_CODE + assetId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    /**
     * Gets all books that have goals set
     */
    suspend fun getBooksWithGoals(): List<ReadingProgressEntity> {
        return repository.getBooksWithGoals()
    }

    /**
     * Sends a broadcast when a goal is reached and triggers immediate widget update
     */
    private fun sendGoalReachedBroadcast(assetId: String, minutesRead: Int, streakCount: Int) {
        val intent = Intent(GOAL_REACHED_ACTION).apply {
            putExtra(EXTRA_ASSET_ID, assetId)
            putExtra(EXTRA_MINUTES_READ, minutesRead)
            putExtra(EXTRA_STREAK_COUNT, streakCount)
            setPackage(context.packageName)
        }
        context.sendBroadcast(intent)

        // Trigger immediate widget update (the widget lives in the app module, so
        // data only broadcasts the request instead of referencing it directly).
        val widgetIntent = Intent("com.reader.app.widget.UPDATE_WIDGET").apply {
            setPackage(context.packageName)
        }
        context.sendBroadcast(widgetIntent)
    }

    /**
     * Updates goal progress in the UI flow
     */
    fun updateGoalProgress(assetId: String, minutesReadToday: Int) {
        scope.launch {
            val progress = getGoalProgress(assetId, minutesReadToday)
            _goalProgress.value = progress
        }
    }

    @OnLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    fun onDestroy() {
        scope.coroutineContext[Job]?.cancel()
    }
}

/**
 * Simple book lookup repository implementation for widget (non-Hilt context)
 * Uses the database directly to fetch book details
 */
private class SimpleBookLookupRepository(private val context: Context) :
    BookLookupRepository {

    private val bookDao = com.reader.app.core.database.AppDatabase.getInstance(context).bookDao()

    override suspend fun getBookByAssetId(assetId: String): BookEntity? {
        return bookDao.getByAssetId(assetId)
    }

    override suspend fun getBooksByAssetIds(assetIds: List<String>): List<BookEntity> {
        return bookDao.getByAssetIds(assetIds)
    }
}