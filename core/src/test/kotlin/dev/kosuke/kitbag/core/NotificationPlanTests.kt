package dev.kosuke.kitbag.core

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

class NotificationPlanTests {
    private val chicago: ZoneId = ZoneId.of("America/Chicago")

    private fun date(day: Int, hour: Int, minute: Int = 0): Instant =
        ZonedDateTime.of(2026, 10, day, hour, minute, 0, 0, chicago).toInstant()

    private fun deadline(
        title: String,
        day: Int,
        hour: Int = 12,
        kind: DeadlineKind = DeadlineKind.ASSIGNMENT,
        done: Boolean = false,
    ): Deadline = Deadline(
        title = title,
        kind = kind,
        date = LocalDate(2026, 10, day),
        time = TimeOfDay.of(hour, 0),
        isDone = done,
        alerts = listOf(DeadlineAlert.hours(1)),
    )

    @Nested
    inner class NotificationPreferencesTests {
        @Test
        fun startsConservative() {
            val preferences = NotificationPreferences()
            assertTrue(preferences.deadlinesEnabled)
            assertFalse(preferences.classesEnabled)
            assertFalse(preferences.quietHoursEnabled)
            assertTrue(preferences.signatureEnabled)
            assertEquals(10, preferences.classLeadMinutes)
        }

        @Test
        fun fillsInWhatAnOlderValueLacks() {
            val preferences = Json.decodeFromString(
                NotificationPreferences.serializer(),
                """{"classesEnabled":true}""",
            )
            assertTrue(preferences.classesEnabled)
            assertTrue(preferences.deadlinesEnabled)
            assertEquals(DeadlineKind.entries.size, preferences.deadlineKinds.size)
        }

        @Test
        fun roundTrips() {
            val preferences = NotificationPreferences(
                classesEnabled = true,
                classLeadMinutes = 30,
                mutedCourseIDs = setOf(UUID.randomUUID()),
                deadlineKinds = setOf(DeadlineKind.EXAM, DeadlineKind.QUIZ),
                quietHoursEnabled = true,
            )
            val encoded = Json.encodeToString(NotificationPreferences.serializer(), preferences)
            assertEquals(preferences, Json.decodeFromString(NotificationPreferences.serializer(), encoded))
        }

        @Test
        fun givesEachKindItsOwnDefaultAlerts() {
            var preferences = NotificationPreferences()
            assertEquals(listOf(7 * 1440, 1440, 60), preferences.alerts(DeadlineKind.EXAM).map { it.leadMinutes })
            assertFalse(preferences.hasCustomAlerts(DeadlineKind.EXAM))
            preferences = preferences.withAlerts(listOf(DeadlineAlert.hours(2)), DeadlineKind.EXAM)
            preferences = preferences.withAlerts(emptyList(), DeadlineKind.QUIZ)
            assertEquals(listOf(120), preferences.alerts(DeadlineKind.EXAM).map { it.leadMinutes })
            assertTrue(preferences.alerts(DeadlineKind.QUIZ).isEmpty())
            assertEquals(2, preferences.alerts(DeadlineKind.PROJECT).size)
            assertTrue(preferences.hasCustomAlerts(DeadlineKind.QUIZ))
            val encoded = Json.encodeToString(NotificationPreferences.serializer(), preferences)
            assertEquals(preferences, Json.decodeFromString(NotificationPreferences.serializer(), encoded))
        }

        @Test
        fun readsAFileFromBeforeTheNewChoices() {
            val old = """{"deadlinesEnabled":true,"quietHoursEnabled":true,"quietStart":"22:00","quietEnd":"07:00"}"""
            val preferences = Json.decodeFromString(NotificationPreferences.serializer(), old)
            assertEquals(TimeOfDay.of(9, 0), preferences.allDayTime)
            assertEquals(0, preferences.followUpDays)
            assertTrue(preferences.defaultAlerts.isEmpty())
            val clamped = Json.decodeFromString(NotificationPreferences.serializer(), """{"followUpDays":40}""")
            assertEquals(NotificationPreferences.MAX_FOLLOW_UPS, clamped.followUpDays)
        }

        @Test
        fun holdsBackAReminderInQuietHours() {
            val quiet = NotificationPreferences(quietHoursEnabled = true) // 22:00 to 07:00
            val due = date(25, 12)
            assertEquals(date(25, 7), quiet.adjusted(date(24, 23), notAfter = due, zone = chicago))
            assertEquals(date(25, 7), quiet.adjusted(date(25, 3), notAfter = due, zone = chicago))
            assertEquals(date(24, 21, 59), quiet.adjusted(date(24, 21, 59), notAfter = due, zone = chicago))
            assertEquals(date(25, 7), quiet.adjusted(date(25, 7), notAfter = due, zone = chicago))
            // When the thing is due before the quiet hours end, the reminder stays where it was.
            assertEquals(date(25, 3), quiet.adjusted(date(25, 3), notAfter = date(25, 6), zone = chicago))
            val off = quiet.copy(quietHoursEnabled = false)
            assertEquals(date(24, 23), off.adjusted(date(24, 23), notAfter = due, zone = chicago))
        }

        @Test
        fun quietHoursThatDoNotCrossMidnight() {
            val preferences = NotificationPreferences(
                quietHoursEnabled = true,
                quietStart = TimeOfDay.of(13, 0),
                quietEnd = TimeOfDay.of(15, 0),
            )
            assertEquals(date(24, 15), preferences.adjusted(date(24, 14), notAfter = date(26, 0), zone = chicago))
            assertEquals(date(24, 12), preferences.adjusted(date(24, 12), notAfter = date(26, 0), zone = chicago))
        }
    }

    @Nested
    inner class NotificationPlannerTests {
        private fun multi(
            alerts: List<DeadlineAlert>,
            day: Int = 22,
            hour: Int? = 12,
            done: Boolean = false,
        ): Deadline = Deadline(
            title = "multi",
            date = LocalDate(2026, 10, day),
            time = hour?.let { TimeOfDay.of(it, 0) },
            isDone = done,
            alerts = alerts,
        )

        @Test
        fun planDeadlineRemindersByThePreferences() {
            val book = DeadlineBook(
                listOf(
                    deadline("quiz", day = 20, kind = DeadlineKind.QUIZ),
                    deadline("exam", day = 21, kind = DeadlineKind.EXAM),
                    deadline("done", day = 22, done = true),
                    deadline("past", day = 10),
                    deadline("hw", day = 23),
                ),
            )
            val now = date(18, 12)
            val all = NotificationPlanner.deadlineReminders(book, NotificationPreferences(), now, chicago, limit = 10)
            assertEquals(listOf("quiz", "exam", "hw"), all.map { it.deadline.title })

            val examsOnly = NotificationPreferences(deadlineKinds = setOf(DeadlineKind.EXAM))
            assertEquals(
                listOf("exam"),
                NotificationPlanner.deadlineReminders(book, examsOnly, now, chicago, limit = 10).map { it.deadline.title },
            )

            val off = NotificationPreferences(deadlinesEnabled = false)
            assertTrue(NotificationPlanner.deadlineReminders(book, off, now, chicago, limit = 10).isEmpty())
            assertEquals(2, NotificationPlanner.deadlineReminders(book, NotificationPreferences(), now, chicago, limit = 2).size)
        }

        @Test
        fun makesOneReminderForEachAlert() {
            val item = multi(listOf(DeadlineAlert.days(1), DeadlineAlert.hours(1), DeadlineAlert.minutes(0)))
            val plan = NotificationPlanner.deadlineReminders(DeadlineBook(listOf(item)), NotificationPreferences(), date(18, 12), chicago, limit = 10)
            assertEquals(listOf(date(21, 12), date(22, 11), date(22, 12)), plan.map { it.fireDate })
            assertEquals(3, plan.map { it.id }.toSet().size)
            assertTrue(plan.all { it.id.startsWith(DeadlineReminder.idPrefix(item.id)) })
            assertTrue(plan.all { it.deadline == item })

            val later = NotificationPlanner.deadlineReminders(DeadlineBook(listOf(item)), NotificationPreferences(), date(21, 13), chicago, limit = 10)
            assertEquals(listOf(date(22, 11), date(22, 12)), later.map { it.fireDate })
        }

        @Test
        fun idsStayTheSameWhenPlannedAgain() {
            val book = DeadlineBook(listOf(multi(listOf(DeadlineAlert.days(1), DeadlineAlert.hours(1)))))
            fun ids(): List<String> =
                NotificationPlanner.deadlineReminders(book, NotificationPreferences(), date(18, 12), chicago, limit = 10).map { it.id }
            assertEquals(ids(), ids())
        }

        @Test
        fun staysSilentWithoutAlertsAndAfterBeingDone() {
            val preferences = NotificationPreferences(followUpDays = 2)
            val book = DeadlineBook(listOf(multi(emptyList()), multi(listOf(DeadlineAlert.days(1)), done = true)))
            assertTrue(NotificationPlanner.deadlineReminders(book, preferences, date(18, 12), chicago, limit = 10).isEmpty())
        }

        @Test
        fun collapsesAlertsThatWouldComeAtTheSameMinute() {
            val book = DeadlineBook(listOf(multi(listOf(DeadlineAlert.hours(1), DeadlineAlert.minutes(60)))))
            assertEquals(1, NotificationPlanner.deadlineReminders(book, NotificationPreferences(), date(18, 12), chicago, limit = 10).size)

            val quiet = NotificationPreferences(quietHoursEnabled = true)
            val crowded = DeadlineBook(listOf(multi(listOf(DeadlineAlert.days(1), DeadlineAlert.hours(13), DeadlineAlert.hours(5)))))
            val plan = NotificationPlanner.deadlineReminders(crowded, quiet, date(18, 12), chicago, limit = 10)
            assertEquals(listOf(date(21, 12), date(22, 7)), plan.map { it.fireDate })
        }

        @Test
        fun followsUpOnTheMorningsAfterADeadlineThatIsNotDone() {
            val preferences = NotificationPreferences(followUpDays = 2)
            val item = multi(listOf(DeadlineAlert.hours(1)))
            val plan = NotificationPlanner.deadlineReminders(DeadlineBook(listOf(item)), preferences, date(18, 12), chicago, limit = 10)
            assertEquals(listOf(date(22, 11), date(23, 9), date(24, 9)), plan.map { it.fireDate })
            assertEquals(
                listOf(
                    DeadlineReminder.Kind.Alert(item.alerts[0]),
                    DeadlineReminder.Kind.FollowUp(1),
                    DeadlineReminder.Kind.FollowUp(2),
                ),
                plan.map { it.kind },
            )
            assertEquals(3, plan.map { it.id }.toSet().size)
            val earlyPrefs = preferences.copy(allDayTime = TimeOfDay.of(8, 30))
            val early = NotificationPlanner.deadlineReminders(DeadlineBook(listOf(item)), earlyPrefs, date(18, 12), chicago, limit = 10)
            assertEquals(listOf(date(22, 11), date(23, 8, 30), date(24, 8, 30)), early.map { it.fireDate })
        }

        @Test
        fun plansTheMorningTimeForADeadlineWithoutATime() {
            val preferences = NotificationPreferences(allDayTime = TimeOfDay.of(7, 45))
            val book = DeadlineBook(listOf(multi(listOf(DeadlineAlert.days(1), DeadlineAlert.days(0, at = TimeOfDay.of(20, 0))), hour = null)))
            val plan = NotificationPlanner.deadlineReminders(book, preferences, date(18, 12), chicago, limit = 10)
            assertEquals(listOf(date(21, 7, 45), date(22, 20)), plan.map { it.fireDate })
        }

        @Test
        fun keepsTheSoonestWhenThereAreMoreThanFit() {
            val book = DeadlineBook(
                listOf(
                    multi(listOf(DeadlineAlert.days(1), DeadlineAlert.hours(1)), day = 22),
                    multi(listOf(DeadlineAlert.hours(1)), day = 20),
                    multi(listOf(DeadlineAlert.days(1)), day = 25),
                ),
            )
            val plan = NotificationPlanner.deadlineReminders(book, NotificationPreferences(), date(18, 12), chicago, limit = 3)
            assertEquals(listOf(date(20, 11), date(21, 12), date(22, 11)), plan.map { it.fireDate })
        }

        private fun library(): Triple<TimetableLibrary, Course, Course> {
            val lecture = Course(
                code = "AA 100",
                title = "Lecture",
                meetings = listOf(
                    Meeting(
                        kind = "LEC", section = "001", days = listOf(Weekday.MONDAY, Weekday.WEDNESDAY),
                        start = TimeOfDay.of(8, 50), end = TimeOfDay.of(9, 40), location = "Hall 1",
                    ),
                ),
            )
            val lab = Course(
                code = "BB 200",
                meetings = listOf(
                    Meeting(
                        kind = "LAB", section = "002", days = listOf(Weekday.MONDAY),
                        start = TimeOfDay.of(13, 20), end = TimeOfDay.of(15, 15), location = "Lab 2",
                    ),
                ),
            )
            val term = Timetable(
                title = "T",
                startDate = LocalDate(2026, 9, 1),
                endDate = LocalDate(2026, 12, 15),
                courses = listOf(lecture, lab),
            )
            return Triple(TimetableLibrary(listOf(term)), lecture, lab)
        }

        @Test
        fun plansClassRemindersAheadOfTime() {
            val (library, _, _) = library()
            assertTrue(
                NotificationPlanner.classReminders(library, NotificationPreferences(), date(18, 12), chicago, horizonDays = 7, limit = 50).isEmpty(),
            )
            val preferences = NotificationPreferences(classesEnabled = true, classLeadMinutes = 10)
            val plan = NotificationPlanner.classReminders(library, preferences, date(18, 12), chicago, horizonDays = 7, limit = 50)
            assertEquals(listOf("AA 100", "BB 200", "AA 100"), plan.map { it.code })
            assertEquals(date(19, 8, 40), plan[0].fireDate)
            assertEquals(date(19, 8, 50), plan[0].start)
            assertEquals("Hall 1", plan[0].location)
            assertEquals(3, plan.map { it.id }.toSet().size)
        }

        @Test
        fun skipsMutedCoursesPastClassesAndDaysOutsideTheTerm() {
            val (library, lecture, _) = library()
            val mutedPrefs = NotificationPreferences(classesEnabled = true, mutedCourseIDs = setOf(lecture.id))
            val muted = NotificationPlanner.classReminders(library, mutedPrefs, date(18, 12), chicago, horizonDays = 7, limit = 50)
            assertEquals(listOf("BB 200"), muted.map { it.code })

            val enabledPrefs = NotificationPreferences(classesEnabled = true)
            val late = NotificationPlanner.classReminders(library, enabledPrefs, date(19, 8, 45), chicago, horizonDays = 1, limit = 50)
            assertEquals(listOf("BB 200"), late.map { it.code })

            val after = NotificationPlanner.classReminders(
                library, enabledPrefs, date(18, 12).plusSeconds(60L * 86400L), chicago, horizonDays = 7, limit = 50,
            )
            assertTrue(after.isEmpty())
            assertEquals(2, NotificationPlanner.classReminders(library, enabledPrefs, date(18, 12), chicago, horizonDays = 7, limit = 2).size)
        }
    }
}
