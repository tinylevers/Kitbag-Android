package dev.kosuke.kitbag.core

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LanguageTests {
    @Test
    fun fixedChoicesIgnoreThePhone() {
        assertEquals("en", LanguageChoice.ENGLISH.resolved(preferred = listOf("ja-JP")))
        assertEquals("ja", LanguageChoice.JAPANESE.resolved(preferred = listOf("en-US")))
    }

    @Test
    fun systemTakesTheFirstLanguageTheAppSpeaks() {
        assertEquals("ja", LanguageChoice.SYSTEM.resolved(preferred = listOf("ja-JP", "en-US")))
        assertEquals("ja", LanguageChoice.SYSTEM.resolved(preferred = listOf("fr-FR", "ja-JP")))
        assertEquals("en", LanguageChoice.SYSTEM.resolved(preferred = listOf("en-GB")))
        assertEquals("en", LanguageChoice.SYSTEM.resolved(preferred = listOf("fr-FR", "de-DE")))
        assertEquals("en", LanguageChoice.SYSTEM.resolved(preferred = emptyList()))
    }

    @Test
    fun readsTheStoredNames() {
        assertEquals(LanguageChoice.JAPANESE, LanguageChoice.fromRawValue("ja"))
        assertEquals(LanguageChoice.ENGLISH, LanguageChoice.fromRawValue("en"))
        assertEquals(LanguageChoice.SYSTEM, LanguageChoice.fromRawValue("system"))
        assertNull(LanguageChoice.fromRawValue("fr"))

        assertEquals(""""ja"""", Json.encodeToString(LanguageChoice.serializer(), LanguageChoice.JAPANESE))
        assertEquals(LanguageChoice.SYSTEM, Json.decodeFromString(LanguageChoice.serializer(), """"system""""))
    }
}
