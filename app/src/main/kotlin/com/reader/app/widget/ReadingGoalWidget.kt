package com.reader.app.widget

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.reader.app.MainActivity
import com.reader.app.core.database.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Home screen widget showing progress towards the daily reading goal.
 *
 * Each widget instance keeps its own configuration (selected book, size,
 * compact mode, streak visibility, daily goal override), written by
 * [WidgetConfigActivity] into [WIDGET_PREFS] using the app widget id as suffix.
 */
class ReadingGoalWidget : GlanceAppWidget() {

    companion object {
        const val WIDGET_PREFS = "reading_goal_widget_prefs"
        const val WIDGET_SIZE_KEY = "widget_size"
        const val SHOW_STREAK_KEY = "show_streak"
        const val SHOW_BOOK_COVER_KEY = "show_book_cover"
        const val COMPACT_MODE_KEY = "compact_mode"
        const val SELECTED_ASSET_ID_KEY = "selected_asset_id"
        const val REMINDER_TIME_KEY = "reminder_time"
        const val DAILY_GOAL_KEY = "daily_goal"

        const val ACTION_UPDATE_WIDGET = "com.reader.app.widget.UPDATE_WIDGET"
        const val ACTION_CONFIG_CHANGED = "com.reader.app.widget.CONFIG_CHANGED"
        const val ACTION_GOAL_REACHED = "com.reader.app.GOAL_REACHED"

        private const val AUTO_BOOK = "auto"

        /** Preferences backing the widget configuration. */
        fun preferences(context: Context): SharedPreferences =
            context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)

        /** Reads the configuration of one widget instance. */
        fun configFor(context: Context, widgetId: Int): WidgetConfig {
            val prefs = preferences(context)
            return WidgetConfig(
                size = prefs.getString("${WIDGET_SIZE_KEY}_$widgetId", "2x2") ?: "2x2",
                showStreak = prefs.getBoolean("${SHOW_STREAK_KEY}_$widgetId", true),
                showBookCover = prefs.getBoolean("${SHOW_BOOK_COVER_KEY}_$widgetId", true),
                compactMode = prefs.getBoolean("${COMPACT_MODE_KEY}_$widgetId", false),
                selectedAssetId = prefs
                    .getString("${SELECTED_ASSET_ID_KEY}_$widgetId", null)
                    ?.takeIf { it.isNotBlank() && it != AUTO_BOOK },
                dailyGoalMinutes = prefs.getInt("${DAILY_GOAL_KEY}_$widgetId", -1)
            )
        }

        /** Refreshes every widget instance. Safe to call from any thread. */
        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                val manager = GlanceAppWidgetManager(appContext)
                manager.getGlanceIds(ReadingGoalWidget::class.java).forEach { id ->
                    runCatching { ReadingGoalWidget().update(appContext, id) }
                }
            }
        }

        /** Refreshes a single widget instance. */
        fun updateWidget(context: Context, widgetId: Int) {
            val appContext = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                val manager = GlanceAppWidgetManager(appContext)
                manager.getGlanceIds(ReadingGoalWidget::class.java)
                    .firstOrNull { manager.getAppWidgetId(it) == widgetId }
                    ?.let { id -> runCatching { ReadingGoalWidget().update(appContext, id) } }
            }
        }

        /** Called when the daily goal is reached. */
        fun onGoalReached(context: Context) = updateAllWidgets(context)
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(0)

        val config = configFor(context, widgetId)
        val data = loadGoalData(context, config)

        provideContent {
            GlanceTheme {
                GoalWidgetContent(data, config)
            }
        }
    }

    private suspend fun loadGoalData(context: Context, config: WidgetConfig): WidgetGoalData {
        return try {
            val database = AppDatabase.getInstance(context)
            val progressDao = database.readingProgressDao()
            val bookDao = database.bookDao()

            val goals = progressDao.getBooksWithGoals()
            val selected = config.selectedAssetId
                ?.let { assetId -> goals.firstOrNull { it.assetId == assetId } }
                ?: goals.maxByOrNull { it.lastReadDate }
                ?: return WidgetGoalData.Empty

            val minutesRead = progressDao.getTodayReadingMinutes(
                selected.assetId,
                startOfToday()
            )
            val book = bookDao.getByAssetId(selected.assetId)
            val goalMinutes = (if (config.dailyGoalMinutes > 0) {
                config.dailyGoalMinutes
            } else {
                selected.dailyGoalMinutes
            }).coerceAtLeast(1)

            WidgetGoalData(
                bookTitle = book?.title ?: "Reading goal",
                coverUri = book?.coverUrl?.takeIf { it.isNotBlank() },
                minutesRead = minutesRead,
                goalMinutes = goalMinutes,
                streakCount = selected.streakCount
            )
        } catch (e: Exception) {
            WidgetGoalData.Empty
        }
    }

    private fun startOfToday(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}

/** Configuration of a single widget instance. */
data class WidgetConfig(
    val size: String,
    val showStreak: Boolean,
    val showBookCover: Boolean,
    val compactMode: Boolean,
    val selectedAssetId: String?,
    val dailyGoalMinutes: Int
) {
    /** 4x1 and compact mode use the single-line layout. */
    val isCompact: Boolean
        get() = compactMode || size == "4x1"
}

/** Data shown by the widget. */
data class WidgetGoalData(
    val bookTitle: String,
    val coverUri: String?,
    val minutesRead: Int,
    val goalMinutes: Int,
    val streakCount: Int
) {
    val progress: Float
        get() = if (goalMinutes <= 0) 0f else (minutesRead.toFloat() / goalMinutes).coerceIn(0f, 1f)

    val progressPercent: Int
        get() = (progress * 100).roundToInt()

    val isGoalReached: Boolean
        get() = minutesRead >= goalMinutes

    companion object {
        val Empty = WidgetGoalData(
            bookTitle = "Reading goal",
            coverUri = null,
            minutesRead = 0,
            goalMinutes = 20,
            streakCount = 0
        )
    }
}

@Composable
private fun GoalWidgetContent(data: WidgetGoalData, config: WidgetConfig) {
    val background = ColorProvider(Color(0xFFF7F4EE))
    val titleColor = ColorProvider(Color(0xFF3B3630))
    val accentColor = ColorProvider(Color(0xFF8A5A2B))
    val trackColor = ColorProvider(Color(0xFFE4DED2))
    val goalColor = ColorProvider(Color(0xFF2E7D32))

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(background)
            .padding(if (config.isCompact) 8.dp else 12.dp)
            .clickable(
                actionStartActivity(
                    android.content.Intent().setClassName(
                        "com.reader.app",
                        "com.reader.app.MainActivity",
                    )
                )
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (config.showBookCover && data.coverUri != null) {
                Image(
                    provider = androidx.glance.appwidget.ImageProvider(android.net.Uri.parse(data.coverUri)),
                    contentDescription = null,
                    modifier = GlanceModifier.size(if (config.isCompact) 28.dp else 36.dp)
                )
            }
            Column(
                modifier = GlanceModifier.defaultWeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = data.bookTitle,
                    maxLines = 1,
                    style = TextStyle(
                        color = titleColor,
                        fontSize = if (config.isCompact) 11.sp else 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
                Text(
                    text = "${data.minutesRead} / ${data.goalMinutes} min",
                    style = TextStyle(
                        color = if (data.isGoalReached) goalColor else accentColor,
                        fontSize = if (config.isCompact) 10.sp else 12.sp
                    )
                )
            }
            Text(
                text = "${data.progressPercent}%",
                style = TextStyle(
                    color = titleColor,
                    fontSize = if (config.isCompact) 11.sp else 12.sp,
                    fontWeight = FontWeight.Medium
                )
            )
        }

        // Progress bar: two weighted boxes give a proper fill at any widget width.
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(top = if (config.isCompact) 4.dp else 8.dp)
                .height(if (config.isCompact) 6.dp else 8.dp)
                .background(trackColor),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (data.progress > 0f) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxHeight()
                        .defaultWeight()
                        .background(if (data.isGoalReached) goalColor else accentColor)
                ) { }
            }
            if (data.progress < 1f) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxHeight()
                        .defaultWeight()
                ) { }
            }
        }

        if (config.showStreak && data.streakCount > 0) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(top = if (config.isCompact) 3.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "${data.streakCount} day streak",
                    style = TextStyle(
                        color = accentColor,
                        fontSize = if (config.isCompact) 10.sp else 12.sp
                    )
                )
            }
        }
    }
}

/** Glance receiver declared in AndroidManifest.xml. */
class ReadingGoalWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ReadingGoalWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ReadingGoalWidget.ACTION_UPDATE_WIDGET ||
            intent.action == ReadingGoalWidget.ACTION_GOAL_REACHED ||
            intent.action == ReadingGoalWidget.ACTION_CONFIG_CHANGED
        ) {
            ReadingGoalWidget.updateAllWidgets(context)
        }
    }
}
