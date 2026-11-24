package dev.kosuke.kitbag.core

import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

// The fixtures are invented courses; a real timetable is personal data and never goes into the repository.

class TimetableTests {
    private val zone: ZoneId = ZoneId.of("America/Chicago")

    /** A date in the fixture time zone. 2026-10-19 is a Monday. */
    private fun instant(day: Int, hour: Int, minute: Int = 0): Instant =
        ZonedDateTime.of(2026, 10, day, hour, minute, 0, 0, zone).toInstant()

    private fun time(hour: Int, minute: Int = 0): TimeOfDay = TimeOfDay.of(hour, minute)

    private val alpha = Course(
        code = "A 100",
        title = "Alpha",
        color = CourseColor.LAVENDER,
        meetings = listOf(
            Meeting(
                kind = "LEC",
                section = "001",
                days = listOf(Weekday.MONDAY, Weekday.WEDNESDAY, Weekday.FRIDAY),
                start = time(9),
                end = time(9, 50),
                location = "Hall 1",
                instructor = "Prof A",
            ),
        ),
    )

    private val beta = Course(
        code = "B 200",
        title = "Beta",
        color = CourseColor.MINT,
        meetings = listOf(
            Meeting(
                kind = "LEC",
                section = "001",
                days = listOf(Weekday.TUESDAY, Weekday.THURSDAY),
                start = time(13),
                end = time(14, 15),
            ),
            Meeting(
                kind = "LAB",
                section = "301",
                days = listOf(Weekday.WEDNESDAY),
                start = time(15, 30),
                end = time(17, 30),
            ),
        ),
    )

    private val gamma = Course(
        code = "C 300",
        title = "Gamma",
        color = CourseColor.ROSE,
        meetings = listOf(
            Meeting(
                kind = "LEC",
                section = "002",
                days = listOf(Weekday.MONDAY),
                start = time(13, 20),
                end = time(14, 10),
            ),
        ),
    )

    private val timetable = Timetable(title = "Test term", courses = listOf(beta, gamma, alpha))

    @Nested
    inner class TimeOfDayTests {
        @Test
        fun readsTwentyFourHourText() {
            assertEquals(530, TimeOfDay.parse("8:50")?.minutes)
            assertEquals(800, TimeOfDay.parse("13:20")?.minutes)
            assertEquals(1440, TimeOfDay.parse("24:00")?.minutes)
            assertEquals(485, TimeOfDay.parse("08:05")?.minutes)
        }

        @Test
        fun rejectsWhatIsNotATime() {
            for (text in listOf("", "8", "8:5", "8:60", "25:00", "24:01", "a:bc", "8:50:00", "-1:00")) {
                assertNull(TimeOfDay.parse(text), text)
            }
        }

        @Test
        fun writesBothClockStyles() {
            assertEquals("13:20", time(13, 20).text)
            assertEquals("1:20", time(13, 20).twelveHourText)
            assertEquals("12:05", time(0, 5).twelveHourText)
            assertEquals("12:00", time(12).twelveHourText)
            assertEquals("8:50", time(8, 50).twelveHourText)
        }

        @Test
        fun isWrittenAsText() {
            val serializer = MapSerializer(String.serializer(), TimeOfDay.serializer())
            val encoded = Json.encodeToString(serializer, mapOf("at" to time(13, 20)))
            assertEquals("""{"at":"13:20"}""", encoded)
            assertEquals(time(13, 20), Json.decodeFromString(serializer, encoded)["at"])
        }

        @Test
        fun clampsToTheDay() {
            assertEquals(0, TimeOfDay.ofMinutes(-5).minutes)
            assertEquals(1440, TimeOfDay.ofMinutes(5000).minutes)
        }
    }

    @Nested
    inner class WeekdayTests {
        @Test
        fun followsTheCalendar() {
            assertEquals(Weekday.MONDAY, Weekday.from(instant(19, 12), zone))
            assertEquals(Weekday.FRIDAY, Weekday.from(instant(23, 12), zone))
            assertEquals(Weekday.SATURDAY, Weekday.from(instant(24, 12), zone))
            assertEquals(Weekday.SUNDAY, Weekday.from(instant(25, 12), zone))
        }

        @Test
        fun indexesCalendarSymbols() {
            assertEquals(1, Weekday.MONDAY.calendarSymbolIndex)
            assertEquals(6, Weekday.SATURDAY.calendarSymbolIndex)
            assertEquals(0, Weekday.SUNDAY.calendarSymbolIndex)
        }

        @Test
        fun decodesBothNamesAndNumbersAndEncodesName() {
            assertEquals(""""monday"""", Json.encodeToString(Weekday.serializer(), Weekday.MONDAY))
            assertEquals(Weekday.WEDNESDAY, Json.decodeFromString(Weekday.serializer(), """"Wednesday""""))
            assertEquals(Weekday.SUNDAY, Json.decodeFromString(Weekday.serializer(), "7"))
            assertThrows(SerializationException::class.java) {
                Json.decodeFromString(Weekday.serializer(), "8")
            }
            assertThrows(SerializationException::class.java) {
                Json.decodeFromString(Weekday.serializer(), """"funday"""")
            }
        }
    }

    @Nested
    inner class LocalDateAndMonthGridTests {
        @Test
        fun parsesAndValidatesIsoDates() {
            val parsed = LocalDate.parse("2026-10-22")
            assertEquals(LocalDate(2026, 10, 22), parsed)
            assertEquals("2026-10-22", parsed?.text)
            assertEquals(LocalDate(2024, 2, 29), LocalDate.parse("2024-02-29"))
            for (bad in listOf("", "2026-2-2", "2026-02-29", "2026-02-30", "2026-13-01", "2026/10/22")) {
                assertNull(LocalDate.parse(bad), bad)
            }
        }

        @Test
        fun supportsDayArithmeticAndJsonRoundTrip() {
            val d1 = LocalDate(2026, 10, 19)
            assertEquals(Weekday.MONDAY, d1.weekday())
            assertEquals(LocalDate(2026, 10, 26), d1.addingDays(7))
            assertEquals(7, LocalDate(2026, 10, 26).daysSince(d1))
            assertEquals(-7, d1.daysSince(LocalDate(2026, 10, 26)))
            val encoded = Json.encodeToString(LocalDate.serializer(), d1)
            assertEquals(""""2026-10-19"""", encoded)
            assertEquals(d1, Json.decodeFromString(LocalDate.serializer(), encoded))
        }

        @Test
        fun buildsMonthGridWithLeadingAndTrailingDays() {
            // October 2026 starts on Thursday (10-01) and has 31 days (Saturday 10-31).
            val sundayGrid = MonthGrid.containing(LocalDate(2026, 10, 15), firstWeekday = Weekday.SUNDAY)
            assertEquals(LocalDate(2026, 10, 1), sundayGrid.month)
            assertEquals(5, sundayGrid.weeks.size)
            assertTrue(sundayGrid.weeks.all { it.size == 7 })
            assertEquals(LocalDate(2026, 9, 27), sundayGrid.weeks.first().first())
            assertEquals(LocalDate(2026, 10, 31), sundayGrid.weeks.last().last())
            assertTrue(sundayGrid.contains(LocalDate(2026, 10, 1)))
            assertFalse(sundayGrid.contains(LocalDate(2026, 9, 27)))
            assertEquals(
                listOf(
                    Weekday.SUNDAY, Weekday.MONDAY, Weekday.TUESDAY, Weekday.WEDNESDAY,
                    Weekday.THURSDAY, Weekday.FRIDAY, Weekday.SATURDAY,
                ),
                MonthGrid.columnOrder(Weekday.SUNDAY),
            )
            assertEquals(
                listOf(
                    Weekday.MONDAY, Weekday.TUESDAY, Weekday.WEDNESDAY, Weekday.THURSDAY,
                    Weekday.FRIDAY, Weekday.SATURDAY, Weekday.SUNDAY,
                ),
                MonthGrid.columnOrder(Weekday.MONDAY),
            )
            val shiftedNext = sundayGrid.shifted(months = 3, firstWeekday = Weekday.SUNDAY)
            assertEquals(LocalDate(2027, 1, 1), shiftedNext.month)
            val shiftedPrev = sundayGrid.shifted(months = -10, firstWeekday = Weekday.SUNDAY)
            assertEquals(LocalDate(2025, 12, 1), shiftedPrev.month)
        }
    }

    @Nested
    inner class TimetableBehaviorTests {
        @Test
        fun listsADaysClassesEarliestFirst() {
            val monday = timetable.slots(on = Weekday.MONDAY)
            assertEquals(listOf("A 100", "C 300"), monday.map { it.course.code })
            assertEquals(listOf("LEC 001", "LAB 301"), timetable.slots(on = Weekday.WEDNESDAY).map { it.meeting.label })
            assertTrue(timetable.slots(on = Weekday.SATURDAY).isEmpty())
        }

        @Test
        fun findsTheClassInProgress() {
            val found = timetable.upcoming(after = instant(19, 9, 30), zone = zone)
            assertNotNull(found)
            assertEquals("A 100", found!!.slot.course.code)
            assertTrue(found.isInProgress(at = instant(19, 9, 30)))
            assertEquals(instant(19, 9), found.start)
            assertEquals(instant(19, 9, 50), found.end)
        }

        @Test
        fun findsTheNextClassLaterTheSameDay() {
            val before = timetable.upcoming(after = instant(19, 8), zone = zone)
            assertNotNull(before)
            assertEquals("A 100", before!!.slot.course.code)
            assertFalse(before.isInProgress(at = instant(19, 8)))

            val between = timetable.upcoming(after = instant(19, 10), zone = zone)
            assertNotNull(between)
            assertEquals("C 300", between!!.slot.course.code)
            assertEquals(instant(19, 13, 20), between.start)
        }

        @Test
        fun movesOnToTheNextDayWithAClass() {
            val tuesday = timetable.upcoming(after = instant(19, 15), zone = zone)
            assertNotNull(tuesday)
            assertEquals("B 200", tuesday!!.slot.course.code)
            assertEquals(instant(20, 13), tuesday.start)
        }

        @Test
        fun skipsTheWeekend() {
            val afterFriday = timetable.upcoming(after = instant(23, 10), zone = zone)
            assertNotNull(afterFriday)
            assertEquals("A 100", afterFriday!!.slot.course.code)
            assertEquals(instant(26, 9), afterFriday.start)

            val sunday = timetable.upcoming(after = instant(25, 12), zone = zone)
            assertNotNull(sunday)
            assertEquals(instant(26, 9), sunday!!.start)
        }

        @Test
        fun countsAClassUntilItEnds() {
            val justBefore = timetable.upcoming(after = instant(19, 9, 49), zone = zone)
            assertNotNull(justBefore)
            assertEquals("A 100", justBefore!!.slot.course.code)
            val atEnd = timetable.upcoming(after = instant(19, 9, 50), zone = zone)
            assertNotNull(atEnd)
            assertEquals("C 300", atEnd!!.slot.course.code)
        }

        @Test
        fun hasNothingToFindInAnEmptyTimetable() {
            assertNull(Timetable().upcoming(after = instant(19, 9), zone = zone))
        }

        @Test
        fun drawsEightToFiveByDefaultAndWidensForOddClasses() {
            assertEquals(8..17, Timetable().hourRange)
            assertEquals(8..17, timetable.hourRange)

            fun makeTimetable(meeting: Meeting): Timetable =
                Timetable(courses = listOf(Course(code = "X 1", meetings = listOf(meeting))))

            val early = Meeting(kind = "LEC", section = "1", days = listOf(Weekday.MONDAY), start = time(7, 30), end = time(8, 20))
            val evening = Meeting(kind = "LEC", section = "1", days = listOf(Weekday.MONDAY), start = time(18), end = time(20, 30))
            val endsOnTheHour = Meeting(kind = "LEC", section = "1", days = listOf(Weekday.MONDAY), start = time(16), end = time(18))
            assertEquals(7..17, makeTimetable(early).hourRange)
            assertEquals(8..20, makeTimetable(evening).hourRange)
            assertEquals(8..17, makeTimetable(endsOnTheHour).hourRange)
        }

        @Test
        fun showsTheWeekendOnlyWhenUsed() {
            assertEquals(Weekday.schoolWeek, timetable.visibleDays)
            val saturday = Timetable(
                courses = listOf(
                    Course(
                        code = "S 1",
                        meetings = listOf(
                            Meeting(kind = "LEC", section = "1", days = listOf(Weekday.SATURDAY), start = time(9), end = time(10)),
                        ),
                    ),
                ),
            )
            assertEquals(Weekday.SATURDAY, saturday.visibleDays.last())
            assertEquals(6, saturday.visibleDays.size)
            val sunday = Timetable(
                courses = listOf(
                    Course(
                        code = "S 1",
                        meetings = listOf(
                            Meeting(kind = "LEC", section = "1", days = listOf(Weekday.SUNDAY), start = time(9), end = time(10)),
                        ),
                    ),
                ),
            )
            assertEquals(7, sunday.visibleDays.size)
        }

        @Test
        fun summarisesSectionsOnceEach() {
            assertEquals("LEC 001 + LAB 301", beta.sectionsSummary)
            val repeated = Course(
                code = "R 1",
                meetings = listOf(
                    Meeting(kind = "LEC", section = "001", days = listOf(Weekday.MONDAY), start = time(9), end = time(10)),
                    Meeting(kind = "LEC", section = "001", days = listOf(Weekday.FRIDAY), start = time(9), end = time(10)),
                ),
            )
            assertEquals("LEC 001", repeated.sectionsSummary)
        }

        @Test
        fun sortsAndDeduplicatesDays() {
            val meeting = Meeting(
                kind = "LEC",
                section = "1",
                days = listOf(Weekday.FRIDAY, Weekday.MONDAY, Weekday.FRIDAY),
                start = time(9),
                end = time(10),
            )
            assertEquals(listOf(Weekday.MONDAY, Weekday.FRIDAY), meeting.days)
        }
    }

    @Nested
    inner class TimetableFileTests {
        @Test
        fun roundTrips() {
            val data = timetable.fileData()
            assertEquals(timetable, Timetable.fromFileData(data))
        }

        @Test
        fun writesTheSameBytesEachTime() {
            assertArrayEquals(timetable.fileData(), timetable.fileData())
        }

        @Test
        fun recordsTheFileVersion() {
            val text = timetable.fileData().decodeToString()
            assertTrue(text.contains(""""version": 2""") || text.contains(""""version" : 2"""))
        }

        @Test
        fun readsAHandWrittenFile() {
            val json = """
                {
                  "title": "My term",
                  "courses": [
                    {
                      "code": "X 101",
                      "title": "Intro",
                      "color": "sky",
                      "meetings": [
                        { "kind": "LEC", "section": "001", "days": ["monday", "wednesday"], "start": "9:00", "end": "9:50" }
                      ]
                    },
                    { "code": "Y 202" }
                  ]
                }
            """.trimIndent()
            val table = Timetable.fromFileData(json.toByteArray(Charsets.UTF_8))
            assertEquals("My term", table.title)
            assertEquals(2, table.courses.size)
            assertEquals(listOf(Weekday.MONDAY, Weekday.WEDNESDAY), table.courses[0].meetings[0].days)
            assertEquals("", table.courses[0].meetings[0].location)
            assertTrue(table.courses[1].meetings.isEmpty())
            assertNotEquals(table.courses[0].id, table.courses[1].id)
        }

        @Test
        fun rejectsABadTime() {
            val json = """{"courses":[{"code":"X","meetings":[{"days":["monday"],"start":"9am","end":"10:00"}]}]}"""
            assertThrows(SerializationException::class.java) {
                Timetable.fromFileData(json.toByteArray(Charsets.UTF_8))
            }
        }
    }
}
