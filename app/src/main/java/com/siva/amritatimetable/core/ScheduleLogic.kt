package com.siva.amritatimetable.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** What kind of day a date is, after applying the academic calendar. */
sealed class DayType {
    /** Classes follow this weekday's timetable (may differ from the real weekday). */
    data class Working(val dayOrder: DayOfWeek) : DayType()
    data class Holiday(val name: String) : DayType()
    object Weekend : DayType()
}

/** A class on a particular date. */
data class UpcomingClass(val date: LocalDate, val block: ClassBlock) {
    val startsAt: LocalDateTime get() = LocalDateTime.of(date, block.start)
    val endsAt: LocalDateTime get() = LocalDateTime.of(date, block.end)
}

enum class Phase {
    NO_CLASSES_TODAY,   // holiday, weekend, or an empty day
    BEFORE_FIRST_CLASS,
    IN_CLASS,
    BETWEEN_CLASSES,    // interval, lunch, or a free slot
    DAY_FINISHED
}

/**
 * Everything the notification, widget and alarms need.
 * nextChange = the moment this status stops being true (when to re-post / re-schedule).
 */
data class ScheduleStatus(
    val phase: Phase,
    val dayType: DayType,
    val current: ClassBlock?,
    val next: UpcomingClass?,
    val nextChange: LocalDateTime
)

/** Holiday beats a day-order override; an override beats the real weekday. */
fun resolveDayType(date: LocalDate, calendar: Map<LocalDate, CalendarDay>): DayType {
    val day = calendar[date]
    val holiday = day?.holidayName
    if (holiday != null) return DayType.Holiday(holiday)
    val override = day?.dayOrder
    if (override != null) return DayType.Working(override)
    return when (date.dayOfWeek) {
        DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> DayType.Weekend
        else -> DayType.Working(date.dayOfWeek)
    }
}

/**
 * The classes of one day order, sorted by time.
 * - A multi-slot entry (lab) becomes one block.
 * - Back-to-back blocks of the same course, type and room merge into one.
 * - Invalid entries (unknown slot, span below 1, touching a break slot) are ignored.
 */
fun blocksFor(timetable: Timetable, dayOrder: DayOfWeek): List<ClassBlock> {
    val slotByIndex = timetable.slots.associateBy { it.index }

    val raw = timetable.entries
        .filter { it.dayOrder == dayOrder }
        .mapNotNull { entry ->
            val covered = (entry.startSlot until entry.startSlot + entry.spanSlots)
                .mapNotNull { slotByIndex[it] }
            if (entry.spanSlots < 1 || covered.size != entry.spanSlots || covered.any { it.isBreak }) {
                null
            } else {
                ClassBlock(entry.courseCode, entry.type, covered.first().start, covered.last().end, cleanRoom(entry.room))
            }
        }
        .sortedBy { it.start }

    val merged = mutableListOf<ClassBlock>()
    for (block in raw) {
        val last = merged.lastOrNull()
        if (last != null &&
            last.courseCode == block.courseCode &&
            last.type == block.type &&
            last.room == block.room &&
            last.end == block.start
        ) {
            merged[merged.size - 1] = last.copy(end = block.end)
        } else {
            merged.add(block)
        }
    }
    return merged
}

/** What one box of the day's grid is. */
enum class SlotKind {
    CLASS, EMPTY, LUNCH, BREAK,

    /** A class that is cancelled for this one date. It is shown, but it is not a class any more. */
    CANCELLED
}

/**
 * One box in the full day grid. title is the course for a class, "-" for a free slot,
 * "Lunch" for the lunch slot and "Break" for the gap between two slots (the interval).
 * courseCode is set for a class. firstOfBlock is true on the first slot of a class that runs
 * over several slots (a lab), so reminders are shown once.
 */
data class DaySlot(
    val kind: SlotKind,
    val title: String,
    val start: LocalTime,
    val end: LocalTime,
    val courseCode: String? = null,
    val firstOfBlock: Boolean = false,
    /** 1, 2, 3 ... for a slot (lunch is slot 7); null for the break between slots. */
    val slotNumber: Int? = null,
    /** "Cancelled" or "Changed" when this class was changed for this one date; otherwise null. */
    val tag: String? = null,
    /** The classroom of a class slot; null for a free slot, lunch, a break or a cancelled class. */
    val room: String? = null
)

/**
 * Every box of the day in time order: each slot (a class or "-"), the lunch slot, and the break
 * between slots where there is a gap. A lab that covers two slots shows in both boxes.
 */
fun daySlotsFor(
    timetable: Timetable,
    dayOrder: DayOfWeek,
    courseNames: Map<String, String> = emptyMap(),
    /** The changes for this one date (already picked for it). A cancelled class still shows. */
    overrides: List<DayOverride> = emptyList()
): List<DaySlot> {
    val blocks = blocksFor(applyOverrides(timetable, dayOrder, overrides), dayOrder)

    // slot number -> the original entry, for the slots whose class was cancelled / changed today
    val cancelled = mutableMapOf<Int, Entry>()
    val changed = mutableSetOf<Int>()
    overrides.forEach { override ->
        val entry = timetable.entries.firstOrNull {
            it.dayOrder == dayOrder && it.startSlot == override.startSlot
        } ?: return@forEach
        val covered = entry.startSlot until entry.startSlot + entry.spanSlots
        if (override.kind == OverrideKind.CANCELLED) covered.forEach { cancelled[it] = entry } else changed.addAll(covered)
    }

    val result = mutableListOf<DaySlot>()
    var previousEnd: LocalTime? = null
    for (slot in timetable.slots.sortedBy { it.start }) {
        val gapStart = previousEnd
        if (gapStart != null && gapStart < slot.start) {
            result.add(DaySlot(SlotKind.BREAK, "Break", gapStart, slot.start))
        }
        if (slot.isBreak) {
            result.add(DaySlot(SlotKind.LUNCH, "Lunch", slot.start, slot.end, slotNumber = slot.index))
        } else {
            val block = blocks.firstOrNull { it.start <= slot.start && slot.end <= it.end }
            val cancelledEntry = cancelled[slot.index]
            result.add(
                if (block != null) {
                    DaySlot(
                        SlotKind.CLASS, blockTitle(block, courseNames), slot.start, slot.end,
                        block.courseCode, block.start == slot.start, slot.index,
                        tag = if (slot.index in changed) "Changed" else null,
                        room = block.room
                    )
                } else if (cancelledEntry != null) {
                    val original = ClassBlock(cancelledEntry.courseCode, cancelledEntry.type, slot.start, slot.end)
                    DaySlot(
                        SlotKind.CANCELLED, blockTitle(original, courseNames), slot.start, slot.end,
                        courseCode = cancelledEntry.courseCode, slotNumber = slot.index, tag = "Cancelled"
                    )
                } else {
                    DaySlot(SlotKind.EMPTY, "-", slot.start, slot.end, slotNumber = slot.index)
                }
            )
        }
        previousEnd = slot.end
    }
    return result
}

/** The first class on or after fromDate, looking at most maxDays ahead. */
fun findNextClass(
    fromDate: LocalDate,
    timetable: Timetable,
    calendar: Map<LocalDate, CalendarDay>,
    maxDays: Int = 14,
    overrides: List<DayOverride> = emptyList()
): UpcomingClass? {
    for (offset in 0 until maxDays) {
        val date = fromDate.plusDays(offset.toLong())
        val type = resolveDayType(date, calendar)
        if (type is DayType.Working) {
            val first = blocksFor(timetableOn(date, type, timetable, overrides), type.dayOrder).firstOrNull()
            if (first != null) return UpcomingClass(date, first)
        }
    }
    return null
}

/** The heart of the app: what is happening at `now`, what is next, and when it changes. */
fun computeStatus(
    now: LocalDateTime,
    timetable: Timetable,
    calendar: Map<LocalDate, CalendarDay>,
    overrides: List<DayOverride> = emptyList()
): ScheduleStatus {
    val today = now.toLocalDate()
    val time = now.toLocalTime()
    val dayType = resolveDayType(today, calendar)
    val midnight = today.plusDays(1).atStartOfDay()
    val firstClassOnLaterDay = { findNextClass(today.plusDays(1), timetable, calendar, overrides = overrides) }

    val todayBlocks =
        if (dayType is DayType.Working) blocksFor(timetableOn(today, dayType, timetable, overrides), dayType.dayOrder) else emptyList()

    if (todayBlocks.isEmpty()) {
        return ScheduleStatus(Phase.NO_CLASSES_TODAY, dayType, null, firstClassOnLaterDay(), midnight)
    }

    val current = todayBlocks.firstOrNull { time >= it.start && time < it.end }
    if (current != null) {
        val nextToday = todayBlocks.firstOrNull { it.start >= current.end }
        val next = if (nextToday != null) UpcomingClass(today, nextToday) else firstClassOnLaterDay()
        return ScheduleStatus(Phase.IN_CLASS, dayType, current, next, LocalDateTime.of(today, current.end))
    }

    val upcoming = todayBlocks.firstOrNull { it.start > time }
    if (upcoming != null) {
        val phase = if (upcoming == todayBlocks.first()) Phase.BEFORE_FIRST_CLASS else Phase.BETWEEN_CLASSES
        return ScheduleStatus(phase, dayType, null, UpcomingClass(today, upcoming), LocalDateTime.of(today, upcoming.start))
    }

    return ScheduleStatus(Phase.DAY_FINISHED, dayType, null, firstClassOnLaterDay(), midnight)
}