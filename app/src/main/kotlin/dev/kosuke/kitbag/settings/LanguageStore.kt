package dev.kosuke.kitbag.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import dev.kosuke.kitbag.core.LanguageChoice
import dev.kosuke.kitbag.support.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Persists user language choice (`system`, `en`, `ja`) and applies per-app locales via AppCompat.
 */
class LanguageStore(
    private val storage: KeyValueStore,
    private val applyLocaleTag: (String) -> Unit = { tag ->
        val locales = if (tag.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    },
    private val readSystemLocaleTag: () -> String? = {
        runCatching { AppCompatDelegate.getApplicationLocales().toLanguageTags() }.getOrNull()
    },
) {
    private val _choice = MutableStateFlow(loadChoice())
    val choice: StateFlow<LanguageChoice> = _choice.asStateFlow()

    fun setChoice(choice: LanguageChoice) {
        _choice.value = choice
        storage.putString(KEY_LANGUAGE, choice.rawValue)
        applyLocaleTag(localeTagFor(choice))
    }

    fun reload(apply: Boolean = false) {
        val loaded = loadChoice()
        _choice.value = loaded
        if (apply) {
            applyLocaleTag(localeTagFor(loaded))
        }
    }

    /**
     * Reconciles stored preference with the per-app locale configured in Android System Settings.
     * Returns true if the resolved [LanguageChoice] changed.
     */
    fun syncFromAppliedLocales(): Boolean {
        val tags = readSystemLocaleTag() ?: return false
        val systemChoice = choiceForLocaleTags(tags)
        if (systemChoice == _choice.value) return false
        _choice.value = systemChoice
        storage.putString(KEY_LANGUAGE, systemChoice.rawValue)
        return true
    }

    private fun loadChoice(): LanguageChoice {
        val raw = storage.getString(KEY_LANGUAGE) ?: return LanguageChoice.SYSTEM
        return LanguageChoice.fromRawValue(raw) ?: LanguageChoice.SYSTEM
    }

    companion object {
        const val KEY_LANGUAGE = "kitbag.language"

        fun localeTagFor(choice: LanguageChoice): String = when (choice) {
            LanguageChoice.SYSTEM -> ""
            LanguageChoice.ENGLISH -> "en"
            LanguageChoice.JAPANESE -> "ja"
        }

        fun choiceForLocaleTags(tags: String): LanguageChoice {
            val firstTag = tags.split(',').firstOrNull()?.trim().orEmpty()
            if (firstTag.isEmpty()) return LanguageChoice.SYSTEM
            val primary = firstTag.lowercase(Locale.ROOT).split('-', '_').firstOrNull()
            return when (primary) {
                "ja" -> LanguageChoice.JAPANESE
                "en" -> LanguageChoice.ENGLISH
                else -> LanguageChoice.SYSTEM
            }
        }
    }
}
