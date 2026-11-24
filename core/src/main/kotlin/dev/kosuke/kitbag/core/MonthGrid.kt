package dev.kosuke.kitbag.core

/**
 * Calendar month grid (4..6 rows of 7 days) aligned to configurable firstWeekday with month shifting.
 */
data class MonthGrid(
    val month: LocalDate,
    val weeks: List<List<LocalDate>>,
) {
    fun contains(day: LocalDate): Boolean =
        day.year == month.year && day.month == month.month

    fun shifted(months: Int, firstWeekday: Weekday = Weekday.SUNDAY): MonthGrid {
        val totalMonths = month.year * 12 + (month.month - 1) + months
        val targetYear = Math.floorDiv(totalMonths, 12)
        val targetMonth = Math.floorMod(totalMonths, 12) + 1
        return containing(LocalDate(targetYear, targetMonth, 1), firstWeekday = firstWeekday)
    }

    companion object {
        fun containing(day: LocalDate, firstWeekday: Weekday = Weekday.SUNDAY): MonthGrid {
            val firstOfMonth = LocalDate(day.year, day.month, 1)
            val leading = Math.floorMod(firstOfMonth.weekday().rawValue - firstWeekday.rawValue, 7)
            val daysInMonth = firstOfMonth.toJavaLocalDate().lengthOfMonth()
            val weekCount = (leading + daysInMonth + 6) / 7
            val gridStart = firstOfMonth.addingDays(-leading)
            val weeks = (0 until weekCount).map { week ->
                (0 until 7).map { offset ->
                    gridStart.addingDays(week * 7 + offset)
                }
            }
            return MonthGrid(month = firstOfMonth, weeks = weeks)
        }

        fun columnOrder(firstWeekday: Weekday): List<Weekday> =
            (0 until 7).map { offset ->
                val raw = Math.floorMod((firstWeekday.rawValue - 1) + offset, 7) + 1
                Weekday.fromRawValue(raw)!!
            }
    }
}
