package dev.kosuke.kitbag.theme

import dev.kosuke.kitbag.support.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reactive store persisting theme, appearance, and style choices under `kitbag.*` keys.
 */
class ThemeStore(
    private val storage: KeyValueStore,
) {
    private val _themeId = MutableStateFlow(
        storage.getString(KEY_THEME)?.let(ThemeId::fromRawValue) ?: ThemeId.IVORY,
    )
    val themeId: StateFlow<ThemeId> = _themeId.asStateFlow()

    private val _appearance = MutableStateFlow(
        storage.getString(KEY_APPEARANCE)?.let(AppearanceMode::fromRawValue) ?: AppearanceMode.SYSTEM,
    )
    val appearance: StateFlow<AppearanceMode> = _appearance.asStateFlow()

    private val _styleId = MutableStateFlow(
        storage.getString(KEY_STYLE)?.let(StyleId::fromRawValue) ?: StyleId.CLASSIC,
    )
    val styleId: StateFlow<StyleId> = _styleId.asStateFlow()

    fun setTheme(id: ThemeId) {
        _themeId.value = id
        storage.putString(KEY_THEME, id.rawValue)
    }

    fun setAppearance(mode: AppearanceMode) {
        _appearance.value = mode
        storage.putString(KEY_APPEARANCE, mode.rawValue)
    }

    fun setStyle(id: StyleId) {
        _styleId.value = id
        storage.putString(KEY_STYLE, id.rawValue)
    }

    fun reload() {
        _themeId.value = storage.getString(KEY_THEME)?.let(ThemeId::fromRawValue) ?: ThemeId.IVORY
        _appearance.value = storage.getString(KEY_APPEARANCE)?.let(AppearanceMode::fromRawValue) ?: AppearanceMode.SYSTEM
        _styleId.value = storage.getString(KEY_STYLE)?.let(StyleId::fromRawValue) ?: StyleId.CLASSIC
    }

    fun resolveDarkTheme(systemIsDark: Boolean): Boolean {
        val spec = KitbagThemeSpec.of(_themeId.value)
        if (spec.forcedDark != null) {
            return spec.forcedDark
        }
        return when (_appearance.value) {
            AppearanceMode.SYSTEM -> systemIsDark
            AppearanceMode.LIGHT -> false
            AppearanceMode.DARK -> true
        }
    }

    fun resolvedPalette(systemIsDark: Boolean): KitbagColors {
        val spec = KitbagThemeSpec.of(_themeId.value)
        return if (resolveDarkTheme(systemIsDark)) spec.dark else spec.light
    }

    companion object {
        const val KEY_THEME = "kitbag.theme"
        const val KEY_APPEARANCE = "kitbag.appearance"
        const val KEY_STYLE = "kitbag.style"
    }
}
