package dev.kosuke.kitbag.support

import android.content.Context
import android.text.format.DateFormat
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.TimeOfDay
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

/** A calendar date as people write it in [locale], for lists, widgets and notifications. */
fun LocalDate.displayText(locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(toJavaLocalDate())

/** A date written with the fields of [skeleton] (for example "MMMMd") in the order and form [locale] uses. */
fun LocalDate.format(skeleton: String, locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(toJavaLocalDate())

/** A time of day as the device writes it: with 24 hours, or with AM and PM. */
fun TimeOfDay.displayText(context: Context): String {
    val time = GregorianCalendar(2000, Calendar.JANUARY, 1, hour % 24, minute)
    return DateFormat.getTimeFormat(context).format(time.time)
}

/** `8 AM`, `1 PM`: always the 12-hour clock, as the printed timetable is written. */
fun hourLabel(hour: Int, locale: Locale = Locale.getDefault()): String {
    val time = GregorianCalendar(2000, Calendar.JANUARY, 1, hour, 0)
    return java.text.SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "ha"), locale).format(time.time)
}
