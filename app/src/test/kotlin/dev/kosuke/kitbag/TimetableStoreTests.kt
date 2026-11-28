package dev.kosuke.kitbag

import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.CourseColor
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Meeting
import dev.kosuke.kitbag.core.Season
import dev.kosuke.kitbag.core.TimeOfDay
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.Weekday
import dev.kosuke.kitbag.home.TodayModel
import dev.kosuke.kitbag.home.TodaySection
import dev.kosuke.kitbag.timetable.Paper
import dev.kosuke.kitbag.timetable.TimetablePageLayout
import dev.kosuke.kitbag.timetable.TimetablePageStyle
import dev.kosuke.kitbag.timetable.TimetableStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.time.ZoneId
import java.time.ZonedDateTime

class TimetableStoreTests {
    @Test
    fun persistsTermsCoursesGradesAndImportsJson(@TempDir tempDir: Path) {
        val file = File(tempDir.toFile(), "timetables.json")
        val store = TimetableStore(file)
        assertTrue(store.orderedTerms().isEmpty())

        val course = Course(
            code = "A B 101",
            title = "Sample Course",
            color = CourseColor.MINT,
            meetings = listOf(
                Meeting(
                    kind = "LEC",
                    section = "001",
                    days = listOf(Weekday.MONDAY, Weekday.WEDNESDAY),
                    start = TimeOfDay.of(9, 0),
                    end = TimeOfDay.of(9, 50),
                    location = "Hall 1",
                ),
            ),
            credits = 3.0,
        )
        val term = Timetable(
            title = "2026 Fall",
            year = 2026,
            season = Season.FALL,
            startDate = LocalDate(2026, 9, 1),
            endDate = LocalDate(2026, 12, 15),
            courses = listOf(course),
        )
        store.upsertTerm(term)
        store.setGrade("A", courseId = course.id, termId = term.id)

        val reloaded = TimetableStore(file)
        assertEquals(1, reloaded.orderedTerms().size)
        assertEquals("A", reloaded.course(course.id)?.grade)

        val imported = Timetable(title = "2027 Spring", year = 2027, season = Season.SPRING)
        val importedId = reloaded.importJsonBytes(imported.fileData())
        assertEquals(imported.id, importedId)
        assertEquals(2, reloaded.orderedTerms().size)

        reloaded.deleteCourse(course.id, term.id)
        assertNull(reloaded.course(course.id))
        reloaded.deleteTerm(term.id)
        assertEquals(1, reloaded.orderedTerms().size)
    }

    @Test
    fun migratesLegacySingleTimetableFile(@TempDir tempDir: Path) {
        val file = File(tempDir.toFile(), "timetables.json")
        val legacy = File(tempDir.toFile(), "timetable.json")
        val old = Timetable(title = "Legacy Term", courses = listOf(Course(code = "OLD 1")))
        legacy.writeBytes(old.fileData())

        val store = TimetableStore(file, legacyFile = legacy)
        assertFalse(store.setAsideUnreadableFile.value)
        assertEquals(1, store.orderedTerms().size)
        assertEquals("Legacy Term", store.orderedTerms().first().title)
        assertTrue(file.exists())
        assertTrue(legacy.exists())
    }

    @Test
    fun setsAsideUnreadableFileWithoutOverwriting(@TempDir tempDir: Path) {
        val file = File(tempDir.toFile(), "timetables.json")
        file.writeText("{not valid json")

        val store = TimetableStore(file)
        assertTrue(store.setAsideUnreadableFile.value)
        assertTrue(store.orderedTerms().isEmpty())
        assertFalse(file.exists())
        val backups = tempDir.toFile().listFiles { _, name -> name.startsWith("timetables.unreadable-") }
        assertNotNull(backups)
        assertEquals(1, backups!!.size)
        assertEquals("{not valid json", backups[0].readText())
    }

    @Test
    fun computesA4PaperAndScreenLayoutsAndTodayModel() {
        val layout = TimetablePageLayout.compute(
            width = Paper.A4_WIDTH,
            height = Paper.A4_HEIGHT,
            style = TimetablePageStyle.PAPER,
            hourCount = 10,
            dayCount = 5,
            courseCount = 6,
            showsLegend = true,
        )
        assertEquals(2, layout.legendRows)
        assertTrue(layout.columnWidth > 0f)
        assertTrue(layout.rowHeight > 0f)
        assertTrue(layout.legendTop + layout.legendHeight <= Paper.A4_HEIGHT + 1f)

        val zone = ZoneId.of("America/Chicago")
        val mondayMorning = ZonedDateTime.of(2026, 10, 19, 8, 30, 0, 0, zone).toInstant()
        val mondayNoon = ZonedDateTime.of(2026, 10, 19, 12, 0, 0, 0, zone).toInstant()
        val term = Timetable(
            courses = listOf(
                Course(
                    code = "X 101",
                    meetings = listOf(
                        Meeting(
                            kind = "LEC",
                            section = "001",
                            days = listOf(Weekday.MONDAY),
                            start = TimeOfDay.of(9, 0),
                            end = TimeOfDay.of(10, 0),
                        ),
                    ),
                ),
            ),
        )
        val emptyModel = TodayModel.from(Timetable(), mondayMorning, zone)
        assertFalse(emptyModel.hasContent(TodaySection.NEXT_CLASS))
        assertFalse(emptyModel.hasContent(TodaySection.TODAYS_CLASSES))

        val morningModel = TodayModel.from(term, mondayMorning, zone)
        assertTrue(morningModel.hasContent(TodaySection.NEXT_CLASS))
        assertTrue(morningModel.hasContent(TodaySection.TODAYS_CLASSES))
        assertFalse(morningModel.isOver(morningModel.slots.first()))

        val noonModel = TodayModel.from(term, mondayNoon, zone)
        assertTrue(noonModel.isOver(noonModel.slots.first()))
    }
}
