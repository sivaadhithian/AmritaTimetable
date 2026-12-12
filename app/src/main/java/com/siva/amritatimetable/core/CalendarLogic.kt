package com.siva.amritatimetable.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private fun dayName(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

/**
 * The cells of a month calendar, Monday first. Cells before the 1st and after the last day are null,
 * so the list always fills whole weeks (its size is a multiple of 7).
 */
fun monthGrid(month: YearMonth): List<LocalDate?> {
    val cells = mutableListOf<LocalDate?>()
    repeat(month.atDay(1).dayOfWeek.value - 1) { cells.add(null) }
    for (dayOfMonth in 1..month.lengthOfMonth()) cells.add(month.atDay(dayOfMonth))
    while (cells.size % 7 != 0) cells.add(null)
    return cells
}

/** Words for what kind of day this is, e.g. "Holiday: Diwali" or "Follows Monday timetable". */
fun describeDayType(type: DayType, date: LocalDate): String = when (type) {
    is DayType.Holiday ->
        if (type.name.startsWith("No classes", ignoreCase = true)) type.name else "Holiday: ${type.name}"
    is DayType.Weekend -> "Weekend · no classes"
    is DayType.Working ->
        if (type.dayOrder == date.dayOfWeek) {
            "Regular ${dayName(date.dayOfWeek)} timetable"
        } else {
            "Follows ${dayName(type.dayOrder)} timetable"
        }
}

/**
 * Turns what the person typed in the day editor into a CalendarDay to save.
 * Returns null when nothing is set, which means "remove this date from the calendar".
 * - Blank text counts as not set.
 * - A holiday cancels the timetable choice (a holiday has no classes).
 * - Choosing the date's own weekday, or Saturday/Sunday, is the same as "normal", so it is dropped.
 */
fun buildCalendarDay(
    date: LocalDate,
    holidayName: String,
    dayOrder: DayOfWeek?,
    note: String
): CalendarDay? {
    val holiday = holidayName.trim().ifEmpty { null }
    val cleanNote = note.trim().ifEmpty { null }
    val order = dayOrder
        ?.takeIf { it.value <= 5 && it != date.dayOfWeek && holiday == null }

    if (holiday == null && order == null && cleanNote == null) return null
    return CalendarDay(date = date, dayOrder = order, holidayName = holiday, importantNote = cleanNote)
}
