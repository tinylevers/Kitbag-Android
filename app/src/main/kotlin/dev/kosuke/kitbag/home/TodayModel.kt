package dev.kosuke.kitbag.home

import dev.kosuke.kitbag.calendar.SubscribedOccurrence
import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.DeadlineBook
import dev.kosuke.kitbag.core.Forecast
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Note
import dev.kosuke.kitbag.core.NoteBook
import dev.kosuke.kitbag.core.TimeOfDay
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.TimetableLibrary
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Projected subscribed-calendar item surfaced in the Today screen's Due soon card.
 */
data class SubscribedTodayItem(
    val id: String,
    val title: String,
    val subscriptionName: String,
    val day: LocalDate,
    val startTime: TimeOfDay?,
    val isAllDay: Boolean,
) {
    companion object {
        fun from(occ: SubscribedOccurrence, zone: ZoneId, today: LocalDate): SubscribedTodayItem {
            val startZdt = occ.start.atZone(zone)
            val time = if (occ.event.isAllDay) null else TimeOfDay.of(startZdt.hour, startZdt.minute)
            return SubscribedTodayItem(
                id = occ.id,
                title = occ.event.title.ifBlank { occ.subscriptionName },
                subscriptionName = occ.subscriptionName,
                // An event of several days that is under way counts as today's.
                day = maxOf(today, occ.day(zone)),
                startTime = time,
                isAllDay = occ.event.isAllDay,
            )
        }
    }
}

/** A line in the Due soon list: one of the person's own deadlines, or an event of a subscribed calendar. */
sealed interface DueEntry {
    val day: LocalDate
    val sortInstant: Instant

    data class Own(val deadline: Deadline, override val sortInstant: Instant) : DueEntry {
        override val day: LocalDate get() = deadline.date
    }

    data class External(val item: SubscribedTodayItem, override val sortInstant: Instant) : DueEntry {
        override val day: LocalDate get() = item.day
    }
}

/**
 * Everything Today shows at one moment, worked out once so that every layout draws the same facts.
 */
data class TodayModel(
    val now: Instant,
    val zone: ZoneId,
    val today: LocalDate,
    /** Whether there is a timetable at all (without one, the next-class card is left out). */
    val hasCourses: Boolean,
    val slots: List<Timetable.Slot>,
    val nextClass: Timetable.Upcoming?,
    val overdueCount: Int = 0,
    /** What is due within two weeks, soonest first, four at most. */
    val soon: List<DueEntry> = emptyList(),
    val pinnedNotes: List<Note> = emptyList(),
    val forecast: Forecast? = null,
) {
    /** Whether a part has anything to show; a part with nothing is left out, not drawn empty. */
    fun hasContent(section: TodaySection): Boolean = when (section) {
        TodaySection.WEATHER -> forecast != null
        TodaySection.NEXT_CLASS -> hasCourses
        TodaySection.TODAYS_CLASSES -> slots.isNotEmpty()
        TodaySection.DUE_SOON -> overdueCount > 0 || soon.isNotEmpty()
        TodaySection.PINNED_NOTES -> pinnedNotes.isNotEmpty()
    }

    fun isOver(slot: Timetable.Slot): Boolean = !now.isBefore(instantFor(slot.meeting.end))

    private fun instantFor(time: TimeOfDay): Instant =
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
        /** How far ahead Today looks for what is due. */
        const val DAYS_AHEAD = 14

        fun from(
            timetable: Timetable?,
            now: Instant = Instant.now(),
            zone: ZoneId = ZoneId.systemDefault(),
            deadlines: List<Deadline> = emptyList(),
            notes: List<Note> = emptyList(),
            forecast: Forecast? = null,
            subscribedEvents: List<SubscribedTodayItem> = emptyList(),
        ): TodayModel {
            val today = LocalDate.from(now, zone)
            val book = DeadlineBook(deadlines)
            val own = book.upcoming(after = now, zone = zone)
                .filter { it.date.daysSince(today) <= DAYS_AHEAD }
                .take(3)
                .map { DueEntry.Own(it, it.dueInstant(zone)) }
            val external = subscribedEvents
                .filter { it.day >= today && it.day.daysSince(today) <= DAYS_AHEAD }
                .map { item ->
                    val time = item.startTime ?: TimeOfDay.of(0, 0)
                    val start = ZonedDateTime.of(item.day.toJavaLocalDate(), LocalTime.of(time.hour % 24, time.minute), zone)
                    DueEntry.External(item, start.toInstant())
                }
                .sortedBy { it.sortInstant }
                .take(3)
            return TodayModel(
                now = now,
                zone = zone,
                today = today,
                hasCourses = timetable?.courses?.isNotEmpty() == true,
                slots = timetable?.slots(on = today) ?: emptyList(),
                nextClass = timetable?.upcoming(after = now, zone = zone, days = 7),
                overdueCount = book.overdue(at = now, zone = zone).size,
                soon = (own + external).sortedBy { it.sortInstant }.take(4),
                pinnedNotes = NoteBook(notes.filterNot { it.isEmpty }).pinned.take(4),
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
            subscribedEvents: List<SubscribedTodayItem> = emptyList(),
        ): TodayModel = from(
            timetable = library.active(now, zone),
            now = now,
            zone = zone,
            deadlines = deadlines,
            notes = notes,
            forecast = forecast,
            subscribedEvents = subscribedEvents,
        )
    }
}
