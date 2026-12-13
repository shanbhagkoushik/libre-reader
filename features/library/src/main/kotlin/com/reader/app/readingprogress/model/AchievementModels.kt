package com.reader.app.readingprogress.model
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color

/**
 * Achievement rarity/tier. [color] is an ARGB integer so consumers can build
 * a Compose color with `Color(tier.color)`.
 */
enum class AchievementTier(val color: Int) {
    BRONZE(0xFFCD7F32.toInt()),
    SILVER(0xFFC0C0C0.toInt()),
    GOLD(0xFFFFD700.toInt()),
    PLATINUM(0xFF7FE3E8.toInt());

    val displayName: String
        get() = when (this) {
            BRONZE -> "Bronze"
            SILVER -> "Silver"
            GOLD -> "Gold"
            PLATINUM -> "Platinum"
        }
}

/**
 * Progress towards an achievement: [current] out of [target].
 */
data class AchievementCriteria(
    val current: Int = 0,
    val target: Int = 0,
)

/**
 * A single achievement badge.
 */
data class Achievement(
    val id: String,
    val name: String,
    val description: String,
    val icon: String,
    val tier: AchievementTier,
    val progress: Int = 0,
    val criteria: AchievementCriteria = AchievementCriteria(),
    val unlockedDate: Long = 0L,
    val isUnlocked: Boolean = false,
)

/**
 * The static catalogue of achievements available in the app.
 *
 * Icon keys are mapped to Material icons by `AchievementsScreen.getMaterialIcon`.
 */
object PredefinedAchievements {

    val all: List<Achievement> = listOf(
        Achievement(
            id = "first_book",
            name = "First Story",
            description = "Finish your first book",
            icon = "book",
            tier = AchievementTier.BRONZE,
            criteria = AchievementCriteria(target = 1),
        ),
        Achievement(
            id = "bookworm",
            name = "Bookworm",
            description = "Finish 10 books",
            icon = "book",
            tier = AchievementTier.SILVER,
            criteria = AchievementCriteria(target = 10),
        ),
        Achievement(
            id = "library_legend",
            name = "Library Legend",
            description = "Finish 50 books",
            icon = "menu_book",
            tier = AchievementTier.GOLD,
            criteria = AchievementCriteria(target = 50),
        ),
        Achievement(
            id = "marathon",
            name = "Marathon Reader",
            description = "Finish 100 books",
            icon = "menu_book",
            tier = AchievementTier.PLATINUM,
            criteria = AchievementCriteria(target = 100),
        ),
        Achievement(
            id = "streak_3",
            name = "On a Roll",
            description = "Read 3 days in a row",
            icon = "local_fire_department",
            tier = AchievementTier.BRONZE,
            criteria = AchievementCriteria(target = 3),
        ),
        Achievement(
            id = "streak_30",
            name = "Unstoppable",
            description = "Read 30 days in a row",
            icon = "local_fire_department",
            tier = AchievementTier.GOLD,
            criteria = AchievementCriteria(target = 30),
        ),
        Achievement(
            id = "night_owl",
            name = "Night Owl",
            description = "Read late at night 10 times",
            icon = "nightlight_round",
            tier = AchievementTier.SILVER,
            criteria = AchievementCriteria(target = 10),
        ),
        Achievement(
            id = "weekend_reader",
            name = "Weekend Warrior",
            description = "Read on 8 different weekend days",
            icon = "weekend",
            tier = AchievementTier.BRONZE,
            criteria = AchievementCriteria(target = 8),
        ),
        Achievement(
            id = "genre_explorer",
            name = "Genre Explorer",
            description = "Build a library across 5 genres",
            icon = "category",
            tier = AchievementTier.SILVER,
            criteria = AchievementCriteria(target = 5),
        ),
        Achievement(
            id = "speed_reader",
            name = "Speed Reader",
            description = "Average 300 words per minute",
            icon = "speed",
            tier = AchievementTier.GOLD,
            criteria = AchievementCriteria(target = 300),
        ),
        Achievement(
            id = "collector",
            name = "The Collector",
            description = "Add 200 books to your library",
            icon = "menu_book",
            tier = AchievementTier.PLATINUM,
            criteria = AchievementCriteria(target = 200),
        ),
    )

    /** Alias for callers that prefer a plural accessor. */
    val achievements: List<Achievement>
        get() = all
}
