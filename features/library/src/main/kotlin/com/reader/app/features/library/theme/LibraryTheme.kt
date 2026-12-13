package com.reader.app.features.library.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.reader.app.features.library.theme.DarkLibraryColors
import com.reader.app.features.library.theme.LibraryAnimation
import com.reader.app.features.library.theme.LibraryColors
import com.reader.app.features.library.theme.LibraryElevation
import com.reader.app.features.library.theme.LibraryShapes
import com.reader.app.features.library.theme.LibraryTypography
import com.reader.app.features.library.theme.LightLibraryColors
import com.reader.app.features.library.theme.getLibraryColors

/**
 * Apple Books-inspired color tokens for Light theme
 */
val LightLibraryColors = LibraryColors(
    // Background surfaces (Libre Reader Parchment)
    background = Color(0xFFF7F2E7),
    surface = Color(0xFFECE6D8),
    surfaceVariant = Color(0xFFDCE5D5),
    surfaceElevated = Color(0xFFECE6D8),

    // Cover/Book specific
    coverBackground = Color(0xFF355A49),
    coverOverlay = Color(0x57101A15),
    coverPlaceholder = Color(0xFFDCE5D5),

    // Text
    onBackground = Color(0xFF27392F),
    onSurface = Color(0xFF27392F),
    onSurfaceVariant = Color(0xFF626B60),
    onCover = Color(0xFFF5EAD2),

    // Accent colors
    primary = Color(0xFFBD462C),
    primaryVariant = Color(0xFFA63C23),
    secondary = Color(0xFF27392F),
    accent = Color(0xFFBD462C),

    // Error/Warning colors
    error = Color(0xFFBD462C),
    warning = Color(0xFFB36740),

    // Progress
    progressBackground = Color(0xFFBECAB8),
    progressFill = Color(0xFFBD462C),
    progressBuffer = Color(0xFFDCE5D5),

    // Goal colors
    goalReached = Color(0xFF355A49),

    // Status badges
    badgeBackground = Color(0xFF27392F),
    badgeText = Color(0xFFFFF9F0),
    finishedBadgeBackground = Color(0xFF355A49),
    sampleBadgeBackground = Color(0xFFB36740),

    // Dividers
    divider = Color(0xFFC9CEBF),
    dividerOpaque = Color(0xFFC9CEBF),

    // Shadows/Elevation
    shadow = Color(0x0D101A15),
    shadowMedium = Color(0x1A101A15),
    shadowLarge = Color(0x26101A15),

    // Search
    searchBackground = Color(0xFFECE6D8),
    searchIcon = Color(0xFF626B60),

    // Chips/Filters
    chipBackground = Color(0xFFECE6D8),
    chipSelectedBackground = Color(0xFFDCE5D5),
    chipText = Color(0xFF27392F),
    chipSelectedText = Color(0xFF27392F),
    onPrimary = Color(0xFFFFF9F0),

    // Series/Collection
    seriesAccent = Color(0xFF325C6C),
    collectionAccent = Color(0xFF355A49),
)

/**
 * Libre Reader color tokens for Dark (Midnight) theme
 */
val DarkLibraryColors = LibraryColors(
    // Background surfaces
    background = Color(0xFF171F1C),
    surface = Color(0xFF26312B),
    surfaceVariant = Color(0xFF34473B),
    surfaceElevated = Color(0xFF26312B),

    // Cover/Book specific
    coverBackground = Color(0xFF355A49),
    coverOverlay = Color(0x80101A15),
    coverPlaceholder = Color(0xFF34473B),

    // Text
    onBackground = Color(0xFFEAE8DC),
    onSurface = Color(0xFFEAE8DC),
    onSurfaceVariant = Color(0xFFABB8AB),
    onCover = Color(0xFFF5EAD2),

    // Accent colors
    primary = Color(0xFFFF9478),
    primaryVariant = Color(0xFFBD462C),
    secondary = Color(0xFFEAE8DC),
    accent = Color(0xFFFF9478),

    // Error/Warning colors
    error = Color(0xFFFF9478),
    warning = Color(0xFFD7BA85),

    // Progress
    progressBackground = Color(0xFF34473B),
    progressFill = Color(0xFFFF9478),
    progressBuffer = Color(0xFF4B5C50),

    // Goal colors
    goalReached = Color(0xFFADC7AA),

    // Status badges
    badgeBackground = Color(0xFF34473B),
    badgeText = Color(0xFFEAE8DC),
    finishedBadgeBackground = Color(0xFF355A49),
    sampleBadgeBackground = Color(0xFFB36740),

    // Dividers
    divider = Color(0xFF4B5C50),
    dividerOpaque = Color(0xFF4B5C50),

    // Shadows/Elevation
    shadow = Color(0x14000000),
    shadowMedium = Color(0x26000000),
    shadowLarge = Color(0x3D000000),

    // Search
    searchBackground = Color(0xFF26312B),
    searchIcon = Color(0xFFABB8AB),

    // Chips/Filters
    chipBackground = Color(0xFF26312B),
    chipSelectedBackground = Color(0xFF34473B),
    chipText = Color(0xFFEAE8DC),
    chipSelectedText = Color(0xFFEAE8DC),
    onPrimary = Color(0xFF171F1C),

    // Series/Collection
    seriesAccent = Color(0xFF303E48),
    collectionAccent = Color(0xFF34473B),
)

/**
 * Apple Books-inspired color tokens for Sepia theme
 */
val SepiaLibraryColors = LibraryColors(
    // Background surfaces
    background = Color(0xFFFDF3E7),
    surface = Color(0xFFEFEBE0),
    surfaceVariant = Color(0xFFE4DFD4),
    surfaceElevated = Color(0xFFF5F0E6),

    // Cover/Book specific
    coverBackground = Color(0xFFE4DFD4),
    coverOverlay = Color(0x803E2723),
    coverPlaceholder = Color(0xFFC9C4B8),

    // Text
    onBackground = Color(0xFF3E2723),
    onSurface = Color(0xFF3E2723),
    onSurfaceVariant = Color(0xFF8D6E63),
    onCover = Color(0xFFFFFFFF),

    // Accent colors
    primary = Color(0xFF5D4037),
    primaryVariant = Color(0xFF4E342E),
    secondary = Color(0xFF689F38),
    accent = Color(0xFFF57F17),

    // Error/Warning colors
    error = Color(0xFFC62828),
    warning = Color(0xFFF57F17),

    // Progress
    progressBackground = Color(0xFFD7CCC8),
    progressFill = Color(0xFF5D4037),
    progressBuffer = Color(0xFFBCAAA4),

    // Goal colors
    goalReached = Color(0xFF689F38),

    // Status badges
    badgeBackground = Color(0xFF5D4037),
    badgeText = Color(0xFFFFFFFF),
    finishedBadgeBackground = Color(0xFF689F38),
    sampleBadgeBackground = Color(0xFFF57F17),

    // Dividers
    divider = Color(0xFFD7CCC8),
    dividerOpaque = Color(0xFFBCAAA4),

    // Shadows/Elevation
    shadow = Color(0x0D3E2723),
    shadowMedium = Color(0x1A3E2723),
    shadowLarge = Color(0x263E2723),

    // Search
    searchBackground = Color(0xFFEFEBE0),
    searchIcon = Color(0xFF8D6E63),

    // Chips/Filters
    chipBackground = Color(0xFFE4DFD4),
    chipSelectedBackground = Color(0xFF5D4037),
    chipText = Color(0xFF3E2723),
    chipSelectedText = Color(0xFFFFFFFF),

    // Series/Collection
    seriesAccent = Color(0xFF7B1FA2),
    collectionAccent = Color(0xFFC2185B),
)

/**
 * Library-specific color tokens extending Material 3
 */
data class LibraryColors(
    // Background surfaces
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceElevated: Color,

    // Cover/Book specific
    val coverBackground: Color,
    val coverOverlay: Color,
    val coverPlaceholder: Color,

    // Text
    val onBackground: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val onCover: Color,

    // Accent colors
    val primary: Color,
    val primaryVariant: Color,
    val secondary: Color,
    val accent: Color,

    // Error/Warning colors
    val error: Color,
    val warning: Color,

    // Progress
    val progressBackground: Color,
    val progressFill: Color,
    val progressBuffer: Color,

    // Goal colors
    val goalReached: Color,

    // Status badges
    val badgeBackground: Color,
    val badgeText: Color,
    val finishedBadgeBackground: Color,
    val sampleBadgeBackground: Color,

    // Dividers
    val divider: Color,
    val dividerOpaque: Color,

    // Shadows/Elevation
    val shadow: Color,
    val shadowMedium: Color,
    val shadowLarge: Color,

    // Search
    val searchBackground: Color,
    val searchIcon: Color,

    // Chips/Filters
    val chipBackground: Color,
    val chipSelectedBackground: Color,
    val chipText: Color,
    val chipSelectedText: Color,

    // Foreground colors for accent surfaces
    val onPrimary: Color = Color(0xFFFFFFFF),

    // Series/Collection
    val seriesAccent: Color,
    val collectionAccent: Color,
) {
    /**
     * Create from Material 3 ColorScheme for compatibility
     */
    companion object {
        fun fromColorScheme(colorScheme: ColorScheme): LibraryColors {
            val isDark = colorScheme.background.luminance() < 0.5
            return if (isDark) DarkLibraryColors else LightLibraryColors
        }
    }
}

/**
 * Resolves the library palette for the current Material 3 color scheme.
 * Single shared helper: screens must use this instead of defining their own.
 */
@Composable
fun getLibraryColors(): LibraryColors {
    val colorScheme = androidx.compose.material3.MaterialTheme.colorScheme
    return LibraryColors.fromColorScheme(colorScheme)
}

/**
 * Apple Books-inspired typography scale
 */
val LibraryTypography = Typography(
    // Large title - used for screen titles
    displayLarge = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 41.sp,
        letterSpacing = -0.5.sp,
    ),
    displayMedium = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = -0.3.sp,
    ),
    displaySmall = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),

    // Headlines - used for section headers
    headlineLarge = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    headlineMedium = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp,
    ),
    headlineSmall = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    ),

    // Titles - used for book titles
    titleLarge = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = -0.2.sp,
    ),
    titleMedium = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = -0.1.sp,
    ),
    titleSmall = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
    ),

    // Body text - used for authors, metadata
    bodyLarge = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = -0.2.sp,
    ),
    bodyMedium = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = -0.1.sp,
    ),
    bodySmall = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
    ),

    // Labels - used for badges, chips, metadata labels
    labelLarge = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
    labelSmall = androidx.compose.ui.text.TextStyle(
        fontFamily = androidx.compose.ui.text.font.FontFamily.Default,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.5.sp,
    ),
)

/**
 * Apple Books-inspired shape tokens
 */
val LibraryShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
)

/**
 * Cover aspect ratios matching Apple Books
 */
object CoverAspectRatio {
    const val PORTRAIT = 3f / 4f  // 3:4
    const val LANDSCAPE = 4f / 3f // 4:3
    const val AUDIOBOOK = 1f      // 1:1 (square)
}

/**
 * Elevation tokens for consistent shadows
 */
object LibraryElevation {
    val Level0 = 0.dp
    val Level1 = 1.dp   // Flat cards
    val Level2 = 4.dp   // Raised cards, chips
    val Level3 = 8.dp   // Floating action, dialogs
    val Level4 = 16.dp  // Modals, bottom sheets
    val Level5 = 24.dp  // Overlay, navigation drawers
}

/**
 * Animation specifications matching Apple Books feel
 */
object LibraryAnimation {
    val Fast: androidx.compose.animation.core.TweenSpec<Float> =
        androidx.compose.animation.core.tween(
            durationMillis = 150,
            easing = androidx.compose.animation.core.FastOutSlowInEasing
        )
    val Medium: androidx.compose.animation.core.TweenSpec<Float> =
        androidx.compose.animation.core.tween(
            durationMillis = 250,
            easing = androidx.compose.animation.core.FastOutSlowInEasing
        )
    val Slow: androidx.compose.animation.core.TweenSpec<Float> =
        androidx.compose.animation.core.tween(
            durationMillis = 350,
            easing = androidx.compose.animation.core.FastOutSlowInEasing
        )
    val Spring: androidx.compose.animation.core.SpringSpec<Float> =
        androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessLow
        )
    val Crossfade: androidx.compose.animation.core.TweenSpec<Float> =
        androidx.compose.animation.core.tween(
            durationMillis = 200,
            easing = androidx.compose.animation.core.LinearEasing
        )
}
