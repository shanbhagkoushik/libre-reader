package com.reader.app.data.goal

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.reader.app.data.R

/**
 * BroadcastReceiver for daily reading goal reminders
 * Triggered by AlarmManager at the user's configured reminder time
 */
class GoalReminderReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "reading_goal_reminders"
        const val NOTIFICATION_ID = 1001
        const val ACTION_GOAL_REMINDER = "com.reader.app.GOAL_REMINDER"
        const val EXTRA_ASSET_ID = "asset_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val assetId = intent.getStringExtra(EXTRA_ASSET_ID)
            ?: return

        // Create notification channel for Android 8.0+
        createNotificationChannel(context)

        // Create intent to open the app on the library screen. The data module
        // cannot reference the app's Activity class, so resolve the launcher
        // intent through the package manager instead.
        val appIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply {
                action = Intent.ACTION_VIEW
                putExtra("open_library", true)
                putExtra("asset_id", assetId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }

        val pendingIntent = appIntent?.let {
            PendingIntent.getActivity(
                context,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        // Build notification
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_reading)
            .setContentTitle("Reading Reminder")
            .setContentText("Time to read! Open your book and make progress on your daily goal.")
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("Time to read! Open your book and make progress on your daily goal."))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()

        // Show notification
        val notificationManager = ContextCompat.getSystemService(context, NotificationManager::class.java)
        notificationManager?.notify(assetId.hashCode(), notification)
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Reading Goal Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily reminders to reach your reading goal"
                enableVibration(false)
                setShowBadge(true)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }
}

/**
 * BroadcastReceiver for goal reached events
 * Used to trigger immediate widget updates when goal is reached
 */
class GoalReachedReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_GOAL_REACHED = "com.reader.app.GOAL_REACHED"
        const val ACTION_UPDATE_WIDGET = "com.reader.app.widget.UPDATE_WIDGET"
        const val EXTRA_ASSET_ID = "asset_id"
        const val EXTRA_MINUTES_READ = "minutes_read"
        const val EXTRA_STREAK_COUNT = "streak_count"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val assetId = intent.getStringExtra(EXTRA_ASSET_ID)
            ?: return

        val minutesRead = intent.getIntExtra(EXTRA_MINUTES_READ, 0)
        val streakCount = intent.getIntExtra(EXTRA_STREAK_COUNT, 0)

        // Trigger widget update for this asset
        triggerWidgetUpdate(context, assetId)
    }

    private fun triggerWidgetUpdate(context: Context, assetId: String) {
        // Ask the widget receiver (in the app module) to refresh. Broadcast action
        // matches ReadingGoalWidget.ACTION_UPDATE_WIDGET.
        val updateIntent = Intent(ACTION_UPDATE_WIDGET).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_ASSET_ID, assetId)
        }
        context.sendBroadcast(updateIntent)
    }
}
