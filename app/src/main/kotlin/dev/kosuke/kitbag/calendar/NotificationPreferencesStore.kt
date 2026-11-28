package dev.kosuke.kitbag.calendar

import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.NotificationPreferences
import dev.kosuke.kitbag.support.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persistence store for [NotificationPreferences] stored as JSON in [KeyValueStore].
 */
class NotificationPreferencesStore(
    private val storage: KeyValueStore,
    var onChanged: (() -> Unit)? = null,
) {
    private val _preferences = MutableStateFlow(load())
    val preferences: StateFlow<NotificationPreferences> = _preferences.asStateFlow()

    @Synchronized
    fun update(transform: (NotificationPreferences) -> NotificationPreferences) {
        val next = transform(_preferences.value)
        if (next == _preferences.value) return
        _preferences.value = next
        persist(next)
        onChanged?.invoke()
    }

    @Synchronized
    fun reload() {
        _preferences.value = load()
    }

    private fun load(): NotificationPreferences {
        val raw = storage.getString(KEY_PREFERENCES) ?: return NotificationPreferences()
        return try {
            CoreJson.json.decodeFromString(NotificationPreferences.serializer(), raw)
        } catch (_: Exception) {
            NotificationPreferences()
        }
    }

    private fun persist(value: NotificationPreferences) {
        val encoded = CoreJson.json.encodeToString(NotificationPreferences.serializer(), value)
        storage.putString(KEY_PREFERENCES, encoded)
    }

    companion object {
        const val KEY_PREFERENCES = "kitbag.notificationPreferences"
    }
}
