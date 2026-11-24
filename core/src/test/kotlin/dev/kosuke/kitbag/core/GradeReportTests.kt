package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * An invented report in the layout of a university grade list: wrapped columns, a wrapped subject name, instructor
 * names that run into the semester column, a course still being taken, and summary pages after the list.
 */
class GradeReportTests {
    private val sample: List<String> = """
        Grade list
        X0AA0000 EXAMPLE PERSON
        Year 3
        Faculty of Examples
        Subject Credit
        s
        Subject f
        Assessmen
        t or calcul
        ating GPA
        Year
        Semester
        Faculty name
        General Education Subjects
        Foundations
        Navigating Academia
        Introduction to Examples
        2.0 AA ○ 2024 Second semAAA BBB
        ester C
        Humanities
        History
        2.0 A ○ 2024 Second semCCC DDD EEE
        ester F
        Languages
        English
        English I-A
        1.0 B ○ 2024 Second sem
        ester
        Career Education
        Special Lecture of Career Education (Digital Entr
        epreneurship Seminar) 2.0 AA ○ 2025 Second semGGG
        ester
        Pass Fail Course
        1.0 P 2025 First semeHHH
        ster
        (Note)The subject that ※ is output in the beginning of its name is being registered now.
        1/ 6 2026/10/14(Wed) 10:56
        Grade list
        X0AA0000 EXAMPLE PERSON
        Specialized Education Subjects
        Mathematics I
        2.0 C ○ 2025 First semeIII JJJ
        ster
        Seminar I
        2.0 A ○ 2025 Second semKKK
        ester
        * 1.0 Seminar II
        2026 Second semLLL
        ester
        Summary of acquired credits
        X0AA0000 EXAMPLE PERSON
        Total
        111.0
        1.0
        112.0
    """.trimIndent().split("\n")

    @Test
    fun readsTheCoursesOfAReport() {
        val courses = GradeReportParser.parse(sample)
        assertNotNull(courses)
        assertEquals(
            listOf(
                "Introduction to Examples",
                "History",
                "English I-A",
                "Special Lecture of Career Education (Digital Entrepreneurship Seminar)",
                "Pass Fail Course",
                "Mathematics I",
                "Seminar I",
                "Seminar II",
            ),
            courses!!.map { it.name },
        )
        assertEquals(listOf(2.0, 2.0, 1.0, 2.0, 1.0, 2.0, 2.0, 1.0), courses.map { it.credits })
        assertEquals(listOf("AA", "A", "B", "AA", "P", "C", "A", null), courses.map { it.grade })
        assertEquals(listOf(true, true, true, true, false, true, true, true), courses.map { it.countsInGPA })
    }

    @Test
    fun readsYearAndSemester() {
        val courses = GradeReportParser.parse(sample)!!
        assertEquals(2024, courses[0].year)
        assertEquals(ReportedCourse.Semester.SECOND, courses[0].semester)
        assertEquals(ReportedCourse.Semester.FIRST, courses[4].semester)
        assertEquals(2026, courses[7].year)
        assertEquals(ReportedCourse.Semester.SECOND, courses[7].semester)
    }

    @Test
    fun leavesOutTheSummaryAndThePerson() {
        val courses = GradeReportParser.parse(sample)!!
        assertTrue(courses.all { !it.name.contains("EXAMPLE") && !it.name.contains("Total") })
        assertEquals(8, courses.size)
    }

    @Test
    fun refusesTextThatIsNotAReport() {
        assertNull(GradeReportParser.parse(listOf("Hello", "2.0 AA ○ 2024 Second semester")))
        assertNull(GradeReportParser.parse(listOf("Grade list", "nothing else")))
        assertNull(GradeReportParser.parse(emptyList()))
    }

    @Test
    fun groupsCoursesIntoTermsOldestFirst() {
        val courses = GradeReportParser.parse(sample)!!
        val terms = ReportedTerm.group(courses)
        assertEquals(
            listOf("2024-second", "2025-first", "2025-second", "2026-second"),
            terms.map { "${it.year}-${it.semester.rawValue}" },
        )
        assertEquals(3, terms[0].courses.size)
        assertEquals("2024 Second semester", terms[0].title)
        assertEquals(Season.SPRING, terms[1].season)
        assertEquals(Season.FALL, terms[0].season)
    }

    @Test
    fun theJapaneseAAScaleCountsAAThroughD() {
        val scale = GradeScale.japanAA
        assertEquals(4.0, scale.points("AA"))
        assertEquals(3.0, scale.points("A"))
        assertEquals(0.0, scale.points("D"))
        assertTrue(scale.earnsCredit("C"))
        assertFalse(scale.earnsCredit("D"))
        assertEquals("japan-aa", GradeScale.scale("japan-aa").id)
    }
}
