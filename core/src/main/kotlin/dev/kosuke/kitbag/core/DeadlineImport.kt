package dev.kosuke.kitbag.core

import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/**
 * Converts parsed [CalendarEvent]s into [Deadline]s with kind inference, whitespace-insensitive
 * course code matching, and idempotent re-import merging.
 */
object DeadlineImport {
    private val QUIZ_ENGLISH = Regex("\\b(quiz|quizzes)\\b")
    private val EXAM_ENGLISH = Regex("\\b(exam|exams|midterm|midterms|final|finals|test)\\b")
    private val PROJECT_ENGLISH = Regex("\\b(project|projects|capstone|thesis)\\b")

    fun guessKind(title: String): DeadlineKind {
        val lower = title.lowercase(Locale.ROOT)
        if (QUIZ_ENGLISH.containsMatchIn(lower) ||
            lower.contains("小テスト") ||
            lower.contains("クイズ")
        ) {
            return DeadlineKind.QUIZ
        }
        if (EXAM_ENGLISH.containsMatchIn(lower) ||
            lower.contains("試験") ||
            lower.contains("中間") ||
            lower.contains("期末") ||
            lower.contains("テスト")
        ) {
            return DeadlineKind.EXAM
        }
        if (PROJECT_ENGLISH.containsMatchIn(lower) ||
            lower.contains("プロジェクト") ||
            lower.contains("卒業研究")
        ) {
            return DeadlineKind.PROJECT
        }
        return DeadlineKind.ASSIGNMENT
    }

    fun matchCourse(text: String, courses: List<Course>): Course? {
        val squashedText = squash(text)
        if (squashedText.isEmpty()) return null
        return courses
            .mapNotNull { course ->
                val squashedCode = squash(course.code)
                if (squashedCode.isEmpty()) null else course to squashedCode
            }
            .sortedByDescending { (_, squashedCode) -> squashedCode.length }
            .firstOrNull { (_, squashedCode) -> squashedText.contains(squashedCode) }
            ?.first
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

                val matchedCourseID = event.kitbagCourse?.let { matchCourse(it, courses)?.id }
                    ?: matchCourse("${event.title} ${event.notes}", courses)?.id

                val note = stripKitbagCoursePrefix(event.notes, event.kitbagCourse)

                val alerts = previous?.alerts ?: DeadlineAlert.normalized(
                    defaultAlerts(kind),
                    hasTime = (time != null),
                )

                imported.add(
                    Deadline(
                        id = previous?.id ?: UUID.randomUUID(),
                        title = event.title,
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

        return imported
    }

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
