package com.siva.amritatimetable.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A kind of important date, with its own name and colour. Four come built in (Test, Lab evaluation,
 * Submission, Note) and the student can add as many more as they like. `id` is what is saved with
 * each event, so renaming or recolouring a type changes every event of that type at once.
 * `sortOrder` decides which type colours a date when several are on it (lowest wins).
 */
data class EventType(
    val id: String,
    val name: String,
    val colorArgb: Int,
    val sortOrder: Int = 0
) {
    companion object {
        val TEST = EventType("TEST", "Test", 0xFFFFF3A8.toInt(), 0)
        val LAB_EVALUATION = EventType("LAB_EVALUATION", "Lab evaluation", 0xFFFFCC80.toInt(), 1)
        val SUBMISSION = EventType("SUBMISSION", "Submission", 0xFFC8E6C9.toInt(), 2)
        val NOTE = EventType("NOTE", "Note", 0xFFE0E0E0.toInt(), 3)

        /** The built-in types, in the order they are listed. They can be edited but not deleted. */
        val defaults: List<EventType> = listOf(TEST, LAB_EVALUATION, SUBMISSION, NOTE)

        val defaultsById: Map<String, EventType> = defaults.associateBy { it.id }

        fun isBuiltIn(id: String): Boolean = id in defaultsById
    }
}

/** USER = typed in by the student, IMPORTED = from the built-in academic calendar. */
enum class EventSource { USER, IMPORTED }

data class CalendarEvent(
    val id: Long,
    val date: LocalDate,
    val type: EventType,
    val text: String,
    val source: EventSource = EventSource.USER,
    /** The time of day the event happens (a test at 2:30 PM), or null when it has no time. */
    val time: LocalTime? = null
)

const val MAX_EVENT_TEXT_LENGTH = 60

fun eventTypeLabel(type: EventType): String = type.name

const val MAX_EVENT_TYPE_NAME_LENGTH = 20
const val MAX_EVENT_TYPES = 20

/** The colours offered when making or editing an event type. */
val EVENT_TYPE_PALETTE: List<Int> = listOf(
    0xFFFFF3A8, 0xFFC8E6C9, 0xFFFFCC80, 0xFFBBDEFB, 0xFFE1BEE7, 0xFFB2DFDB,
    0xFFF0F4C3, 0xFFFFCCBC, 0xFFC5CAE9, 0xFFB2EBF2, 0xFFD7CCC8, 0xFFE0E0E0
).map { it.toInt() }

/** A fresh id for a type the student makes. */
fun newEventTypeId(): String = "custom_" + java.util.UUID.randomUUID().toString().take(8)

/**
 * Returns null when the name is fine, otherwise the reason. `editingId` is the type being edited,
 * so that keeping its own name is not a clash.
 */
fun validateEventTypeName(name: String, existing: List<EventType>, editingId: String? = null): String? {
    val clean = name.trim()
    if (clean.isEmpty()) return "Give the type a name"
    if (clean.length > MAX_EVENT_TYPE_NAME_LENGTH) return "At most $MAX_EVENT_TYPE_NAME_LENGTH characters"
    if (existing.any { it.id != editingId && it.name.equals(clean, ignoreCase = true) }) {
        return "A type with this name already exists"
    }
    return null
}

/** Returns null when the text is fine, otherwise the reason. */
fun validateEvent(text: String): String? {
    val clean = text.trim()
    if (clean.isEmpty()) return "Write a short description"
    if (clean.length > MAX_EVENT_TEXT_LENGTH) return "At most $MAX_EVENT_TEXT_LENGTH characters"
    return null
}

/** The events of one date, in the order of their types (Test first, then the student's own types), then by text. */
fun eventsOn(date: LocalDate, events: List<CalendarEvent>): List<CalendarEvent> =
    events.filter { it.date == date }
        .sortedWith(compareBy({ it.type.sortOrder }, { it.text.lowercase() }))

/**
 * The type that colours a calendar box, or null when the date has none. Every type colours its dates
 * except the built-in Note; when several are on one date, the one listed first wins.
 */
fun cellEventType(date: LocalDate, events: List<CalendarEvent>): EventType? =
    events.filter { it.date == date && it.type.id != EventType.NOTE.id }
        .map { it.type }
        .minByOrNull { it.sortOrder }

// ---- the "next days" list -------------------------------------------------------

/** A holiday, a day that follows another weekday's timetable, or an event (see `UpcomingItem.type`). */
enum class ItemKind { HOLIDAY, TIMETABLE_CHANGE, EVENT }

/** One line of the upcoming list. Several days in a row with the same holiday become one item. */
data class UpcomingItem(
    val start: LocalDate,
    val end: LocalDate,
    val kind: ItemKind,
    val text: String,
    val type: EventType? = null,
    /** The event behind an EVENT item, so the list can offer to edit or remove it. Null for holidays and changes. */
    val event: CalendarEvent? = null
)

private val kindOrder = listOf(ItemKind.HOLIDAY, ItemKind.TIMETABLE_CHANGE, ItemKind.EVENT)

private val listDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

private fun isWeekend(date: LocalDate) =
    date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY

/**
 * Everything worth listing from `from` for `days` days: holidays, timetable changes and events.
 * With `yourEventsOnly` the list holds only the events the student added themselves: no holidays,
 * no timetable changes and nothing from the built-in academic calendar.
 * Holidays with the same name on neighbouring days (a weekend in between does not break a run)
 * are joined into one item, e.g. "Mon 11 Jan – Thu 14 Jan · Winter Break".
 */
fun upcomingItems(
    calendar: Map<LocalDate, CalendarDay>,
    events: List<CalendarEvent>,
    from: LocalDate,
    days: Int,
    yourEventsOnly: Boolean = false
): List<UpcomingItem> {
    val until = from.plusDays(days.toLong())
    fun inRange(date: LocalDate) = !date.isBefore(from) && date.isBefore(until)

    val holidays = calendar.values
        .filter { !yourEventsOnly && inRange(it.date) && !it.holidayName.isNullOrBlank() }
        .sortedBy { it.date }

    val items = mutableListOf<UpcomingItem>()

    // holidays, joined into runs
    val holidayDates = holidays.map { it.date }.toSet()
    var run: UpcomingItem? = null
    for (day in holidays) {
        val name = day.holidayName!!
        val current = run
        val joinable = current != null &&
                current.text == name &&
                generateSequence(current.end.plusDays(1)) { it.plusDays(1) }
                    .takeWhile { it.isBefore(day.date) }
                    .all { isWeekend(it) && it !in holidayDates }
        run = if (joinable) {
            current!!.copy(end = day.date)
        } else {
            if (current != null) items.add(current)
            UpcomingItem(day.date, day.date, ItemKind.HOLIDAY, name)
        }
    }
    run?.let { items.add(it) }

    // timetable changes (a holiday date has no classes, so it never also "follows" a timetable)
    calendar.values
        .filter { !yourEventsOnly && inRange(it.date) && it.dayOrder != null && it.holidayName.isNullOrBlank() }
        .forEach {
            val name = it.dayOrder!!.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)
            items.add(UpcomingItem(it.date, it.date, ItemKind.TIMETABLE_CHANGE, "Follows $name timetable"))
        }

    // events
    events.filter { inRange(it.date) && (!yourEventsOnly || it.source == EventSource.USER) }
        .forEach { items.add(UpcomingItem(it.date, it.date, ItemKind.EVENT, it.text, it.type, it)) }

    return items.sortedWith(
        compareBy(
            { it.start },
            { kindOrder.indexOf(it.kind) },
            { it.event?.time ?: LocalTime.MAX },
            { it.type?.sortOrder ?: 0 },
            { it.text.lowercase() }
        )
    )
}

/** The date part of an upcoming item, e.g. "Sat 19 Dec" or "Mon 11 Jan – Thu 14 Jan". */
fun upcomingItemDate(item: UpcomingItem): String =
    if (item.start == item.end) {
        item.start.format(listDate)
    } else {
        "${item.start.format(listDate)} – ${item.end.format(listDate)}"
    }

/** The words part of an upcoming item, e.g. "Test: DSA quiz" or "Holiday: Diwali". */
fun upcomingItemLabel(item: UpcomingItem): String = when (item.kind) {
    ItemKind.HOLIDAY ->
        if (item.text.startsWith("No classes", ignoreCase = true)) item.text else "Holiday: ${item.text}"
    ItemKind.TIMETABLE_CHANGE -> item.text
    ItemKind.EVENT ->
        "${(item.type ?: EventType.NOTE).name}: ${item.text}" + (item.event?.time?.let { " · ${formatTime(it)}" } ?: "")
}

/**
 * Identifies an event of the built-in academic calendar, so one the student removed or changed is not
 * brought back when the built-in calendar is loaded again.
 */
fun calendarEventKey(date: String, typeId: String, text: String): String = "$date|$typeId|$text"

/** The built-in events that the student has not removed or changed. */
fun List<CalendarEvent>.withoutDismissed(dismissed: Set<String>): List<CalendarEvent> =
    filterNot { calendarEventKey(it.date.toString(), it.type.id, it.text) in dismissed }

/** "45 min", "3h" or "3h 20m". */
fun formatShortDuration(minutes: Long): String {
    val m = minutes.coerceAtLeast(0)
    return when {
        m < 60 -> "$m min"
        m % 60 == 0L -> "${m / 60}h"
        else -> "${m / 60}h ${m % 60}m"
    }
}

/** How long after its start a timed event still says "Started … ago" before it just says "Earlier today". */
private const val STARTED_WINDOW_MINUTES = 6 * 60L

/**
 * What to say about a timed event on the day it happens: "in 3h 20m", "Starting now",
 * "Started 20 min ago". Null for an event without a time, or on any other day.
 */
fun eventTimeLeftText(event: CalendarEvent, now: LocalDateTime): String? {
    val time = event.time ?: return null
    if (event.date != now.toLocalDate()) return null
    val seconds = Duration.between(now, LocalDateTime.of(event.date, time)).seconds
    return when {
        seconds > 0 -> "in ${formatShortDuration((seconds + 59) / 60)}"
        seconds > -60 -> "Starting now"
        else -> {
            val minutesAgo = (-seconds) / 60
            if (minutesAgo <= STARTED_WINDOW_MINUTES) "Started ${formatShortDuration(minutesAgo)} ago" else "Earlier today"
        }
    }
}

/**
 * When the widget and app should next redraw so the "time left" of today's timed events stays right:
 * every `stepMinutes` from 6 hours before an event until 6 hours after it, otherwise null. Never past midnight.
 */
fun nextEventTick(now: LocalDateTime, events: List<CalendarEvent>, stepMinutes: Int = 5): LocalDateTime? {
    val today = now.toLocalDate()
    val midnight = today.plusDays(1).atStartOfDay()
    val window = Duration.ofMinutes(STARTED_WINDOW_MINUTES)
    return events
        .filter { it.source == EventSource.USER && it.date == today && it.time != null }
        .mapNotNull { event ->
            val start = LocalDateTime.of(today, event.time)
            when {
                now.isBefore(start.minus(window)) -> start.minus(window)
                now.isBefore(start.plus(window)) ->
                    now.withSecond(0).withNano(0).plusMinutes((stepMinutes - now.minute % stepMinutes).toLong())
                else -> null
            }
        }
        .filter { it.isBefore(midnight) }
        .minOrNull()
}

/** One line for the list, e.g. "Sat 19 Dec · Follows Wednesday timetable". */
fun describeUpcomingItem(item: UpcomingItem): String =
    "${upcomingItemDate(item)} · ${upcomingItemLabel(item)}"
