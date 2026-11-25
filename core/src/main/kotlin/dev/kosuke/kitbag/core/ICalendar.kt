package dev.kosuke.kitbag.core

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import java.util.UUID

/**
 * RFC 5545 iCalendar parser supporting line unfolding, quoted parameters, DATE/UTC/TZID/floating
 * timestamps, DURATION, VEVENT/VTODO, VALARM skipping, RRULE subset, EXDATE, and X-KITBAG fields.
 */
object ICalendar {
    data class ContentLine(
        val name: String,
        val params: Map<String, String>,
        val value: String,
    )

    data class ParsedDate(
        val instant: Instant,
        val isAllDay: Boolean,
        val timeZoneID: String?,
    )

    fun unfold(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val lines = ArrayList<String>()
        for (rawLine in normalized.split('\n')) {
            if (rawLine.isNotEmpty() && (rawLine[0] == ' ' || rawLine[0] == '\t') && lines.isNotEmpty()) {
                lines[lines.lastIndex] = lines[lines.lastIndex] + rawLine.substring(1)
            } else if (rawLine.isNotEmpty()) {
                lines.add(rawLine)
            }
        }
        return lines
    }

    fun parseLine(line: String): ContentLine? {
        var inQuotes = false
        var colonIndex = -1
        for (i in line.indices) {
            val ch = line[i]
            if (ch == '"') {
                inQuotes = !inQuotes
            } else if (ch == ':' && !inQuotes) {
                colonIndex = i
                break
            }
        }
        if (colonIndex <= 0) return null

        val header = line.substring(0, colonIndex)
        val value = line.substring(colonIndex + 1)

        val parts = ArrayList<String>()
        val current = StringBuilder()
        var partInQuotes = false
        for (ch in header) {
            if (ch == '"') {
                partInQuotes = !partInQuotes
                current.append(ch)
            } else if (ch == ';' && !partInQuotes) {
                parts.add(current.toString())
                current.setLength(0)
            } else {
                current.append(ch)
            }
        }
        parts.add(current.toString())

        val name = parts.firstOrNull()?.trim()?.uppercase(Locale.ROOT) ?: return null
        if (name.isEmpty()) return null

        val params = LinkedHashMap<String, String>()
        for (i in 1 until parts.size) {
            val segment = parts[i]
            val eqIndex = segment.indexOf('=')
            if (eqIndex <= 0) continue
            val key = segment.substring(0, eqIndex).trim().uppercase(Locale.ROOT)
            var paramValue = segment.substring(eqIndex + 1).trim()
            if (paramValue.length >= 2 && paramValue.startsWith('"') && paramValue.endsWith('"')) {
                paramValue = paramValue.substring(1, paramValue.length - 1)
            }
            if (key.isNotEmpty()) {
                params[key] = paramValue
            }
        }

        return ContentLine(name = name, params = params, value = value)
    }

    fun unescape(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < text.length) {
                val next = text[i + 1]
                when (next) {
                    'n', 'N' -> out.append('\n')
                    ',' -> out.append(',')
                    ';' -> out.append(';')
                    '\\' -> out.append('\\')
                    else -> {
                        out.append(ch)
                        out.append(next)
                    }
                }
                i += 2
            } else {
                out.append(ch)
                i += 1
            }
        }
        return out.toString()
    }

    fun parseDate(
        raw: String,
        params: Map<String, String> = emptyMap(),
        defaultZone: ZoneId = ZoneId.systemDefault(),
    ): ParsedDate? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        val isExplicitDate = params["VALUE"]?.equals("DATE", ignoreCase = true) == true
        if (text.length == 8 && text.all { it in '0'..'9' }) {
            val date = parseBasicDate(text) ?: return null
            return ParsedDate(
                instant = date.atStartOfDay(ZoneOffset.UTC).toInstant(),
                isAllDay = true,
                timeZoneID = null,
            )
        }
        if (isExplicitDate) return null

        val isUtc = text.endsWith("Z", ignoreCase = true)
        val core = if (isUtc) text.dropLast(1) else text
        val tIndex = core.indexOf('T')
        if (tIndex != 8) return null

        val datePart = core.substring(0, 8)
        val timePart = core.substring(9)
        val date = parseBasicDate(datePart) ?: return null
        val time = parseBasicTime(timePart) ?: return null
        val ldt = LocalDateTime.of(date, time)

        if (isUtc) {
            return ParsedDate(
                instant = ldt.atZone(ZoneOffset.UTC).toInstant(),
                isAllDay = false,
                timeZoneID = "UTC",
            )
        }

        val tzid = params["TZID"]?.takeIf { it.isNotBlank() }
        if (tzid != null) {
            val resolvedZone = try {
                ZoneId.of(tzid)
            } catch (_: DateTimeException) {
                null
            }
            return if (resolvedZone != null) {
                ParsedDate(
                    instant = ldt.atZone(resolvedZone).toInstant(),
                    isAllDay = false,
                    timeZoneID = tzid,
                )
            } else {
                ParsedDate(
                    instant = ldt.atZone(defaultZone).toInstant(),
                    isAllDay = false,
                    timeZoneID = null,
                )
            }
        }

        return ParsedDate(
            instant = ldt.atZone(defaultZone).toInstant(),
            isAllDay = false,
            timeZoneID = null,
        )
    }

    fun parseDuration(raw: String): Double? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val match = DURATION_REGEX.matchEntire(trimmed) ?: return null
        val sign = if (match.groupValues[1] == "-") -1.0 else 1.0
        val weeksStr = match.groupValues[2]
        val daysStr = match.groupValues[3]
        val hoursStr = match.groupValues[4]
        val minsStr = match.groupValues[5]
        val secsStr = match.groupValues[6]

        if (weeksStr.isEmpty() && daysStr.isEmpty() && hoursStr.isEmpty() && minsStr.isEmpty() && secsStr.isEmpty()) {
            return null
        }

        val weeks = if (weeksStr.isEmpty()) 0L else (weeksStr.toLongOrNull() ?: return null)
        val days = if (daysStr.isEmpty()) 0L else (daysStr.toLongOrNull() ?: return null)
        val hours = if (hoursStr.isEmpty()) 0L else (hoursStr.toLongOrNull() ?: return null)
        val mins = if (minsStr.isEmpty()) 0L else (minsStr.toLongOrNull() ?: return null)
        val secs = if (secsStr.isEmpty()) 0L else (secsStr.toLongOrNull() ?: return null)

        val totalSeconds = weeks * 604_800.0 + days * 86_400.0 + hours * 3_600.0 + mins * 60.0 + secs.toDouble()
        return sign * totalSeconds
    }

    fun parseRule(raw: String, defaultZone: ZoneId = ZoneId.systemDefault()): Recurrence? {
        val parts = LinkedHashMap<String, String>()
        for (segment in raw.trim().split(';')) {
            if (segment.isEmpty()) continue
            val eqIdx = segment.indexOf('=')
            if (eqIdx <= 0) return null
            val key = segment.substring(0, eqIdx).trim().uppercase(Locale.ROOT)
            val value = segment.substring(eqIdx + 1).trim().uppercase(Locale.ROOT)
            parts[key] = value
        }

        val freq = when (parts["FREQ"]) {
            "DAILY" -> Recurrence.Frequency.DAILY
            "WEEKLY" -> Recurrence.Frequency.WEEKLY
            "MONTHLY" -> Recurrence.Frequency.MONTHLY
            "YEARLY" -> Recurrence.Frequency.YEARLY
            else -> return null
        }

        if ("BYMONTHDAY" in parts || "BYSETPOS" in parts || "BYYEARDAY" in parts || "BYWEEKNO" in parts) {
            return null
        }
        if ("BYMONTH" in parts && freq != Recurrence.Frequency.YEARLY) {
            return null
        }
        if ("BYDAY" in parts && freq != Recurrence.Frequency.WEEKLY) {
            return null
        }

        val interval = parts["INTERVAL"]?.let { rawInterval ->
            val n = rawInterval.toIntOrNull() ?: return null
            if (n < 1) return null
            n
        } ?: 1

        val count = parts["COUNT"]?.let { rawCount ->
            val n = rawCount.toIntOrNull() ?: return null
            if (n < 1) return null
            n
        }

        val until = parts["UNTIL"]?.let { rawUntil ->
            if (rawUntil.length == 8 && rawUntil.all { it in '0'..'9' }) {
                val date = parseBasicDate(rawUntil) ?: return null
                ZonedDateTime.of(date, LocalTime.of(23, 59, 59), ZoneOffset.UTC).toInstant()
            } else {
                parseDate(rawUntil, defaultZone = defaultZone)?.instant ?: return null
            }
        }

        val days = parts["BYDAY"]?.let { rawDays ->
            if (rawDays.isEmpty()) return null
            rawDays.split(',').map { token ->
                icsWeekday(token.trim()) ?: return null
            }
        } ?: emptyList()

        return Recurrence(
            frequency = freq,
            interval = interval,
            count = count,
            until = until,
            days = days,
        )
    }

    fun parse(text: String, defaultZone: ZoneId = ZoneId.systemDefault()): List<CalendarEvent> {
        val lines = unfold(text)
        val events = ArrayList<CalendarEvent>()

        var componentType: String? = null
        var alarmDepth = 0
        var uid: String? = null
        var summary: String? = null
        var location: String? = null
        var description: String? = null
        var dtStart: ParsedDate? = null
        var dtEnd: ParsedDate? = null
        var due: ParsedDate? = null
        var durationSeconds: Double? = null
        var rruleRaw: String? = null
        val exceptions = HashSet<Instant>()
        var status: String? = null
        var kitbagKind: String? = null
        var kitbagCourse: String? = null
        var kitbagDone = false

        fun resetComponent(type: String) {
            componentType = type
            alarmDepth = 0
            uid = null
            summary = null
            location = null
            description = null
            dtStart = null
            dtEnd = null
            due = null
            durationSeconds = null
            rruleRaw = null
            exceptions.clear()
            status = null
            kitbagKind = null
            kitbagCourse = null
            kitbagDone = false
        }

        for (rawLine in lines) {
            val content = parseLine(rawLine) ?: continue
            val propName = content.name
            val propVal = content.value

            if (propName == "BEGIN") {
                val block = propVal.trim().uppercase(Locale.ROOT)
                if (componentType == null && (block == "VEVENT" || block == "VTODO")) {
                    resetComponent(block)
                } else if (componentType != null && block == "VALARM") {
                    alarmDepth += 1
                }
                continue
            }

            if (propName == "END") {
                val block = propVal.trim().uppercase(Locale.ROOT)
                if (componentType != null && block == "VALARM" && alarmDepth > 0) {
                    alarmDepth -= 1
                    continue
                }
                if (componentType != null && block == componentType) {
                    val isTask = componentType == "VTODO"
                    val effectiveStart = if (isTask) (due ?: dtStart) else dtStart
                    if (effectiveStart != null) {
                        val effectiveEnd = if (isTask) {
                            null
                        } else {
                            dtEnd?.instant ?: durationSeconds?.let { secs ->
                                effectiveStart.instant.plusMillis(Math.round(secs * 1000.0))
                            }
                        }
                        events.add(
                            CalendarEvent(
                                id = uid?.takeIf { it.isNotEmpty() } ?: UUID.randomUUID().toString(),
                                title = unescape(summary ?: "").trim(),
                                location = unescape(location ?: "").trim(),
                                notes = unescape(description ?: ""),
                                start = effectiveStart.instant,
                                end = effectiveEnd,
                                isAllDay = effectiveStart.isAllDay,
                                timeZoneID = effectiveStart.timeZoneID,
                                recurrence = rruleRaw?.let { parseRule(it, defaultZone) },
                                exceptions = exceptions.toSet(),
                                isTask = isTask,
                                isCompleted = status?.equals("COMPLETED", ignoreCase = true) == true,
                                kitbagKind = kitbagKind?.let { unescape(it) },
                                kitbagCourse = kitbagCourse?.let { unescape(it) },
                                kitbagDone = kitbagDone,
                            ),
                        )
                    }
                    componentType = null
                    alarmDepth = 0
                }
                continue
            }

            if (componentType == null || alarmDepth > 0) continue

            when (propName) {
                "UID" -> uid = propVal.trim()
                "SUMMARY" -> summary = propVal
                "LOCATION" -> location = propVal
                "DESCRIPTION" -> description = propVal
                "DTSTART" -> dtStart = parseDate(propVal, content.params, defaultZone)
                "DTEND" -> dtEnd = parseDate(propVal, content.params, defaultZone)
                "DUE" -> due = parseDate(propVal, content.params, defaultZone)
                "DURATION" -> durationSeconds = parseDuration(propVal)
                "RRULE" -> rruleRaw = propVal
                "EXDATE" -> {
                    for (token in propVal.split(',')) {
                        parseDate(token, content.params, defaultZone)?.let { exceptions.add(it.instant) }
                    }
                }
                "STATUS" -> status = propVal.trim()
                "X-KITBAG-KIND" -> kitbagKind = propVal.trim()
                "X-KITBAG-COURSE" -> kitbagCourse = propVal
                "X-KITBAG-DONE" -> {
                    val trimmed = propVal.trim()
                    kitbagDone = trimmed == "1" || trimmed.equals("true", ignoreCase = true)
                }
            }
        }

        return events
    }

    private fun parseBasicDate(text: String): java.time.LocalDate? {
        if (text.length != 8 || !text.all { it in '0'..'9' }) return null
        val y = text.substring(0, 4).toIntOrNull() ?: return null
        val m = text.substring(4, 6).toIntOrNull() ?: return null
        val d = text.substring(6, 8).toIntOrNull() ?: return null
        return try {
            java.time.LocalDate.of(y, m, d)
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun parseBasicTime(text: String): LocalTime? {
        if ((text.length != 6 && text.length != 4) || !text.all { it in '0'..'9' }) return null
        val h = text.substring(0, 2).toIntOrNull() ?: return null
        val m = text.substring(2, 4).toIntOrNull() ?: return null
        val s = if (text.length == 6) (text.substring(4, 6).toIntOrNull() ?: return null) else 0
        return try {
            LocalTime.of(h, m, s)
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun icsWeekday(token: String): Weekday? = when (token) {
        "MO" -> Weekday.MONDAY
        "TU" -> Weekday.TUESDAY
        "WE" -> Weekday.WEDNESDAY
        "TH" -> Weekday.THURSDAY
        "FR" -> Weekday.FRIDAY
        "SA" -> Weekday.SATURDAY
        "SU" -> Weekday.SUNDAY
        else -> null
    }

    private val DURATION_REGEX =
        Regex("^([+-])?P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?=\\d)(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?$")
}
