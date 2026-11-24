package dev.kosuke.kitbag.core

/**
 * Single course entry parsed from a university grade list report.
 */
data class ReportedCourse(
    val name: String,
    val credits: Double,
    val grade: String?,
    val countsInGPA: Boolean,
    val year: Int,
    val semester: Semester,
) {
    enum class Semester(val rawValue: String) {
        FIRST("first"),
        SECOND("second"),
    }
}

/**
 * Parses extracted grade list lines into [ReportedCourse] entries.
 */
object GradeReportParser {
    private val gradedRowRegex = Regex(
        """^(?:(.*?)\s+)?(\d+(?:\.\d+)?)\s+(\S+)\s+(?:(○)\s+)?((?:19|20)\d{2})\s+(First|Second)\b.*$""",
        RegexOption.IGNORE_CASE,
    )
    private val openRowRegex = Regex("""^[*※]\s*(\d+(?:\.\d+)?)\s+(.+)$""")
    private val termLineRegex = Regex("""^((?:19|20)\d{2})\s+(First|Second)\b.*$""", RegexOption.IGNORE_CASE)

    fun parse(lines: List<String>): List<ReportedCourse>? {
        val courses = ArrayList<ReportedCourse>()
        var sawHeader = false
        var previousLine: String? = null
        var index = 0

        while (index < lines.size) {
            val trimmed = lines[index].trim()
            if (trimmed == "Grade list" || trimmed.contains("Grade list")) {
                sawHeader = true
                previousLine = null
                index++
                continue
            }
            if (!sawHeader) {
                index++
                continue
            }
            if (trimmed.startsWith("Summary of acquired credits")) {
                break
            }
            if (trimmed.isEmpty() || trimmed.startsWith("(Note)")) {
                previousLine = null
                index++
                continue
            }

            val openMatch = openRowRegex.matchEntire(trimmed)
            if (openMatch != null && index + 1 < lines.size) {
                val nextTrimmed = lines[index + 1].trim()
                val termMatch = termLineRegex.matchEntire(nextTrimmed)
                if (termMatch != null) {
                    val credits = openMatch.groupValues[1].toDoubleOrNull()
                    val name = openMatch.groupValues[2].trim()
                    val year = termMatch.groupValues[1].toIntOrNull()
                    val semester = parseSemester(termMatch.groupValues[2])
                    if (credits != null && name.isNotEmpty() && year != null) {
                        courses.add(
                            ReportedCourse(
                                name = name,
                                credits = credits,
                                grade = null,
                                countsInGPA = true,
                                year = year,
                                semester = semester,
                            ),
                        )
                        previousLine = null
                        index += 2
                        continue
                    }
                }
            }

            val gradedMatch = gradedRowRegex.matchEntire(trimmed)
            if (gradedMatch != null) {
                val prefix = gradedMatch.groupValues[1].trim()
                val credits = gradedMatch.groupValues[2].toDoubleOrNull()
                val grade = gradedMatch.groupValues[3]
                val countsInGPA = gradedMatch.groupValues[4] == "○"
                val year = gradedMatch.groupValues[5].toIntOrNull()
                val semester = parseSemester(gradedMatch.groupValues[6])

                val name = when {
                    prefix.isNotEmpty() && previousLine != null -> {
                        if (prefix.first().isLowerCase()) {
                            "$previousLine$prefix"
                        } else {
                            "$previousLine $prefix"
                        }
                    }
                    prefix.isNotEmpty() -> prefix
                    else -> previousLine ?: ""
                }.trim()

                if (credits != null && name.isNotEmpty() && year != null) {
                    courses.add(
                        ReportedCourse(
                            name = name,
                            credits = credits,
                            grade = grade,
                            countsInGPA = countsInGPA,
                            year = year,
                            semester = semester,
                        ),
                    )
                    previousLine = null
                    index++
                    continue
                }
            }

            previousLine = trimmed
            index++
        }

        if (!sawHeader || courses.isEmpty()) {
            return null
        }
        return courses
    }

    private fun parseSemester(token: String): ReportedCourse.Semester =
        if (token.equals("First", ignoreCase = true)) {
            ReportedCourse.Semester.FIRST
        } else {
            ReportedCourse.Semester.SECOND
        }
}

/**
 * Courses grouped by academic year and semester, ordered oldest first.
 */
data class ReportedTerm(
    val year: Int,
    val semester: ReportedCourse.Semester,
    val courses: List<ReportedCourse>,
) {
    val title: String
        get() {
            val label = if (semester == ReportedCourse.Semester.FIRST) "First" else "Second"
            return "$year $label semester"
        }

    val season: Season
        get() = when (semester) {
            ReportedCourse.Semester.FIRST -> Season.SPRING
            ReportedCourse.Semester.SECOND -> Season.FALL
        }

    companion object {
        fun group(courses: List<ReportedCourse>): List<ReportedTerm> {
            val grouped = LinkedHashMap<Pair<Int, ReportedCourse.Semester>, MutableList<ReportedCourse>>()
            for (course in courses) {
                grouped.getOrPut(course.year to course.semester) { ArrayList() }.add(course)
            }
            return grouped.entries
                .sortedWith(compareBy<Map.Entry<Pair<Int, ReportedCourse.Semester>, *>> { it.key.first }.thenBy { it.key.second })
                .map { (key, list) ->
                    ReportedTerm(
                        year = key.first,
                        semester = key.second,
                        courses = list,
                    )
                }
        }
    }
}
