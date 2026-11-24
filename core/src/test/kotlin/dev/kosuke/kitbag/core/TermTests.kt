package dev.kosuke.kitbag.core

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

class TermTests {
    private val zone: ZoneId = ZoneId.of("America/Chicago")

    private fun day(month: Int, day: Int, year: Int = 2026): LocalDate = LocalDate(year, month, day)

    private fun moment(month: Int, day: Int, hour: Int = 12): Instant =
        ZonedDateTime.of(2026, month, day, hour, 0, 0, 0, zone).toInstant()

    private fun monday(atHour: Int): Course = Course(
        code = "A 1",
        meetings = listOf(
            Meeting(
                kind = "LEC",
                section = "001",
                days = listOf(Weekday.MONDAY),
                start = TimeOfDay.of(atHour, 0),
                end = TimeOfDay.of(atHour + 1, 0),
            ),
        ),
    )

    @Nested
    inner class TermBehaviorTests {
        @Test
        fun countsEveryDayWhenThereAreNoDates() {
            val term = Timetable(courses = emptyList())
            assertTrue(term.contains(day(1, 1)))
            assertFalse(term.hasDates)
        }

        @Test
        fun containsDaysWithinItsDates() {
            val term = Timetable(startDate = day(9, 2), endDate = day(12, 9))
            assertTrue(term.contains(day(9, 2)))
            assertTrue(term.contains(day(12, 9)))
            assertFalse(term.contains(day(9, 1)))
            assertFalse(term.contains(day(12, 10)))

            val openEnded = Timetable(startDate = day(9, 2))
            assertTrue(openEnded.contains(day(12, 31)))
            assertFalse(openEnded.contains(day(8, 31)))
        }

        @Test
        fun numbersTheWeeksFromTheFirstDay() {
            val term = Timetable(startDate = day(9, 2), endDate = day(12, 9))
            assertEquals(1, term.weekNumber(on = day(9, 2)))
            assertEquals(1, term.weekNumber(on = day(9, 8)))
            assertEquals(2, term.weekNumber(on = day(9, 9)))
            assertNull(term.weekNumber(on = day(9, 1)))
            assertEquals(15, term.totalWeeks())
            assertNull(Timetable().weekNumber(on = day(9, 2)))
            assertNull(Timetable(startDate = day(9, 2)).totalWeeks())
        }

        @Test
        fun holdsNoClassesOutsideItsDates() {
            val term = Timetable(startDate = day(10, 26), endDate = day(12, 9), courses = listOf(monday(9)))
            assertTrue(term.slots(on = day(10, 19)).isEmpty()) // a Monday before the term
            assertEquals(1, term.slots(on = day(10, 26)).size)
            assertTrue(term.slots(on = day(12, 14)).isEmpty()) // a Monday after it
        }

        @Test
        fun looksForTheNextClassOnlyInsideTheTerm() {
            val notStarted = Timetable(startDate = day(10, 26), endDate = day(12, 9), courses = listOf(monday(9)))
            val first = notStarted.upcoming(after = moment(10, 19), zone = zone)
            assertNotNull(first)
            assertEquals(moment(10, 26, 9), first!!.start)

            val over = Timetable(startDate = day(9, 2), endDate = day(10, 21), courses = listOf(monday(9)))
            assertNull(over.upcoming(after = moment(10, 22), zone = zone))
        }

        @Test
        fun sumsCredits() {
            val term = Timetable(courses = listOf(Course(code = "A", credits = 3.0), Course(code = "B", credits = 1.5), Course(code = "C")))
            assertEquals(4.5, term.totalCredits)
        }

        @Test
        fun readsAnOldFileWithoutTermFields() {
            val json = """{"version": 1, "title": "Old", "courses": [{"code": "X 1"}]}"""
            val term = Timetable.fromFileData(json.toByteArray(Charsets.UTF_8))
            assertEquals("Old", term.title)
            assertNull(term.year)
            assertNull(term.startDate)
            assertNull(term.courses[0].credits)
        }

        @Test
        fun roundTripsTermFieldsAndGrades() {
            val term = Timetable(
                title = "T",
                year = 2026,
                season = Season.FALL,
                startDate = day(9, 2),
                endDate = day(12, 9),
                courses = listOf(Course(code = "A", credits = 3.0, grade = "AB")),
            )
            val loaded = Timetable.fromFileData(term.fileData())
            assertEquals(term, loaded)
            assertEquals("AB", loaded.courses[0].grade)
        }

        @Test
        fun listsInstructorsOnce() {
            val course = Course(
                code = "A",
                meetings = listOf(
                    Meeting(
                        kind = "LEC", section = "1", days = listOf(Weekday.MONDAY),
                        start = TimeOfDay.of(9, 0), end = TimeOfDay.of(10, 0), instructor = "Ann",
                    ),
                    Meeting(
                        kind = "LAB", section = "2", days = listOf(Weekday.TUESDAY),
                        start = TimeOfDay.of(9, 0), end = TimeOfDay.of(10, 0), instructor = "Ann",
                    ),
                    Meeting(
                        kind = "DIS", section = "3", days = listOf(Weekday.FRIDAY),
                        start = TimeOfDay.of(9, 0), end = TimeOfDay.of(10, 0), instructor = "Bo",
                    ),
                ),
            )
            assertEquals(listOf("Ann", "Bo"), course.instructors)
        }
    }

    @Nested
    inner class TimetableLibraryTests {
        private val spring = Timetable(title = "Spring", year = 2026, season = Season.SPRING, startDate = day(1, 20), endDate = day(5, 8))
        private val fall = Timetable(title = "Fall", year = 2026, season = Season.FALL, startDate = day(9, 2), endDate = day(12, 9))
        private val next = Timetable(title = "Next", year = 2027, season = Season.SPRING, startDate = day(1, 19, year = 2027), endDate = day(5, 7, year = 2027))

        @Test
        fun picksTheTermThatContainsToday() {
            val library = TimetableLibrary(timetables = listOf(spring, fall, next))
            assertEquals("Spring", library.active(on = moment(3, 1), zone = zone)?.title)
            assertEquals("Fall", library.active(on = moment(10, 18), zone = zone)?.title)
        }

        @Test
        fun fallsBackToTheLatestTermThatBegan() {
            val library = TimetableLibrary(timetables = listOf(spring, fall, next))
            assertEquals("Spring", library.active(on = moment(7, 1), zone = zone)?.title)
            assertEquals("Fall", library.active(on = moment(12, 20), zone = zone)?.title)
        }

        @Test
        fun usesThePreferredTermWhenNothingHasBegun() {
            val library = TimetableLibrary(timetables = listOf(fall, next), preferredID = next.id)
            assertEquals("Next", library.active(on = moment(3, 1), zone = zone)?.title)
            assertEquals("Fall", TimetableLibrary(timetables = listOf(fall)).active(on = moment(3, 1), zone = zone)?.title)
            assertNull(TimetableLibrary().active(on = moment(3, 1), zone = zone))
        }

        @Test
        fun usesATermWithoutDatesWhenItIsTheOnlyOne() {
            val undated = Timetable(title = "Undated")
            assertEquals("Undated", TimetableLibrary(timetables = listOf(undated)).active(on = moment(3, 1), zone = zone)?.title)
        }

        @Test
        fun listsTheLatestTermFirst() {
            val library = TimetableLibrary(timetables = listOf(spring, next, fall, Timetable(title = "Undated")))
            assertEquals(listOf("Next", "Fall", "Spring", "Undated"), library.ordered.map { it.title })
        }

        @Test
        fun addsReplacesAndRemoves() {
            var library = TimetableLibrary(timetables = listOf(fall), preferredID = fall.id)
            val changed = fall.copy(title = "Renamed")
            library = library.upserted(changed)
            library = library.upserted(spring)
            assertEquals(2, library.timetables.size)
            assertEquals("Renamed", library.timetable(fall.id)?.title)
            library = library.removed(fall.id)
            assertEquals(1, library.timetables.size)
            assertNull(library.preferredID)
        }

        @Test
        fun startsANewTermFromAnOldOne() {
            val course = Course(
                code = "A",
                meetings = listOf(
                    Meeting(
                        kind = "LEC", section = "1", days = listOf(Weekday.MONDAY),
                        start = TimeOfDay.of(9, 0), end = TimeOfDay.of(10, 0),
                    ),
                ),
                credits = 3.0,
                grade = "B",
            )
            val old = Timetable(courses = listOf(course))
            val copies = TimetableLibrary().continuing(from = old)
            assertEquals(1, copies.size)
            assertNotEquals(course.id, copies[0].id)
            assertNotEquals(course.meetings[0].id, copies[0].meetings[0].id)
            assertNull(copies[0].grade)
            assertEquals(3.0, copies[0].credits)
            assertEquals("A", copies[0].code)
        }

        @Test
        fun roundTripsThroughAFile() {
            val library = TimetableLibrary(timetables = listOf(spring, fall), preferredID = fall.id)
            assertEquals(library, TimetableLibrary.fromFileData(library.fileData()))
        }
    }

    @Nested
    inner class GradeTests {
        private val uw = GradeScale.usAB

        @Test
        fun knowsTheABScale() {
            assertEquals(4.0, uw.points("A"))
            assertEquals(3.5, uw.points("AB"))
            assertEquals(2.5, uw.points("BC"))
            assertEquals(0.0, uw.points("F"))
            assertNull(uw.points("S"))
            assertTrue(uw.contains("S"))
            assertFalse(uw.contains("A+"))
        }

        @Test
        fun averagesByCredits() {
            val result = GPA.result(listOf(GPA.Entry(4.0, "A"), GPA.Entry(2.0, "BC")), uw)
            assertNotNull(result)
            assertEquals(6.0, result!!.credits)
            assertEquals(4 * 4.0 + 2 * 2.5, result.points)
            assertTrue(abs(result.gpa - 3.5) < 1e-9)
        }

        @Test
        fun leavesOutWhatDoesNotCount() {
            val result = GPA.result(
                listOf(
                    GPA.Entry(3.0, "B"),
                    GPA.Entry(3.0, "S"),
                    GPA.Entry(3.0, null),
                    GPA.Entry(0.0, "A"),
                    GPA.Entry(3.0, "nonsense"),
                ),
                uw,
            )
            assertNotNull(result)
            assertEquals(3.0, result!!.credits)
            assertEquals(3.0, result.gpa)
        }

        @Test
        fun hasNoResultWithoutGrades() {
            assertNull(GPA.result(listOf(GPA.Entry(3.0, null)), uw))
            assertNull(GPA.result(emptyList(), uw))
        }

        @Test
        fun addsResultsAcrossTerms() {
            val a = GPA.result(listOf(GPA.Entry(3.0, "A")), uw)!!
            val b = GPA.result(listOf(GPA.Entry(3.0, "C")), uw)!!
            assertEquals(3.0, (a + b).gpa)
        }

        @Test
        fun findsTheAverageNeededForATarget() {
            val current = GPA.Result(credits = 30.0, points = 105.0) // a 3.5 so far
            val needed = GPA.requiredAverage(current = current, plannedCredits = 15.0, target = 3.6)
            assertNotNull(needed)
            assertTrue(abs(needed!! - 3.8) < 1e-9)
            assertEquals(3.0, GPA.requiredAverage(current = null, plannedCredits = 12.0, target = 3.0))
            assertNull(GPA.requiredAverage(current = current, plannedCredits = 0.0, target = 3.6))
        }

        @Test
        fun findsTheLowestGradeThatReachesAnAverage() {
            assertEquals("A", GPA.lowestGrade(reaching = 3.8, scale = uw))
            assertEquals("AB", GPA.lowestGrade(reaching = 3.5, scale = uw))
            assertEquals("B", GPA.lowestGrade(reaching = 2.6, scale = uw))
            assertEquals("F", GPA.lowestGrade(reaching = -1.0, scale = uw))
            assertNull(GPA.lowestGrade(reaching = 4.2, scale = uw))
        }

        @Test
        fun listsThePresetsAndFallsBack() {
            assertEquals(listOf("us-ab", "us-plus-minus", "japan", "japan-aa"), GradeScale.presets.map { it.id })
            assertEquals(4.0, GradeScale.scale("japan").points("S"))
            assertEquals("us-ab", GradeScale.scale("unknown").id)
            assertEquals(3.7, GradeScale.usPlusMinus.points("A-"))
        }

        @Test
        fun presetsAreNamedByTheirGradesNotByAPlace() {
            assertEquals(
                listOf("A, AB, B, BC, C, D, F", "A+, A, A-, B+ … D, F", "S, A, B, C, D", "AA, A, B, C, D"),
                GradeScale.presets.map { it.name },
            )
            val places = setOf("us", "usa", "america", "japan", "japanese", "tohoku", "madison", "uw")
            for (preset in GradeScale.presets) {
                val words = (preset.name ?: "").lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
                assertTrue(places.none { it in words })
            }
        }

        @Test
        fun aCopyOfAPresetThatWasChangedWinsOverThePreset() {
            val modifiedGrades = GradeScale.japanAA.grades.toMutableList()
            modifiedGrades[0] = modifiedGrades[0].copy(points = 4.3)
            val mine = GradeScale.japanAA.copy(name = "My AA scale", grades = modifiedGrades)
            assertEquals(4.3, GradeScale.scale("japan-aa", custom = listOf(mine)).points("AA"))
            assertEquals("My AA scale", GradeScale.scale("japan-aa", custom = listOf(mine)).name)
            assertEquals(4.0, GradeScale.scale("japan-aa").points("AA"))
        }

        @Test
        fun adoptsOnlyThePresetsThatSomethingStillUses() {
            val own = GradeScale(
                id = "custom-1",
                name = "Mine",
                grades = listOf(GradeScale.Grade(label = "P", points = null, earnsCredit = true)),
            )
            val adopted = GradeScale.presetsToAdopt(inUse = setOf("japan-aa", "us-ab", "custom-1"), among = listOf(own))
            assertEquals(listOf("us-ab", "japan-aa"), adopted.map { it.id })
            assertEquals(
                listOf("us-ab"),
                GradeScale.presetsToAdopt(inUse = setOf("japan-aa", "us-ab"), among = listOf(own, GradeScale.japanAA)).map { it.id },
            )
            assertTrue(GradeScale.presetsToAdopt(inUse = setOf("custom-1"), among = listOf(own)).isEmpty())
        }

        @Test
        fun readsTheIDsFromTheFirstVersions() {
            assertEquals("us-ab", GradeScale.scale("uw-madison").id)
            assertEquals("japan-aa", GradeScale.scale("tohoku").id)
            assertEquals("us-plus-minus", GradeScale.canonicalID("us-plus-minus"))
            val json = """{"title":"Old term","gradeScaleID":"tohoku","courses":[]}"""
            val term = Json.decodeFromString(Timetable.serializer(), json)
            assertEquals("japan-aa", term.gradeScaleID)
        }
    }
}
