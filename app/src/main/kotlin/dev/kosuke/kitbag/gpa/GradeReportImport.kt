package dev.kosuke.kitbag.gpa

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.CourseColor
import dev.kosuke.kitbag.core.GPAMode
import dev.kosuke.kitbag.core.GradeReportParser
import dev.kosuke.kitbag.core.GradeScale
import dev.kosuke.kitbag.core.ReportedCourse
import dev.kosuke.kitbag.core.ReportedTerm
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.timetable.TimetableStore
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Abstraction for extracting plain text lines from a PDF input stream.
 */
fun interface PdfTextExtractor {
    fun extractLines(input: InputStream): List<String>
}

/**
 * Apache PDFBox-Android text extractor with lazy thread-safe resource initialization.
 */
class PdfBoxTextExtractor(
    private val context: Context,
) : PdfTextExtractor {
    override fun extractLines(input: InputStream): List<String> {
        ensureInitialized(context)
        return PDDocument.load(input).use { document ->
            PDFTextStripper().getText(document).lines()
        }
    }

    companion object {
        private val initialized = AtomicBoolean(false)
        private val initLock = Any()

        fun ensureInitialized(context: Context) {
            if (initialized.get()) return
            synchronized(initLock) {
                if (!initialized.get()) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized.set(true)
                }
            }
        }
    }
}

/**
 * Reads grade report PDFs and idempotently merges grouped terms into [TimetableStore].
 */
object GradeReportImporter {
    data class ImportSummary(
        val terms: Int,
        val courses: Int,
    )

    fun read(
        input: InputStream,
        extractor: PdfTextExtractor,
    ): List<ReportedCourse>? {
        val lines = extractor.extractLines(input)
        return GradeReportParser.parse(lines)
    }

    fun apply(
        terms: List<ReportedTerm>,
        store: TimetableStore,
        titleFor: (ReportedTerm) -> String = { it.title },
    ): ImportSummary {
        var courseCount = 0
        store.updateLibrary { library ->
            var next = library
            for (reportedTerm in terms) {
                val existing = findMatchingGradesOnlyTerm(next.timetables, reportedTerm)
                val mergedCourses = mergeCourses(existing?.courses.orEmpty(), reportedTerm.courses)
                courseCount += reportedTerm.courses.size
                val updatedTerm = Timetable(
                    id = existing?.id ?: UUID.randomUUID(),
                    title = titleFor(reportedTerm),
                    year = reportedTerm.year,
                    season = reportedTerm.season,
                    startDate = existing?.startDate,
                    endDate = existing?.endDate,
                    courses = mergedCourses,
                    gradeScaleID = GradeScale.japanAA.id,
                    countsInCumulativeGPA = existing?.countsInCumulativeGPA ?: true,
                    gradesOnly = true,
                )
                next = next.upserted(updatedTerm)
            }
            next
        }
        return ImportSummary(terms = terms.size, courses = courseCount)
    }

    private fun findMatchingGradesOnlyTerm(
        existingTerms: List<Timetable>,
        reportedTerm: ReportedTerm,
    ): Timetable? {
        existingTerms.firstOrNull {
            it.gradesOnly && it.title == reportedTerm.title
        }?.let { return it }

        existingTerms.firstOrNull {
            it.gradesOnly && it.title.endsWith(reportedTerm.title)
        }?.let { return it }

        // The name depends on the language at the time of the import; the year and season do not.
        return existingTerms.firstOrNull {
            it.gradesOnly && it.year == reportedTerm.year && it.season == reportedTerm.season
        }
    }

    private fun mergeCourses(
        existingCourses: List<Course>,
        reportedCourses: List<ReportedCourse>,
    ): List<Course> {
        val mutable = existingCourses.toMutableList()
        val palette = CourseColor.entries
        reportedCourses.forEachIndexed { index, reported ->
            val gpaMode = if (reported.countsInGPA) GPAMode.COUNTED else GPAMode.EXCLUDED
            val matchIndex = mutable.indexOfFirst { it.code == reported.name }
            if (matchIndex >= 0) {
                val current = mutable[matchIndex]
                mutable[matchIndex] = current.copy(
                    credits = reported.credits,
                    grade = reported.grade,
                    gpaMode = gpaMode,
                )
            } else {
                mutable.add(
                    Course(
                        code = reported.name,
                        color = palette[index % palette.size],
                        credits = reported.credits,
                        grade = reported.grade,
                        gpaMode = gpaMode,
                    ),
                )
            }
        }
        return mutable
    }
}
