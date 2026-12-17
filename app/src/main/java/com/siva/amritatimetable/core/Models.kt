package com.siva.amritatimetable.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** What kind of block a timetable cell is. */
enum class EntryType { CLASS, LAB, MENTORING, ELECTIVE }

/**
 * One numbered period of the day (Slot 1, Slot 2 ...).
 * A break such as lunch is a slot with isBreak = true, so it can never hold a class.
 * The short interval break is NOT a slot: it is just the gap between slot 3 and slot 4.
 */
data class SlotTime(
    val index: Int,
    val start: LocalTime,
    val end: LocalTime,
    val isBreak: Boolean = false
)

/**
 * One cell (or merged cell) of the weekly timetable.
 * dayOrder is the weekday whose timetable this belongs to (Monday order, Tuesday order ...).
 * A lab that covers slots 5 and 6 is ONE entry with startSlot = 5 and spanSlots = 2.
 */
data class Entry(
    val dayOrder: DayOfWeek,
    val startSlot: Int,
    val spanSlots: Int = 1,
    val courseCode: String,
    val type: EntryType = EntryType.CLASS,
    /** The classroom, e.g. "AB III - C102". Null when the student has not entered one. */
    val room: String? = null
)

data class Timetable(
    val slots: List<SlotTime>,
    val entries: List<Entry>
)

/**
 * Academic calendar information for one date.
 * dayOrder = "follow this weekday's timetable" (e.g. a Saturday that follows Monday).
 * holidayName = the date is a holiday.
 */
data class CalendarDay(
    val date: LocalDate,
    val dayOrder: DayOfWeek? = null,
    val holidayName: String? = null,
    val importantNote: String? = null
)

/** A class on a specific day, after merging spans and back-to-back slots. */
data class ClassBlock(
    val courseCode: String,
    val type: EntryType,
    val start: LocalTime,
    val end: LocalTime,
    /** The classroom of this class, or null when none was entered. */
    val room: String? = null
)

/** The default Amrita slot times. They can be replaced if a timetable uses different ones. */
object AmritaSlots {
    private fun t(h: Int, m: Int) = LocalTime.of(h, m)

    val default: List<SlotTime> = listOf(
        SlotTime(1, t(8, 0), t(8, 50)),
        SlotTime(2, t(8, 50), t(9, 40)),
        SlotTime(3, t(9, 40), t(10, 30)),
        // 10:30 - 10:45 interval break: a gap, not a slot
        SlotTime(4, t(10, 45), t(11, 35)),
        SlotTime(5, t(11, 35), t(12, 25)),
        SlotTime(6, t(12, 25), t(13, 15)),
        SlotTime(7, t(13, 15), t(14, 5), isBreak = true), // lunch
        SlotTime(8, t(14, 5), t(14, 55)),
        SlotTime(9, t(14, 55), t(15, 45)),
        SlotTime(10, t(15, 45), t(16, 35)),
        SlotTime(11, t(16, 35), t(17, 25))
    )
}
