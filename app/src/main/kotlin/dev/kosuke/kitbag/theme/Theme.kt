package dev.kosuke.kitbag.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.CourseColor

/**
 * Built-in Kitbag themes matching iOS v0.8.5.
 */
enum class ThemeId(
    val rawValue: String,
    @param:StringRes val labelRes: Int,
) {
    IVORY("ivory", R.string.theme_ivory),
    SLATE("slate", R.string.theme_slate),
    MIDNIGHT("midnight", R.string.theme_midnight),
    FOREST("forest", R.string.theme_forest),
    SYSTEM("system", R.string.theme_system),
    ;

    companion object {
        fun fromRawValue(rawValue: String): ThemeId? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

/**
 * Light / dark appearance override.
 */
enum class AppearanceMode(
    val rawValue: String,
    @param:StringRes val labelRes: Int,
) {
    SYSTEM("system", R.string.appearance_system),
    LIGHT("light", R.string.appearance_light),
    DARK("dark", R.string.appearance_dark),
    ;

    companion object {
        fun fromRawValue(rawValue: String): AppearanceMode? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

/**
 * Accessible color tokens resolved from a theme and dark/light state.
 */
@Immutable
data class KitbagColors(
    val isDark: Boolean,
    val background: Color,
    val backgroundSecondary: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceGlass: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val rule: Color,
    val ruleStrong: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
)

/**
 * Specification for a single Kitbag theme across light and dark palettes.
 */
@Immutable
data class KitbagThemeSpec(
    val id: ThemeId,
    val forcedDark: Boolean?,
    val usesSerif: Boolean,
    val light: KitbagColors,
    val dark: KitbagColors,
) {
    companion object {
        private val ivoryLight = KitbagColors(
            isDark = false,
            background = Color(0xFFFBF8F3),
            backgroundSecondary = Color(0xFFF3ECE1),
            surface = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFF7F2E9),
            surfaceGlass = Color(0xCCFFFFFF),
            ink = Color(0xFF1F1A17),
            inkSecondary = Color(0xFF554B43),
            inkMuted = Color(0xFF6F645B),
            accent = Color(0xFF8C2F39),
            onAccent = Color(0xFFFFFFFF),
            accentSoft = Color(0x1C8C2F39),
            rule = Color(0xFFE4DDD1),
            ruleStrong = Color(0xFFC8BDB0),
            danger = Color(0xFFB3261E),
            success = Color(0xFF28693B),
            warning = Color(0xFF945600),
        )

        private val ivoryDark = KitbagColors(
            isDark = true,
            background = Color(0xFF181512),
            backgroundSecondary = Color(0xFF211C18),
            surface = Color(0xFF241F1B),
            surfaceElevated = Color(0xFF2E2722),
            surfaceGlass = Color(0xB82B241F),
            ink = Color(0xFFF5EFE6),
            inkSecondary = Color(0xFFCBC0B4),
            inkMuted = Color(0xFFA09488),
            accent = Color(0xFFDDA66B),
            onAccent = Color(0xFF241607),
            accentSoft = Color(0x29DDA66B),
            rule = Color(0xFF3A322B),
            ruleStrong = Color(0xFF54493F),
            danger = Color(0xFFF28B82),
            success = Color(0xFF81C995),
            warning = Color(0xFFF6BD60),
        )

        private val slateLight = KitbagColors(
            isDark = false,
            background = Color(0xFFF5F7FB),
            backgroundSecondary = Color(0xFFEAEFF8),
            surface = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFEDF1F8),
            surfaceGlass = Color(0xCCFFFFFF),
            ink = Color(0xFF111827),
            inkSecondary = Color(0xFF475569),
            inkMuted = Color(0xFF5A697D),
            accent = Color(0xFF3B5BDB),
            onAccent = Color(0xFFFFFFFF),
            accentSoft = Color(0x1C3B5BDB),
            rule = Color(0xFFE1E6F0),
            ruleStrong = Color(0xFFC2CBE0),
            danger = Color(0xFFC92A2A),
            success = Color(0xFF267D39),
            warning = Color(0xFFB45309),
        )

        private val slateDark = KitbagColors(
            isDark = true,
            background = Color(0xFF0F141E),
            backgroundSecondary = Color(0xFF151C2A),
            surface = Color(0xFF182030),
            surfaceElevated = Color(0xFF222C42),
            surfaceGlass = Color(0xB81B2538),
            ink = Color(0xFFF1F5F9),
            inkSecondary = Color(0xFFBBC7D9),
            inkMuted = Color(0xFF8C9BB3),
            accent = Color(0xFF748FFC),
            onAccent = Color(0xFF0B122E),
            accentSoft = Color(0x29748FFC),
            rule = Color(0xFF2A364C),
            ruleStrong = Color(0xFF3F4F6E),
            danger = Color(0xFFFF8787),
            success = Color(0xFF69DB7C),
            warning = Color(0xFFFFD43B),
        )

        private val midnightDark = KitbagColors(
            isDark = true,
            background = Color(0xFF0B0E17),
            backgroundSecondary = Color(0xFF121726),
            surface = Color(0xFF141928),
            surfaceElevated = Color(0xFF1D2439),
            surfaceGlass = Color(0xB8182034),
            ink = Color(0xFFF3EFE6),
            inkSecondary = Color(0xFFC5C2B4),
            inkMuted = Color(0xFF939188),
            accent = Color(0xFFE3C27E),
            onAccent = Color(0xFF241B06),
            accentSoft = Color(0x29E3C27E),
            rule = Color(0xFF262E45),
            ruleStrong = Color(0xFF3B4666),
            danger = Color(0xFFF28B82),
            success = Color(0xFF81C995),
            warning = Color(0xFFE3C27E),
        )

        private val forestDark = KitbagColors(
            isDark = true,
            background = Color(0xFF0C1510),
            backgroundSecondary = Color(0xFF122018),
            surface = Color(0xFF15241C),
            surfaceElevated = Color(0xFF1E3227),
            surfaceGlass = Color(0xB8182920),
            ink = Color(0xFFEEF5F0),
            inkSecondary = Color(0xFFBACFC2),
            inkMuted = Color(0xFF89A193),
            accent = Color(0xFF9ED9AE),
            onAccent = Color(0xFF082112),
            accentSoft = Color(0x299ED9AE),
            rule = Color(0xFF253C2F),
            ruleStrong = Color(0xFF3A5B49),
            danger = Color(0xFFF28B82),
            success = Color(0xFF9ED9AE),
            warning = Color(0xFFF4C97A),
        )

        private val systemLight = KitbagColors(
            isDark = false,
            background = Color(0xFFF9F9FB),
            backgroundSecondary = Color(0xFFEFEFF4),
            surface = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFF3F4F8),
            surfaceGlass = Color(0xCCFFFFFF),
            ink = Color(0xFF18181B),
            inkSecondary = Color(0xFF4B4B55),
            inkMuted = Color(0xFF6B6B76),
            accent = Color(0xFF2563EB),
            onAccent = Color(0xFFFFFFFF),
            accentSoft = Color(0x1C2563EB),
            rule = Color(0xFFE4E4E7),
            ruleStrong = Color(0xFFD0D0D7),
            danger = Color(0xFFDC2626),
            success = Color(0xFF15803D),
            warning = Color(0xFFB45309),
        )

        private val systemDark = KitbagColors(
            isDark = true,
            background = Color(0xFF111114),
            backgroundSecondary = Color(0xFF18181C),
            surface = Color(0xFF1B1B20),
            surfaceElevated = Color(0xFF25252C),
            surfaceGlass = Color(0xB81F1F26),
            ink = Color(0xFFF4F4F5),
            inkSecondary = Color(0xFFB2B2BC),
            inkMuted = Color(0xFF8A8A96),
            accent = Color(0xFF60A5FA),
            onAccent = Color(0xFF0A192F),
            accentSoft = Color(0x2960A5FA),
            rule = Color(0xFF2A2A32),
            ruleStrong = Color(0xFF41414B),
            danger = Color(0xFFF87171),
            success = Color(0xFF4ADE80),
            warning = Color(0xFFFBBF24),
        )

        private val specs: Map<ThemeId, KitbagThemeSpec> = mapOf(
            ThemeId.IVORY to KitbagThemeSpec(
                id = ThemeId.IVORY,
                forcedDark = null,
                usesSerif = true,
                light = ivoryLight,
                dark = ivoryDark,
            ),
            ThemeId.SLATE to KitbagThemeSpec(
                id = ThemeId.SLATE,
                forcedDark = null,
                usesSerif = false,
                light = slateLight,
                dark = slateDark,
            ),
            ThemeId.MIDNIGHT to KitbagThemeSpec(
                id = ThemeId.MIDNIGHT,
                forcedDark = true,
                usesSerif = true,
                light = midnightDark,
                dark = midnightDark,
            ),
            ThemeId.FOREST to KitbagThemeSpec(
                id = ThemeId.FOREST,
                forcedDark = true,
                usesSerif = false,
                light = forestDark,
                dark = forestDark,
            ),
            ThemeId.SYSTEM to KitbagThemeSpec(
                id = ThemeId.SYSTEM,
                forcedDark = null,
                usesSerif = false,
                light = systemLight,
                dark = systemDark,
            ),
        )

        fun of(id: ThemeId): KitbagThemeSpec = specs.getValue(id)
    }
}

/**
 * Soft background fill color for a course block on the timetable grid.
 */
fun CourseColor.blockColor(isDark: Boolean): Color = when (this) {
    CourseColor.LAVENDER -> if (isDark) Color(0xFF3B3054) else Color(0xFFEDE7F6)
    CourseColor.PERIWINKLE -> if (isDark) Color(0xFF2D395C) else Color(0xFFE6EAFA)
    CourseColor.MINT -> if (isDark) Color(0xFF214238) else Color(0xFFE0F5EC)
    CourseColor.ROSE -> if (isDark) Color(0xFF522D39) else Color(0xFFFBE6EC)
    CourseColor.PEACH -> if (isDark) Color(0xFF523728) else Color(0xFFFCEADF)
    CourseColor.BUTTER -> if (isDark) Color(0xFF493F21) else Color(0xFFFAF1D6)
    CourseColor.SKY -> if (isDark) Color(0xFF233E52) else Color(0xFFE1F0FA)
    CourseColor.SAGE -> if (isDark) Color(0xFF2B412D) else Color(0xFFE5F2E4)
}

/**
 * Saturated accent color for course indicators, borders, and legend chips.
 */
fun CourseColor.strongColor(): Color = when (this) {
    CourseColor.LAVENDER -> Color(0xFF7C5CBF)
    CourseColor.PERIWINKLE -> Color(0xFF4D66D0)
    CourseColor.MINT -> Color(0xFF2A9D74)
    CourseColor.ROSE -> Color(0xFFC94A6E)
    CourseColor.PEACH -> Color(0xFFD97240)
    CourseColor.BUTTER -> Color(0xFFC4921A)
    CourseColor.SKY -> Color(0xFF2C83B8)
    CourseColor.SAGE -> Color(0xFF4F8E54)
}

/**
 * High-contrast ink color legible on top of [blockColor].
 */
fun CourseColor.inkColor(isDark: Boolean): Color = when (this) {
    CourseColor.LAVENDER -> if (isDark) Color(0xFFEDE7F6) else Color(0xFF2E1E4D)
    CourseColor.PERIWINKLE -> if (isDark) Color(0xFFE6EAFA) else Color(0xFF1D2954)
    CourseColor.MINT -> if (isDark) Color(0xFFE0F5EC) else Color(0xFF123B2D)
    CourseColor.ROSE -> if (isDark) Color(0xFFFBE6EC) else Color(0xFF4E1A2A)
    CourseColor.PEACH -> if (isDark) Color(0xFFFCEADF) else Color(0xFF4A2512)
    CourseColor.BUTTER -> if (isDark) Color(0xFFFAF1D6) else Color(0xFF423209)
    CourseColor.SKY -> if (isDark) Color(0xFFE1F0FA) else Color(0xFF12324A)
    CourseColor.SAGE -> if (isDark) Color(0xFFE5F2E4) else Color(0xFF1B381E)
}
