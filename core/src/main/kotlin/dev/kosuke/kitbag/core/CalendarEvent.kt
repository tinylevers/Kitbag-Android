package dev.kosuke.kitbag.core

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.Month
import java.time.Year
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/**
 * Closed instant interval `[start, end]`.
 */
data class InstantInterval(
    val start: Instant,
    val end: Instant,
) {
    operator fun contains(instant: Instant): Boolean =
        !instant.isBefore(start) && !instant.isAfter(end)
}

/**
 * Supported subset of RFC 5545 recurrence rules with normalized positive interval and sorted days.
 */
class Recurrence(
    val frequency: Frequency,
    interval: Int = 1,
    val count: Int? = null,
    val until: Instant? = null,
    days: List<Weekday> = emptyList(),
) {
    enum class Frequency {
        DAILY,
        WEEKLY,
        MONTHLY,
        YEARLY,
    }

    val interval: Int = maxOf(interval, 1)
    val days: List<Weekday> = days.distinct().sorted()

    fun copy(
        frequency: Frequency = this.frequency,
        interval: Int = this.interval,
        count: Int? = this.count,
        until: Instant? = this.until,
        days: List<Weekday> = this.days,
    ): Recurrence = Recurrence(
        frequency = frequency,
        interval = interval,
        count = count,
        until = until,
        days = days,
    )

    override fun equals(other: Any?): Boolean =
        this === other || (
            other is Recurrence &&
                frequency == other.frequency &&
                interval == other.interval &&
                count == other.count &&
                until == other.until &&
                days == other.days
            )

    override fun hashCode(): Int {
        var result = frequency.hashCode()
        result = 31 * result + interval
        result = 31 * result + (count ?: 0)
        result = 31 * result + (until?.hashCode() ?: 0)
        result = 31 * result + days.hashCode()
        return result
    }

    override fun toString(): String =
        "Recurrence(frequency=$frequency, interval=$interval, count=$count, until=$until, days=$days)"
}

/**
 * Parsed or generated calendar event / task with DST-aware recurrence expansion.
 */
data class CalendarEvent(
    val id: String,
    val title: String,
    val location: String = "",
    val notes: String = "",
    val start: Instant,
    val end: Instant? = null,
    val isAllDay: Boolean = false,
    val timeZoneID: String? = null,
    val recurrence: Recurrence? = null,
    val exceptions: Set<Instant> = emptySet(),
    val isTask: Boolean = false,
    val isCompleted: Boolean = false,
    val kitbagKind: String? = null,
    val kitbagCourse: String? = null,
    val kitbagDone: Boolean = false,
) {
    data class Occurrence(
        val event: CalendarEvent,
        val start: Instant,
        val end: Instant?,
    )

    fun day(of: Instant, zone: ZoneId): LocalDate =
        LocalDate.from(of, if (isAllDay) ZoneOffset.UTC else zone)

    /**
     * The days an occurrence starting at [of] covers. An all-day event can cover several (its end is the day after the
     * last one); any other counts on the day it starts.
     */
    fun days(of: Instant, zone: ZoneId): ClosedRange<LocalDate> {
        val first = day(of, zone)
        val end = end
        if (!isAllDay || end == null) return first..first
        val last = day(of.plus(Duration.between(start, end)).minusSeconds(1), zone)
        return first..maxOf(first, last)
    }

    /** The occurrences that cover any day from [first] to [last], those already under way on [first] included. */
    fun occurrences(first: LocalDate, last: LocalDate, zone: ZoneId): List<Occurrence> {
        val length = end?.let { Duration.between(start, it) }?.takeUnless { it.isNegative } ?: Duration.ZERO
        // An all-day start is midnight UTC of its day: take a day of slack on each side, then judge each by its days.
        val window = InstantInterval(
            start = first.atStartOfDay(zone).minus(length).minus(Duration.ofDays(1)),
            end = last.addingDays(1).atStartOfDay(zone).plus(Duration.ofDays(1)),
        )
        return occurrences(window, zone).filter {
            val days = days(it.start, zone)
            days.start <= last && days.endInclusive >= first
        }
    }

    fun occurrences(window: InstantInterval, zone: ZoneId): List<Occurrence> {
        val duration = end?.let { Duration.between(start, it) }
        val rule = recurrence
        if (rule == null) {
            // An all-day event of several days that is under way belongs to the window too, as on iOS.
            val underWay = isAllDay && end != null && start < window.end && end > window.start
            return if (start !in exceptions && (start in window || underWay)) {
                listOf(Occurrence(this, start, end))
            } else {
                emptyList()
            }
        }

        if (rule.count != null && rule.count <= 0) {
            return emptyList()
        }

        val eventZone = resolveEventZone(zone)
        val startZdt = start.atZone(eventZone)
        val startDay = startZdt.toLocalDate()
        val wallTime = startZdt.toLocalTime()
        val maxEpochDay = java.time.LocalDate.MAX.toEpochDay()

        val results = ArrayList<Occurrence>()
        var totalGenerated = 0
        var index = 0

        fun emitDay(candidateDay: java.time.LocalDate): Boolean {
            val occStart = ZonedDateTime.of(candidateDay, wallTime, eventZone).toInstant()
            if (rule.until != null && occStart.isAfter(rule.until)) return false
            if (occStart.isAfter(window.end)) return false

            totalGenerated += 1
            if (occStart !in exceptions && occStart in window) {
                results.add(Occurrence(this, occStart, duration?.let { occStart.plus(it) }))
                if (results.size >= MAX_PRODUCED) return false
            }
            if (rule.count != null && totalGenerated >= rule.count) return false
            return true
        }

        val startEpochDay = startDay.toEpochDay()
        val intervalLong = rule.interval.toLong()

        when (rule.frequency) {
            Recurrence.Frequency.DAILY -> {
                while (index < MAX_INDEX && results.size < MAX_PRODUCED) {
                    val idxLong = index.toLong()
                    if (idxLong > (maxEpochDay - startEpochDay) / intervalLong) break
                    val candidateDay = startDay.plusDays(idxLong * intervalLong)
                    index += 1
                    if (!emitDay(candidateDay)) break
                }
            }
            Recurrence.Frequency.WEEKLY -> {
                if (rule.days.isEmpty()) {
                    val stepDays = intervalLong * 7L
                    while (index < MAX_INDEX && results.size < MAX_PRODUCED) {
                        val idxLong = index.toLong()
                        if (idxLong > (maxEpochDay - startEpochDay) / stepDays) break
                        val candidateDay = startDay.plusDays(idxLong * stepDays)
                        index += 1
                        if (!emitDay(candidateDay)) break
                    }
                } else {
                    val weekAnchor = startDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    val anchorEpoch = weekAnchor.toEpochDay()
                    val stepDays = intervalLong * 7L
                    var weekStep = 0L
                    outer@ while (index < MAX_INDEX && results.size < MAX_PRODUCED) {
                        if (weekStep > (maxEpochDay - anchorEpoch) / stepDays) break
                        val baseEpoch = anchorEpoch + weekStep * stepDays
                        weekStep += 1
                        for (wd in rule.days) {
                            if (index >= MAX_INDEX || results.size >= MAX_PRODUCED) break@outer
                            val dayEpoch = baseEpoch + (wd.rawValue - 1).toLong()
                            index += 1
                            if (dayEpoch > maxEpochDay) break@outer
                            val candidateDay = java.time.LocalDate.ofEpochDay(dayEpoch)
                            if (candidateDay.isBefore(startDay)) continue
                            if (!emitDay(candidateDay)) break@outer
                        }
                    }
                }
            }
            Recurrence.Frequency.MONTHLY -> {
                val anchorMonths = startDay.year.toLong() * 12L + (startDay.monthValue - 1).toLong()
                val maxMonths = Year.MAX_VALUE.toLong() * 12L + 11L
                while (index < MAX_INDEX && results.size < MAX_PRODUCED) {
                    val idxLong = index.toLong()
                    if (idxLong > (maxMonths - anchorMonths) / intervalLong) break
                    val totalMonths = anchorMonths + idxLong * intervalLong
                    val targetYear = Math.floorDiv(totalMonths, 12L)
                    if (targetYear > Year.MAX_VALUE.toLong() || targetYear < Year.MIN_VALUE.toLong()) break
                    val targetMonth = Math.floorMod(totalMonths, 12L).toInt() + 1
                    val ym = YearMonth.of(targetYear.toInt(), targetMonth)
                    index += 1
                    if (startDay.dayOfMonth <= ym.lengthOfMonth()) {
                        val candidateDay = ym.atDay(startDay.dayOfMonth)
                        if (!emitDay(candidateDay)) break
                    }
                }
            }
            Recurrence.Frequency.YEARLY -> {
                val startYearLong = startDay.year.toLong()
                val maxYearLong = Year.MAX_VALUE.toLong()
                while (index < MAX_INDEX && results.size < MAX_PRODUCED) {
                    val idxLong = index.toLong()
                    if (idxLong > (maxYearLong - startYearLong) / intervalLong) break
                    val targetYear = (startYearLong + idxLong * intervalLong).toInt()
                    index += 1
                    if (startDay.month == Month.FEBRUARY &&
                        startDay.dayOfMonth == 29 &&
                        !Year.isLeap(targetYear.toLong())
                    ) {
                        continue
                    }
                    val candidateDay = java.time.LocalDate.of(targetYear, startDay.month, startDay.dayOfMonth)
                    if (!emitDay(candidateDay)) break
                }
            }
        }

        return results
    }

    private fun resolveEventZone(fallbackZone: ZoneId): ZoneId {
        if (isAllDay) return ZoneOffset.UTC
        val id = timeZoneID ?: return fallbackZone
        return try {
            ZoneId.of(id)
        } catch (_: DateTimeException) {
            fallbackZone
        }
    }

    companion object {
        private const val MAX_PRODUCED = 5000
        private const val MAX_INDEX = 20000
    }
}
