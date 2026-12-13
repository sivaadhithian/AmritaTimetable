package com.siva.amritatimetable.core

import java.time.DayOfWeek
import java.time.LocalDate

/** What happens to one class on one date. */
enum class OverrideKind { CANCELLED, REPLACED }

/**
 * A change to ONE class on ONE date only (the class is cancelled, or another course takes its place).
 * The weekly timetable itself is never touched, so the next week is back to normal.
 *
 * startSlot = the startSlot of the timetable entry that is changed (a lab that covers slots 5 and 6
 * has startSlot 5). courseCode = the course that takes the place, for REPLACED.
 */
data class DayOverride(
    val date: LocalDate,
    val startSlot: Int,
    val kind: OverrideKind,
    val courseCode: String? = null
)

/** The overrides that belong to one date. */
fun overridesOn(date: LocalDate, all: List<DayOverride>): List<DayOverride> =
    all.filter { it.date == date }

/** The timetable entry of `dayOrder` that covers slot number `slotIndex`, or null when it is free. */
fun entryCovering(timetable: Timetable, dayOrder: DayOfWeek, slotIndex: Int): Entry? =
    timetable.entries.firstOrNull {
        it.dayOrder == dayOrder && slotIndex >= it.startSlot && slotIndex < it.startSlot + it.spanSlots
    }

/**
 * The timetable as it is on a date with overrides: a cancelled entry is removed and a replaced one
 * gets its new course. `overrides` must already be the ones of that date.
 */
fun applyOverrides(timetable: Timetable, dayOrder: DayOfWeek, overrides: List<DayOverride>): Timetable {
    if (overrides.isEmpty()) return timetable
    val bySlot = overrides.associateBy { it.startSlot }
    val entries = timetable.entries.mapNotNull { entry ->
        val override = if (entry.dayOrder == dayOrder) bySlot[entry.startSlot] else null
        when {
            override == null -> entry
            override.kind == OverrideKind.CANCELLED -> null
            else -> override.courseCode?.let { entry.copy(courseCode = it) } ?: entry
        }
    }
    return timetable.copy(entries = entries)
}

/** The timetable to use for `date`: the weekly one, with that date's overrides applied on a working day. */
fun timetableOn(
    date: LocalDate,
    dayType: DayType,
    timetable: Timetable,
    overrides: List<DayOverride>
): Timetable =
    if (dayType is DayType.Working && overrides.isNotEmpty()) {
        applyOverrides(timetable, dayType.dayOrder, overridesOn(date, overrides))
    } else {
        timetable
    }
