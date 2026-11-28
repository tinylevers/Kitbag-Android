package dev.kosuke.kitbag

import dev.kosuke.kitbag.core.GPAMode
import dev.kosuke.kitbag.core.GradeScale
import dev.kosuke.kitbag.core.ReportedTerm
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.gpa.GradeReportImporter
import dev.kosuke.kitbag.gpa.GradeScaleStore
import dev.kosuke.kitbag.gpa.PdfTextExtractor
import dev.kosuke.kitbag.support.InMemoryKeyValueStore
import dev.kosuke.kitbag.timetable.TimetableStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Path

class GradeScaleStoreAndImportTests {
    @Test
    fun migratesLegacyIdsAdoptsInUsePresetsAndProtectsActiveScales() {
        val storage = InMemoryKeyValueStore()
        storage.putString("kitbag.gradeScale", "uw-madison")
        val terms = listOf(
            Timetable(title = "Past", gradeScaleID = "tohoku", gradesOnly = true),
        )
        val store = GradeScaleStore(storage) { terms }
        assertEquals("us-ab", store.chosenId.value)

        store.adoptInUse()
        assertEquals(listOf("us-ab", "japan-aa"), store.scales.value.map { it.id })
        // Second call adds nothing.
        store.adoptInUse()
        assertEquals(2, store.scales.value.size)

        val usUsage = store.usage("us-ab")
        assertTrue(usUsage.isChosen)
        assertEquals(0, usUsage.terms)
        assertFalse(store.canDelete("us-ab"))

        val jpUsage = store.usage("japan-aa")
        assertFalse(jpUsage.isChosen)
        assertEquals(1, jpUsage.terms)
        assertFalse(store.canDelete("japan-aa"))

        val unused = GradeScale(
            id = "custom-unused",
            name = "Custom",
            grades = listOf(GradeScale.Grade("Pass", null, earnsCredit = true)),
        )
        store.upsert(unused)
        assertTrue(store.canDelete("custom-unused"))
        store.remove("custom-unused")
        assertFalse(store.scales.value.any { it.id == "custom-unused" })
    }

    @Test
    fun importsAndIdempotentlyUpdatesGradeReportFromInventedLines(@TempDir tempDir: Path) {
        val sampleLines = """
            Grade list
            X0AA0000 EXAMPLE PERSON
            Introduction to Examples
            2.0 AA ○ 2024 Second semAAA BBB
            ester
            Pass Fail Course
            1.0 P 2025 First semeCCC
            ster
            * 1.0 Seminar II
            2026 Second semDDD
            ester
            Summary of acquired credits
            Total
            4.0
        """.trimIndent().lines()

        val extractor = PdfTextExtractor { sampleLines }
        val parsed = GradeReportImporter.read(ByteArrayInputStream(ByteArray(0)), extractor)
        assertNotNull(parsed)
        assertEquals(3, parsed!!.size)

        val store = TimetableStore(File(tempDir.toFile(), "timetables.json"))
        // Pre-seed a legacy prefixed grades-only term to verify migration without duplication.
        store.upsertTerm(
            Timetable(
                title = "Example 2024 Second semester",
                year = 2024,
                gradeScaleID = GradeScale.japanAA.id,
                gradesOnly = true,
            ),
        )

        val terms = ReportedTerm.group(parsed)
        val summary1 = GradeReportImporter.apply(terms, store)
        assertEquals(3, summary1.terms)
        assertEquals(3, summary1.courses)
        assertEquals(3, store.orderedTerms().size)

        val term2024 = store.orderedTerms().first { it.title == "2024 Second semester" }
        assertTrue(term2024.gradesOnly)
        assertEquals(GradeScale.japanAA.id, term2024.gradeScaleID)
        assertEquals("AA", term2024.courses.first { it.code == "Introduction to Examples" }.grade)
        assertEquals(GPAMode.COUNTED, term2024.courses.first { it.code == "Introduction to Examples" }.gpaMode)

        val term2025 = store.orderedTerms().first { it.title == "2025 First semester" }
        assertEquals(GPAMode.EXCLUDED, term2025.courses.first { it.code == "Pass Fail Course" }.gpaMode)

        // Importing the same report again updates in place without duplicating terms or courses.
        GradeReportImporter.apply(terms, store)
        assertEquals(3, store.orderedTerms().size)
        assertEquals(1, store.orderedTerms().first { it.title == "2024 Second semester" }.courses.size)
    }
}
