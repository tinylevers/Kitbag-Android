package dev.kosuke.kitbag.core

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class GPAOptionsTests {
    private val scale = GradeScale.usAB

    @Test
    fun leavesOutExcludedAndPassFailCourses() {
        val entries = listOf(
            GPA.Entry(3.0, "A"),
            GPA.Entry(3.0, "C"),
            GPA.Entry(3.0, "A", GPAMode.EXCLUDED),
            GPA.Entry(4.0, "S", GPAMode.PASS_FAIL),
        )
        val result = GPA.result(entries, scale)
        assertEquals(6.0, result?.credits)
        assertEquals(3.0, result?.gpa)
        assertNull(GPA.result(listOf(GPA.Entry(3.0, "A", GPAMode.EXCLUDED)), scale))
    }

    @Test
    fun countsEarnedCreditsApartFromTheGPA() {
        val entries = listOf(
            GPA.Entry(3.0, "B"),
            GPA.Entry(3.0, "F"),
            GPA.Entry(2.0, "S", GPAMode.PASS_FAIL),
            GPA.Entry(2.0, "U", GPAMode.PASS_FAIL),
            GPA.Entry(4.0, "A", GPAMode.EXCLUDED),
            GPA.Entry(3.0, null),
        )
        assertEquals(9.0, GPA.earnedCredits(entries, scale))
    }

    @Test
    fun addsUpTermsOnTheirOwnScalesAndSkipsLeftOutTerms() {
        val home = GPA.TermInput(
            entries = listOf(GPA.Entry(3.0, "A"), GPA.Entry(3.0, "B")),
            scale = GradeScale.usAB,
        )
        val abroad = GPA.TermInput(
            entries = listOf(GPA.Entry(4.0, "S")),
            scale = GradeScale.japan,
        )
        val leftOut = GPA.TermInput(
            entries = listOf(GPA.Entry(4.0, "A")),
            scale = GradeScale.usAB,
            included = false,
        )
        val cumulative = GPA.cumulative(listOf(home, abroad, leftOut))
        assertEquals(10.0, cumulative?.credits)
        assertEquals(37.0, cumulative?.points)
        assertNull(GPA.cumulative(listOf(leftOut)))
        assertNull(GPA.cumulative(emptyList()))
    }

    @Test
    fun readsAScaleThePersonWrote() {
        val mine = GradeScale(
            id = "custom-1",
            name = "Abroad",
            grades = listOf(
                GradeScale.Grade("1", 4.0),
                GradeScale.Grade("2", 3.0),
                GradeScale.Grade("3", 2.0),
                GradeScale.Grade("4", 0.0),
                GradeScale.Grade("Pass", null, earnsCredit = true),
            ),
        )
        val encoded = Json.encodeToString(GradeScale.serializer(), mine)
        val back = Json.decodeFromString(GradeScale.serializer(), encoded)
        assertEquals(mine, back)
        assertEquals("Abroad", GradeScale.scale("custom-1", custom = listOf(mine)).name)
        assertEquals("us-ab", GradeScale.scale("unknown", custom = listOf(mine)).id)
        assertTrue(mine.earnsCredit("Pass"))
        assertFalse(mine.earnsCredit("4"))
        assertTrue(mine.earnsCredit("2"))
        assertEquals(
            3.0,
            GPA.result(listOf(GPA.Entry(2.0, "2"), GPA.Entry(2.0, "Pass")), mine)?.gpa,
        )
    }

    @Test
    fun savesTheOptionsOnlyWhenTheyAreNotTheDefaults() {
        val plain = Course(code = "A 1", credits = 3.0, grade = "A")
        val plainJson = Json.encodeToString(Course.serializer(), plain)
        assertFalse(plainJson.contains("gpaMode"))
        val changed = plain.copy(gpaMode = GPAMode.EXCLUDED)
        assertEquals(
            GPAMode.EXCLUDED,
            Json.decodeFromString(Course.serializer(), Json.encodeToString(Course.serializer(), changed)).gpaMode,
        )

        val term = Timetable(title = "Old", courses = listOf(plain))
        val termJson = term.fileData().decodeToString()
        assertFalse(termJson.contains("gradeScaleID"))
        assertFalse(termJson.contains("countsInCumulativeGPA"))
        assertFalse(termJson.contains("gradesOnly"))

        val special = Timetable(
            title = "Abroad",
            courses = listOf(plain),
            gradeScaleID = "japan",
            countsInCumulativeGPA = false,
            gradesOnly = true,
        )
        val back = Timetable.fromFileData(special.fileData())
        assertEquals("japan", back.gradeScaleID)
        assertFalse(back.countsInCumulativeGPA)
        assertTrue(back.gradesOnly)
    }

    @Test
    fun aGradesOnlyTermIsNeverTheTermInForce() {
        val current = Timetable(
            title = "Now",
            startDate = LocalDate(2026, 9, 1),
            endDate = LocalDate(2026, 12, 15),
            courses = listOf(
                Course(
                    code = "X 1",
                    meetings = listOf(
                        Meeting(
                            kind = "LEC", section = "1", days = listOf(Weekday.MONDAY),
                            start = TimeOfDay.of(9, 0), end = TimeOfDay.of(10, 0),
                        ),
                    ),
                ),
            ),
        )
        val old = Timetable(
            title = "Old",
            startDate = LocalDate(2026, 9, 1),
            endDate = LocalDate(2026, 12, 15),
            courses = listOf(Course(code = "Y 2", credits = 3.0, grade = "A")),
            gradesOnly = true,
        )
        val library = TimetableLibrary(timetables = listOf(old, current))
        val zone = ZoneId.of("UTC")
        val day = ZonedDateTime.of(2026, 10, 18, 12, 0, 0, 0, zone).toInstant()
        assertEquals("Now", library.active(on = day, zone = zone)?.title)
        assertEquals("Old", TimetableLibrary(timetables = listOf(old)).active(on = day, zone = zone)?.title)
        val withClass = old.copy(courses = listOf(old.courses[0].copy(meetings = current.courses[0].meetings)))
        assertFalse(withClass.isGradesOnly)
    }
}
