package dev.kosuke.kitbag.widgets

import dev.kosuke.kitbag.calendar.DeadlineStore
import dev.kosuke.kitbag.core.CourseColor
import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.DeadlineBook
import dev.kosuke.kitbag.core.DeadlineKind
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.TimeOfDay
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.TimetableLibrary
import dev.kosuke.kitbag.core.Weekday
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID
import dev.kosuke.kitbag.support.displayText

/**
 * Snapshot entry representing one scheduled class slot in the Timetable home widget.
 */
data class TimetableWidgetItem(
    val courseId: UUID,
    val code: String,
    val title: String,
    val location: String,
    val startText: String,
    val endText: String,
    val colorHex: Long,
    val isInProgress: Boolean,
    val isOver: Boolean,
    /** The weekday, when the class is not today. */
    val dayLabel: String? = null,
)

/**
 * Compact per-weekday summary used by the Timetable widget's week overview strip.
 */
data class DayScheduleSummary(
    val day: Weekday,
    val slotCount: Int,
    val firstStartText: String?,
    val isToday: Boolean,
)

/**
 * Complete immutable state rendered by [TimetableWidget].
 */
data class TimetableWidgetSnapshot(
    val termTitle: String?,
    val currentOrNext: TimetableWidgetItem?,
    val isCurrentInProgress: Boolean,
    val todaySlots: List<TimetableWidgetItem>,
    val weekDays: List<DayScheduleSummary>,
)

/**
 * Snapshot entry representing one open deadline in the Deadlines home widget.
 */
data class DeadlineWidgetItem(
    val id: UUID,
    val title: String,
    val dueText: String,
    val courseCode: String? = null,
    val isOverdue: Boolean,
    val isExam: Boolean,
)

/**
 * Complete immutable state rendered by [DeadlinesWidget].
 */
data class DeadlinesWidgetSnapshot(
    val overdueCount: Int,
    val openCount: Int,
    val items: List<DeadlineWidgetItem>,
)

/**
 * Pure JVM snapshot builders translating Kitbag `:core` models into widget display snapshots.
 */
object WidgetSnapshotBuilder {

    /** When the timetable widget next needs drawing: a class of today starting or ending, or midnight. */
    fun nextChange(library: TimetableLibrary, now: Instant, zone: ZoneId): Instant {
        val today = LocalDate.from(now, zone)
        val classTimes = library.active(now, zone)?.slots(on = today).orEmpty().flatMap {
            listOf(instantOn(today, it.meeting.start, zone), instantOn(today, it.meeting.end, zone))
        }
        val midnight = today.addingDays(1).atStartOfDay(zone)
        return (classTimes + midnight).filter { it.isAfter(now) }.min()
    }

    fun buildTimetable(
        library: TimetableLibrary,
        now: Instant,
        zone: ZoneId,
        locale: Locale = Locale.getDefault(),
        timeText: (TimeOfDay) -> String = ::clockText,
    ): TimetableWidgetSnapshot {
        val activeTerm = library.active(now, zone)
            ?: return TimetableWidgetSnapshot(
                termTitle = null,
                currentOrNext = null,
                isCurrentInProgress = false,
                todaySlots = emptyList(),
                weekDays = emptyList(),
            )

        val today = LocalDate.from(now, zone)
        val todayWeekday = today.weekday()
        val rawTodaySlots = activeTerm.slots(on = today)
        val todayItems = rawTodaySlots.map { slot ->
            val startInstant = instantOn(today, slot.meeting.start, zone)
            val endInstant = instantOn(today, slot.meeting.end, zone)
            val isInProgress = !now.isBefore(startInstant) && now.isBefore(endInstant)
            val isOver = !now.isBefore(endInstant)
            slot.toWidgetItem(isInProgress = isInProgress, isOver = isOver, timeText = timeText)
        }

        val inProgressToday = todayItems.firstOrNull { it.isInProgress }
        val nextToday = todayItems.firstOrNull { !it.isOver }
        val currentOrNext: TimetableWidgetItem?
        val isCurrentInProgress: Boolean

        when {
            inProgressToday != null -> {
                currentOrNext = inProgressToday
                isCurrentInProgress = true
            }
            nextToday != null -> {
                currentOrNext = nextToday
                isCurrentInProgress = false
            }
            else -> {
                var wrappedSlot: Timetable.Slot? = null
                var wrappedDay = today
                for (offset in 1..7) {
                    val futureDate = today.addingDays(offset)
                    val firstOnDay = activeTerm.slots(on = futureDate).firstOrNull()
                    if (firstOnDay != null) {
                        wrappedSlot = firstOnDay
                        wrappedDay = futureDate
                        break
                    }
                }
                val dayLabel = wrappedDay.toJavaLocalDate().dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                currentOrNext = wrappedSlot?.toWidgetItem(isInProgress = false, isOver = false, timeText = timeText)
                    ?.copy(dayLabel = dayLabel)
                isCurrentInProgress = false
            }
        }

        val weekDays = Weekday.entries.mapNotNull { day ->
            val daySlots = activeTerm.slots(on = day)
            val include = day in Weekday.schoolWeek || daySlots.isNotEmpty() || day == todayWeekday
            if (!include) {
                null
            } else {
                DayScheduleSummary(
                    day = day,
                    slotCount = daySlots.size,
                    firstStartText = daySlots.firstOrNull()?.meeting?.start?.let(timeText),
                    isToday = day == todayWeekday,
                )
            }
        }

        return TimetableWidgetSnapshot(
            termTitle = activeTerm.title.takeIf { it.isNotBlank() },
            currentOrNext = currentOrNext,
            isCurrentInProgress = isCurrentInProgress,
            todaySlots = todayItems,
            weekDays = weekDays,
        )
    }

    fun buildDeadlines(
        book: DeadlineBook,
        now: Instant,
        zone: ZoneId,
        maxItems: Int = 5,
        locale: Locale = Locale.getDefault(),
        courseCode: (UUID) -> String? = { null },
        dateText: (LocalDate) -> String = { it.displayText(locale) },
        timeText: (TimeOfDay) -> String = ::clockText,
    ): DeadlinesWidgetSnapshot {
        val today = LocalDate.from(now, zone)
        val openDeadlines = book.deadlines
            .filter { !it.isDone }
            .sortedWith(
                compareBy<Deadline>(
                    { it.date },
                    { it.time ?: TimeOfDay.of(23, 59) },
                    { it.title.lowercase(Locale.ROOT) },
                    { it.title },
                ),
            )

        var overdueCount = 0
        val mapped = openDeadlines.map { deadline ->
            val overdue = isDeadlineOverdue(deadline, today, now, zone)
            if (overdue) overdueCount++
            DeadlineWidgetItem(
                id = deadline.id,
                title = deadline.title,
                dueText = listOfNotNull(dateText(deadline.date), deadline.time?.let(timeText))
                    .joinToString(" "),
                courseCode = deadline.courseID?.let(courseCode),
                isOverdue = overdue,
                isExam = deadline.kind == DeadlineKind.EXAM,
            )
        }

        return DeadlinesWidgetSnapshot(
            overdueCount = overdueCount,
            openCount = openDeadlines.size,
            items = mapped.take(maxItems.coerceAtLeast(0)),
        )
    }

    private fun isDeadlineOverdue(
        deadline: Deadline,
        today: LocalDate,
        now: Instant,
        zone: ZoneId,
    ): Boolean {
        if (deadline.isDone) return false
        val dueTime = deadline.time ?: return deadline.date < today
        val dueInstant = instantOn(deadline.date, dueTime, zone)
        return now.isAfter(dueInstant)
    }

    private fun Timetable.Slot.toWidgetItem(
        isInProgress: Boolean,
        isOver: Boolean,
        timeText: (TimeOfDay) -> String,
    ): TimetableWidgetItem = TimetableWidgetItem(
        courseId = course.id,
        code = course.code,
        title = course.title,
        location = meeting.location,
        startText = timeText(meeting.start),
        endText = timeText(meeting.end),
        colorHex = course.color.widgetColorHex(),
        isInProgress = isInProgress,
        isOver = isOver,
    )

    private fun instantOn(day: LocalDate, time: TimeOfDay, zone: ZoneId): Instant =
        if (time.minutes >= 1440) {
            day.addingDays(1).atStartOfDay(zone)
        } else {
            ZonedDateTime.of(
                day.toJavaLocalDate(),
                LocalTime.of(time.hour, time.minute),
                zone,
            ).toInstant()
        }

    /** For callers without a device to ask how it writes the time. */
    private fun clockText(time: TimeOfDay): String = "%02d:%02d".format(Locale.ROOT, time.hour, time.minute)
}

/**
 * Shared one-tap completion helper used by [MarkDeadlineDoneAction] and unit tests.
 */
object WidgetDeadlineActions {
    fun markDeadlineDone(
        deadlineId: UUID,
        deadlineStore: DeadlineStore,
        onAfterUpdate: () -> Unit = {},
    ): Boolean {
        val updated = deadlineStore.withFileLock {
            deadlineStore.reload()
            val target = deadlineStore.book.value.deadline(deadlineId)
            if (target != null && !target.isDone) {
                deadlineStore.toggleDone(deadlineId)
                true
            } else {
                false
            }
        }
        if (updated) {
            onAfterUpdate()
        }
        return updated
    }
}

internal fun CourseColor.widgetColorHex(): Long = when (this) {
    CourseColor.LAVENDER -> 0xFF7C5CBFL
    CourseColor.PERIWINKLE -> 0xFF4D66D0L
    CourseColor.MINT -> 0xFF2A9D74L
    CourseColor.ROSE -> 0xFFC94A6EL
    CourseColor.PEACH -> 0xFFD97240L
    CourseColor.BUTTER -> 0xFFC4921AL
    CourseColor.SKY -> 0xFF2C83B8L
    CourseColor.SAGE -> 0xFF4F8E54L
}
