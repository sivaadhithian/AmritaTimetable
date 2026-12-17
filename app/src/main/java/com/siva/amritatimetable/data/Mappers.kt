package com.siva.amritatimetable.data

import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.CalendarEvent
import com.siva.amritatimetable.core.DayOverride
import com.siva.amritatimetable.core.OverrideKind
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.EntryType
import com.siva.amritatimetable.core.EventSource
import com.siva.amritatimetable.core.EventType
import com.siva.amritatimetable.core.ReminderItem
import com.siva.amritatimetable.core.cleanRoom
import java.time.DayOfWeek
import java.time.LocalDate

// ---- timetable entries ------------------------------------------------------

fun Entry.toEntity() = EntryEntity(
    dayOrder = dayOrder.value,
    startSlot = startSlot,
    spanSlots = spanSlots,
    courseCode = courseCode,
    type = type.name,
    room = cleanRoom(room)
)

fun EntryEntity.toCore() = Entry(
    dayOrder = DayOfWeek.of(dayOrder),
    startSlot = startSlot,
    spanSlots = spanSlots,
    courseCode = courseCode,
    type = EntryType.entries.firstOrNull { it.name == type } ?: EntryType.CLASS,
    room = cleanRoom(room)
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

// ---- event types and calendar events ---------------------------------------

fun EventType.toEntity() = EventTypeEntity(id = id, name = name, colorArgb = colorArgb, sortOrder = sortOrder)

fun EventTypeEntity.toCore() = EventType(id = id, name = name, colorArgb = colorArgb, sortOrder = sortOrder)

/** id -> type, for looking up the type of each saved event. */
fun List<EventTypeEntity>.toTypeMap(): Map<String, EventType> = associate { it.id to it.toCore() }

fun CalendarEvent.toEntity() = CalendarEventEntity(
    id = id,
    date = date.toString(),
    type = type.id,
    text = text,
    source = source.name,
    startTime = time?.toString()
)

/**
 * `types` is every saved type by id. An id that is not in it (a deleted or unknown type) becomes a
 * Note; an unknown source becomes User; a broken date means the row is skipped (null).
 */
fun CalendarEventEntity.toCore(types: Map<String, EventType> = EventType.defaultsById): CalendarEvent? = runCatching {
    CalendarEvent(
        id = id,
        date = LocalDate.parse(date),
        type = types[type] ?: EventType.NOTE,
        text = text,
        source = EventSource.entries.firstOrNull { it.name == source } ?: EventSource.USER,
        time = startTime?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }
    )
}.getOrNull()

fun List<CalendarEventEntity>.toCoreEvents(types: Map<String, EventType> = EventType.defaultsById): List<CalendarEvent> =
    mapNotNull { it.toCore(types) }

// ---- reminders ---------------------------------------------------------------

/**
 * A broken added-date means the reminder is treated as added long ago. A broken end date means
 * the reminder shows always (better than silently losing it).
 */
fun ReminderEntity.toItem() = ReminderItem(
    id = id,
    courseCode = courseCode,
    text = text,
    createdOn = runCatching { LocalDate.parse(createdOn) }.getOrDefault(LocalDate.of(2000, 1, 1)),
    lastDay = lastDay?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
)

// ---- changes for one date -----------------------------------------------------

fun DayOverride.toEntity() = DayOverrideEntity(
    date = date.toString(),
    startSlot = startSlot,
    kind = kind.name,
    courseCode = courseCode
)

/** A row with a broken date or an unknown kind is skipped (null). */
fun DayOverrideEntity.toCore(): DayOverride? = runCatching {
    DayOverride(
        date = LocalDate.parse(date),
        startSlot = startSlot,
        kind = OverrideKind.valueOf(kind),
        courseCode = courseCode
    )
}.getOrNull()
