package dev.kosuke.kitbag.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource

/**
 * Data saved by Kitbag 0.4.2 and earlier, when the four presets were fixed scales that only existed in the code. From
 * 0.5.0 every scale is the person's own, and a copy of each preset that something refers to is added to theirs (with
 * the same id), so the GPA must come out as it did.
 */
class GradeScaleMigrationTests {
    private val timetablesJson = """
        {"version": 2, "timetables": [
          {"id": "11111111-1111-1111-1111-111111111111", "title": "Term A", "year": 2026, "season": "fall",
           "courses": [{"code": "MATH 1", "credits": 3, "grade": "A"}, {"code": "PHYS 1", "credits": 3, "grade": "AB"}]},
          {"id": "22222222-2222-2222-2222-222222222222", "title": "2024 First semester", "gradeScaleID": "japan-aa",
           "gradesOnly": true,
           "courses": [{"code": "X", "credits": 2, "grade": "AA"}, {"code": "Y", "credits": 2, "grade": "B"}]},
          {"id": "33333333-3333-3333-3333-333333333333", "title": "2023 Second semester", "gradeScaleID": "tohoku",
           "gradesOnly": true, "courses": [{"code": "Z", "credits": 4, "grade": "A"}]},
          {"id": "44444444-4444-4444-4444-444444444444", "title": "Abroad", "gradeScaleID": "custom-1",
           "courses": [{"code": "W", "credits": 3, "grade": "2"}, {"code": "V", "credits": 3, "grade": "Pass"}]}
        ]}
    """.trimIndent()

    private val customScalesJson = """
        [{"id": "custom-1", "name": "Abroad", "grades": [
          {"label": "1", "points": 4, "earnsCredit": true}, {"label": "2", "points": 3, "earnsCredit": true},
          {"label": "3", "points": 2, "earnsCredit": true}, {"label": "4", "points": 0, "earnsCredit": false},
          {"label": "Pass", "earnsCredit": true}]}]
    """.trimIndent()

    private fun library(): TimetableLibrary =
        TimetableLibrary.fromFileData(timetablesJson.toByteArray(Charsets.UTF_8))

    private fun customScales(): List<GradeScale> =
        Json.decodeFromString(ListSerializer(GradeScale.serializer()), customScalesJson)

    private fun inputs(
        terms: List<Timetable>,
        chosen: String?,
        resolveScale: (String) -> GradeScale,
    ): List<GPA.TermInput> = terms.map { term ->
        val entries = term.courses.mapNotNull { course ->
            course.credits?.let { GPA.Entry(credits = it, grade = course.grade, mode = course.gpaMode) }
        }
        GPA.TermInput(
            entries = entries,
            scale = resolveScale(term.gradeScaleID ?: chosen ?: GradeScale.usAB.id),
            included = term.countsInCumulativeGPA,
        )
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = ["us-ab", "uw-madison"])
    fun savedDataOf042GivesTheSameGPAAfterTheCopiesAreAdopted(chosen: String?) {
        val terms = library().ordered
        val own = customScales()

        val before = inputs(terms, chosen) { id ->
            (GradeScale.presets + own).firstOrNull { it.id == GradeScale.canonicalID(id) } ?: GradeScale.usAB
        }

        val inUse = GradeScale.idsInUse(termScaleIDs = terms.map { it.gradeScaleID }, chosen = chosen)
        val adopted = GradeScale.presetsToAdopt(inUse = inUse, among = own)
        val mine = own + adopted
        val reloaded = Json.decodeFromString(
            ListSerializer(GradeScale.serializer()),
            Json.encodeToString(ListSerializer(GradeScale.serializer()), mine),
        )
        val after = inputs(terms, chosen) { GradeScale.scale(it, custom = reloaded) }

        assertEquals(setOf("us-ab", "japan-aa", "custom-1"), inUse)
        assertEquals(listOf("us-ab", "japan-aa"), adopted.map { it.id })
        assertTrue(inUse.all { id -> reloaded.any { it.id == id } })
        assertEquals(GradeScale.japanAA.grades, reloaded.firstOrNull { it.id == "japan-aa" }?.grades)
        assertEquals(GradeScale.usAB.grades, reloaded.firstOrNull { it.id == "us-ab" }?.grades)

        for ((old, new) in before.zip(after)) {
            assertEquals(GPA.result(old.entries, old.scale), GPA.result(new.entries, new.scale))
        }
        val expected = listOf(22.5 to 6.0, 12.0 to 4.0, 12.0 to 4.0, 9.0 to 3.0)
        for ((index, term) in after.withIndex()) {
            val result = GPA.result(term.entries, term.scale)
            assertEquals(expected[index].first, result?.points)
            assertEquals(expected[index].second, result?.credits)
        }
        assertEquals(GPA.cumulative(before), GPA.cumulative(after))
        assertEquals(GPA.Result(credits = 17.0, points = 55.5), GPA.cumulative(after))
        for ((term, input) in terms.zip(after)) {
            assertTrue(term.courses.mapNotNull { it.grade }.all { input.scale.contains(it) })
        }
    }

    @Test
    fun aSecondLaunchAddsNothingMore() {
        val terms = library().ordered
        val own = customScales()
        val inUse = GradeScale.idsInUse(termScaleIDs = terms.map { it.gradeScaleID }, chosen = null)
        val mine = own + GradeScale.presetsToAdopt(inUse = inUse, among = own)
        assertTrue(GradeScale.presetsToAdopt(inUse = inUse, among = mine).isEmpty())
    }

    @Test
    fun aPresetThePersonChangedKeepsTheirChangeAtTheNextLaunch() {
        val modifiedGrades = GradeScale.japanAA.grades.toMutableList()
        modifiedGrades[0] = modifiedGrades[0].copy(points = 4.3)
        val changed = GradeScale.japanAA.copy(grades = modifiedGrades)
        val inUse = GradeScale.idsInUse(termScaleIDs = listOf("japan-aa"), chosen = "japan-aa")
        assertTrue(GradeScale.presetsToAdopt(inUse = inUse, among = listOf(changed)).isEmpty())
        assertEquals(4.3, GradeScale.scale("japan-aa", custom = listOf(changed)).points("AA"))
    }
}
