package com.reader.app.ui.theme

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Global appearance modes for Libre Reader.
 */
enum class LibreAppearanceMode(val storageKey: String, val label: String) {
    LIGHT("Light", "Light"),
    DARK("Dark", "Dark"),
    SYSTEM("System", "System"),
    AUTO_AMBIENT("Auto", "Auto by ambient light");

    companion object {
        fun fromStorage(raw: String?): LibreAppearanceMode =
            values().firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

/**
 * Six reading page themes for Libre Reader.
 */
enum class LibrePageTheme(
    val id: String,
    val displayName: String,
    val pageBackgroundHex: String,
    val primaryTextHex: String,
    val secondaryTextHex: String,
    val accentHex: String,
    val surfaceHex: String,
    val pageBackground: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val surface: Color,
    val container: Color,
    val outline: Color,
    val onAccent: Color,
    val isDark: Boolean,
) {
    PARCHMENT(
        id = "Parchment",
        displayName = "Parchment",
        pageBackgroundHex = "#F7F2E7",
        primaryTextHex = "#27392F",
        secondaryTextHex = "#626B60",
        accentHex = "#BD462C",
        surfaceHex = "#ECE6D8",
        pageBackground = Color(0xFFF7F2E7),
        primaryText = Color(0xFF27392F),
        secondaryText = Color(0xFF626B60),
        accent = Color(0xFFBD462C),
        surface = Color(0xFFECE6D8),
        container = Color(0xFFDCE5D5),
        outline = Color(0xFFC9CEBF),
        onAccent = Color(0xFFFFF9F0),
        isDark = false,
    ),
    MIDNIGHT(
        id = "Midnight",
        displayName = "Midnight",
        pageBackgroundHex = "#171F1C",
        primaryTextHex = "#EAE8DC",
        secondaryTextHex = "#ABB8AB",
        accentHex = "#FF9478",
        surfaceHex = "#26312B",
        pageBackground = Color(0xFF171F1C),
        primaryText = Color(0xFFEAE8DC),
        secondaryText = Color(0xFFABB8AB),
        accent = Color(0xFFFF9478),
        surface = Color(0xFF26312B),
        container = Color(0xFF34473B),
        outline = Color(0xFF4B5C50),
        onAccent = Color(0xFF171F1C),
        isDark = true,
    ),
    SAGE(
        id = "Sage",
        displayName = "Sage",
        pageBackgroundHex = "#E4EBDF",
        primaryTextHex = "#253B2F",
        secondaryTextHex = "#596B5E",
        accentHex = "#B7432B",
        surfaceHex = "#D2DDCC",
        pageBackground = Color(0xFFE4EBDF),
        primaryText = Color(0xFF253B2F),
        secondaryText = Color(0xFF596B5E),
        accent = Color(0xFFB7432B),
        surface = Color(0xFFD2DDCC),
        container = Color(0xFFC4D3BD),
        outline = Color(0xFFB5C4AE),
        onAccent = Color(0xFFFFF9F0),
        isDark = false,
    ),
    SLATE(
        id = "Slate",
        displayName = "Slate",
        pageBackgroundHex = "#252E38",
        primaryTextHex = "#E5E8EA",
        secondaryTextHex = "#AFBCC6",
        accentHex = "#FF9478",
        surfaceHex = "#35414D",
        pageBackground = Color(0xFF252E38),
        primaryText = Color(0xFFE5E8EA),
        secondaryText = Color(0xFFAFBCC6),
        accent = Color(0xFFFF9478),
        surface = Color(0xFF35414D),
        container = Color(0xFF41505E),
        outline = Color(0xFF526273),
        onAccent = Color(0xFF171F1C),
        isDark = true,
    ),
    SEPIA(
        id = "Sepia",
        displayName = "Sepia",
        pageBackgroundHex = "#EBD9BB",
        primaryTextHex = "#493B2A",
        secondaryTextHex = "#75624B",
        accentHex = "#A63C23",
        surfaceHex = "#DCC6A2",
        pageBackground = Color(0xFFEBD9BB),
        primaryText = Color(0xFF493B2A),
        secondaryText = Color(0xFF75624B),
        accent = Color(0xFFA63C23),
        surface = Color(0xFFDCC6A2),
        container = Color(0xFFCFB78F),
        outline = Color(0xFFBFA67E),
        onAccent = Color(0xFFFFF9F0),
        isDark = false,
    ),
    CHALK(
        id = "Chalk",
        displayName = "Chalk",
        pageBackgroundHex = "#FCFCF8",
        primaryTextHex = "#29332F",
        secondaryTextHex = "#667168",
        accentHex = "#BD462C",
        surfaceHex = "#EDF0E9",
        pageBackground = Color(0xFFFCFCF8),
        primaryText = Color(0xFF29332F),
        secondaryText = Color(0xFF667168),
        accent = Color(0xFFBD462C),
        surface = Color(0xFFEDF0E9),
        container = Color(0xFFDCE5D5),
        outline = Color(0xFFC9CEBF),
        onAccent = Color(0xFFFFF9F0),
        isDark = false,
    );

    companion object {
        fun fromName(raw: String?): LibrePageTheme = when (raw) {
            "Midnight" -> MIDNIGHT
            "Sage", "Quiet" -> SAGE
            "Slate" -> SLATE
            "Sepia", "Paper" -> SEPIA
            "Chalk" -> CHALK
            else -> PARCHMENT
        }
    }
}

/**
 * Shared support & decorative color tokens.
 */
object LibreDesignTokens {
    val PageStackWidth = 4.dp
    val PageStackLine = 0.4.dp
    val SheetHorizontalPadding = 24.dp
    val SheetRowPadding = 12.dp
    val HighlightSand = Color(0xFFEED286)
    val HighlightSage = Color(0xFFADC7AA)
    val HighlightRose = Color(0xFFE4B4A5)
    val Scrim = Color(0xFF101A15)

    val CoverCreamInk = Color(0xFFF5EAD2)
    val CoverGoldRule = Color(0xFFD2B66E)
    val ProgressTrackSage = Color(0xFFBECAB8)

    val CoverBackgrounds = listOf(
        Color(0xFF355A49), // Forest
        Color(0xFF325C6C), // Ocean
        Color(0xFF7A504B), // Rosewood
        Color(0xFF424A67), // Indigo
        Color(0xFFB36740), // Terracotta
        Color(0xFF67754E), // Olive
    )

    val LightCollectionSurfaces = listOf(
        Color(0xFFDCE5D5), // Sage
        Color(0xFFE9DCC3), // Sand
        Color(0xFFDCE2E9), // Soft Blue
    )

    val DarkCollectionSurfaces = listOf(
        Color(0xFF34473B), // Dark Sage
        Color(0xFF493E2F), // Dark Sand
        Color(0xFF303E48), // Dark Blue
    )

    fun coverBackgroundFor(seed: String): Color {
        val hash = seed.fold(0) { acc, c -> (31 * acc + c.code) and Int.MAX_VALUE }
        return CoverBackgrounds[hash % CoverBackgrounds.size]
    }
}

/**
 * Resolved UI palette for Light (Parchment) or Dark (Midnight) chrome, or any active [LibrePageTheme].
 */
data class LibrePalette(
    val pageBackground: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val surface: Color,
    val container: Color,
    val outline: Color,
    val onAccent: Color,
    val isDark: Boolean,
    val progressTrack: Color,
    val collectionSurfaces: List<Color>,
) {
    companion object {
        fun fromPageTheme(theme: LibrePageTheme): LibrePalette = LibrePalette(
            pageBackground = theme.pageBackground,
            primaryText = theme.primaryText,
            secondaryText = theme.secondaryText,
            accent = theme.accent,
            surface = theme.surface,
            container = theme.container,
            outline = theme.outline,
            onAccent = theme.onAccent,
            isDark = theme.isDark,
            progressTrack = if (theme.isDark) theme.outline else LibreDesignTokens.ProgressTrackSage,
            collectionSurfaces = if (theme.isDark) {
                LibreDesignTokens.DarkCollectionSurfaces
            } else {
                LibreDesignTokens.LightCollectionSurfaces
            },
        )

        val Light = fromPageTheme(LibrePageTheme.PARCHMENT)
        val Dark = fromPageTheme(LibrePageTheme.MIDNIGHT)
    }
}

val LocalLibrePalette = staticCompositionLocalOf { LibrePalette.Light }

/**
 * Reactive global appearance controller so changing Light / Dark / System / Auto by ambient light
 * in Reading Settings or App Settings updates the entire app immediately.
 */
object LibreThemeController {
    private const val PREFS_NAME = "reader_preferences"
    private const val KEY_APPEARANCE = "libre_appearance_mode"

    private val _appearanceMode = MutableStateFlow(LibreAppearanceMode.SYSTEM)
    val appearanceMode: StateFlow<LibreAppearanceMode> = _appearanceMode.asStateFlow()
    private var initialized = false

    fun ensureLoaded(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _appearanceMode.value = LibreAppearanceMode.fromStorage(prefs.getString(KEY_APPEARANCE, null))
    }

    fun setAppearanceMode(context: Context, mode: LibreAppearanceMode) {
        _appearanceMode.value = mode
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APPEARANCE, mode.storageKey)
            .apply()
    }
}

val LightColorScheme: ColorScheme = lightColorScheme(
    primary = LibrePageTheme.PARCHMENT.accent,
    onPrimary = LibrePageTheme.PARCHMENT.onAccent,
    primaryContainer = LibrePageTheme.PARCHMENT.container,
    onPrimaryContainer = LibrePageTheme.PARCHMENT.primaryText,
    secondary = LibrePageTheme.PARCHMENT.primaryText,
    onSecondary = LibrePageTheme.PARCHMENT.pageBackground,
    secondaryContainer = LibrePageTheme.PARCHMENT.container,
    onSecondaryContainer = LibrePageTheme.PARCHMENT.primaryText,
    tertiary = LibrePageTheme.PARCHMENT.accent,
    background = LibrePageTheme.PARCHMENT.pageBackground,
    onBackground = LibrePageTheme.PARCHMENT.primaryText,
    surface = LibrePageTheme.PARCHMENT.surface,
    onSurface = LibrePageTheme.PARCHMENT.primaryText,
    surfaceVariant = LibrePageTheme.PARCHMENT.container,
    onSurfaceVariant = LibrePageTheme.PARCHMENT.secondaryText,
    surfaceContainerLow = LibrePageTheme.PARCHMENT.surface,
    surfaceContainer = LibrePageTheme.PARCHMENT.surface,
    surfaceContainerHigh = LibrePageTheme.PARCHMENT.container,
    surfaceContainerHighest = LibrePageTheme.PARCHMENT.container,
    outline = LibrePageTheme.PARCHMENT.outline,
    scrim = LibreDesignTokens.Scrim,
)

val DarkColorScheme: ColorScheme = darkColorScheme(
    primary = LibrePageTheme.MIDNIGHT.accent,
    onPrimary = LibrePageTheme.MIDNIGHT.onAccent,
    primaryContainer = LibrePageTheme.MIDNIGHT.container,
    onPrimaryContainer = LibrePageTheme.MIDNIGHT.primaryText,
    secondary = LibrePageTheme.MIDNIGHT.primaryText,
    onSecondary = LibrePageTheme.MIDNIGHT.pageBackground,
    secondaryContainer = LibrePageTheme.MIDNIGHT.container,
    onSecondaryContainer = LibrePageTheme.MIDNIGHT.primaryText,
    tertiary = LibrePageTheme.MIDNIGHT.accent,
    background = LibrePageTheme.MIDNIGHT.pageBackground,
    onBackground = LibrePageTheme.MIDNIGHT.primaryText,
    surface = LibrePageTheme.MIDNIGHT.surface,
    onSurface = LibrePageTheme.MIDNIGHT.primaryText,
    surfaceVariant = LibrePageTheme.MIDNIGHT.container,
    onSurfaceVariant = LibrePageTheme.MIDNIGHT.secondaryText,
    surfaceContainerLow = LibrePageTheme.MIDNIGHT.surface,
    surfaceContainer = LibrePageTheme.MIDNIGHT.surface,
    surfaceContainerHigh = LibrePageTheme.MIDNIGHT.container,
    surfaceContainerHighest = LibrePageTheme.MIDNIGHT.container,
    outline = LibrePageTheme.MIDNIGHT.outline,
    scrim = LibreDesignTokens.Scrim,
)

private val SepiaColorScheme: ColorScheme = lightColorScheme(
    primary = LibrePageTheme.SEPIA.accent,
    onPrimary = LibrePageTheme.SEPIA.onAccent,
    primaryContainer = LibrePageTheme.SEPIA.container,
    onPrimaryContainer = LibrePageTheme.SEPIA.primaryText,
    secondary = LibrePageTheme.SEPIA.primaryText,
    onSecondary = LibrePageTheme.SEPIA.pageBackground,
    secondaryContainer = LibrePageTheme.SEPIA.container,
    onSecondaryContainer = LibrePageTheme.SEPIA.primaryText,
    tertiary = LibrePageTheme.SEPIA.accent,
    background = LibrePageTheme.SEPIA.pageBackground,
    onBackground = LibrePageTheme.SEPIA.primaryText,
    surface = LibrePageTheme.SEPIA.surface,
    onSurface = LibrePageTheme.SEPIA.primaryText,
    surfaceVariant = LibrePageTheme.SEPIA.container,
    onSurfaceVariant = LibrePageTheme.SEPIA.secondaryText,
    outline = LibrePageTheme.SEPIA.outline,
    scrim = LibreDesignTokens.Scrim,
)

val LibreUiFontFamily: FontFamily = FontFamily.SansSerif
val LibreReadingFontFamily: FontFamily = FontFamily.Serif

object LibreTextStyles {
    val Eyebrow = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.6.sp,
    )
    val Display40 = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 40.sp,
        lineHeight = 52.sp,
    )
    val Headline30 = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 30.sp,
        lineHeight = 40.sp,
    )
    val SheetTitle26 = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 26.sp,
        lineHeight = 36.sp,
    )
    val Title22 = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 30.sp,
    )
    val Body16 = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    )
    val Label16Medium = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    )
    val Label14 = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )
    val Label14Medium = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )
    val Caption12 = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    )
    val Caption12Medium = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    )
    val Micro10 = TextStyle(
        fontFamily = LibreUiFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        lineHeight = 14.sp,
    )
    val ReadingTitle30 = TextStyle(
        fontFamily = LibreReadingFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 30.sp,
        lineHeight = 42.sp,
    )
    val HeroBookTitle24 = TextStyle(
        fontFamily = LibreReadingFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    )
    val BookCover22 = TextStyle(
        fontFamily = LibreReadingFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    )
    val ReadingBody18 = TextStyle(
        fontFamily = LibreReadingFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        lineHeight = 31.5.sp,
    )
    val ReadingItalic18 = TextStyle(
        fontFamily = LibreReadingFontFamily,
        fontWeight = FontWeight.Normal,
        fontStyle = FontStyle.Italic,
        fontSize = 18.sp,
        lineHeight = 31.5.sp,
    )
}

/** Material 3 typography used by [ReaderTheme]. */
val ReaderTypography = Typography(
    displayLarge = LibreTextStyles.Display40,
    displayMedium = LibreTextStyles.Headline30,
    displaySmall = LibreTextStyles.SheetTitle26,
    headlineLarge = LibreTextStyles.Headline30,
    headlineMedium = LibreTextStyles.SheetTitle26,
    headlineSmall = LibreTextStyles.Title22,
    titleLarge = LibreTextStyles.Title22,
    titleMedium = LibreTextStyles.Label16Medium,
    titleSmall = LibreTextStyles.Label14Medium,
    bodyLarge = LibreTextStyles.Body16,
    bodyMedium = LibreTextStyles.Label14,
    bodySmall = LibreTextStyles.Caption12,
    labelLarge = LibreTextStyles.Label14Medium,
    labelMedium = LibreTextStyles.Caption12Medium,
    labelSmall = LibreTextStyles.Micro10,
)

val LibreShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun rememberAmbientDarkState(enabled: Boolean, fallbackDark: Boolean): Boolean {
    val context = LocalContext.current
    var ambientDark by remember { mutableStateOf(fallbackDark) }
    DisposableEffect(enabled, context) {
        if (!enabled) {
            onDispose { }
        } else {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
            if (sensorManager == null || lightSensor == null) {
                ambientDark = fallbackDark
                onDispose { }
            } else {
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent?) {
                        val lux = event?.values?.firstOrNull() ?: return
                        if (lux < 18f && !ambientDark) {
                            ambientDark = true
                        } else if (lux > 28f && ambientDark) {
                            ambientDark = false
                        }
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                sensorManager.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
                onDispose {
                    sensorManager.unregisterListener(listener)
                }
            }
        }
    }
    return ambientDark
}

@Composable
fun ReaderTheme(
    darkTheme: Boolean? = null,
    useSepia: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        LibreThemeController.ensureLoaded(context)
    }
    val appearanceMode by LibreThemeController.appearanceMode.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val ambientDark = rememberAmbientDarkState(
        enabled = appearanceMode == LibreAppearanceMode.AUTO_AMBIENT,
        fallbackDark = systemDark,
    )
    val resolvedDark = darkTheme ?: when (appearanceMode) {
        LibreAppearanceMode.LIGHT -> false
        LibreAppearanceMode.DARK -> true
        LibreAppearanceMode.SYSTEM -> systemDark
        LibreAppearanceMode.AUTO_AMBIENT -> ambientDark
    }

    val palette = when {
        useSepia -> LibrePalette.fromPageTheme(LibrePageTheme.SEPIA)
        resolvedDark -> LibrePalette.Dark
        else -> LibrePalette.Light
    }

    val colorScheme = when {
        useSepia -> SepiaColorScheme
        resolvedDark -> DarkColorScheme
        else -> LightColorScheme
    }

    CompositionLocalProvider(LocalLibrePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ReaderTypography,
            shapes = LibreShapes,
            content = content,
        )
    }
}
