package dev.kosuke.kitbag

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LocalizationParityTest {
    private fun loadStringEntries(relativePath: String): Map<String, String> {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate $relativePath from ${File(".").absolutePath}")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = linkedMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            val name = node.attributes.getNamedItem("name").nodeValue
            assertTrue(map.put(name, node.textContent) == null, "Duplicate string key '$name' in $relativePath")
        }
        return map
    }

    @Test
    fun englishAndJapaneseStringsHaveExactKeyParityAndNonEmptyValues() {
        val en = loadStringEntries("src/main/res/values/strings.xml")
        val ja = loadStringEntries("src/main/res/values-ja/strings.xml")

        val missingInJa = en.keys - ja.keys
        val extraInJa = ja.keys - en.keys
        assertEquals(emptySet<String>(), missingInJa, "Missing keys in values-ja/strings.xml")
        assertEquals(emptySet<String>(), extraInJa, "Extra keys in values-ja/strings.xml")
        assertTrue(en.size >= 100, "Expected complete K1-3 string catalog, got ${en.size}")

        for ((key, value) in en) {
            assertTrue(value.isNotBlank(), "Blank English string for '$key'")
        }
        for ((key, value) in ja) {
            assertTrue(value.isNotBlank(), "Blank Japanese string for '$key'")
        }
    }
}
