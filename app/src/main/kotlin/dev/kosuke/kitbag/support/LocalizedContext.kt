package dev.kosuke.kitbag.support

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import dev.kosuke.kitbag.settings.LanguageStore
import java.util.Locale

/**
 * Application context resolved to the in-app language choice.
 *
 * Below API 33 AppCompat applies the per-app language to activities only, so receivers, workers and widgets have to
 * apply the stored choice themselves before reading string resources.
 */
fun Context.inAppLanguage(): Context {
    val appContext = applicationContext
    val storedRaw = runCatching {
        appContext.getSharedPreferences("kitbag_preferences", Context.MODE_PRIVATE)
            .getString(LanguageStore.KEY_LANGUAGE, null)
    }.getOrNull()
    val tag = when (storedRaw) {
        "en", "ja" -> storedRaw
        "system" -> null
        else -> runCatching {
            val locales = AppCompatDelegate.getApplicationLocales()
            if (!locales.isEmpty) locales[0]?.toLanguageTag() else null
        }.getOrNull()
    } ?: return appContext
    val config = Configuration(appContext.resources.configuration).apply {
        setLocale(Locale.forLanguageTag(tag))
    }
    return appContext.createConfigurationContext(config)
}
