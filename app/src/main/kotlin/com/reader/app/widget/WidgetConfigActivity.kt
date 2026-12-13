package com.reader.app.widget
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.Spinner
import android.widget.TimePicker
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.reader.app.R
import com.reader.app.data.repository.ReadingProgressRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar
import androidx.compose.foundation.layout.size
/** * Configuration Activity for the Reading Goal Widget * Allows user to: * - Select widget size (2x2, 4x2, 4x1) * - Toggle: show streak, show book cover, compact mode * - Select reminder time * - Select which book to track (optional) */class WidgetConfigActivity : AppCompatActivity() {
private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
private var widgetSize = "2x2"
private var showStreak = true
private var showBookCover = true
private var compactMode = false
private var selectedAssetId: String? = null
private var reminderHour = 21 // 9 PM default
private var reminderMinute = 0
private lateinit var sizeSpinner: Spinner
private lateinit var streakCheckBox: CheckBox
private lateinit var bookCoverCheckBox: CheckBox
private lateinit var compactModeCheckBox: CheckBox
private lateinit var bookSpinner: Spinner
private lateinit var timePicker: TimePicker
private lateinit var goalMinutesEditText: EditText
private val sizeOptions = arrayOf(
"2x2" to getString(R.string.widget_size_2x2),
"4x2" to getString(R.string.widget_size_4x2),
"4x1" to getString(R.string.widget_size_4x1)
)
private var bookOptions: List<Pair<String, String>> = emptyList() // (assetId, displayName)
override fun onCreate(savedInstanceState: Bundle?) {
super.onCreate(savedInstanceState)
setContentView(R.layout.activity_widget_config)
// Get widget ID from intent
val extras = intent.extras
if (extras != null) {
widgetId = extras.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
}
// If no valid widget ID, finish
if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
finish()
return
}
// Load existing preferences
loadPreferences()
// Initialize views
initViews()
// Load books with goals
loadBooksWithGoals()
}
private fun initViews() {
sizeSpinner = findViewById(R.id.spinner_widget_size)
streakCheckBox = findViewById(R.id.checkbox_show_streak)
bookCoverCheckBox = findViewById(R.id.checkbox_show_book_cover)
compactModeCheckBox = findViewById(R.id.checkbox_compact_mode)
bookSpinner = findViewById(R.id.spinner_book)
timePicker = findViewById(R.id.time_picker_reminder)
goalMinutesEditText = findViewById(R.id.edit_text_daily_goal)
// Setup size spinner
val sizeAdapter = ArrayAdapter<String>(
this,
android.R.layout.simple_spinner_item,
sizeOptions.map { it.second }.toTypedArray()
)
sizeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
sizeSpinner.adapter = sizeAdapter
sizeSpinner.setSelection(sizeOptions.indexOfFirst { it.first == widgetSize }.coerceAtLeast(0))
sizeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
widgetSize = sizeOptions[position].first
}
override fun onNothingSelected(parent: AdapterView<*>?) {}
}
// Setup checkboxes
streakCheckBox.isChecked = showStreak
bookCoverCheckBox.isChecked = showBookCover
compactModeCheckBox.isChecked = compactMode
streakCheckBox.setOnCheckedChangeListener { _, isChecked -> showStreak = isChecked }
bookCoverCheckBox.setOnCheckedChangeListener { _, isChecked -> showBookCover = isChecked }
compactModeCheckBox.setOnCheckedChangeListener { _, isChecked -> compactMode = isChecked }
// Setup time picker
if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
timePicker.hour = reminderHour
timePicker.minute = reminderMinute
} else {
timePicker.currentHour = reminderHour
timePicker.currentMinute = reminderMinute
}
timePicker.setOnTimeChangedListener { _, hour, minute ->
reminderHour = hour
reminderMinute = minute
}
// Set default goal minutes
goalMinutesEditText.setText("20")
// Setup save button
findViewById<View>(R.id.button_save).setOnClickListener { saveConfiguration() }
findViewById<View>(R.id.button_cancel).setOnClickListener { cancelConfiguration() }
}
private fun loadPreferences() {
val prefs = getSharedPreferences(ReadingGoalWidget.WIDGET_PREFS, Context.MODE_PRIVATE)
widgetSize = prefs.getString("${ReadingGoalWidget.WIDGET_SIZE_KEY}_$widgetId", "2x2") ?: "2x2"
showStreak = prefs.getBoolean("${ReadingGoalWidget.SHOW_STREAK_KEY}_$widgetId", true)
showBookCover = prefs.getBoolean("${ReadingGoalWidget.SHOW_BOOK_COVER_KEY}_$widgetId", true)
compactMode = prefs.getBoolean("${ReadingGoalWidget.COMPACT_MODE_KEY}_$widgetId", false)
selectedAssetId = prefs.getString("${ReadingGoalWidget.SELECTED_ASSET_ID_KEY}_$widgetId", null)
// Load reminder time
val reminderTime = prefs.getInt("${ReadingGoalWidget.REMINDER_TIME_KEY}_$widgetId", -1)
if (reminderTime != -1) {
reminderHour = reminderTime / 60
reminderMinute = reminderTime % 60
}
}
private fun loadBooksWithGoals() {
scope.launch {
try {
val repository = getRepository()
val booksWithGoals = repository.getBooksWithGoals()
val options = booksWithGoals.map { book ->
val displayName = book.assetId
book.assetId to displayName
}.toList()
// Add "Auto (most recent)" option at the beginning
val autoOption = Pair("auto", getString(R.string.widget_select_book))
bookOptions = listOf(autoOption) + options
runOnUiThread {
setupBookSpinner()
}
} catch (e: Exception) {
Log.e("WidgetConfig", "Error loading books", e)
}
}
}
private fun setupBookSpinner() {
val bookAdapter = ArrayAdapter<String>(
this,
android.R.layout.simple_spinner_item,
bookOptions.map { it.second }.toTypedArray()
)
bookAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
bookSpinner.adapter = bookAdapter
// Set selection to match current assetId
val selectedIndex = bookOptions.indexOfFirst { it.first == (selectedAssetId ?: "auto") }.coerceAtLeast(0)
bookSpinner.setSelection(selectedIndex)
bookSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
val selected = bookOptions[position].first
selectedAssetId = if (selected == "auto") null else selected
}
override fun onNothingSelected(parent: AdapterView<*>?) {}
}
}
private fun saveConfiguration() {
// Validate daily goal
val goalMinutesText = goalMinutesEditText.text.toString().trim()
val goalMinutes = goalMinutesText.toIntOrNull() ?: 20
if (goalMinutes < 5 || goalMinutes > 120) {
goalMinutesEditText.error = "Goal must be between 5 and 120 minutes"
return
}
// Get reminder time from time picker
val reminderTimeMinutes = reminderHour * 60 + reminderMinute
// Save preferences
val prefs = getSharedPreferences(ReadingGoalWidget.WIDGET_PREFS, Context.MODE_PRIVATE)
prefs.edit()
.putString("${ReadingGoalWidget.WIDGET_SIZE_KEY}_$widgetId", widgetSize)
.putBoolean("${ReadingGoalWidget.SHOW_STREAK_KEY}_$widgetId", showStreak)
.putBoolean("${ReadingGoalWidget.SHOW_BOOK_COVER_KEY}_$widgetId", showBookCover)
.putBoolean("${ReadingGoalWidget.COMPACT_MODE_KEY}_$widgetId", compactMode)
.putString("${ReadingGoalWidget.SELECTED_ASSET_ID_KEY}_$widgetId", selectedAssetId)
.putInt("${ReadingGoalWidget.REMINDER_TIME_KEY}_$widgetId", reminderTimeMinutes)
.putInt("${ReadingGoalWidget.DAILY_GOAL_KEY}_$widgetId", goalMinutes)
.apply()
// Update the widget
ReadingGoalWidget.updateWidget(this, widgetId)
// Return result
val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
setResult(Activity.RESULT_OK, resultValue)
finish()
}
private fun cancelConfiguration() {
val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
setResult(Activity.RESULT_CANCELED, resultValue)
finish()
}
private fun getRepository(): ReadingProgressRepository {
val app = applicationContext as? com.reader.app.ReaderApplication
return app?.repository ?: error("Application repository is not initialized")
}
override fun onDestroy() {
scope.coroutineContext[Job]?.cancel()
super.onDestroy()
}}
