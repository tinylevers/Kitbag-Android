package dev.kosuke.kitbag.timetable

import android.content.Context
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Season
import dev.kosuke.kitbag.core.Timetable

/** What a term is called in lists and file names, as on iOS: "2026 Fall" when the year and season are set. */
fun Timetable.termName(context: Context): String {
    // A term made from a grade report keeps the title it was given (it says which school's semester it is).
    if (gradesOnly && title.isNotEmpty()) return title
    val termYear = year
    val termSeason = season
    if (termYear != null && termSeason != null) return "$termYear ${context.getString(termSeason.labelRes)}"
    return title.ifEmpty { context.getString(R.string.timetable_untitled_term) }
}

/** The heading of the printed page: the one that was written, or one made from the term's name. */
fun Timetable.pageHeading(context: Context): String =
    title.ifEmpty { context.getString(R.string.timetable_page_heading_fmt, termName(context)) }

val Season.labelRes: Int
    get() = when (this) {
        Season.SPRING -> R.string.season_spring
        Season.SUMMER -> R.string.season_summer
        Season.FALL -> R.string.season_fall
        Season.WINTER -> R.string.season_winter
    }

/** The season a month of the year falls in. */
fun seasonOfMonth(month: Int): Season = when (month) {
    in 1..5 -> Season.SPRING
    in 6..8 -> Season.SUMMER
    else -> Season.FALL
}

/** Plausible first and last days of classes, to start from; they are meant to be edited. */
fun Season.defaultDates(year: Int): Pair<LocalDate, LocalDate> = when (this) {
    Season.SPRING -> LocalDate(year, 1, 20) to LocalDate(year, 5, 10)
    Season.SUMMER -> LocalDate(year, 6, 1) to LocalDate(year, 8, 15)
    Season.FALL -> LocalDate(year, 9, 1) to LocalDate(year, 12, 20)
    Season.WINTER -> LocalDate(year, 1, 5) to LocalDate(year, 2, 28)
}
