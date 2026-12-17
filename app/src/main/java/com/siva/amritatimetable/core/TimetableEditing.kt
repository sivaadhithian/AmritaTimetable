package com.siva.amritatimetable.core

import java.time.DayOfWeek
import java.time.LocalTime

/**
 * One row of the editor for a single day.
 * A class that covers slots 5 and 6 is ONE row (startSlot = 5, endSlot = 6).
 * Slots covered by an earlier multi-slot class get no row of their own.
 */
data class SlotRow(
    val startSlot: Int,
    val endSlot: Int,
    val start: LocalTime,
    val end: LocalTime,
    val entry: Entry?,
    val isBreak: Boolean
)

/** The rows the editor shows for one day, from the first slot to the last. */
fun daySlotRows(entries: List<Entry>, slots: List<SlotTime>, dayOrder: DayOfWeek): List<SlotRow> {
    val dayEntries = entries.filter { it.dayOrder == dayOrder }
    val sorted = slots.sortedBy { it.index }
    val rows = mutableListOf<SlotRow>()
    var coveredUntil = -1

    for (slot in sorted) {
        if (slot.index <= coveredUntil) continue

        if (slot.isBreak) {
            rows.add(SlotRow(slot.index, slot.index, slot.start, slot.end, null, true))
            continue
        }

        val entry = dayEntries.firstOrNull { it.startSlot == slot.index }
        if (entry == null) {
            rows.add(SlotRow(slot.index, slot.index, slot.start, slot.end, null, false))
        } else {
            val lastIndex = entry.startSlot + maxOf(entry.spanSlots, 1) - 1
            val lastSlot = sorted.firstOrNull { it.index == lastIndex } ?: slot
            rows.add(SlotRow(slot.index, lastSlot.index, slot.start, lastSlot.end, entry, false))
            coveredUntil = lastSlot.index
        }
    }
    return rows
}

/**
 * Checks whether `candidate` can be saved.
 * Returns null when it is fine, otherwise a short message for the person editing.
 * `replacing` is the entry being edited (it is allowed to overlap itself).
 */
fun validatePlacement(
    entries: List<Entry>,
    slots: List<SlotTime>,
    candidate: Entry,
    replacing: Entry? = null
): String? {
    if (candidate.courseCode.isBlank()) return "Enter a course code"
    if (candidate.spanSlots < 1) return "A class needs at least 1 slot"

    val byIndex = slots.associateBy { it.index }
    val lastSlot = candidate.startSlot + candidate.spanSlots - 1
    for (index in candidate.startSlot..lastSlot) {
        val slot = byIndex[index] ?: return "That would run past the last slot of the day"
        if (slot.isBreak) return "Slot $index is a break, so it can't hold a class"
    }

    val clash = entries.firstOrNull { other ->
        other != replacing &&
            other.dayOrder == candidate.dayOrder &&
            other.startSlot <= lastSlot &&
            other.startSlot + other.spanSlots - 1 >= candidate.startSlot
    }
    if (clash != null) return "Overlaps with ${clash.courseCode} in slot ${clash.startSlot}"

    return null
}

/** The timetable after saving `candidate`, removing `replacing` first if there is one. */
fun applyPlacement(entries: List<Entry>, candidate: Entry, replacing: Entry? = null): List<Entry> {
    val list = entries.toMutableList()
    if (replacing != null) list.remove(replacing)
    list.add(candidate)
    return list
}

/** The timetable without `entry`. */
fun removeEntry(entries: List<Entry>, entry: Entry): List<Entry> {
    val list = entries.toMutableList()
    list.remove(entry)
    return list
}
