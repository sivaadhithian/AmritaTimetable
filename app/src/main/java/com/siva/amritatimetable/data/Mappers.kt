package com.siva.amritatimetable.data

import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.EntryType
import java.time.DayOfWeek
import java.time.LocalDate

// ---- timetable entries ------------------------------------------------------

fun Entry.toEntity() = EntryEntity(
    dayOrder = dayOrder.value,
    startSlot = startSlot,
    spanSlots = spanSlots,
    courseCode = courseCode,
    type = type.name
)

fun EntryEntity.toCore() = Entry(
    dayOrder = DayOfWeek.of(dayOrder),
    startSlot = startSlot,
    spanSlots = spanSlots,
    courseCode = courseCode,
    type = EntryType.entries.firstOrNull { it.name == type } ?: EntryType.CLASS
)

/** Converts saved rows to core entries, skipping any row with a broken day number. */
fun List<EntryEntity>.toCoreEntries(): List<Entry> =
    mapNotNull { runCatching { it.toCore() }.getOrNull() }

// ---- calendar days ----------------------------------------------------------

fun CalendarDay.toEntity() = CalendarDayEntity(
    date = date.toString(),
    dayOrder = dayOrder?.value,
    holidayName = holidayName,
    importantNote = importantNote
)

fun CalendarDayEntity.toCore(): CalendarDay? = runCatching {
    CalendarDay(
        date = LocalDate.parse(date),
        dayOrder = dayOrder?.let { DayOfWeek.of(it) },
        holidayName = holidayName,
        importantNote = importantNote
    )
}.getOrNull()

/** Converts saved rows to the lookup map that computeStatus() expects. */
fun List<CalendarDayEntity>.toCalendarMap(): Map<LocalDate, CalendarDay> =
    mapNotNull { it.toCore() }.associateBy { it.date }
