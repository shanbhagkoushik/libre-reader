package com.reader.app.features.annotations.settings

import android.content.Context
import androidx.annotation.FloatRange
import androidx.annotation.IntRange
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Default highlight colors matching Apple Books
 */
enum class DefaultHighlightColor(
    val id: Int,
    val displayName: String,
    val cssColor: String
) {
    YELLOW(0, "Yellow", "#FFEB3B"),
    GREEN(1, "Green", "#4CAF50"),
    BLUE(2, "Blue", "#2196F3"),
    PINK(3, "Pink", "#E91E63"),
    PURPLE(4, "Purple", "#9C27B0"),
    RED(5, "Red", "#F44336");

    companion object {
        fun fromId(id: Int): DefaultHighlightColor = values().firstOrNull { it.id == id } ?: YELLOW
    }
}

/**
 * Annotation sync strategy
 */
enum class SyncStrategy {
    LAST_WRITE_WINS,      // Automatic: keep the most recently modified
    MANUAL_MERGE,         // Manual: prompt user to resolve conflicts
    KEEP_LOCAL,           // Always keep local changes
    KEEP_REMOTE           // Always accept remote changes
}

/**
 * Export format options
 */
enum class ExportFormat {
    JSON,                 // Full fidelity JSON
    MARKDOWN,             // Human-readable Markdown (Obsidian-compatible)
    WEB_ANNOTATIONS,      // W3C Web Annotations standard
    CSV,                  // Spreadsheet compatible
    PLAIN_TEXT            // Simple text backup
}

/**
 * Settings for annotations feature
 * Persists user preferences via SharedPreferences
 */
data class AnnotationsSettings(
    /** Default highlight color for new annotations */
    val defaultHighlightColor: DefaultHighlightColor = DefaultHighlightColor.YELLOW,

    /** Automatically show note editor when creating a highlight */
    val autoShowNoteEditor: Boolean = false,

    /** Enable annotation sync across devices */
    val syncAnnotationsEnabled: Boolean = true,

    /** Sync strategy for conflict resolution */
    val syncStrategy: SyncStrategy = SyncStrategy.LAST_WRITE_WINS,

    /** Show underline as an annotation type option */
    val showUnderlineOption: Boolean = true,

    /** Show bookmark as an annotation type option */
    val showBookmarkOption: Boolean = true,

    /** Default annotation type when creating new annotation */
    val defaultAnnotationType: AnnotationTypeSetting = AnnotationTypeSetting.HIGHLIGHT,

    /** Maximum number of annotations to show in recents */
    val maxRecentAnnotations: Int = 50,

    /** Enable haptic feedback on annotation actions */
    val hapticFeedbackEnabled: Boolean = true,

    /** Show note indicators in reader */
    val showNoteIndicators: Boolean = true,

    /** Auto-expand note indicators on tap */
    val autoExpandNotes: Boolean = false,

    /** Default export format */
    val defaultExportFormat: ExportFormat = ExportFormat.MARKDOWN,

    /** Include metadata in exports */
    val includeMetadataInExport: Boolean = true,

    /** Group exports by chapter */
    val groupExportsByChapter: Boolean = true,

    /** Sync interval in minutes (0 = manual only) */
    @IntRange(from = 0, to = 1440)
    val syncIntervalMinutes: Int = 15,

    /** Maximum annotation note length */
    @IntRange(from = 100, to = 10000)
    val maxNoteLength: Int = 5000,

    /** Show annotation count badges */
    val showAnnotationBadges: Boolean = true,

    /** Highlight opacity (0.1 - 1.0) */
    @FloatRange(from = 0.1, to = 1.0)
    val highlightOpacity: Float = 0.4f,

    /** Underline thickness in dp */
    @FloatRange(from = 1.0, to = 4.0)
    val underlineThickness: Float = 2.0f,

    /** Enable rich text in notes (future feature) */
    val enableRichTextNotes: Boolean = false
) {
    /** Annotation type setting for defaults */
    enum class AnnotationTypeSetting {
        HIGHLIGHT,
        NOTE,
        UNDERLINE,
        BOOKMARK
    }

    companion object {
        private const val PREFS_NAME = "annotations_settings"
        private const val KEY_SETTINGS = "annotations_settings_json"

        /** Default settings instance */
        val DEFAULT = AnnotationsSettings()

        /** Load settings from SharedPreferences */
        fun load(context: Context): AnnotationsSettings {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_SETTINGS, null)
            return if (json != null) {
                try {
                    fromJson(JSONObject(json))
                } catch (e: Exception) {
                    e.printStackTrace()
                    DEFAULT
                }
            } else {
                DEFAULT
            }
        }

        /** Save settings to SharedPreferences */
        fun save(context: Context, settings: AnnotationsSettings) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val json = toJson(settings).toString()
            prefs.edit().putString(KEY_SETTINGS, json).apply()
        }

        private fun toJson(settings: AnnotationsSettings): JSONObject = JSONObject().apply {
            put("defaultHighlightColor", settings.defaultHighlightColor.name)
            put("autoShowNoteEditor", settings.autoShowNoteEditor)
            put("syncAnnotationsEnabled", settings.syncAnnotationsEnabled)
            put("syncStrategy", settings.syncStrategy.name)
            put("showUnderlineOption", settings.showUnderlineOption)
            put("showBookmarkOption", settings.showBookmarkOption)
            put("defaultAnnotationType", settings.defaultAnnotationType.name)
            put("maxRecentAnnotations", settings.maxRecentAnnotations)
            put("hapticFeedbackEnabled", settings.hapticFeedbackEnabled)
            put("showNoteIndicators", settings.showNoteIndicators)
            put("autoExpandNotes", settings.autoExpandNotes)
            put("defaultExportFormat", settings.defaultExportFormat.name)
            put("includeMetadataInExport", settings.includeMetadataInExport)
            put("groupExportsByChapter", settings.groupExportsByChapter)
            put("syncIntervalMinutes", settings.syncIntervalMinutes)
            put("maxNoteLength", settings.maxNoteLength)
            put("showAnnotationBadges", settings.showAnnotationBadges)
            put("highlightOpacity", settings.highlightOpacity.toDouble())
            put("underlineThickness", settings.underlineThickness.toDouble())
            put("enableRichTextNotes", settings.enableRichTextNotes)
        }

        private fun fromJson(json: JSONObject): AnnotationsSettings {
            fun <T : Enum<T>> enumOr(value: String?, default: T, values: Array<T>): T =
                values.firstOrNull { it.name == value } ?: default

            return AnnotationsSettings(
                defaultHighlightColor = enumOr(json.optString("defaultHighlightColor"), DefaultHighlightColor.YELLOW, DefaultHighlightColor.values()),
                autoShowNoteEditor = json.optBoolean("autoShowNoteEditor", DEFAULT.autoShowNoteEditor),
                syncAnnotationsEnabled = json.optBoolean("syncAnnotationsEnabled", DEFAULT.syncAnnotationsEnabled),
                syncStrategy = enumOr(json.optString("syncStrategy"), SyncStrategy.LAST_WRITE_WINS, SyncStrategy.values()),
                showUnderlineOption = json.optBoolean("showUnderlineOption", DEFAULT.showUnderlineOption),
                showBookmarkOption = json.optBoolean("showBookmarkOption", DEFAULT.showBookmarkOption),
                defaultAnnotationType = enumOr(json.optString("defaultAnnotationType"), AnnotationTypeSetting.HIGHLIGHT, AnnotationTypeSetting.values()),
                maxRecentAnnotations = json.optInt("maxRecentAnnotations", DEFAULT.maxRecentAnnotations),
                hapticFeedbackEnabled = json.optBoolean("hapticFeedbackEnabled", DEFAULT.hapticFeedbackEnabled),
                showNoteIndicators = json.optBoolean("showNoteIndicators", DEFAULT.showNoteIndicators),
                autoExpandNotes = json.optBoolean("autoExpandNotes", DEFAULT.autoExpandNotes),
                defaultExportFormat = enumOr(json.optString("defaultExportFormat"), ExportFormat.MARKDOWN, ExportFormat.values()),
                includeMetadataInExport = json.optBoolean("includeMetadataInExport", DEFAULT.includeMetadataInExport),
                groupExportsByChapter = json.optBoolean("groupExportsByChapter", DEFAULT.groupExportsByChapter),
                syncIntervalMinutes = json.optInt("syncIntervalMinutes", DEFAULT.syncIntervalMinutes),
                maxNoteLength = json.optInt("maxNoteLength", DEFAULT.maxNoteLength),
                showAnnotationBadges = json.optBoolean("showAnnotationBadges", DEFAULT.showAnnotationBadges),
                highlightOpacity = json.optDouble("highlightOpacity", DEFAULT.highlightOpacity.toDouble()).toFloat(),
                underlineThickness = json.optDouble("underlineThickness", DEFAULT.underlineThickness.toDouble()).toFloat(),
                enableRichTextNotes = json.optBoolean("enableRichTextNotes", DEFAULT.enableRichTextNotes)
            )
        }

        /** Create a copy with modified values */
        fun copy(
            current: AnnotationsSettings,
            defaultHighlightColor: DefaultHighlightColor? = null,
            autoShowNoteEditor: Boolean? = null,
            syncAnnotationsEnabled: Boolean? = null,
            syncStrategy: SyncStrategy? = null,
            showUnderlineOption: Boolean? = null,
            showBookmarkOption: Boolean? = null,
            defaultAnnotationType: AnnotationTypeSetting? = null,
            maxRecentAnnotations: Int? = null,
            hapticFeedbackEnabled: Boolean? = null,
            showNoteIndicators: Boolean? = null,
            autoExpandNotes: Boolean? = null,
            defaultExportFormat: ExportFormat? = null,
            includeMetadataInExport: Boolean? = null,
            groupExportsByChapter: Boolean? = null,
            syncIntervalMinutes: Int? = null,
            maxNoteLength: Int? = null,
            showAnnotationBadges: Boolean? = null,
            highlightOpacity: Float? = null,
            underlineThickness: Float? = null,
            enableRichTextNotes: Boolean? = null
        ): AnnotationsSettings {
            return current.copy(
                defaultHighlightColor = defaultHighlightColor ?: current.defaultHighlightColor,
                autoShowNoteEditor = autoShowNoteEditor ?: current.autoShowNoteEditor,
                syncAnnotationsEnabled = syncAnnotationsEnabled ?: current.syncAnnotationsEnabled,
                syncStrategy = syncStrategy ?: current.syncStrategy,
                showUnderlineOption = showUnderlineOption ?: current.showUnderlineOption,
                showBookmarkOption = showBookmarkOption ?: current.showBookmarkOption,
                defaultAnnotationType = defaultAnnotationType ?: current.defaultAnnotationType,
                maxRecentAnnotations = maxRecentAnnotations ?: current.maxRecentAnnotations,
                hapticFeedbackEnabled = hapticFeedbackEnabled ?: current.hapticFeedbackEnabled,
                showNoteIndicators = showNoteIndicators ?: current.showNoteIndicators,
                autoExpandNotes = autoExpandNotes ?: current.autoExpandNotes,
                defaultExportFormat = defaultExportFormat ?: current.defaultExportFormat,
                includeMetadataInExport = includeMetadataInExport ?: current.includeMetadataInExport,
                groupExportsByChapter = groupExportsByChapter ?: current.groupExportsByChapter,
                syncIntervalMinutes = syncIntervalMinutes ?: current.syncIntervalMinutes,
                maxNoteLength = maxNoteLength ?: current.maxNoteLength,
                showAnnotationBadges = showAnnotationBadges ?: current.showAnnotationBadges,
                highlightOpacity = highlightOpacity ?: current.highlightOpacity,
                underlineThickness = underlineThickness ?: current.underlineThickness,
                enableRichTextNotes = enableRichTextNotes ?: current.enableRichTextNotes
            )
        }
    }
}

/**
 * UI State for annotations settings screen
 */
data class AnnotationsSettingsUiState(
    val settings: AnnotationsSettings = AnnotationsSettings.DEFAULT,
    val isLoading: Boolean = false,
    val error: String? = null
)

/**
 * Settings screen for annotations
 */
@Composable
fun AnnotationsSettingsScreen(
    onSettingsChanged: (AnnotationsSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(AnnotationsSettings.load(context)) }
    var hasChanges by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // Default Highlight Color
        SettingsSection(title = "Default Highlight Color") {
            ColorPickerSetting(
                title = "Highlight Color",
                subtitle = "Color used for new highlights",
                selectedColor = settings.defaultHighlightColor,
                onColorSelected = { color ->
                    settings = AnnotationsSettings.copy(settings, defaultHighlightColor = color)
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )
        }

        // Annotation Behavior
        SettingsSection(title = "Annotation Behavior") {
            ToggleSetting(
                title = "Auto-show Note Editor",
                subtitle = "Open note editor automatically when creating highlights",
                checked = settings.autoShowNoteEditor,
                onCheckedChange = { checked ->
                    settings = AnnotationsSettings.copy(settings, autoShowNoteEditor = checked)
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )

            ToggleSetting(
                title = "Show Underline Option",
                subtitle = "Allow underline as an annotation type",
                checked = settings.showUnderlineOption,
                onCheckedChange = { checked ->
                    settings = AnnotationsSettings.copy(settings, showUnderlineOption = checked)
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )

            ToggleSetting(
                title = "Show Bookmark Option",
                subtitle = "Allow bookmarks as an annotation type",
                checked = settings.showBookmarkOption,
                onCheckedChange = { checked ->
                    settings = AnnotationsSettings.copy(settings, showBookmarkOption = checked)
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )

            DropdownSetting(
                title = "Default Annotation Type",
                subtitle = "Type used when creating new annotations",
                options = AnnotationsSettings.AnnotationTypeSetting.values().map { it.name },
                selectedIndex = settings.defaultAnnotationType.ordinal,
                onOptionSelected = { index ->
                    settings = AnnotationsSettings.copy(
                        settings,
                        defaultAnnotationType = AnnotationsSettings.AnnotationTypeSetting.values()[index]
                    )
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )
        }

        // Display Settings
        SettingsSection(title = "Display") {
            ToggleSetting(
                title = "Show Note Indicators",
                subtitle = "Show note markers next to highlighted text",
                checked = settings.showNoteIndicators,
                onCheckedChange = { checked ->
                    settings = AnnotationsSettings.copy(settings, showNoteIndicators = checked)
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )

            ToggleSetting(
                title = "Auto-expand Notes",
                subtitle = "Automatically expand note popups on tap",
                checked = settings.autoExpandNotes,
                onCheckedChange = { checked ->
                    settings = AnnotationsSettings.copy(settings, autoExpandNotes = checked)
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )

            ToggleSetting(
                title = "Show Annotation Badges",
                subtitle = "Show annotation count badges in library",
                checked = settings.showAnnotationBadges,
                onCheckedChange = { checked ->
                    settings = AnnotationsSettings.copy(settings, showAnnotationBadges = checked)
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )

            SliderSetting(
                title = "Highlight Opacity",
                subtitle = "Transparency of highlight colors",
                value = settings.highlightOpacity,
                valueRange = 0.1f..1.0f,
                onValueChange = { value ->
                    settings = AnnotationsSettings.copy(settings, highlightOpacity = value)
                    hasChanges = true
                    onSettingsChanged(settings)
                },
                formatValue = { "${(it * 100).toInt()}%" }
            )

            SliderSetting(
                title = "Underline Thickness",
                subtitle = "Thickness of underline annotations",
                value = settings.underlineThickness,
                valueRange = 1.0f..4.0f,
                steps = 3,
                onValueChange = { value ->
                    settings = AnnotationsSettings.copy(settings, underlineThickness = value)
                    hasChanges = true
                    onSettingsChanged(settings)
                },
                formatValue = { "${it} dp" }
            )
        }

        // Export Settings
        SettingsSection(title = "Export") {
            DropdownSetting(
                title = "Default Export Format",
                subtitle = "Format used when exporting annotations",
                options = ExportFormat.values().map { it.name.replace("_", " ") },
                selectedIndex = settings.defaultExportFormat.ordinal,
                onOptionSelected = { index ->
                    settings = AnnotationsSettings.copy(settings, defaultExportFormat = ExportFormat.values()[index])
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )

            ToggleSetting(
                title = "Include Metadata",
                subtitle = "Include creation/modification dates in exports",
                checked = settings.includeMetadataInExport,
                onCheckedChange = { checked ->
                    settings = AnnotationsSettings.copy(settings, includeMetadataInExport = checked)
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )

            ToggleSetting(
                title = "Group by Chapter",
                subtitle = "Organize exported annotations by chapter",
                checked = settings.groupExportsByChapter,
                onCheckedChange = { checked ->
                    settings = AnnotationsSettings.copy(settings, groupExportsByChapter = checked)
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )
        }

        // Advanced Settings
        SettingsSection(title = "Advanced") {
            SliderSetting(
                title = "Max Recent Annotations",
                subtitle = "Maximum annotations shown in recents list",
                value = settings.maxRecentAnnotations.toFloat(),
                valueRange = 10f..200f,
                steps = 19,
                onValueChange = { value ->
                    settings = AnnotationsSettings.copy(settings, maxRecentAnnotations = value.roundToInt())
                    hasChanges = true
                    onSettingsChanged(settings)
                },
                formatValue = { it.toInt().toString() }
            )

            SliderSetting(
                title = "Max Note Length",
                subtitle = "Maximum characters allowed in notes",
                value = settings.maxNoteLength.toFloat(),
                valueRange = 100f..10000f,
                steps = 99,
                onValueChange = { value ->
                    settings = AnnotationsSettings.copy(settings, maxNoteLength = value.roundToInt())
                    hasChanges = true
                    onSettingsChanged(settings)
                },
                formatValue = { "${it.toInt()} chars" }
            )

            ToggleSetting(
                title = "Haptic Feedback",
                subtitle = "Vibration feedback on annotation actions",
                checked = settings.hapticFeedbackEnabled,
                onCheckedChange = { checked ->
                    settings = AnnotationsSettings.copy(settings, hapticFeedbackEnabled = checked)
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )

            ToggleSetting(
                title = "Enable Rich Text Notes",
                subtitle = "Allow formatting in notes (experimental)",
                checked = settings.enableRichTextNotes,
                onCheckedChange = { checked ->
                    settings = AnnotationsSettings.copy(settings, enableRichTextNotes = checked)
                    hasChanges = true
                    onSettingsChanged(settings)
                }
            )
        }

        // Reset to defaults
        if (hasChanges) {
            SettingsSection() {
                Button(
                    onClick = {
                        settings = AnnotationsSettings.DEFAULT
                        AnnotationsSettings.save(context, settings)
                        onSettingsChanged(settings)
                        hasChanges = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) {
                    Text("Reset to Defaults")
                }
            }
        }
    }
}

// ===== Settings UI Components =====

@Composable
fun SettingsSection(
    title: String = "",
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp)
            )
        }
        content()
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
fun ToggleSetting(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.primary,
                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DropdownSetting(
    title: String,
    subtitle: String,
    options: List<String>,
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        TextField(
            value = options[selectedIndex.coerceIn(0, options.size - 1)],
            onValueChange = {},
            readOnly = true,
            label = { Text(title) },
            trailingIcon = {
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onOptionSelected(index)
                        expanded = false
                    }
                )
            }
        }
    }

    Text(
        text = subtitle,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp, 0.dp, 16.dp, 16.dp)
    )
}

@Composable
fun SliderSetting(
    title: String,
    subtitle: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
    formatValue: (Float) -> String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = formatValue(value),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        androidx.compose.material3.Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
    }
}

@Composable
fun ColorPickerSetting(
    title: String,
    subtitle: String,
    selectedColor: DefaultHighlightColor,
    onColorSelected: (DefaultHighlightColor) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DefaultHighlightColor.values().forEach { color ->
                val composeColor = Color(android.graphics.Color.parseColor(color.cssColor))
                val isSelected = selectedColor == color

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(composeColor)
                        .padding(if (isSelected) 3.dp else 0.dp)
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent, androidx.compose.foundation.shape.CircleShape)
                        .weight(1f)
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { onColorSelected(color) })
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = if (color == DefaultHighlightColor.YELLOW) Color.Black else Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Helper to convert DefaultHighlightColor to AnnotationColor
 */
fun DefaultHighlightColor.toAnnotationColor(): com.reader.app.features.annotations.model.AnnotationColor {
    return when (this) {
        DefaultHighlightColor.YELLOW -> com.reader.app.features.annotations.model.AnnotationColor.YELLOW
        DefaultHighlightColor.GREEN -> com.reader.app.features.annotations.model.AnnotationColor.GREEN
        DefaultHighlightColor.BLUE -> com.reader.app.features.annotations.model.AnnotationColor.BLUE
        DefaultHighlightColor.PINK -> com.reader.app.features.annotations.model.AnnotationColor.PINK
        DefaultHighlightColor.PURPLE -> com.reader.app.features.annotations.model.AnnotationColor.PURPLE
        DefaultHighlightColor.RED -> com.reader.app.features.annotations.model.AnnotationColor.RED
    }
}

/**
 * Annotation settings view model for use with Hilt
 */
@javax.inject.Singleton
class AnnotationsSettingsViewModel @javax.inject.Inject constructor(
    private val context: Context
) : androidx.lifecycle.ViewModel() {

    private var _settings = AnnotationsSettings.load(context)
    val settings: AnnotationsSettings
        get() = _settings

    fun updateSettings(newSettings: AnnotationsSettings) {
        _settings = newSettings
        AnnotationsSettings.save(context, newSettings)
    }

    fun updateDefaultColor(color: DefaultHighlightColor) {
        _settings = AnnotationsSettings.copy(_settings, defaultHighlightColor = color)
        AnnotationsSettings.save(context, _settings)
    }

    fun toggleSync(enabled: Boolean) {
        _settings = AnnotationsSettings.copy(_settings, syncAnnotationsEnabled = enabled)
        AnnotationsSettings.save(context, _settings)
    }

    fun setSyncStrategy(strategy: SyncStrategy) {
        _settings = AnnotationsSettings.copy(_settings, syncStrategy = strategy)
        AnnotationsSettings.save(context, _settings)
    }
}
