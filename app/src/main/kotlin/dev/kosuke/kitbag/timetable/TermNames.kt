package dev.kosuke.kitbag.timetable

import android.content.Context
import dev.kosuke.kitbag.R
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
