package dev.kosuke.kitbag.support

import android.content.SharedPreferences
import androidx.core.content.edit
import java.util.concurrent.ConcurrentHashMap

/**
 * Key-value persistence abstraction backed by SharedPreferences on Android and in-memory map for JVM tests.
 */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun getStringSet(key: String): Set<String>?
    fun putStringSet(key: String, value: Set<String>?)
    fun getBoolean(key: String, defaultValue: Boolean = false): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun remove(key: String)
}

/**
 * Thread-safe in-memory [KeyValueStore] suitable for JVM unit tests and Compose previews.
 */
class InMemoryKeyValueStore : KeyValueStore {
    private val map = ConcurrentHashMap<String, Any>()

    override fun getString(key: String): String? = map[key] as? String

    override fun putString(key: String, value: String?) {
        if (value == null) {
            map.remove(key)
        } else {
            map[key] = value
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String): Set<String>? =
        (map[key] as? Set<String>)?.toSet()

    override fun putStringSet(key: String, value: Set<String>?) {
        if (value == null) {
            map.remove(key)
        } else {
            map[key] = value.toSet()
        }
    }

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        (map[key] as? Boolean) ?: defaultValue

    override fun putBoolean(key: String, value: Boolean) {
        map[key] = value
    }

    override fun remove(key: String) {
        map.remove(key)
    }
}

/**
 * [KeyValueStore] backed by Android [SharedPreferences].
 */
class SharedPreferencesKeyValueStore(
    private val preferences: SharedPreferences,
) : KeyValueStore {
    override fun getString(key: String): String? =
        preferences.getString(key, null)

    override fun putString(key: String, value: String?) {
        preferences.edit {
            if (value == null) {
                remove(key)
            } else {
                putString(key, value)
            }
        }
    }

    override fun getStringSet(key: String): Set<String>? =
        preferences.getStringSet(key, null)?.toSet()

    override fun putStringSet(key: String, value: Set<String>?) {
        preferences.edit {
            if (value == null) {
                remove(key)
            } else {
                putStringSet(key, value.toSet())
            }
        }
    }

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        preferences.getBoolean(key, defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        preferences.edit {
            putBoolean(key, value)
        }
    }

    override fun remove(key: String) {
        preferences.edit {
            remove(key)
        }
    }
}
