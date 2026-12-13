package com.reader.app.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.reader.app.data.goal.GoalReachedReceiver
import java.util.concurrent.TimeUnit

/**
 * Scheduler for widget updates using WorkManager
 * - Periodic updates every 30 minutes
 * - Immediate updates when goal is reached
 */
class WidgetScheduler private constructor(private val context: Context) {

    companion object {
        @Volatile private var INSTANCE: WidgetScheduler? = null

        fun getInstance(context: Context): WidgetScheduler {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: WidgetScheduler(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    /**
     * Starts the periodic widget update schedule
     */
    fun schedulePeriodicUpdates() {
        val workRequest = PeriodicWorkRequest.Builder(WidgetUpdateWorker::class.java, WidgetUpdateWorker.UPDATE_INTERVAL_MINUTES, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WidgetUpdateWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )
    }

    /**
     * Cancels the periodic widget update schedule
     */
    fun cancelPeriodicUpdates() {
        WorkManager.getInstance(context).cancelUniqueWork(WidgetUpdateWorker.WORK_NAME)
    }

    /**
     * Triggers an immediate widget update (e.g., when goal is reached)
     */
    fun triggerImmediateUpdate() {
        val workRequest = androidx.work.OneTimeWorkRequest.Builder(GoalReachedWidgetWorker::class.java)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            GoalReachedWidgetWorker.WORK_NAME,
            androidx.work.ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }
}

/**
 * BroadcastReceiver for handling goal reached events and triggering immediate widget updates
 */
class WidgetGoalReachedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == GoalReachedReceiver.ACTION_GOAL_REACHED) {
            // Trigger immediate widget update
            WidgetScheduler.getInstance(context).triggerImmediateUpdate()
        }
    }
}

/**
 * BroadcastReceiver for handling widget update requests
 */
class WidgetUpdateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ReadingGoalWidget.ACTION_UPDATE_WIDGET) {
            // Trigger widget update
            ReadingGoalWidget.updateAllWidgets(context)
        }
    }
}