package dev.kosuke.kitbag.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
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
    /** The tint of the small headings above a section. */
    val heading: Color,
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
            background = Color(0xFFFBF7EF),
            backgroundSecondary = Color(0xFFF0E7D6),
            surface = Color(0xFFFFFFFF).copy(alpha = 0.82f).compositeOver(Color(0xFFF6EFE3)),
            surfaceElevated = Color(0xFFF7F2E9),
            surfaceGlass = Color(0xCCFFFFFF),
            ink = Color(0xFF1F1A17),
            inkSecondary = Color(0xFF554B43),
            inkMuted = Color(0xFF6F645B),
            accent = Color(0xFF8C2F39),
            onAccent = Color(0xFFFFFFFF),
            accentSoft = Color(0x1C8C2F39),
            rule = Color(0xFFDCCDB1).copy(alpha = 0.7f).compositeOver(Color(0xFFF6EFE3)),
            ruleStrong = Color(0xFFC8BDB0),
            danger = Color(0xFFB3261E),
            success = Color(0xFF28693B),
            warning = Color(0xFF945600),
            heading = Color(0xFF706148),
        )

        private val ivoryDark = KitbagColors(
            isDark = true,
            background = Color(0xFF1D1A16),
            backgroundSecondary = Color(0xFF272119),
            surface = Color(0xFFFFFFFF).copy(alpha = 0.06f).compositeOver(Color(0xFF221E18)),
            surfaceElevated = Color(0xFF2E2722),
            surfaceGlass = Color(0xB82B241F),
            ink = Color(0xFFF5EFE6),
            inkSecondary = Color(0xFFCBC0B4),
            inkMuted = Color(0xFFA09488),
            accent = Color(0xFFDDA66B),
            onAccent = Color(0xFF241607),
            accentSoft = Color(0x29DDA66B),
            rule = Color(0xFFFFFFFF).copy(alpha = 0.10f).compositeOver(Color(0xFF221E18)),
            ruleStrong = Color(0xFF54493F),
            danger = Color(0xFFF28B82),
            success = Color(0xFF81C995),
            warning = Color(0xFFF6BD60),
            heading = Color(0xFFB59F79),
        )

        private val slateLight = KitbagColors(
            isDark = false,
            background = Color(0xFFF4F6FA),
            backgroundSecondary = Color(0xFFE4E9F2),
            surface = Color(0xFFFFFFFF).copy(alpha = 0.9f).compositeOver(Color(0xFFECEFF6)),
            surfaceElevated = Color(0xFFEDF1F8),
            surfaceGlass = Color(0xCCFFFFFF),
            ink = Color(0xFF111827),
            inkSecondary = Color(0xFF475569),
            inkMuted = Color(0xFF5A697D),
            accent = Color(0xFF3B5BDB),
            onAccent = Color(0xFFFFFFFF),
            accentSoft = Color(0x1C3B5BDB),
            rule = Color(0xFFD3DAE8).copy(alpha = 0.8f).compositeOver(Color(0xFFECEFF6)),
            ruleStrong = Color(0xFFC2CBE0),
            danger = Color(0xFFC92A2A),
            success = Color(0xFF267D39),
            warning = Color(0xFFB45309),
            heading = Color(0xFF58627C),
        )

        private val slateDark = KitbagColors(
            isDark = true,
            background = Color(0xFF11141B),
            backgroundSecondary = Color(0xFF1A202C),
            surface = Color(0xFFFFFFFF).copy(alpha = 0.06f).compositeOver(Color(0xFF161A24)),
            surfaceElevated = Color(0xFF222C42),
            surfaceGlass = Color(0xB81B2538),
            ink = Color(0xFFF1F5F9),
            inkSecondary = Color(0xFFBBC7D9),
            inkMuted = Color(0xFF8C9BB3),
            accent = Color(0xFF819CFF),
            onAccent = Color(0xFF0B122E),
            accentSoft = Color(0x29748FFC),
            rule = Color(0xFFFFFFFF).copy(alpha = 0.09f).compositeOver(Color(0xFF161A24)),
            ruleStrong = Color(0xFF3F4F6E),
            danger = Color(0xFFFF8787),
            success = Color(0xFF69DB7C),
            warning = Color(0xFFFFD43B),
            heading = Color(0xFF8D97AE),
        )

        private val midnightDark = KitbagColors(
            isDark = true,
            background = Color(0xFF0A0F1F),
            backgroundSecondary = Color(0xFF1A2748),
            surface = Color(0xFFFFFFFF).copy(alpha = 0.07f).compositeOver(Color(0xFF121B34)),
            surfaceElevated = Color(0xFF1D2439),
            surfaceGlass = Color(0xB8182034),
            ink = Color(0xFFF3EFE6),
            inkSecondary = Color(0xFFC5C2B4),
            inkMuted = Color(0xFF939188),
            accent = Color(0xFFE3C27E),
            onAccent = Color(0xFF241B06),
            accentSoft = Color(0x29E3C27E),
            rule = Color(0xFFFFFFFF).copy(alpha = 0.13f).compositeOver(Color(0xFF121B34)),
            ruleStrong = Color(0xFF3B4666),
            danger = Color(0xFFF28B82),
            success = Color(0xFF81C995),
            warning = Color(0xFFE3C27E),
            heading = Color(0xFF9FB0D6),
        )

        private val forestDark = KitbagColors(
            isDark = true,
            background = Color(0xFF0B1D18),
            backgroundSecondary = Color(0xFF17372E),
            surface = Color(0xFFFFFFFF).copy(alpha = 0.07f).compositeOver(Color(0xFF112A23)),
            surfaceElevated = Color(0xFF1E3227),
            surfaceGlass = Color(0xB8182920),
            ink = Color(0xFFEEF5F0),
            inkSecondary = Color(0xFFBACFC2),
            inkMuted = Color(0xFF89A193),
            accent = Color(0xFF9ED9AE),
            onAccent = Color(0xFF082112),
            accentSoft = Color(0x299ED9AE),
            rule = Color(0xFFFFFFFF).copy(alpha = 0.12f).compositeOver(Color(0xFF112A23)),
            ruleStrong = Color(0xFF3A5B49),
            danger = Color(0xFFF28B82),
            success = Color(0xFF9ED9AE),
            warning = Color(0xFFF4C97A),
            heading = Color(0xFF8FB5A2),
        )

        private val systemLight = KitbagColors(
            isDark = false,
            background = Color(0xFFF2F2F7),
            backgroundSecondary = Color(0xFFF2F2F7),
            surface = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFF3F4F8),
            surfaceGlass = Color(0xCCFFFFFF),
            ink = Color(0xFF18181B),
            inkSecondary = Color(0xFF4B4B55),
            inkMuted = Color(0xFF6B6B76),
            accent = Color(0xFF007AFF),
            onAccent = Color(0xFFFFFFFF),
            accentSoft = Color(0x1C2563EB),
            rule = Color(0xFFE4E4E7),
            ruleStrong = Color(0xFFD0D0D7),
            danger = Color(0xFFDC2626),
            success = Color(0xFF15803D),
            warning = Color(0xFFB45309),
            heading = Color(0xFF5C5C5E),
        )

        private val systemDark = KitbagColors(
            isDark = true,
            background = Color(0xFF000000),
            backgroundSecondary = Color(0xFF000000),
            surface = Color(0xFF1C1C1E),
            surfaceElevated = Color(0xFF25252C),
            surfaceGlass = Color(0xB81F1F26),
            ink = Color(0xFFF4F4F5),
            inkSecondary = Color(0xFFB2B2BC),
            inkMuted = Color(0xFF8A8A96),
            accent = Color(0xFF0A84FF),
            onAccent = Color(0xFF0A192F),
            accentSoft = Color(0x2960A5FA),
            rule = Color(0xFF2A2A32),
            ruleStrong = Color(0xFF41414B),
            danger = Color(0xFFF87171),
            success = Color(0xFF4ADE80),
            warning = Color(0xFFFBBF24),
            heading = Color(0xFF98989F),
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
 * Soft background fill color for a course block: a light pastel like a printed timetable, a muted deep tone in dark mode.
 */
fun CourseColor.blockColor(isDark: Boolean): Color = when (this) {
    CourseColor.LAVENDER -> if (isDark) Color(0xFF4A3F63) else Color(0xFFE0D6F0)
    CourseColor.PERIWINKLE -> if (isDark) Color(0xFF3A4668) else Color(0xFFDAE1F1)
    CourseColor.MINT -> if (isDark) Color(0xFF3B5640) else Color(0xFFE2EFDB)
    CourseColor.ROSE -> if (isDark) Color(0xFF683D3D) else Color(0xFFF1D0D0)
    CourseColor.PEACH -> if (isDark) Color(0xFF6A4B35) else Color(0xFFF7E4D6)
    CourseColor.BUTTER -> if (isDark) Color(0xFF62592B) else Color(0xFFF8F0C8)
    CourseColor.SKY -> if (isDark) Color(0xFF2F5169) else Color(0xFFD5EAF6)
    CourseColor.SAGE -> if (isDark) Color(0xFF30574F) else Color(0xFFD6E8E2)
}

/**
 * A deeper tone of the color, for a bar or a dot beside a course.
 */
fun CourseColor.strongColor(): Color = when (this) {
    CourseColor.LAVENDER -> Color(0xFF8A74C9)
    CourseColor.PERIWINKLE -> Color(0xFF6B83C8)
    CourseColor.MINT -> Color(0xFF5BA36B)
    CourseColor.ROSE -> Color(0xFFD06B6B)
    CourseColor.PEACH -> Color(0xFFE09A5C)
    CourseColor.BUTTER -> Color(0xFFC9B24A)
    CourseColor.SKY -> Color(0xFF4C9BCB)
    CourseColor.SAGE -> Color(0xFF4FA394)
}

/** The paper of a pinned note. */
fun stickyNoteColor(isDark: Boolean): Color = if (isDark) Color(0xFF5C4F1F) else Color(0xFFFFF5C2)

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
