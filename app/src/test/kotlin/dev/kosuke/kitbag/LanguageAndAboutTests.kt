package dev.kosuke.kitbag

import dev.kosuke.kitbag.core.LanguageChoice
import dev.kosuke.kitbag.settings.AboutLinks
import dev.kosuke.kitbag.settings.LanguageStore
import dev.kosuke.kitbag.settings.LicenceTexts
import dev.kosuke.kitbag.settings.ThirdPartyLicenses
import dev.kosuke.kitbag.support.InMemoryKeyValueStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class LanguageAndAboutTests {

    @Test
    fun languageStorePersistsAndMapsLocaleTags() {
        val storage = InMemoryKeyValueStore()
        val appliedTags = mutableListOf<String>()
        val store = LanguageStore(
            storage = storage,
            applyLocaleTag = { appliedTags.add(it) },
        )

        assertEquals(LanguageChoice.SYSTEM, store.choice.value)
        assertEquals("", LanguageStore.localeTagFor(LanguageChoice.SYSTEM))
        assertEquals("en", LanguageStore.localeTagFor(LanguageChoice.ENGLISH))
        assertEquals("ja", LanguageStore.localeTagFor(LanguageChoice.JAPANESE))

        store.setChoice(LanguageChoice.JAPANESE)
        assertEquals(LanguageChoice.JAPANESE, store.choice.value)
        assertEquals("ja", storage.getString(LanguageStore.KEY_LANGUAGE))
        assertEquals(listOf("ja"), appliedTags)

        store.setChoice(LanguageChoice.SYSTEM)
        assertEquals(LanguageChoice.SYSTEM, store.choice.value)
        assertEquals("system", storage.getString(LanguageStore.KEY_LANGUAGE))
        assertEquals(listOf("ja", ""), appliedTags)

        // Reload picks up restored value
        storage.putString(LanguageStore.KEY_LANGUAGE, "en")
        store.reload(apply = true)
        assertEquals(LanguageChoice.ENGLISH, store.choice.value)
        assertEquals(listOf("ja", "", "en"), appliedTags)
    }

    @Test
    fun thirdPartyLicensesListsShippedLibrariesAndNoPlayServices() {
        val libs = ThirdPartyLicenses.libraries
        assertTrue(libs.isNotEmpty())
        val artifacts = libs.map { it.artifact }
        assertTrue(artifacts.any { it.contains("okhttp") })
        assertTrue(artifacts.any { it.contains("okio") })
        assertTrue(artifacts.any { it.contains("pdfbox-android") })
        assertTrue(artifacts.any { it.contains("bcprov") })
        assertTrue(artifacts.any { it.contains("bcpkix") })
        assertTrue(artifacts.any { it.contains("bcutil") })
        assertTrue(artifacts.any { it.contains("work-runtime-ktx") })
        assertTrue(artifacts.any { it.contains("documentfile") })
        assertTrue(artifacts.any { it.startsWith("androidx.compose.") })
        assertFalse(artifacts.any { it.contains("play-services", ignoreCase = true) })
        assertFalse(artifacts.any { it.contains("firebase", ignoreCase = true) })
        assertTrue(libs.all { it.name.isNotBlank() && it.version.isNotBlank() && it.license.isNotBlank() })
    }

    @Test
    fun everyLicenceTextShownInAboutIsBundled() {
        for (entry in LicenceTexts.all) {
            val file = File("src/main/assets", entry.asset)
            assertTrue(file.isFile && file.length() > 0, entry.asset)
        }
        val apache = File("src/main/assets/licenses/apache-2.0.txt").readText()
        assertTrue(apache.contains("TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION"))
        val bouncyCastle = File("src/main/assets/licenses/bouncy-castle.txt").readText()
        assertTrue(bouncyCastle.contains("The Legion of the Bouncy Castle"))
    }

    @Test
    fun aboutLinksPointToAndroidRepository() {
        assertEquals("https://github.com/tinylevers/Kitbag-Android", AboutLinks.SOURCE_CODE)
        assertEquals("https://github.com/tinylevers/Kitbag-Android/blob/main/PRIVACY.md", AboutLinks.PRIVACY_POLICY)
        assertEquals("https://github.com/tinylevers/Kitbag-Android/issues", AboutLinks.SUPPORT)
    }
}
