package dev.kosuke.kitbag.core

import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/**
 * Converts parsed [CalendarEvent]s into [Deadline]s with kind inference, whitespace-insensitive
 * course code matching, and idempotent re-import merging.
 */
object DeadlineImport {
    private val EXAM_WORDS = listOf("exam", "midterm", "final", "試験", "テスト")
    private val PROJECT_WORDS = listOf("project", "プロジェクト", "presentation")

    /** Words that make an event an exam, a quiz or a project; everything else is taken for an assignment. */
    fun guessKind(title: String): DeadlineKind {
        val lower = title.lowercase(Locale.ROOT)
        return when {
            // A "小テスト" is a quiz although it contains "テスト".
            lower.contains("小テスト") -> DeadlineKind.QUIZ
            EXAM_WORDS.any(lower::contains) -> DeadlineKind.EXAM
            lower.contains("quiz") -> DeadlineKind.QUIZ
            PROJECT_WORDS.any(lower::contains) -> DeadlineKind.PROJECT
            else -> DeadlineKind.ASSIGNMENT
        }
    }

    /** The course whose code appears in the text, ignoring spaces and case: `QR352` finds `Q R 352`. */
    fun matchCourse(text: String, courses: List<Course>): Course? {
        val haystack = squash(text)
        return courses
            .filter { it.code.isNotEmpty() && haystack.contains(squash(it.code)) }
            .maxByOrNull { it.code.length }
    }

    fun deadlines(
        events: List<CalendarEvent>,
        courses: List<Course>,
        existing: List<Deadline> = emptyList(),
        zone: ZoneId,
        window: InstantInterval,
        defaultAlerts: (DeadlineKind) -> List<DeadlineAlert> = { DeadlineAlert.standard(it) },
    ): List<Deadline> {
        val existingByUID = HashMap<String, Deadline>()
        for (deadline in existing) {
            val uid = deadline.sourceUID ?: continue
            existingByUID.putIfAbsent(uid, deadline)
        }

        val seenUIDs = HashSet<String>()
        val imported = ArrayList<Deadline>()

        for (event in events) {
            val occurrences = event.occurrences(window = window, zone = zone)
            for (occ in occurrences) {
                val day = event.day(occ.start, zone)
                val time = if (event.isAllDay) {
                    null
                } else {
                    val zdt = occ.start.atZone(zone)
                    TimeOfDay.of(zdt.hour, zdt.minute)
                }

                val sourceUID = if (event.recurrence == null) {
                    event.id
                } else {
                    "${event.id}#${day.text}"
                }
                if (!seenUIDs.add(sourceUID)) continue

                val previous = existingByUID[sourceUID]
                val kind = event.kitbagKind?.let { DeadlineKind.fromRawValue(it) }
                    ?: guessKind(event.title)

                val matchedCourseID = matchCourse(event.kitbagCourse ?: event.title, courses)?.id

                val note = stripKitbagCoursePrefix(event.notes, event.kitbagCourse)

                val alerts = previous?.alerts ?: DeadlineAlert.normalized(
                    defaultAlerts(kind),
                    hasTime = (time != null),
                )

                imported.add(
                    Deadline(
                        id = previous?.id ?: UUID.randomUUID(),
                        title = event.title.ifEmpty { "(untitled)" },
                        kind = kind,
                        courseID = previous?.courseID ?: matchedCourseID,
                        date = day,
                        time = time,
                        isDone = previous?.isDone ?: (event.kitbagDone || event.isCompleted),
                        note = note,
                        alerts = alerts,
                        sourceUID = sourceUID,
                    ),
                )
            }
        }

        return imported.sortedWith(compareBy({ it.date }, { it.time?.minutes ?: 0 }, { it.title }))
    }

    /** Kitbag writes the course code at the head of the description; reading its own file must not add it to the note. */
    private fun stripKitbagCoursePrefix(notes: String, courseCode: String?): String {
        if (courseCode.isNullOrEmpty()) return notes
        if (notes == courseCode) return ""
        val prefix = "$courseCode\n"
        return if (notes.startsWith(prefix)) notes.removePrefix(prefix) else notes
    }

    private fun squash(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (!ch.isWhitespace()) {
                sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }
}
