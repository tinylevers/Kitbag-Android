package dev.kosuke.kitbag

import dev.kosuke.kitbag.calendar.DeadlineStore
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.CourseColor
import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.DeadlineBook
import dev.kosuke.kitbag.core.DeadlineKind
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Meeting
import dev.kosuke.kitbag.core.TimeOfDay
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.TimetableLibrary
import dev.kosuke.kitbag.core.Weekday
import dev.kosuke.kitbag.settings.ThirdPartyLicenses
import dev.kosuke.kitbag.widgets.WidgetDeadlineActions
import dev.kosuke.kitbag.widgets.WidgetSnapshotBuilder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID

class WidgetSnapshotTests {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun buildTimetableSnapshotCapturesCurrentNextTodayAndWeek() {
        val csId = UUID.randomUUID()
        val mathId = UUID.randomUUID()
        val term = Timetable(
            id = UUID.randomUUID(),
            title = "2026 Fall",
            startDate = LocalDate(2026, 9, 1),
            endDate = LocalDate(2026, 12, 20),
            courses = listOf(
                Course(
                    id = csId,
                    code = "CS101",
                    title = "Algorithms",
                    color = CourseColor.COBALT,
                    meetings = listOf(
                        Meeting(
                            id = UUID.randomUUID(),
                            days = setOf(Weekday.MONDAY, Weekday.WEDNESDAY),
                            start = TimeOfDay(9, 0),
                            end = TimeOfDay(10, 30),
                            location = "B201",
                        ),
                    ),
                ),
                Course(
                    id = mathId,
                    code = "MATH201",
                    title = "Linear Algebra",
                    color = CourseColor.SAGE,
                    meetings = listOf(
                        Meeting(
                            id = UUID.randomUUID(),
                            days = setOf(Weekday.MONDAY),
                            start = TimeOfDay(13, 0),
                            end = TimeOfDay(14, 30),
                            location = "A105",
                        ),
                    ),
                ),
            ),
        )
        val library = TimetableLibrary(timetables = listOf(term))

        // Monday 2026-11-30 09:30 UTC (CS101 is in progress)
        val duringClass = Instant.parse("2026-11-30T09:30:00Z")
        val snapInProgress = WidgetSnapshotBuilder.buildTimetable(library, duringClass, ZoneOffset.UTC)
        assertEquals("2026 Fall", snapInProgress.termTitle)
        assertTrue(snapInProgress.isCurrentInProgress)
        assertEquals("CS101", snapInProgress.currentOrNext?.code)
        assertEquals(2, snapInProgress.todaySlots.size)
        assertTrue(snapInProgress.todaySlots[0].isInProgress)
        assertFalse(snapInProgress.todaySlots[0].isOver)
        assertFalse(snapInProgress.todaySlots[1].isInProgress)

        val mondaySummary = snapInProgress.weekDays.first { it.day == Weekday.MONDAY }
        assertEquals(2, mondaySummary.slotCount)
        assertEquals("09:00", mondaySummary.firstStartText)
        assertTrue(mondaySummary.isToday)
        val wedSummary = snapInProgress.weekDays.first { it.day == Weekday.WEDNESDAY }
        assertEquals(1, wedSummary.slotCount)
        assertFalse(wedSummary.isToday)

        // Monday 2026-11-30 11:00 UTC (between classes -> MATH201 is next)
        val betweenClasses = Instant.parse("2026-11-30T11:00:00Z")
        val snapBetween = WidgetSnapshotBuilder.buildTimetable(library, betweenClasses, ZoneOffset.UTC)
        assertFalse(snapBetween.isCurrentInProgress)
        assertEquals("MATH201", snapBetween.currentOrNext?.code)
        assertTrue(snapBetween.todaySlots[0].isOver)
        assertFalse(snapBetween.todaySlots[1].isOver)

        // Sunday 2026-11-29 20:00 UTC (wraps around to Monday CS101)
        val sundayEvening = Instant.parse("2026-11-29T20:00:00Z")
        val snapSunday = WidgetSnapshotBuilder.buildTimetable(library, sundayEvening, ZoneOffset.UTC)
        assertFalse(snapSunday.isCurrentInProgress)
        assertNotNull(snapSunday.currentOrNext)
        assertEquals("CS101", snapSunday.currentOrNext?.code)
        assertTrue(snapSunday.todaySlots.isEmpty())
    }

    @Test
    fun timetableChangesWithClassBoundariesAndNamesTheDayOfALaterClass() {
        val meeting = Meeting(days = listOf(Weekday.MONDAY), start = TimeOfDay.of(9, 0), end = TimeOfDay.of(10, 0))
        val library = TimetableLibrary(
            timetables = listOf(Timetable(courses = listOf(Course(code = "ZZ 1", meetings = listOf(meeting))))),
        )
        val monday = java.time.LocalDate.of(2026, 10, 5).atStartOfDay(ZoneOffset.UTC).toInstant()
        fun at(hours: Long) = monday.plusSeconds(hours * 3600)

        assertEquals(at(9), WidgetSnapshotBuilder.nextChange(library, at(8), ZoneOffset.UTC))
        assertEquals(at(10), WidgetSnapshotBuilder.nextChange(library, at(9), ZoneOffset.UTC))
        assertEquals(at(24), WidgetSnapshotBuilder.nextChange(library, at(10), ZoneOffset.UTC))

        val before = WidgetSnapshotBuilder.buildTimetable(library, at(8), ZoneOffset.UTC, Locale.US)
        assertNull(before.currentOrNext?.dayLabel)
        val after = WidgetSnapshotBuilder.buildTimetable(library, at(11), ZoneOffset.UTC, Locale.US)
        assertEquals("Mon", after.currentOrNext?.dayLabel)
    }

    @Test
    fun buildDeadlinesSnapshotSortsUpcomingCountsOverdueAndExcludesDone() {
        val now = Instant.parse("2026-11-29T12:00:00Z")
        val overdue = Deadline(
            id = UUID.randomUUID(),
            title = "Lab 3",
            kind = DeadlineKind.ASSIGNMENT,
            date = LocalDate(2026, 11, 28),
        )
        val todayExam = Deadline(
            id = UUID.randomUUID(),
            title = "Midterm Exam",
            kind = DeadlineKind.EXAM,
            date = LocalDate(2026, 11, 29),
            time = TimeOfDay(15, 0),
        )
        val tomorrowTask = Deadline(
            id = UUID.randomUUID(),
            title = "Reading Notes",
            kind = DeadlineKind.OTHER,
            date = LocalDate(2026, 11, 30),
        )
        val finished = Deadline(
            id = UUID.randomUUID(),
            title = "Already Done",
            kind = DeadlineKind.ASSIGNMENT,
            date = LocalDate(2026, 11, 27),
            isDone = true,
        )

        val book = DeadlineBook(deadlines = listOf(tomorrowTask, finished, todayExam, overdue))
        val snapshot = WidgetSnapshotBuilder.buildDeadlines(book, now, ZoneOffset.UTC, maxItems = 5)

        assertEquals(1, snapshot.overdueCount)
        assertEquals(3, snapshot.openCount)
        assertEquals(listOf("Lab 3", "Midterm Exam", "Reading Notes"), snapshot.items.map { it.title })
        assertTrue(snapshot.items[0].isOverdue)
        assertFalse(snapshot.items[1].isOverdue)
        assertTrue(snapshot.items[1].isExam)
    }

    @Test
    fun markDeadlineDonePersistsToDiskAndInvokesCallback() {
        val file = File(tempDir.toFile(), "deadlines.json")
        val store = DeadlineStore(file)
        val target = Deadline(
            id = UUID.randomUUID(),
            title = "Submit Essay",
            kind = DeadlineKind.ASSIGNMENT,
            date = LocalDate(2026, 12, 1),
        )
        store.add(target)

        var callbacks = 0
        val changed = WidgetDeadlineActions.markDeadlineDone(
            deadlineId = target.id,
            deadlineStore = store,
            onAfterUpdate = { callbacks++ },
        )
        assertTrue(changed)
        assertEquals(1, callbacks)
        assertTrue(store.book.value.deadline(target.id)?.isDone == true)

        // Fresh store reads persisted done state from disk
        val reloaded = DeadlineStore(file)
        assertTrue(reloaded.book.value.deadline(target.id)?.isDone == true)

        // Calling again on already-done deadline is a no-op
        val second = WidgetDeadlineActions.markDeadlineDone(
            deadlineId = target.id,
            deadlineStore = reloaded,
            onAfterUpdate = { callbacks++ },
        )
        assertFalse(second)
        assertEquals(1, callbacks)
    }

    @Test
    fun thirdPartyLicensesIncludesGlance() {
        val artifacts = ThirdPartyLicenses.libraries.map { it.artifact }
        assertTrue(artifacts.any { it.contains("glance-appwidget") })
        assertTrue(artifacts.any { it.contains("glance-material3") })
    }
}
