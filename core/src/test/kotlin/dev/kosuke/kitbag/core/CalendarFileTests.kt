package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

// The files below are invented, in the shapes that Canvas, Google Calendar and Apple Calendar write.

class CalendarFileTests {
    private val chicago: ZoneId = ZoneId.of("America/Chicago")

    private fun moment(month: Int, day: Int, hour: Int = 0, minute: Int = 0, year: Int = 2026): Instant =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, chicago).toInstant()

    private val wholeSeason = InstantInterval(start = moment(1, 1), end = moment(12, 31))

    private fun ics(vararg lines: String): String =
        (listOf("BEGIN:VCALENDAR", "VERSION:2.0") + lines.toList() + listOf("END:VCALENDAR")).joinToString("\r\n") + "\r\n"

    @Nested
    inner class ICalendarReaderTests {
        @Test
        fun readsAnEventInUTC() {
            val text = ics(
                "BEGIN:VEVENT", "UID:abc-1", "DTSTART:20261022T235900Z", "DTEND:20261023T005900Z",
                "SUMMARY:Lab 5 report [QR 271]", "LOCATION:Room 3654", "END:VEVENT",
            )
            val event = ICalendar.parse(text, defaultZone = chicago).firstOrNull()
            assertNotNull(event)
            assertEquals("abc-1", event!!.id)
            assertEquals("Lab 5 report [QR 271]", event.title)
            assertEquals("Room 3654", event.location)
            assertEquals(moment(10, 22, 18, 59), event.start)
            assertEquals(moment(10, 22, 19, 59), event.end)
            assertFalse(event.isAllDay)
            assertEquals(LocalDate(2026, 10, 22), event.day(event.start, chicago))
        }

        @Test
        fun readsAllDayEventsAsADayNotAMoment() {
            val text = ics(
                "BEGIN:VEVENT", "UID:d", "DTSTART;VALUE=DATE:20261105", "DTEND;VALUE=DATE:20261106",
                "SUMMARY:Holiday", "END:VEVENT",
            )
            val event = ICalendar.parse(text).first()
            assertTrue(event.isAllDay)
            val tokyo = ZoneId.of("Asia/Tokyo")
            assertEquals(LocalDate(2026, 11, 5), event.day(event.start, chicago))
            assertEquals(LocalDate(2026, 11, 5), event.day(event.start, tokyo))
        }

        @Test
        fun readsTimesInTheirOwnZoneAndFloatingTimesInTheDefault() {
            val text = ics(
                "BEGIN:VEVENT", "UID:z", "DTSTART;TZID=America/Chicago:20261022T130000", "SUMMARY:Zoned", "END:VEVENT",
                "BEGIN:VEVENT", "UID:f", "DTSTART:20261022T130000", "SUMMARY:Floating", "END:VEVENT",
            )
            val tokyo = ZoneId.of("Asia/Tokyo")
            val events = ICalendar.parse(text, defaultZone = tokyo)
            assertEquals(moment(10, 22, 13), events[0].start)
            assertEquals("America/Chicago", events[0].timeZoneID)
            assertEquals(ZonedDateTime.of(2026, 10, 22, 13, 0, 0, 0, tokyo).toInstant(), events[1].start)
        }

        @Test
        fun unfoldsLongLinesAndUnescapesText() {
            val text = "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nUID:u\r\nDTSTART:20261022T130000Z\r\n" +
                "SUMMARY:Read chapters 1\\, 2\\; and 3\r\n" +
                "DESCRIPTION:First line\\nSecond line that is\r\n  folded here\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"
            val event = ICalendar.parse(text).first()
            assertEquals("Read chapters 1, 2; and 3", event.title)
            assertEquals("First line\nSecond line that is folded here", event.notes)
        }

        @Test
        fun readsLinesWithQuotedParametersAndLineEndsOfAnyKind() {
            val text = "BEGIN:VCALENDAR\nBEGIN:VEVENT\nUID:q\nDTSTART;TZID=\"America/Chicago\":20261022T130000\n" +
                "SUMMARY:Quoted: with colon\nEND:VEVENT\nEND:VCALENDAR\n"
            val event = ICalendar.parse(text).first()
            assertEquals("Quoted: with colon", event.title)
            assertEquals(moment(10, 22, 13), event.start)
        }

        @Test
        fun readsATaskAtItsDueMoment() {
            val text = ics(
                "BEGIN:VTODO", "UID:t", "DTSTART:20261001T000000Z", "DUE:20261030T170000Z",
                "SUMMARY:Essay", "STATUS:COMPLETED", "END:VTODO",
            )
            val task = ICalendar.parse(text).first()
            assertTrue(task.isTask)
            assertTrue(task.isCompleted)
            assertEquals(moment(10, 30, 12), task.start)
        }

        @Test
        fun readsADurationInPlaceOfAnEnd() {
            val text = ics(
                "BEGIN:VEVENT", "UID:d", "DTSTART:20261022T130000Z", "DURATION:PT1H30M",
                "SUMMARY:Meeting", "END:VEVENT",
            )
            val event = ICalendar.parse(text).first()
            assertEquals(5400L, Duration.between(event.start, event.end).seconds)
            assertEquals(93600.0, ICalendar.parseDuration("P1DT2H"))
            assertEquals(1_209_600.0, ICalendar.parseDuration("P2W"))
            assertEquals(-900.0, ICalendar.parseDuration("-PT15M"))
        }

        @Test
        fun ignoresWhatIsInsideAnAlarm() {
            val text = ics(
                "BEGIN:VEVENT", "UID:a", "DTSTART:20261022T130000Z", "SUMMARY:Real title",
                "BEGIN:VALARM", "ACTION:DISPLAY", "SUMMARY:Alarm text", "DESCRIPTION:Alarm description",
                "TRIGGER:-PT15M", "END:VALARM", "END:VEVENT",
            )
            val event = ICalendar.parse(text).first()
            assertEquals("Real title", event.title)
            assertEquals("", event.notes)
        }

        @Test
        fun skipsWhatItCannotRead() {
            val text = ics(
                "BEGIN:VEVENT", "UID:x", "SUMMARY:No start", "END:VEVENT",
                "not a content line",
                "BEGIN:VEVENT", "DTSTART:garbage", "END:VEVENT",
            )
            assertTrue(ICalendar.parse(text).isEmpty())
            assertTrue(ICalendar.parse("").isEmpty())
        }
    }

    @Nested
    inner class RecurrenceTests {
        private fun days(event: CalendarEvent): List<Int> =
            event.occurrences(wholeSeason, chicago).map { it.start.atZone(chicago).dayOfMonth }

        @Test
        fun includesAnAllDayEventThatIsUnderWay() {
            val text = ics(
                "BEGIN:VEVENT", "UID:trip", "SUMMARY:Trip", "DTSTART;VALUE=DATE:20261019",
                "DTEND;VALUE=DATE:20261023", "END:VEVENT",
            )
            val event = ICalendar.parse(text, defaultZone = chicago).first()
            val during = InstantInterval(start = moment(10, 21, 9), end = moment(10, 30))
            assertEquals(1, event.occurrences(during, chicago).size)
            val after = InstantInterval(start = moment(10, 24), end = moment(10, 30))
            assertTrue(event.occurrences(after, chicago).isEmpty())
        }

        @Test
        fun expandsAWeeklyRuleWithDaysUntilAndAnException() {
            val text = ics(
                "BEGIN:VEVENT", "UID:w", "SUMMARY:Class", "DTSTART;TZID=America/Chicago:20261019T140000",
                "RRULE:FREQ=WEEKLY;BYDAY=MO,WE,FR;UNTIL=20261030T235959Z",
                "EXDATE;TZID=America/Chicago:20261021T140000", "END:VEVENT",
            )
            val event = ICalendar.parse(text, defaultZone = chicago).first()
            assertEquals(listOf(19, 23, 26, 28, 30), days(event))
        }

        @Test
        fun keepsTheWallClockAcrossADaylightSavingChange() {
            val text = ics(
                "BEGIN:VEVENT", "UID:w", "SUMMARY:Class", "DTSTART;TZID=America/Chicago:20261026T140000",
                "RRULE:FREQ=WEEKLY;COUNT=3", "END:VEVENT",
            )
            val event = ICalendar.parse(text, defaultZone = chicago).first()
            val starts = event.occurrences(wholeSeason, chicago).map { it.start }
            assertEquals(listOf(moment(10, 26, 14), moment(11, 2, 14), moment(11, 9, 14)), starts)
        }

        @Test
        fun countsOccurrencesAndStepsByInterval() {
            val daily = ICalendar.parse(
                ics("BEGIN:VEVENT", "UID:d", "SUMMARY:x", "DTSTART:20261019T140000Z", "RRULE:FREQ=DAILY;COUNT=3", "END:VEVENT"),
            ).first()
            assertEquals(3, daily.occurrences(wholeSeason, chicago).size)
            val biweekly = ICalendar.parse(
                ics(
                    "BEGIN:VEVENT", "UID:b", "SUMMARY:x", "DTSTART;TZID=America/Chicago:20261019T140000",
                    "RRULE:FREQ=WEEKLY;INTERVAL=2;COUNT=3", "END:VEVENT",
                ),
                defaultZone = chicago,
            ).first()
            assertEquals(listOf(19, 2, 16), days(biweekly))
        }

        @Test
        fun expandsMonthlyAndYearlyRules() {
            val monthly = ICalendar.parse(
                ics(
                    "BEGIN:VEVENT", "UID:m", "SUMMARY:x", "DTSTART;TZID=America/Chicago:20261015T090000",
                    "RRULE:FREQ=MONTHLY;COUNT=3", "END:VEVENT",
                ),
                defaultZone = chicago,
            ).first()
            assertEquals(listOf(15, 15, 15), days(monthly))
            val yearly = ICalendar.parse(
                ics("BEGIN:VEVENT", "UID:y", "SUMMARY:x", "DTSTART;VALUE=DATE:20261105", "RRULE:FREQ=YEARLY", "END:VEVENT"),
                defaultZone = chicago,
            ).first()
            val window = InstantInterval(start = moment(1, 1), end = moment(12, 31, year = 2029))
            assertEquals(4, yearly.occurrences(window, chicago).size)
        }

        @Test
        fun onlyReturnsWhatFallsInTheWindow() {
            val text = ics(
                "BEGIN:VEVENT", "UID:d", "SUMMARY:x", "DTSTART;TZID=America/Chicago:20261019T140000",
                "RRULE:FREQ=DAILY", "END:VEVENT",
            )
            val event = ICalendar.parse(text, defaultZone = chicago).first()
            val week = InstantInterval(start = moment(10, 25), end = moment(10, 31))
            assertEquals(6, event.occurrences(week, chicago).size)
            val single = ICalendar.parse(ics("BEGIN:VEVENT", "UID:s", "SUMMARY:x", "DTSTART:20261201T140000Z", "END:VEVENT")).first()
            assertTrue(single.occurrences(week, chicago).isEmpty())
        }

        @Test
        fun treatsARuleItDoesNotUnderstandAsASingleEvent() {
            val text = ics(
                "BEGIN:VEVENT", "UID:x", "SUMMARY:x", "DTSTART;TZID=America/Chicago:20261019T140000",
                "RRULE:FREQ=MONTHLY;BYDAY=1MO", "END:VEVENT",
            )
            val event = ICalendar.parse(text, defaultZone = chicago).first()
            assertNull(event.recurrence)
            assertEquals(listOf(19), days(event))
        }
    }

    @Nested
    inner class ICSWriterTests {
        private val course = Course(code = "Q R 271", title = "Sample Laboratory")

        private fun sample(): List<Deadline> = listOf(
            Deadline(
                title = "Lab 5 report, part A; draft",
                kind = DeadlineKind.ASSIGNMENT,
                courseID = course.id,
                date = LocalDate(2026, 10, 22),
                time = TimeOfDay.of(14, 30),
                note = "Bring the data.\nUse tables.",
                alerts = listOf(DeadlineAlert.days(1), DeadlineAlert.hours(1)),
            ),
            Deadline(
                title = "Midterm",
                kind = DeadlineKind.EXAM,
                date = LocalDate(2026, 10, 27),
                isDone = true,
                alerts = emptyList(),
            ),
        )

        @Test
        fun writesEventsThatReadBackTheSame() {
            val text = ICSWriter.deadlines(sample(), courseCode = { course.code }, zone = chicago, now = moment(10, 1))
            val events = ICalendar.parse(text, defaultZone = chicago)
            assertEquals(2, events.size)
            assertEquals("Lab 5 report, part A; draft", events[0].title)
            assertEquals(moment(10, 22, 14, 30), events[0].start)
            assertEquals("Q R 271\nBring the data.\nUse tables.", events[0].notes)
            assertEquals("assignment", events[0].kitbagKind)
            assertEquals("Q R 271", events[0].kitbagCourse)
            assertTrue(events[1].isAllDay)
            assertTrue(events[1].kitbagDone)
            assertEquals("exam", events[1].kitbagKind)
        }

        @Test
        fun comesBackAsTheSameDeadlinesThroughTheImport() {
            val text = ICSWriter.deadlines(sample(), courseCode = { course.code }, zone = chicago, now = moment(10, 1))
            val events = ICalendar.parse(text, defaultZone = chicago)
            val back = DeadlineImport.deadlines(events = events, courses = listOf(course), zone = chicago, window = wholeSeason)
            assertEquals(2, back.size)
            assertEquals(LocalDate(2026, 10, 22), back[0].date)
            assertEquals(TimeOfDay.of(14, 30), back[0].time)
            assertEquals(course.id, back[0].courseID)
            assertEquals(DeadlineKind.ASSIGNMENT, back[0].kind)
            assertEquals(DeadlineKind.EXAM, back[1].kind)
            assertTrue(back[1].isDone)
            assertNull(back[1].time)
        }

        @Test
        fun addsAnAlarmForEachAlertAndLeavesThemOutWhenDone() {
            val text = ICSWriter.deadlines(sample(), courseCode = { null }, zone = chicago, now = moment(10, 1))
            assertEquals(3, text.split("BEGIN:VALARM").size)
            assertTrue(text.contains("TRIGGER;VALUE=DATE-TIME:20261021T193000Z"))
            assertTrue(text.contains("TRIGGER;VALUE=DATE-TIME:20261022T183000Z"))
            val done = sample().mapIndexed { i, d -> if (i == 0) d.copy(isDone = true) else d }
            val quiet = ICSWriter.deadlines(done, courseCode = { null }, zone = chicago, now = moment(10, 1))
            assertFalse(quiet.contains("BEGIN:VALARM"))
        }

        @Test
        fun timesAlertsForAllDayDeadlinesAtTheChosenTime() {
            val essay = Deadline(title = "Essay", date = LocalDate(2026, 10, 22), alerts = listOf(DeadlineAlert.days(1)))
            val text = ICSWriter.deadlines(
                listOf(essay),
                courseCode = { null },
                zone = chicago,
                now = moment(10, 1),
                allDayTime = TimeOfDay.of(18, 0),
            )
            assertTrue(text.contains("TRIGGER;VALUE=DATE-TIME:20261021T230000Z"))
        }

        @Test
        fun stopsTheClassesOfATermWithoutAnEndDateAfterSixteenWeeks() {
            val meeting = Meeting(
                days = listOf(Weekday.MONDAY, Weekday.WEDNESDAY),
                start = TimeOfDay.of(9, 0),
                end = TimeOfDay.of(10, 0),
            )
            val term = Timetable(
                startDate = LocalDate(2026, 9, 2),
                courses = listOf(Course(code = "Z Z 376", meetings = listOf(meeting))),
            )
            val text = ICSWriter.classes(term = term, zone = chicago, now = moment(9, 1))
            assertTrue(text.contains("RRULE:FREQ=WEEKLY;BYDAY=MO,WE;COUNT=32"))
        }

        @Test
        fun foldsLongLinesWithoutBreakingText() {
            val long = "日本語のとても長い課題名 ".repeat(12)
            val text = ICSWriter.deadlines(
                listOf(Deadline(title = long, date = LocalDate(2026, 10, 22))),
                courseCode = { null },
                zone = chicago,
            )
            for (line in text.split("\r\n")) {
                assertTrue(line.toByteArray(Charsets.UTF_8).size <= 75)
            }
            assertTrue(text.endsWith("\r\n"))
            val event = ICalendar.parse(text, defaultZone = chicago).first()
            assertEquals(long.trim(), event.title)
        }

        @Test
        fun writesTheClassesOfATermAsWeeklyEvents() {
            val term = Timetable(
                startDate = LocalDate(2026, 9, 2),
                endDate = LocalDate(2026, 12, 9),
                courses = listOf(
                    Course(
                        code = "Z Z 376",
                        title = "Sample Lecture",
                        meetings = listOf(
                            Meeting(
                                kind = "LEC", section = "001", days = listOf(Weekday.MONDAY, Weekday.WEDNESDAY, Weekday.FRIDAY),
                                start = TimeOfDay.of(8, 50), end = TimeOfDay.of(9, 40), location = "1800 Hall", instructor = "A. Prof",
                            ),
                        ),
                    ),
                ),
            )
            val text = ICSWriter.classes(term = term, zone = chicago, now = moment(9, 1))
            val event = ICalendar.parse(text, defaultZone = chicago).first()
            assertEquals("Z Z 376 · LEC 001", event.title)
            assertEquals("1800 Hall", event.location)
            assertEquals(listOf(Weekday.MONDAY, Weekday.WEDNESDAY, Weekday.FRIDAY), event.recurrence?.days)
            assertEquals(moment(9, 2, 8, 50), event.start)
            val starts = event.occurrences(wholeSeason, chicago).map { it.start }
            assertEquals(moment(9, 2, 8, 50), starts.first())
            assertEquals(moment(12, 9, 8, 50), starts.last())
            var expected = 0
            var day = LocalDate(2026, 9, 2)
            while (day <= LocalDate(2026, 12, 9)) {
                if (day.weekday() in listOf(Weekday.MONDAY, Weekday.WEDNESDAY, Weekday.FRIDAY)) expected += 1
                day = day.addingDays(1)
            }
            assertEquals(expected, starts.size)
        }
    }

    @Nested
    inner class DeadlineImportTests {
        @Test
        fun guessesTheKindFromTheTitle() {
            assertEquals(DeadlineKind.EXAM, DeadlineImport.guessKind("Midterm Exam 1"))
            assertEquals(DeadlineKind.EXAM, DeadlineImport.guessKind("FINAL"))
            assertEquals(DeadlineKind.QUIZ, DeadlineImport.guessKind("Quiz 3: circuits"))
            assertEquals(DeadlineKind.PROJECT, DeadlineImport.guessKind("Group project demo"))
            assertEquals(DeadlineKind.ASSIGNMENT, DeadlineImport.guessKind("Problem set 4"))
            assertEquals(DeadlineKind.EXAM, DeadlineImport.guessKind("中間試験"))
        }

        @Test
        fun matchesTheCourseByItsCodeIgnoringSpaces() {
            val courses = listOf(Course(code = "Q R 352"), Course(code = "Q R 271"), Course(code = "A 1"), Course(code = "A 12"))
            assertEquals("Q R 271", DeadlineImport.matchCourse("Lab report [QR 271 LAB 001 FA26]", courses)?.code)
            assertEquals("A 12", DeadlineImport.matchCourse("Read for a 12 class", courses)?.code)
            assertNull(DeadlineImport.matchCourse("Dentist", courses))
        }

        @Test
        fun importsEachOccurrenceOfARepeatingEventOnce() {
            val text = ics(
                "BEGIN:VEVENT", "UID:hw", "SUMMARY:Weekly quiz", "DTSTART;VALUE=DATE:20261023",
                "RRULE:FREQ=WEEKLY;COUNT=3", "END:VEVENT",
            )
            val events = ICalendar.parse(text, defaultZone = chicago)
            val deadlines = DeadlineImport.deadlines(events = events, courses = emptyList(), zone = chicago, window = wholeSeason)
            assertEquals(
                listOf(LocalDate(2026, 10, 23), LocalDate(2026, 10, 30), LocalDate(2026, 11, 6)),
                deadlines.map { it.date },
            )
            assertEquals(3, deadlines.mapNotNull { it.sourceUID }.toSet().size)
            assertTrue(deadlines.all { it.kind == DeadlineKind.QUIZ && it.time == null })
        }

        @Test
        fun givesNewDeadlinesTheAlertsOfTheirKind() {
            val text = ics(
                "BEGIN:VEVENT", "UID:u1", "SUMMARY:Midterm exam", "DTSTART;VALUE=DATE:20261030", "END:VEVENT",
                "BEGIN:VEVENT", "UID:u2", "SUMMARY:Essay", "DTSTART:20261030T150000Z", "END:VEVENT",
            )
            val events = ICalendar.parse(text, defaultZone = chicago)
            val result = DeadlineImport.deadlines(
                events = events,
                courses = emptyList(),
                zone = chicago,
                window = wholeSeason,
                defaultAlerts = { kind ->
                    if (kind == DeadlineKind.EXAM) listOf(DeadlineAlert.weeks(1), DeadlineAlert.hours(2))
                    else listOf(DeadlineAlert.hours(3))
                },
            )
            val exam = result.first { it.title == "Midterm exam" }
            val essay = result.first { it.title == "Essay" }
            assertEquals(listOf(7 * 1440, 0), exam.alerts.map { it.leadMinutes })
            assertEquals(listOf(180), essay.alerts.map { it.leadMinutes })
        }

        @Test
        fun keepsWhatThePersonChangedWhenImportingAgain() {
            val text = ics(
                "BEGIN:VEVENT", "UID:u1", "SUMMARY:Essay", "DTSTART;VALUE=DATE:20261030",
                "DESCRIPTION:New text", "END:VEVENT",
            )
            val events = ICalendar.parse(text, defaultZone = chicago)
            val course = Course(code = "X 1")
            val earlier = Deadline(
                title = "Essay",
                courseID = course.id,
                date = LocalDate(2026, 10, 29),
                isDone = true,
                note = "old",
                alerts = emptyList(),
                sourceUID = "u1",
            )
            val result = DeadlineImport.deadlines(
                events = events,
                courses = emptyList(),
                existing = listOf(earlier),
                zone = chicago,
                window = wholeSeason,
            )
            assertEquals(1, result.size)
            assertEquals(earlier.id, result[0].id)
            assertTrue(result[0].isDone)
            assertEquals(course.id, result[0].courseID)
            assertTrue(result[0].alerts.isEmpty())
            assertEquals(LocalDate(2026, 10, 30), result[0].date)
            assertEquals("New text", result[0].note)
        }
    }
}
