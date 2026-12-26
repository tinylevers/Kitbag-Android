package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId

class SharedBugTests {
    private val losAngeles = ZoneId.of("America/Los_Angeles")

    @Test
    fun savingAFormDoesNotUndoALaterDone() {
        val opened = Deadline(title = "Essay", date = LocalDate(2027, 1, 12))
        val done = opened.copy(isDone = true)

        assertTrue(opened.copy(title = "Essay draft").savingOver(done, opened).isDone)
        // What the form itself changed wins.
        val reopened = done.copy(isDone = false)
        assertFalse(reopened.savingOver(done, done).isDone)
    }

    @Test
    fun anAllDayEventOfSeveralDaysIsListedOnEachOfThem() {
        val fair = CalendarEvent(
            id = "fair",
            title = "Career fair",
            start = Instant.parse("2027-01-12T00:00:00Z"),
            end = Instant.parse("2027-01-15T00:00:00Z"),
            isAllDay = true,
        )

        for (day in listOf(12, 13, 14)) {
            val date = LocalDate(2027, 1, day)
            assertEquals(1, fair.occurrences(date, date, losAngeles).size, "January $day")
        }
        for (day in listOf(11, 15)) {
            val date = LocalDate(2027, 1, day)
            assertEquals(0, fair.occurrences(date, date, losAngeles).size, "January $day")
        }
    }

    @Test
    fun aRepeatingAllDayEventUnderWayIsListed() {
        val retreat = CalendarEvent(
            id = "retreat",
            title = "Retreat",
            start = Instant.parse("2027-01-08T00:00:00Z"),
            end = Instant.parse("2027-01-11T00:00:00Z"),
            isAllDay = true,
            recurrence = Recurrence(frequency = Recurrence.Frequency.WEEKLY),
        )
        val sundayOfTheSecondWeek = LocalDate(2027, 1, 17)

        assertEquals(1, retreat.occurrences(sundayOfTheSecondWeek, sundayOfTheSecondWeek, losAngeles).size)
    }
}
