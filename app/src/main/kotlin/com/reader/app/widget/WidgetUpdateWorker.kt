package com.reader.app.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Worker for periodic widget updates (every 30 minutes)
 * Updates all widget instances with latest reading goal progress
 */
class WidgetUpdateWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            withContext(Dispatchers.IO) {
                // Update all widget instances
                ReadingGoalWidget.updateAllWidgets(applicationContext)
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "widget_update_work"
        const val UPDATE_INTERVAL_MINUTES = 30L
    }
}

/**
 * Worker for immediate widget update when goal is reached
 */
class GoalReachedWidgetWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            withContext(Dispatchers.IO) {
                // Update all widget instances immediately
                ReadingGoalWidget.updateAllWidgets(applicationContext)
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "goal_reached_widget_work"
    }
}
