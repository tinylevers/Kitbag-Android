package dev.kosuke.kitbag.support

import dev.kosuke.kitbag.core.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** A calendar date as people write it in [locale], for lists, widgets and notifications. */
fun LocalDate.displayText(locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(toJavaLocalDate())
