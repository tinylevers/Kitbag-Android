package dev.kosuke.kitbag.core

import kotlinx.serialization.SerializationException
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

// The fixtures are invented; real deadlines are personal data and never go into the repository.

class DeadlineTests {
    private val zone: ZoneId = ZoneId.of("America/Chicago")

    private fun day(day: Int, month: Int = 10): LocalDate = LocalDate(2026, month, day)

    private fun moment(day: Int, hour: Int, minute: Int = 0): Instant =
        ZonedDateTime.of(2026, 10, day, hour, minute, 0, 0, zone).toInstant()

    @Nested
    inner class LocalDateExtraTests {
        @Test
        fun readsAndWritesISOText() {
            assertEquals(day(22), LocalDate.parse("2026-10-22"))
            assertEquals("2026-10-05", day(5).text)
        }

        @Test
        fun rejectsWhatIsNotADay() {
            for (text in listOf("", "2026-10", "2026-13-01", "2026-02-30", "26-10-22", "2026-1-5", "2026/10/22", "x")) {
                assertNull(LocalDate.parse(text), text)
            }
            assertNotNull(LocalDate.parse("2028-02-29"))
            assertNull(LocalDate.parse("2026-02-29"))
        }

        @Test
        fun followsTheTimeZone() {
            // 03:00 UTC on the 19th is still the evening of the 18th in Chicago.
            val late = Instant.ofEpochSecond(1_792_378_800L) // 2026-10-19T03:00:00Z
            assertEquals(day(18), LocalDate.from(late, zone))
        }

        @Test
        fun doesDayArithmeticAndOrdering() {
            assertEquals(day(2, month = 11), day(30).addingDays(3))
            assertEquals(LocalDate(2026, 9, 30), day(1).addingDays(-1))
            assertEquals(3, day(22).daysSince(day(19)))
            assertEquals(-3, day(19).daysSince(day(22)))
            assertEquals(Weekday.MONDAY, day(19).weekday())
            assertTrue(day(5) < day(6))
            assertTrue(day(31) < day(1, month = 11))
        }
    }

    @Nested
    inner class MonthGridExtraTests {
        @Test
        fun fillsWholeWeeksStartingOnTheFirstWeekday() {
            val monday = MonthGrid.containing(day(18), firstWeekday = Weekday.MONDAY)
            assertEquals(5, monday.weeks.size)
            assertEquals(LocalDate(2026, 9, 28), monday.weeks[0].first())
            assertEquals(day(1), monday.weeks[0][3])
            assertEquals(day(1, month = 11), monday.weeks.last().last())
            assertTrue(monday.weeks.all { it.size == 7 })

            val sunday = MonthGrid.containing(day(18), firstWeekday = Weekday.SUNDAY)
            assertEquals(LocalDate(2026, 9, 27), sunday.weeks[0].first())
            assertEquals(day(1), sunday.weeks[0][4])
        }

        @Test
        fun needsSixRowsWhenTheMonthSpansSix() {
            // August 2026 starts on a Saturday and has 31 days: with Sunday first it needs six rows.
            assertEquals(6, MonthGrid.containing(day(10, month = 8), firstWeekday = Weekday.SUNDAY).weeks.size)
        }

        @Test
        fun movesBetweenMonthsAndOrdersColumns() {
            val grid = MonthGrid.containing(day(18), firstWeekday = Weekday.MONDAY)
            assertEquals(day(1, month = 11), grid.shifted(1, Weekday.MONDAY).month)
            assertEquals(LocalDate(2025, 12, 1), grid.shifted(-10, Weekday.MONDAY).month)
            assertEquals(LocalDate(2027, 1, 1), grid.shifted(3, Weekday.MONDAY).month)
            assertEquals(grid, grid.shifted(0, Weekday.MONDAY))
            assertEquals(Weekday.MONDAY, MonthGrid.columnOrder(Weekday.MONDAY).first())
            assertEquals(Weekday.SUNDAY, MonthGrid.columnOrder(Weekday.MONDAY).last())
        }
    }

    @Nested
    inner class DeadlineBehaviorTests {
        @Test
        fun isDueAtItsTimeOrTheEndOfItsDay() {
            val timed = Deadline(title = "Lab report", date = day(22), time = TimeOfDay.of(14, 30))
            assertEquals(moment(22, 14, 30), timed.dueInstant(zone))
            val allDay = Deadline(title = "Essay", date = day(22))
            assertEquals(moment(22, 23, 59), allDay.dueInstant(zone))
        }

        @Test
        fun isOverdueOnlyWhenNotDone() {
            val item = Deadline(title = "Essay", date = day(22))
            assertFalse(item.isOverdue(at = moment(22, 23, 0), zone = zone))
            assertTrue(item.isOverdue(at = moment(23, 0, 1), zone = zone))
            assertFalse(item.copy(isDone = true).isOverdue(at = moment(23, 0, 1), zone = zone))
        }

        @Test
        fun remindsBeforeATimedDeadline() {
            val item = Deadline(
                title = "x",
                date = day(22),
                time = TimeOfDay.of(14, 30),
                alerts = listOf(
                    DeadlineAlert.minutes(0),
                    DeadlineAlert.minutes(15),
                    DeadlineAlert.hours(1),
                    DeadlineAlert.days(1),
                    DeadlineAlert.weeks(1),
                ),
            )
            val fires = item.alertDates(zone = zone).map { it.fire }
            assertEquals(
                listOf(moment(15, 14, 30), moment(21, 14, 30), moment(22, 13, 30), moment(22, 14, 15), moment(22, 14, 30)),
                fires,
            )
        }

        @Test
        fun remindsAtTheUsualTimeForADeadlineWithoutATime() {
            val item = Deadline(
                title = "x",
                date = day(22),
                alerts = listOf(DeadlineAlert.days(0), DeadlineAlert.days(1), DeadlineAlert.days(2), DeadlineAlert.weeks(1)),
            )
            assertEquals(
                listOf(moment(15, 9), moment(20, 9), moment(21, 9), moment(22, 9)),
                item.alertDates(zone = zone).map { it.fire },
            )
            val evening = Deadline(
                title = "x",
                date = day(22),
                alerts = listOf(DeadlineAlert.days(1), DeadlineAlert.days(1, at = TimeOfDay.of(18, 30))),
            )
            assertEquals(
                listOf(moment(21, 8, 15), moment(21, 18, 30)),
                evening.alertDates(defaultTime = TimeOfDay.of(8, 15), zone = zone).map { it.fire },
            )
        }

        @Test
        fun hasNoDatesWithoutAlerts() {
            assertTrue(Deadline(title = "x", date = day(22), alerts = emptyList()).alertDates(zone = zone).isEmpty())
        }

        @Test
        fun keepsTheWallClockAcrossADaylightSavingChange() {
            // Clocks go back on 2026-11-01 in the US. A reminder the day before a 9:00 deadline is still at 9:00.
            val item = Deadline(
                title = "x",
                date = LocalDate(2026, 11, 2),
                time = TimeOfDay.of(9, 0),
                alerts = listOf(DeadlineAlert.days(1)),
            )
            val expected = ZonedDateTime.of(2026, 11, 1, 9, 0, 0, 0, zone).toInstant()
            assertEquals(listOf(expected), item.alertDates(zone = zone).map { it.fire })
            val allDay = Deadline(
                title = "x",
                date = LocalDate(2026, 11, 1),
                alerts = listOf(DeadlineAlert.days(0)),
            )
            assertEquals(listOf(expected), allDay.alertDates(zone = zone).map { it.fire })
        }

        @Test
        fun newDeadlinesStartWithTheAlertsOfTheirKind() {
            assertEquals(listOf(7 * 1440, 1440, 60), Deadline(title = "x", kind = DeadlineKind.EXAM, date = day(22)).alerts.map { it.leadMinutes })
            assertEquals(listOf(1440), Deadline(title = "x", kind = DeadlineKind.OTHER, date = day(22)).alerts.map { it.leadMinutes })
            assertTrue(Deadline(title = "x", date = day(22), alerts = emptyList()).alerts.isEmpty())
        }
    }

    @Nested
    inner class DeadlineAlertTests {
        @Test
        fun putsAlertsInTheOrderTheyFireWithoutRepeats() {
            val list = DeadlineAlert.normalized(
                listOf(
                    DeadlineAlert.hours(1),
                    DeadlineAlert.days(1),
                    DeadlineAlert.minutes(60),
                    DeadlineAlert.weeks(1),
                    DeadlineAlert.days(1),
                ),
                hasTime = true,
            )
            assertEquals(listOf(7 * 1440, 1440, 60), list.map { it.leadMinutes })
        }

        @Test
        fun turnsSmallUnitsIntoTheDayForADeadlineWithoutATime() {
            val list = DeadlineAlert.normalized(
                listOf(DeadlineAlert.hours(2), DeadlineAlert.minutes(30), DeadlineAlert.days(1)),
                hasTime = false,
            )
            assertEquals(listOf(1440, 0), list.map { it.leadMinutes })
            assertTrue(list.all { it.unit.isWholeDays })
        }

        @Test
        fun keepsTheTimeOfDayOnlyWhereItMeansSomething() {
            val evening = TimeOfDay.of(18, 0)
            val withTime = DeadlineAlert.normalized(listOf(DeadlineAlert.days(1, at = evening)), hasTime = true)
            assertNull(withTime[0].timeOfDay)
            val allDay = DeadlineAlert.normalized(listOf(DeadlineAlert.days(1, at = evening), DeadlineAlert.days(1)), hasTime = false)
            assertEquals(2, allDay.size)
            assertEquals(listOf(null, 18), allDay.map { it.timeOfDay?.hour })
        }

        @Test
        fun keepsEverythingForTheAlertsAKindStartsWith() {
            val evening = TimeOfDay.of(18, 0)
            val list = DeadlineAlert.normalized(
                listOf(DeadlineAlert.hours(2), DeadlineAlert.days(1, at = evening), DeadlineAlert.hours(2)),
                hasTime = null,
            )
            assertEquals(listOf(1440, 120), list.map { it.leadMinutes })
            assertEquals(evening, list[0].timeOfDay)
            assertEquals(DeadlineAlert.Unit.HOURS, list[1].unit)
        }

        @Test
        fun readsTheChoiceOfAnEarlierVersion() {
            val json = """
                { "deadlines": [
                  { "title": "A", "date": "2026-10-22" },
                  { "title": "B", "date": "2026-10-22", "reminder": "twoDaysBefore" },
                  { "title": "C", "date": "2026-10-22", "reminder": "none" },
                  { "title": "D", "date": "2026-10-22", "reminder": "hourBefore", "alerts": [ { "amount": 3, "unit": "days" } ] }
                ] }
            """.trimIndent()
            val loaded = DeadlineBook.fromFileData(json.toByteArray(Charsets.UTF_8)).deadlines
            assertEquals(listOf(1440), loaded[0].alerts.map { it.leadMinutes })
            assertEquals(listOf(2880), loaded[1].alerts.map { it.leadMinutes })
            assertTrue(loaded[2].alerts.isEmpty())
            assertEquals(listOf(4320), loaded[3].alerts.map { it.leadMinutes })
        }

        @Test
        fun writesAlertsAndNotTheOldChoice() {
            val item = Deadline(
                title = "x",
                date = day(22),
                alerts = listOf(DeadlineAlert.hours(2), DeadlineAlert.days(1, at = TimeOfDay.of(18, 0))),
            )
            val text = DeadlineBook(listOf(item)).fileData().decodeToString()
            assertTrue(text.contains(""""alerts""""))
            assertFalse(text.contains(""""reminder""""))
            val back = DeadlineBook.fromFileData(text.toByteArray(Charsets.UTF_8))
            assertEquals(listOf(item), back.deadlines)
        }

        @Test
        fun refusesNegativeAmounts() {
            assertEquals(0, DeadlineAlert(amount = -5, unit = DeadlineAlert.Unit.MINUTES).amount)
        }
    }

    @Nested
    inner class DeadlineBookTests {
        private val book = DeadlineBook(
            deadlines = listOf(
                Deadline(title = "Old", date = day(15)),
                Deadline(title = "Soon, timed", date = day(20), time = TimeOfDay.of(10, 0)),
                Deadline(title = "Soon, all day", date = day(20)),
                Deadline(title = "Next week", date = day(27)),
                Deadline(title = "Far", date = day(30, month = 11)),
                Deadline(title = "Handed in", date = day(20), isDone = true),
            ),
        )
        private val now = moment(19, 12)

        @Test
        fun listsADaysDeadlinesEarliestFirst() {
            assertEquals(
                listOf("Soon, timed", "Handed in", "Soon, all day"),
                book.on(day(20), zone).map { it.title },
            )
        }

        @Test
        fun separatesUpcomingFromOverdueAndDone() {
            assertEquals(
                listOf("Soon, timed", "Soon, all day", "Next week", "Far"),
                book.upcoming(after = now, zone = zone).map { it.title },
            )
            assertEquals(listOf("Old"), book.overdue(at = now, zone = zone).map { it.title })
            assertEquals(listOf("Handed in"), book.done(zone = zone).map { it.title })
        }

        @Test
        fun groupsByHowSoon() {
            val groups = book.grouped(now = now, zone = zone)
            assertEquals(
                listOf(DeadlineBucket.OVERDUE, DeadlineBucket.TOMORROW, DeadlineBucket.THIS_WEEK, DeadlineBucket.LATER),
                groups.map { it.bucket },
            )
            assertEquals(listOf("Soon, timed", "Soon, all day"), groups[1].deadlines.map { it.title })
            assertEquals(listOf("Next week"), groups[2].deadlines.map { it.title })

            val tomorrow = DeadlineBook(listOf(Deadline(title = "t", date = day(20))))
            assertEquals(DeadlineBucket.TOMORROW, tomorrow.grouped(now, zone).first().bucket)
            val today = DeadlineBook(listOf(Deadline(title = "t", date = day(19))))
            assertEquals(DeadlineBucket.TODAY, today.grouped(now, zone).first().bucket)
        }

        @Test
        fun marksDaysForTheMonthPage() {
            assertEquals(listOf(DeadlineKind.ASSIGNMENT, DeadlineKind.ASSIGNMENT), book.openKinds(day(20)))
            assertTrue(book.hasDeadlines(day(20)))
            assertFalse(book.hasDeadlines(day(21)))
        }

        @Test
        fun addsReplacesAndRemoves() {
            var copy = book
            val first = copy.deadlines[0]
            copy = copy.upserted(first.copy(title = "Renamed"))
            assertEquals(book.deadlines.size, copy.deadlines.size)
            assertEquals("Renamed", copy.deadlines[0].title)
            copy = copy.upserted(Deadline(title = "New", date = day(25)))
            assertEquals(book.deadlines.size + 1, copy.deadlines.size)
            copy = copy.removed(first.id)
            assertEquals(book.deadlines.size, copy.deadlines.size)
        }

        @Test
        fun roundTripsThroughAFile() {
            val data = book.fileData()
            assertEquals(book, DeadlineBook.fromFileData(data))
            assertArrayEquals(book.fileData(), book.fileData())
        }

        @Test
        fun readsAHandWrittenFile() {
            val json = """
                { "deadlines": [ { "title": "Essay", "date": "2026-10-22" }, { "title": "Exam", "kind": "exam", "date": "2026-12-10", "time": "13:00", "reminder": "twoDaysBefore" } ] }
            """.trimIndent()
            val loaded = DeadlineBook.fromFileData(json.toByteArray(Charsets.UTF_8))
            assertEquals(2, loaded.deadlines.size)
            assertEquals(DeadlineKind.ASSIGNMENT, loaded.deadlines[0].kind)
            assertEquals(listOf(1440), loaded.deadlines[0].alerts.map { it.leadMinutes })
            assertFalse(loaded.deadlines[0].isDone)
            assertEquals(TimeOfDay.of(13, 0), loaded.deadlines[1].time)
            assertEquals(listOf(2880), loaded.deadlines[1].alerts.map { it.leadMinutes })
        }

        @Test
        fun rejectsABadDay() {
            val json = """{"deadlines":[{"title":"x","date":"22/10/2026"}]}"""
            assertThrows(SerializationException::class.java) {
                DeadlineBook.fromFileData(json.toByteArray(Charsets.UTF_8))
            }
        }
    }
}
