package dev.kosuke.kitbag.home

import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.Forecast
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Note
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.TimetableLibrary
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Snapshot of Today home agenda data derived from active term, classes, deadlines, notes, and weather.
 */
data class TodayModel(
    val now: Instant,
    val zone: ZoneId,
    val today: LocalDate,
    val activeTerm: Timetable?,
    val slots: List<Timetable.Slot>,
    val nextClass: Timetable.Upcoming?,
    val dueSoon: List<Deadline> = emptyList(),
    val overdueCount: Int = 0,
    val pinnedNotes: List<Note> = emptyList(),
    val forecast: Forecast? = null,
) {
    val weekNumber: Int?
        get() = activeTerm?.weekNumber(today)

    val totalWeeks: Int?
        get() = activeTerm?.totalWeeks()

    fun hasContent(section: TodaySection): Boolean = when (section) {
        TodaySection.WEATHER -> forecast != null
        TodaySection.NEXT_CLASS -> nextClass != null || (activeTerm != null && activeTerm.courses.any { it.meetings.isNotEmpty() })
        TodaySection.TODAYS_CLASSES -> slots.isNotEmpty()
        TodaySection.DUE_SOON -> dueSoon.isNotEmpty() || overdueCount > 0
        TodaySection.PINNED_NOTES -> pinnedNotes.isNotEmpty()
    }

    fun isInProgress(slot: Timetable.Slot): Boolean {
        val start = instantFor(slot.meeting.start)
        val end = instantFor(slot.meeting.end)
        return !now.isBefore(start) && now.isBefore(end)
    }

    fun isOver(slot: Timetable.Slot): Boolean {
        val end = instantFor(slot.meeting.end)
        return !now.isBefore(end)
    }

    private fun instantFor(time: dev.kosuke.kitbag.core.TimeOfDay): Instant =
        if (time.minutes >= 1440) {
            today.addingDays(1).atStartOfDay(zone)
        } else {
            ZonedDateTime.of(
                today.toJavaLocalDate(),
                LocalTime.of(time.hour, time.minute),
                zone,
            ).toInstant()
        }

    companion object {
        fun from(
            timetable: Timetable?,
            now: Instant = Instant.now(),
            zone: ZoneId = ZoneId.systemDefault(),
            deadlines: List<Deadline> = emptyList(),
            notes: List<Note> = emptyList(),
            forecast: Forecast? = null,
        ): TodayModel {
            val today = LocalDate.from(now, zone)
            val slots = timetable?.slots(on = today) ?: emptyList()
            val nextClass = timetable?.upcoming(after = now, zone = zone, days = 7)
                ?: timetable?.upcoming(after = now, zone = zone, days = 14)
            return TodayModel(
                now = now,
                zone = zone,
                today = today,
                activeTerm = timetable,
                slots = slots,
                nextClass = nextClass,
                dueSoon = deadlines.filter { !it.isDone && !it.isOverdue(now, zone) },
                overdueCount = deadlines.count { it.isOverdue(now, zone) },
                pinnedNotes = notes.filter { it.isPinned },
                forecast = forecast,
            )
        }

        fun from(
            library: TimetableLibrary,
            now: Instant = Instant.now(),
            zone: ZoneId = ZoneId.systemDefault(),
            deadlines: List<Deadline> = emptyList(),
            notes: List<Note> = emptyList(),
            forecast: Forecast? = null,
        ): TodayModel = from(
            timetable = library.active(now, zone),
            now = now,
            zone = zone,
            deadlines = deadlines,
            notes = notes,
            forecast = forecast,
        )
    }
}
