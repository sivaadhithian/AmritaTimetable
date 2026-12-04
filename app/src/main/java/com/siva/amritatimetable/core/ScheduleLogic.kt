package com.siva.amritatimetable.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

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
 * - Back-to-back blocks of the same course and type merge into one.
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
                ClassBlock(entry.courseCode, entry.type, covered.first().start, covered.last().end)
            }
        }
        .sortedBy { it.start }

    val merged = mutableListOf<ClassBlock>()
    for (block in raw) {
        val last = merged.lastOrNull()
        if (last != null &&
            last.courseCode == block.courseCode &&
            last.type == block.type &&
            last.end == block.start
        ) {
            merged[merged.size - 1] = last.copy(end = block.end)
        } else {
            merged.add(block)
        }
    }
    return merged
}

/** The first class on or after fromDate, looking at most maxDays ahead. */
fun findNextClass(
    fromDate: LocalDate,
    timetable: Timetable,
    calendar: Map<LocalDate, CalendarDay>,
    maxDays: Int = 14
): UpcomingClass? {
    for (offset in 0 until maxDays) {
        val date = fromDate.plusDays(offset.toLong())
        val type = resolveDayType(date, calendar)
        if (type is DayType.Working) {
            val first = blocksFor(timetable, type.dayOrder).firstOrNull()
            if (first != null) return UpcomingClass(date, first)
        }
    }
    return null
}

/** The heart of the app: what is happening at `now`, what is next, and when it changes. */
fun computeStatus(
    now: LocalDateTime,
    timetable: Timetable,
    calendar: Map<LocalDate, CalendarDay>
): ScheduleStatus {
    val today = now.toLocalDate()
    val time = now.toLocalTime()
    val dayType = resolveDayType(today, calendar)
    val midnight = today.plusDays(1).atStartOfDay()
    val firstClassOnLaterDay = { findNextClass(today.plusDays(1), timetable, calendar) }

    val todayBlocks =
        if (dayType is DayType.Working) blocksFor(timetable, dayType.dayOrder) else emptyList()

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
