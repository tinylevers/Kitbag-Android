package dev.kosuke.kitbag.core

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * RFC 5545 iCalendar writer exporting deadlines (with VALARM and X-KITBAG extensions) and
 * timetable classes with UTF-8 code-point safe 75-byte CRLF line folding.
 */
object ICSWriter {
    private const val MAX_OCTETS = 74
    private val UTC_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC)
    private val LOCAL_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss", Locale.ROOT)
    private val DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ROOT)

    fun escape(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            when (val ch = text[i]) {
                '\\' -> out.append("\\\\")
                ';' -> out.append("\\;")
                ',' -> out.append("\\,")
                '\r' -> {
                    if (i + 1 < text.length && text[i + 1] == '\n') {
                        i += 1
                    }
                    out.append("\\n")
                }
                '\n' -> out.append("\\n")
                else -> out.append(ch)
            }
            i += 1
        }
        return out.toString()
    }

    fun fold(line: String): String {
        val out = StringBuilder(line.length + 8)
        var currentBytes = 0
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val charCount = Character.charCount(cp)
            val cpBytes = utf8ByteCount(cp)
            if (currentBytes + cpBytes > MAX_OCTETS && currentBytes > 0) {
                out.append("\r\n ")
                currentBytes = 1
            }
            out.append(line, i, i + charCount)
            currentBytes += cpBytes
            i += charCount
        }
        return out.toString()
    }

    /** How many weeks of classes to write for a term that has no end date, as on iOS. */
    private const val WEEKS_WITHOUT_END_DATE = 16

    fun deadlines(
        deadlines: List<Deadline>,
        courseCode: (UUID?) -> String?,
        zone: ZoneId = ZoneId.systemDefault(),
        now: Instant = Instant.now(),
        allDayTime: TimeOfDay = TimeOfDay.USUAL_REMINDER,
    ): String {
        val lines = ArrayList<String>()
        lines.add("BEGIN:VCALENDAR")
        lines.add("VERSION:2.0")
        lines.add("PRODID:-//Kosuke Satake//Kitbag//EN")
        lines.add("CALSCALE:GREGORIAN")

        val dtStamp = UTC_FORMATTER.format(now)
        for (deadline in deadlines) {
            lines.add("BEGIN:VEVENT")
            lines.add("UID:${deadline.id.toString().uppercase(Locale.ROOT)}@kitbag")
            lines.add("DTSTAMP:$dtStamp")
            lines.add("SUMMARY:${escape(deadline.title)}")

            val time = deadline.time
            if (time != null) {
                val start = zonedDateTime(deadline.date, time, zone)
                lines.add("DTSTART;TZID=${zone.id}:${LOCAL_FORMATTER.format(start)}")
                lines.add("DTEND;TZID=${zone.id}:${LOCAL_FORMATTER.format(start.plusMinutes(30))}")
            } else {
                lines.add("DTSTART;VALUE=DATE:${DATE_FORMATTER.format(deadline.date.toJavaLocalDate())}")
                lines.add("DTEND;VALUE=DATE:${DATE_FORMATTER.format(deadline.date.addingDays(1).toJavaLocalDate())}")
            }

            val code = deadline.courseID?.let(courseCode)
            val description = listOfNotNull(code, deadline.note).filter { it.isNotEmpty() }.joinToString("\n")
            if (description.isNotEmpty()) lines.add("DESCRIPTION:${escape(description)}")
            lines.add("CATEGORIES:${deadline.kind.rawValue.uppercase(Locale.ROOT)}")
            lines.add("X-KITBAG-KIND:${deadline.kind.rawValue}")
            if (code != null) lines.add("X-KITBAG-COURSE:${escape(code)}")
            if (deadline.isDone) lines.add("X-KITBAG-DONE:TRUE")

            if (!deadline.isDone) {
                for (alertFire in deadline.alertDates(defaultTime = allDayTime, zone = zone)) {
                    lines.add("BEGIN:VALARM")
                    lines.add("ACTION:DISPLAY")
                    lines.add("DESCRIPTION:${escape(deadline.title)}")
                    lines.add("TRIGGER;VALUE=DATE-TIME:${UTC_FORMATTER.format(alertFire.fire)}")
                    lines.add("END:VALARM")
                }
            }
            lines.add("END:VEVENT")
        }

        lines.add("END:VCALENDAR")
        return lines.joinToString("\r\n", postfix = "\r\n") { fold(it) }
    }

    fun classes(
        term: Timetable,
        zone: ZoneId = ZoneId.systemDefault(),
        now: Instant = Instant.now(),
    ): String {
        val lines = ArrayList<String>()
        lines.add("BEGIN:VCALENDAR")
        lines.add("VERSION:2.0")
        lines.add("PRODID:-//Kosuke Satake//Kitbag//EN")
        lines.add("CALSCALE:GREGORIAN")

        val dtStamp = UTC_FORMATTER.format(now)
        val anchorStart = term.startDate ?: LocalDate.from(now, zone)
        // The last minute of the last day.
        val untilUtc = term.endDate?.let { endDay ->
            UTC_FORMATTER.format(endDay.atStartOfDay(zone).plusSeconds((24 * 60 - 1) * 60L))
        }

        for (course in term.courses) {
            for (meeting in course.meetings) {
                if (meeting.days.isEmpty()) continue
                val firstDay = findFirstDay(anchorStart, term.endDate, meeting.days) ?: continue
                val start = zonedDateTime(firstDay, meeting.start, zone)
                val end = zonedDateTime(firstDay, meeting.end, zone)
                val byDay = meeting.days.joinToString(",") { icsWeekday(it) }
                val rule = if (untilUtc != null) {
                    "FREQ=WEEKLY;BYDAY=$byDay;UNTIL=$untilUtc"
                } else {
                    "FREQ=WEEKLY;BYDAY=$byDay;COUNT=${WEEKS_WITHOUT_END_DATE * meeting.days.size}"
                }

                lines.add("BEGIN:VEVENT")
                lines.add(
                    "UID:${course.id.toString().uppercase(Locale.ROOT)}-" +
                        "${meeting.id.toString().uppercase(Locale.ROOT)}@kitbag",
                )
                lines.add("DTSTAMP:$dtStamp")
                val summary = listOf(course.code, meeting.label).filter { it.isNotEmpty() }.joinToString(" \u00B7 ")
                lines.add("SUMMARY:${escape(summary)}")
                lines.add("DTSTART;TZID=${zone.id}:${LOCAL_FORMATTER.format(start)}")
                lines.add("DTEND;TZID=${zone.id}:${LOCAL_FORMATTER.format(end)}")
                lines.add("RRULE:$rule")
                if (meeting.location.isNotEmpty()) lines.add("LOCATION:${escape(meeting.location)}")
                val description = listOf(course.title, meeting.instructor).filter { it.isNotEmpty() }.joinToString("\n")
                if (description.isNotEmpty()) lines.add("DESCRIPTION:${escape(description)}")
                lines.add("END:VEVENT")
            }
        }

        lines.add("END:VCALENDAR")
        return lines.joinToString("\r\n", postfix = "\r\n") { fold(it) }
    }

    private fun findFirstDay(
        start: LocalDate,
        end: LocalDate?,
        days: List<Weekday>,
    ): LocalDate? {
        for (offset in 0 until 7) {
            val candidate = start.addingDays(offset)
            if (end != null && candidate > end) return null
            if (candidate.weekday() in days) return candidate
        }
        return null
    }

    private fun zonedDateTime(day: LocalDate, time: TimeOfDay, zone: ZoneId): ZonedDateTime =
        if (time.minutes >= 1440) {
            day.addingDays(1).toJavaLocalDate().atStartOfDay(zone)
        } else {
            ZonedDateTime.of(day.toJavaLocalDate(), LocalTime.of(time.hour, time.minute), zone)
        }

    private fun icsWeekday(day: Weekday): String = when (day) {
        Weekday.MONDAY -> "MO"
        Weekday.TUESDAY -> "TU"
        Weekday.WEDNESDAY -> "WE"
        Weekday.THURSDAY -> "TH"
        Weekday.FRIDAY -> "FR"
        Weekday.SATURDAY -> "SA"
        Weekday.SUNDAY -> "SU"
    }

    private fun utf8ByteCount(cp: Int): Int = when {
        cp <= 0x7F -> 1
        cp <= 0x7FF -> 2
        cp <= 0xFFFF -> 3
        else -> 4
    }
}
