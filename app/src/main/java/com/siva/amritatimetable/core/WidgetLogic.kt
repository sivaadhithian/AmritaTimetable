package com.siva.amritatimetable.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** One class in the widget. Reminders are already wrapped in quotes. */
data class WidgetRow(
    val title: String,
    val timeText: String,
    val isCurrent: Boolean,
    val reminders: List<String>,
    val kind: SlotKind = SlotKind.CLASS,
    /** "1", "2" ... shown at the left of the box; empty for the break between slots. */
    val slotNumber: String = "",
    /** The classroom of a class; empty when there is none. Shown next to the time. */
    val room: String = ""
)

/**
 * Everything the home-screen widget shows for one day.
 * message = shown instead of the list when there is nothing to list (holiday, weekend, ...).
 * note = a small line under the date, e.g. "Follows Monday timetable".
 */
data class WidgetDay(
    val dateLabel: String,
    val isToday: Boolean,
    val note: String?,
    val message: String?,
    val rows: List<WidgetRow>
)

private val widgetDateFormat = DateTimeFormatter.ofPattern("MMM d, EEE", Locale.ENGLISH)

/** Builds what the widget shows for `date`. `now` decides which class is highlighted (today only). */
fun buildWidgetDay(
    date: LocalDate,
    now: LocalDateTime,
    timetable: Timetable,
    calendar: Map<LocalDate, CalendarDay>,
    courseNames: Map<String, String>,
    reminders: Map<String, List<String>>,
    /** Changes for single dates (all dates; the ones of `date` are used). */
    overrides: List<DayOverride> = emptyList(),
    /** Show the classroom of each class (Settings > Widget > Timetable). */
    showRoom: Boolean = true
): WidgetDay {
    val isToday = date == now.toLocalDate()
    val label = date.format(widgetDateFormat)

    if (timetable.entries.isEmpty()) {
        return WidgetDay(label, isToday, null, "Open the app to set up your timetable", emptyList())
    }

    return when (val type = resolveDayType(date, calendar)) {
        is DayType.Holiday -> WidgetDay(label, isToday, null, describeDayType(type, date), emptyList())
        is DayType.Weekend -> WidgetDay(label, isToday, null, describeDayType(type, date), emptyList())
        is DayType.Working -> {
            val slots = daySlotsFor(timetable, type.dayOrder, courseNames, overridesOn(date, overrides))
            val note = if (type.dayOrder != date.dayOfWeek) describeDayType(type, date) else null
            if (slots.isEmpty()) {
                WidgetDay(label, isToday, note, "No classes scheduled", emptyList())
            } else {
                // Every slot is listed: the class, "-" when free, plus lunch and the break.
                val time = now.toLocalTime()
                val rows = slots.map { slot ->
                    WidgetRow(
                        title = if (slot.tag != null) "${slot.title} · ${slot.tag}" else slot.title,
                        timeText = "${formatTime(slot.start)} – ${formatTime(slot.end)}",
                        isCurrent = isToday && time >= slot.start && time < slot.end,
                        reminders = if (slot.firstOfBlock) {
                            slot.courseCode?.let { reminders[it] }.orEmpty().map { "“$it”" }
                        } else {
                            emptyList()
                        },
                        kind = slot.kind,
                        slotNumber = slot.slotNumber?.toString().orEmpty(),
                        room = if (showRoom) slot.room.orEmpty() else ""
                    )
                }
                WidgetDay(label, isToday, note, null, rows)
            }
        }
    }
}

// ---- which day the widget is showing --------------------------------------------

/** The day the person navigated to (days from `setOn`), remembered per widget. */
data class WidgetNav(val offsetDays: Int, val setOn: LocalDate)

/** The widget always starts on today again each new day. */
fun resolveWidgetDate(nav: WidgetNav?, today: LocalDate): LocalDate =
    if (nav == null || nav.setOn != today) today else today.plusDays(nav.offsetDays.toLong())

/** Moves the widget `delta` days (±1 for the arrows), staying within `limitDays` of today. */
fun shiftWidgetNav(nav: WidgetNav?, today: LocalDate, delta: Int, limitDays: Int = 60): WidgetNav {
    val current = if (nav == null || nav.setOn != today) 0 else nav.offsetDays
    return WidgetNav((current + delta).coerceIn(-limitDays, limitDays), today)
}

// ---- the three tabs: Timetable, Events, Calendar ----------------------------

enum class WidgetTab(val label: String) {
    TIMETABLE("Timetable"),
    EVENTS("Events"),
    CALENDAR("Calendar")
}

/**
 * Which tab the widget shows and which month the Calendar tab shows (months from this month),
 * remembered per widget. Like the day navigation, it starts fresh each new day.
 */
data class WidgetView(
    val tab: WidgetTab,
    val monthOffset: Int,
    val setOn: LocalDate,
    /** The date picked in the Calendar tab (its events show under the grid). Null = today. */
    val selected: LocalDate? = null
)

private fun WidgetView?.freshOn(today: LocalDate): WidgetView? = this?.takeIf { it.setOn == today }

fun resolveWidgetTab(view: WidgetView?, today: LocalDate): WidgetTab =
    view.freshOn(today)?.tab ?: WidgetTab.TIMETABLE

fun resolveWidgetMonth(view: WidgetView?, today: LocalDate): YearMonth =
    YearMonth.from(today).plusMonths((view.freshOn(today)?.monthOffset ?: 0).toLong())

fun selectWidgetTab(view: WidgetView?, today: LocalDate, tab: WidgetTab): WidgetView {
    val fresh = view.freshOn(today)
    return WidgetView(tab, fresh?.monthOffset ?: 0, today, fresh?.selected)
}

/** The date whose events the Calendar tab shows under the grid. Today until another is tapped. */
fun resolveWidgetSelected(view: WidgetView?, today: LocalDate): LocalDate =
    view.freshOn(today)?.selected ?: today

/** Picks a date in the Calendar tab. */
fun selectWidgetDate(view: WidgetView?, today: LocalDate, date: LocalDate): WidgetView =
    WidgetView(WidgetTab.CALENDAR, view.freshOn(today)?.monthOffset ?: 0, today, date)

/** Moves the Calendar tab `delta` months, staying within `limitMonths` of this month. */
fun shiftWidgetMonth(view: WidgetView?, today: LocalDate, delta: Int, limitMonths: Int = 12): WidgetView {
    val fresh = view.freshOn(today)
    val offset = ((fresh?.monthOffset ?: 0) + delta).coerceIn(-limitMonths, limitMonths)
    return WidgetView(fresh?.tab ?: WidgetTab.CALENDAR, offset, today, fresh?.selected)
}

/** Back to the current month, keeping the tab. */
fun resetWidgetMonth(view: WidgetView?, today: LocalDate): WidgetView {
    val fresh = view.freshOn(today)
    return WidgetView(fresh?.tab ?: WidgetTab.CALENDAR, 0, today, fresh?.selected)
}

// ---- Events tab -------------------------------------------------------------------

/**
 * One line of the Events tab. `colorArgb` is the event type's colour (null for holidays and timetable
 * changes, which have fixed colours); `daysLeft` is shown at the right corner.
 */
data class WidgetEventRow(
    val dateText: String,
    val label: String,
    val kind: ItemKind,
    val daysLeft: String = "",
    val colorArgb: Int? = null
)

/** "Today", "Tomorrow" or "5 days left". */
fun daysLeftText(from: LocalDate, to: LocalDate): String {
    val days = ChronoUnit.DAYS.between(from, to)
    return when {
        days <= 0L -> "Today"
        days == 1L -> "Tomorrow"
        else -> "$days days left"
    }
}

/**
 * The events for the next `days` days. By default only the ones the student added themselves; with
 * `yourEventsOnly = false` also holidays, timetable changes and the academic calendar's events.
 * Pass `now` so a timed event of today shows how long is left ("in 3h 20m") instead of "Today".
 */
fun buildWidgetEvents(
    calendar: Map<LocalDate, CalendarDay>,
    events: List<CalendarEvent>,
    today: LocalDate,
    days: Int = 60,
    yourEventsOnly: Boolean = true,
    now: LocalDateTime? = null
): List<WidgetEventRow> =
    upcomingItems(calendar, events, today, days, yourEventsOnly = yourEventsOnly)
        .map {
            WidgetEventRow(
                dateText = upcomingItemDate(it),
                label = upcomingItemLabel(it),
                kind = it.kind,
                daysLeft = now?.let { n -> it.event?.let { e -> eventTimeLeftText(e, n) } }
                    ?: daysLeftText(today, it.start),
                colorArgb = it.type?.colorArgb
            )
        }

/**
 * What is on one date, for the card under the Calendar grid.
 * lines = the first few items; hiddenCount = how many more there are; emptyText = shown when none.
 */
data class WidgetDayDetails(
    val title: String,
    val lines: List<WidgetEventRow>,
    val hiddenCount: Int,
    val emptyText: String
)

private val detailsTitleFormat = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

fun buildWidgetDayDetails(
    date: LocalDate,
    calendar: Map<LocalDate, CalendarDay>,
    events: List<CalendarEvent>,
    maxLines: Int = 2
): WidgetDayDetails {
    val all = upcomingItems(calendar, events, date, 1)
        .map {
            WidgetEventRow(
                dateText = upcomingItemDate(it),
                label = upcomingItemLabel(it),
                kind = it.kind,
                colorArgb = it.type?.colorArgb
            )
        }
    val empty = if (resolveDayType(date, calendar) is DayType.Weekend) {
        "Weekend · no classes"
    } else {
        "No events on this day"
    }
    return WidgetDayDetails(
        title = date.format(detailsTitleFormat),
        lines = all.take(maxLines),
        hiddenCount = (all.size - maxLines).coerceAtLeast(0),
        emptyText = empty
    )
}

// ---- Calendar tab -----------------------------------------------------------------

/** SATURDAY_OFF = a Saturday with no classes (Amrita lists these as holidays); WEEKEND = a Sunday. */
enum class CellShade { NONE, HOLIDAY, EVENT, WEEKEND, SATURDAY_OFF, OVERRIDE }

/**
 * One day of the month grid. label = e.g. "MON" when the date follows another weekday's timetable.
 * eventColorArgb is the colour of the event type on this date (only set when shade is EVENT).
 */
data class WidgetCell(
    val date: LocalDate,
    val shade: CellShade,
    val label: String,
    val isToday: Boolean,
    val isSelected: Boolean = false,
    val eventColorArgb: Int? = null
)

/**
 * weeks = rows of 7 (Monday first); a null cell is empty space before the 1st or after the last day.
 * legend = the event types that colour a date in this month, for the key under the grid.
 */
data class WidgetMonth(
    val title: String,
    val weeks: List<List<WidgetCell?>>,
    val legend: List<EventType> = emptyList()
)

private val widgetMonthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

/** Same colour rules as the Calendar screen: holiday, then event, then weekend, then day-order change. */
fun buildWidgetMonth(
    month: YearMonth,
    today: LocalDate,
    calendar: Map<LocalDate, CalendarDay>,
    events: List<CalendarEvent>,
    selected: LocalDate? = null
): WidgetMonth {
    val cells = monthGrid(month).map { date ->
        if (date == null) {
            null
        } else {
            val type = resolveDayType(date, calendar)
            val following = type is DayType.Working && type.dayOrder != date.dayOfWeek
            val eventType = if (type is DayType.Holiday) null else cellEventType(date, events)
            val shade = when {
                type is DayType.Holiday -> CellShade.HOLIDAY
                eventType != null -> CellShade.EVENT
                type is DayType.Weekend && date.dayOfWeek == java.time.DayOfWeek.SATURDAY ->
                    CellShade.SATURDAY_OFF
                type is DayType.Weekend -> CellShade.WEEKEND
                following -> CellShade.OVERRIDE
                else -> CellShade.NONE
            }
            val label = if (type is DayType.Working && following) {
                type.dayOrder.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase()
            } else {
                ""
            }
            WidgetCell(date, shade, label, date == today, date == selected, eventType?.colorArgb)
        }
    }
    val legend = cells.filterNotNull()
        .filter { it.shade == CellShade.EVENT }
        .mapNotNull { cell -> cellEventType(cell.date, events) }
        .distinctBy { it.id }
        .sortedBy { it.sortOrder }
    return WidgetMonth(month.format(widgetMonthFormat), cells.chunked(7), legend)
}