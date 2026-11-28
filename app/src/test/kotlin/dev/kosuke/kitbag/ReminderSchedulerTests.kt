package dev.kosuke.kitbag

import dev.kosuke.kitbag.calendar.DeadlineAction
import dev.kosuke.kitbag.calendar.DeadlineStore
import dev.kosuke.kitbag.calendar.PendingReminder
import dev.kosuke.kitbag.calendar.ReminderAlarmBackend
import dev.kosuke.kitbag.calendar.ReminderScheduler
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.DeadlineAlert
import dev.kosuke.kitbag.core.DeadlineKind
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Meeting
import dev.kosuke.kitbag.core.NotificationPreferences
import dev.kosuke.kitbag.core.Season
import dev.kosuke.kitbag.core.TimeOfDay
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.TimetableLibrary
import dev.kosuke.kitbag.core.Weekday
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset

private class FakeReminderAlarmBackend(var allowed: Boolean = true) : ReminderAlarmBackend {
    val scheduled = LinkedHashMap<String, PendingReminder>()
    val cancelled = ArrayList<String>()

    override fun canPostNotifications(): Boolean = allowed

    override fun schedule(reminder: PendingReminder) {
        scheduled[reminder.id] = reminder
    }

    override fun cancel(reminderId: String) {
        scheduled.remove(reminderId)
        cancelled.add(reminderId)
    }
}

class ReminderSchedulerTests {

    @Test
    fun syncSchedulesDeadlinesAndClassesWithinLimitsAndCancelsStale(@TempDir tempDir: Path) {
        val now = Instant.parse("2026-10-19T08:00:00Z") // Monday
        val backend = FakeReminderAlarmBackend()
        val scheduler = ReminderScheduler(
            dataDir = tempDir.toFile(),
            backend = backend,
            nowProvider = { now },
            zoneProvider = { ZoneOffset.UTC },
        )

        val course = Course(
            code = "CS 101",
            title = "Algorithms",
            meetings = listOf(
                Meeting(
                    days = listOf(Weekday.MONDAY, Weekday.WEDNESDAY),
                    start = TimeOfDay.of(10, 0),
                    end = TimeOfDay.of(11, 0),
                    location = "Hall 101",
                ),
            ),
        )
        val term = Timetable(
            year = 2026,
            season = Season.FALL,
            title = "2026 Fall",
            startDate = LocalDate(2026, 9, 1),
            endDate = LocalDate(2026, 12, 15),
            courses = listOf(course),
        )
        val library = TimetableLibrary(timetables = listOf(term), preferredID = term.id)

        val dOpen = Deadline(
            title = "HW 2",
            kind = DeadlineKind.ASSIGNMENT,
            courseID = course.id,
            date = LocalDate(2026, 10, 21),
            time = TimeOfDay.of(18, 0),
            alerts = listOf(DeadlineAlert.hours(2), DeadlineAlert.days(1)),
        )
        val dDone = Deadline(
            title = "HW 1",
            kind = DeadlineKind.ASSIGNMENT,
            date = LocalDate(2026, 10, 21),
            isDone = true,
        )
        val deadlineStore = DeadlineStore(dataDir = tempDir.toFile())
        deadlineStore.upsert(dOpen)
        deadlineStore.upsert(dDone)

        val prefs = NotificationPreferences(
            deadlinesEnabled = true,
            classesEnabled = true,
            classLeadMinutes = 15,
        )

        scheduler.sync(
            deadlines = deadlineStore.book.value,
            library = library,
            preferences = prefs,
            courseCode = { if (it == course.id) course.code else null },
        )

        val summary = scheduler.pendingSummary()
        assertTrue(summary.any { it.kind == PendingReminder.Kind.DEADLINE && it.title == "HW 2" })
        assertTrue(summary.any { it.kind == PendingReminder.Kind.CLASS_START && it.title.contains("CS 101") })
        assertFalse(summary.any { it.title == "HW 1" })
        assertTrue(summary.size <= ReminderScheduler.OWN_LIMIT)

        // Marking deadline done and disabling class reminders cancels everything cleanly
        deadlineStore.setDone(dOpen.id, true)
        scheduler.sync(
            deadlines = deadlineStore.book.value,
            library = library,
            preferences = prefs.copy(classesEnabled = false),
            courseCode = { null },
        )
        assertTrue(scheduler.pendingSummary().isEmpty())
        assertTrue(backend.scheduled.isEmpty())
    }

    @Test
    fun handleActionSupportsSnooze10mSnooze1hTomorrowAndDone(@TempDir tempDir: Path) {
        val now = Instant.parse("2026-10-19T14:00:00Z")
        val backend = FakeReminderAlarmBackend()
        val dataDir = tempDir.toFile()
        val deadlineStore = DeadlineStore(dataDir = dataDir)
        val scheduler = ReminderScheduler(
            dataDir = dataDir,
            backend = backend,
            nowProvider = { now },
            zoneProvider = { ZoneOffset.UTC },
        )
        val d = Deadline(
            title = "Lab Report",
            kind = DeadlineKind.ASSIGNMENT,
            date = LocalDate(2026, 10, 22),
            time = TimeOfDay.of(17, 0),
            alerts = listOf(DeadlineAlert.hours(1)),
        )
        deadlineStore.upsert(d)
        val prefs = NotificationPreferences(deadlinesEnabled = true)
        val emptyLib = TimetableLibrary()

        scheduler.sync(deadlineStore.book.value, emptyLib, prefs, courseCode = { null })
        assertEquals(1, scheduler.pendingSummary().size)

        // Snooze 10 minutes
        scheduler.handleAction(
            action = DeadlineAction.SNOOZE_10M,
            deadlineId = d.id,
            title = d.title,
            subtitle = "Assignment",
            body = "Due Oct 22",
            morning = TimeOfDay.of(9, 0),
            deadlineStore = deadlineStore,
            library = emptyLib,
            preferences = prefs,
            courseCode = { null },
        )
        val snoozeId = ReminderScheduler.snoozeId(d.id)
        assertEquals(now.plusSeconds(600).toEpochMilli(), backend.scheduled[snoozeId]?.fireEpochMillis)

        // Snooze 1 hour replaces earlier snooze
        scheduler.handleAction(
            action = DeadlineAction.SNOOZE_1H,
            deadlineId = d.id,
            title = d.title,
            subtitle = "Assignment",
            body = "Due Oct 22",
            morning = TimeOfDay.of(9, 0),
            deadlineStore = deadlineStore,
            library = emptyLib,
            preferences = prefs,
            courseCode = { null },
        )
        assertEquals(now.plusSeconds(3_600).toEpochMilli(), backend.scheduled[snoozeId]?.fireEpochMillis)

        // Remind tomorrow at 09:00 UTC -> 2026-10-20T09:00:00Z
        scheduler.handleAction(
            action = DeadlineAction.REMIND_TOMORROW,
            deadlineId = d.id,
            title = d.title,
            subtitle = "Assignment",
            body = "Due Oct 22",
            morning = TimeOfDay.of(9, 0),
            deadlineStore = deadlineStore,
            library = emptyLib,
            preferences = prefs,
            courseCode = { null },
        )
        assertEquals(
            Instant.parse("2026-10-20T09:00:00Z").toEpochMilli(),
            backend.scheduled[snoozeId]?.fireEpochMillis,
        )

        // Done marks deadline done and cancels both original and snoozed reminders
        scheduler.handleAction(
            action = DeadlineAction.DONE,
            deadlineId = d.id,
            title = d.title,
            subtitle = "Assignment",
            body = "Due Oct 22",
            morning = TimeOfDay.of(9, 0),
            deadlineStore = deadlineStore,
            library = emptyLib,
            preferences = prefs,
            courseCode = { null },
        )
        assertTrue(deadlineStore.book.value.deadlines.first().isDone)
        assertTrue(scheduler.pendingSummary().isEmpty())
        assertTrue(backend.scheduled.isEmpty())
    }
}
