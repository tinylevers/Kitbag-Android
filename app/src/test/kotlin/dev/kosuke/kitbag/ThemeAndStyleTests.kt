package dev.kosuke.kitbag

import androidx.compose.ui.graphics.Color
import dev.kosuke.kitbag.core.CourseColor
import dev.kosuke.kitbag.support.InMemoryKeyValueStore
import dev.kosuke.kitbag.theme.AppearanceMode
import dev.kosuke.kitbag.theme.DateHeaderStyle
import dev.kosuke.kitbag.theme.KitbagStyleSpec
import dev.kosuke.kitbag.theme.KitbagThemeSpec
import dev.kosuke.kitbag.theme.StyleId
import dev.kosuke.kitbag.theme.ThemeId
import dev.kosuke.kitbag.theme.ThemeStore
import dev.kosuke.kitbag.theme.TodayLayout
import dev.kosuke.kitbag.theme.ToolsLayout
import dev.kosuke.kitbag.theme.blockColor
import dev.kosuke.kitbag.theme.strongColor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ThemeAndStyleTests {
    @Test
    fun definesAllFiveThemesWithExpectedPalettesAndForcedDarkRules() {
        assertEquals(
            listOf(ThemeId.IVORY, ThemeId.SLATE, ThemeId.MIDNIGHT, ThemeId.FOREST, ThemeId.SYSTEM),
            ThemeId.entries,
        )
        assertNull(KitbagThemeSpec.of(ThemeId.IVORY).forcedDark)
        assertNull(KitbagThemeSpec.of(ThemeId.SLATE).forcedDark)
        assertEquals(true, KitbagThemeSpec.of(ThemeId.MIDNIGHT).forcedDark)
        assertEquals(true, KitbagThemeSpec.of(ThemeId.FOREST).forcedDark)
        assertNull(KitbagThemeSpec.of(ThemeId.SYSTEM).forcedDark)

        assertEquals(Color(0xFF8C2F39), KitbagThemeSpec.of(ThemeId.IVORY).light.accent)
        assertEquals(Color(0xFFDDA66B), KitbagThemeSpec.of(ThemeId.IVORY).dark.accent)
        assertEquals(Color(0xFF3B5BDB), KitbagThemeSpec.of(ThemeId.SLATE).light.accent)
        assertEquals(Color(0xFFE3C27E), KitbagThemeSpec.of(ThemeId.MIDNIGHT).dark.accent)
        assertEquals(Color(0xFF9ED9AE), KitbagThemeSpec.of(ThemeId.FOREST).dark.accent)
    }

    @Test
    fun definesAllFiveStylesWithMatchingLayouts() {
        assertEquals(
            listOf(StyleId.CLASSIC, StyleId.GLASS, StyleId.BENTO, StyleId.EDITORIAL, StyleId.COMPACT),
            StyleId.entries,
        )
        val classic = KitbagStyleSpec.of(StyleId.CLASSIC)
        assertEquals(TodayLayout.STACK, classic.todayLayout)
        assertEquals(ToolsLayout.ICONS, classic.toolsLayout)
        assertFalse(classic.usesMaterial)

        val glass = KitbagStyleSpec.of(StyleId.GLASS)
        assertTrue(glass.usesMaterial)
        assertEquals(TodayLayout.STACK, glass.todayLayout)

        val bento = KitbagStyleSpec.of(StyleId.BENTO)
        assertEquals(TodayLayout.BENTO, bento.todayLayout)
        assertEquals(ToolsLayout.TILES, bento.toolsLayout)

        val editorial = KitbagStyleSpec.of(StyleId.EDITORIAL)
        assertEquals(TodayLayout.EDITORIAL, editorial.todayLayout)
        assertEquals(ToolsLayout.LIST, editorial.toolsLayout)
        assertEquals(DateHeaderStyle.EDITORIAL, editorial.header)
        assertEquals(0f, editorial.shadowScale)

        val compact = KitbagStyleSpec.of(StyleId.COMPACT)
        assertEquals(TodayLayout.COMPACT, compact.todayLayout)
        assertEquals(ToolsLayout.SMALL_ICONS, compact.toolsLayout)
        assertEquals(DateHeaderStyle.COMPACT, compact.header)
    }

    @Test
    fun themeStorePersistsChoicesAndRespectsForcedDarkThemes() {
        val storage = InMemoryKeyValueStore()
        val store = ThemeStore(storage)
        assertEquals(ThemeId.IVORY, store.themeId.value)
        assertEquals(AppearanceMode.SYSTEM, store.appearance.value)
        assertEquals(StyleId.CLASSIC, store.styleId.value)

        assertFalse(store.resolveDarkTheme(systemIsDark = false))
        assertTrue(store.resolveDarkTheme(systemIsDark = true))

        store.setAppearance(AppearanceMode.LIGHT)
        assertFalse(store.resolveDarkTheme(systemIsDark = true))

        store.setTheme(ThemeId.MIDNIGHT)
        // Midnight is always dark even when appearance is LIGHT.
        assertTrue(store.resolveDarkTheme(systemIsDark = false))
        assertTrue(store.resolvedPalette(systemIsDark = false).isDark)

        store.setStyle(StyleId.BENTO)
        val reloaded = ThemeStore(storage)
        assertEquals(ThemeId.MIDNIGHT, reloaded.themeId.value)
        assertEquals(AppearanceMode.LIGHT, reloaded.appearance.value)
        assertEquals(StyleId.BENTO, reloaded.styleId.value)
    }

    @Test
    fun courseColorsProvideDistinctLightDarkAndStrongTones() {
        for (color in CourseColor.entries) {
            assertNotEquals(color.blockColor(isDark = false), color.blockColor(isDark = true))
            assertNotEquals(Color.Transparent, color.strongColor())
        }
    }
}
