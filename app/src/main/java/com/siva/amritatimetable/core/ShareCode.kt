package com.siva.amritatimetable.core

import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Base64
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * A timetable that can be passed from one student to another as a short text code.
 * It carries the classes and the names of the courses they use, and the sender's calendar:
 * the events they added and the dates they changed from the built-in academic calendar.
 * Reminders are personal, so they are never part of a code.
 */
data class SharedTimetable(
    val entries: List<Entry>,
    /** course code -> name, only for codes used by `entries` that have a name. */
    val courseNames: Map<String, String>,
    /** Dates the sender changed from the built-in calendar (a holiday, or a day that follows another timetable). */
    val calendarDays: List<CalendarDay> = emptyList(),
    /** The events the sender added themselves. */
    val events: List<CalendarEvent> = emptyList(),
    /** The event types the sender made that `events` use. The built-in types are not listed. */
    val eventTypes: List<EventType> = emptyList()
) {
    val hasCalendar: Boolean get() = calendarDays.isNotEmpty() || events.isNotEmpty()
}

sealed interface ShareCodeResult {
    data class Valid(val timetable: SharedTimetable) : ShareCodeResult
    data class Invalid(val reason: String) : ShareCodeResult
}

/**
 * A code looks like "AMRT1-eNpz....". The number after AMRT is the format version, so a later
 * version of the app can change the format and still read old codes.
 *
 * Inside (before compression) it is plain text, one line per item, fields split by tabs:
 *   C  <code>  <name>                              one per course, in order (name may be empty)
 *   E  <day 1-5>  <slot>  <span>  <course index>  <type letter>
 * Version 3 adds the classroom as a last field of every E line (empty when a class has none).
 * A code is only written as version 3 when at least one class has a room, so codes without
 * rooms can still be read by older copies of the app, and version 3 codes may carry a calendar too.
 * Version 2 adds the calendar (version 1 codes are still read; a code without a calendar is still
 * written as version 1, so older copies of the app can read it):
 *   T  <id>  <name>  <colour>  <order>             an event type the sender made
 *   D  <date>  <day 0-5>  <holiday>                a date changed from the academic calendar (0 = none)
 *   V  <date>  <type id>  <text>                   an event
 * The text is compressed with zlib (which also carries a checksum, so a damaged code is caught)
 * and written in URL-safe Base64, so it survives WhatsApp, email and copy-paste.
 */
private const val PREFIX = "AMRT"
private const val VERSION = 1
private const val CALENDAR_VERSION = 2
private const val ROOM_VERSION = 3

/** Far more than a real timetable needs; stops a hostile code from eating memory. */
private const val MAX_TEXT_BYTES = 64 * 1024
const val MAX_ENTRIES = 5 * 11
private const val MAX_SHARED_DAYS = 400
private const val MAX_SHARED_EVENTS = 300
private const val MAX_HOLIDAY_NAME_LENGTH = 100
private val typeIdPattern = Regex("[A-Za-z0-9_]{1,40}")

private val codePattern = Regex("""AMRT(\d+)-([A-Za-z0-9_-]+)""")

private val typeLetters = mapOf(
    EntryType.CLASS to "C",
    EntryType.LAB to "L",
    EntryType.MENTORING to "M",
    EntryType.ELECTIVE to "E"
)

private const val DAMAGED = "The code is incomplete or damaged. Ask for it again and copy all of it."

/** Tabs and line breaks would break the format, so they become spaces. */
private fun clean(text: String): String = text.replace(Regex("[\t\r\n]"), " ").trim()

/**
 * Turns the timetable into a share code. Only names of courses the timetable uses are included.
 * `calendarDays` and `events` are the sender's own changes; with neither, the code is a version 1 code.
 */
fun encodeShareCode(
    entries: List<Entry>,
    courseNames: Map<String, String>,
    calendarDays: List<CalendarDay> = emptyList(),
    events: List<CalendarEvent> = emptyList()
): String {
    val sorted = entries.sortedWith(compareBy({ it.dayOrder.value }, { it.startSlot }))
    val hasRooms = sorted.any { cleanRoom(it.room) != null }
    val codes = sorted.map { it.courseCode }.distinct()
    val index = codes.withIndex().associate { (i, code) -> code to i }

    val lines = mutableListOf<String>()
    codes.forEach { code -> lines.add("C\t${clean(code)}\t${clean(courseNames[code].orEmpty())}") }
    sorted.forEach { e ->
        val line = "E\t${e.dayOrder.value}\t${e.startSlot}\t${e.spanSlots}\t${index[e.courseCode]}\t${typeLetters[e.type]}"
        lines.add(if (hasRooms) "$line\t${clean(cleanRoom(e.room).orEmpty())}" else line)
    }

    val days = calendarDays
        .filter { !it.holidayName.isNullOrBlank() || it.dayOrder != null }
        .sortedBy { it.date }
        .take(MAX_SHARED_DAYS)
    val sharedEvents = events
        .sortedWith(compareBy({ it.date }, { it.text }))
        .take(MAX_SHARED_EVENTS)
    val customTypes = sharedEvents.map { it.type }
        .filter { !EventType.isBuiltIn(it.id) }
        .distinctBy { it.id }

    customTypes.forEach { t ->
        lines.add("T\t${clean(t.id)}\t${clean(t.name)}\t${t.colorArgb}\t${t.sortOrder}")
    }
    days.forEach { d ->
        lines.add("D\t${d.date}\t${d.dayOrder?.value ?: 0}\t${clean(d.holidayName.orEmpty()).take(MAX_HOLIDAY_NAME_LENGTH)}")
    }
    sharedEvents.forEach { e ->
        lines.add("V\t${e.date}\t${clean(e.type.id)}\t${clean(e.text)}")
    }

    val version = when {
        hasRooms -> ROOM_VERSION
        days.isEmpty() && sharedEvents.isEmpty() -> VERSION
        else -> CALENDAR_VERSION
    }
    val packed = deflate(lines.joinToString("\n").toByteArray(Charsets.UTF_8))
    val body = Base64.getUrlEncoder().withoutPadding().encodeToString(packed)
    return "$PREFIX$version-$body."
}

/** The message sent through the share sheet. Pasting the whole message also works. */
fun shareMessage(code: String): String =
    "Here's my class timetable and calendar for the Amrita Timetable app. " +
        "Open the app, go to Timetable › Import, and paste this:\n\n$code"

/**
 * Reads a share code. The person may paste the whole shared message, or a code that a chat app
 * split over several lines, so spaces and line breaks are ignored and the code is found inside.
 * Every class is checked the same way the editor checks it, so a code can never produce a
 * timetable the app could not have made itself.
 */
fun decodeShareCode(input: String, slots: List<SlotTime> = AmritaSlots.default): ShareCodeResult {
    val compact = input.filterNot { it.isWhitespace() }
    val match = codePattern.find(compact)
        ?: return ShareCodeResult.Invalid("That isn't a timetable code. It should start with $PREFIX")

    val version = match.groupValues[1].toIntOrNull()
    if (version == null || version !in VERSION..ROOM_VERSION) {
        return ShareCodeResult.Invalid("This code was made by a newer version of the app. Update the app, then try again.")
    }

    val packed = runCatching { Base64.getUrlDecoder().decode(match.groupValues[2]) }.getOrNull()
        ?: return ShareCodeResult.Invalid(DAMAGED)
    val text = inflate(packed)?.toString(Charsets.UTF_8)
        ?: return ShareCodeResult.Invalid(DAMAGED)

    val codes = mutableListOf<String>()
    val names = mutableMapOf<String, String>()
    val entries = mutableListOf<Entry>()
    val customTypes = mutableListOf<EventType>()
    val days = linkedMapOf<LocalDate, CalendarDay>()
    val events = mutableListOf<CalendarEvent>()

    for (line in text.split('\n')) {
        if (line.isEmpty()) continue
        val f = line.split('\t')
        when (f[0]) {
            "C" -> {
                if (f.size != 3) return ShareCodeResult.Invalid(DAMAGED)
                val code = f[1].trim()
                val name = f[2].trim()
                if (code.isEmpty() || code.length > MAX_COURSE_CODE_LENGTH) return ShareCodeResult.Invalid(DAMAGED)
                if (name.length > MAX_COURSE_NAME_LENGTH) return ShareCodeResult.Invalid(DAMAGED)
                if (codes.any { it.equals(code, ignoreCase = true) }) return ShareCodeResult.Invalid(DAMAGED)
                codes.add(code)
                if (name.isNotEmpty()) names[code] = name
            }
            "E" -> {
                if (f.size != (if (version >= ROOM_VERSION) 7 else 6)) return ShareCodeResult.Invalid(DAMAGED)
                val room = if (version >= ROOM_VERSION) f[6].trim() else ""
                if (room.length > MAX_ROOM_LENGTH) return ShareCodeResult.Invalid(DAMAGED)
                val day = f[1].toIntOrNull()
                val slot = f[2].toIntOrNull()
                val span = f[3].toIntOrNull()
                val course = f[4].toIntOrNull()?.let { codes.getOrNull(it) }
                val type = typeLetters.entries.firstOrNull { it.value == f[5] }?.key
                if (day == null || day !in 1..5 || slot == null || span == null || course == null || type == null) {
                    return ShareCodeResult.Invalid(DAMAGED)
                }
                val entry = Entry(DayOfWeek.of(day), slot, span, course, type, cleanRoom(room))
                if (validatePlacement(entries, slots, entry) != null) return ShareCodeResult.Invalid(DAMAGED)
                entries.add(entry)
                if (entries.size > MAX_ENTRIES) return ShareCodeResult.Invalid(DAMAGED)
            }
            "T" -> {
                if (version < CALENDAR_VERSION || f.size != 5) return ShareCodeResult.Invalid(DAMAGED)
                val id = f[1].trim()
                val name = f[2].trim()
                val color = f[3].toIntOrNull()
                val order = f[4].toIntOrNull()
                val problem = validateEventTypeName(name, EventType.defaults + customTypes)
                if (!typeIdPattern.matches(id) || EventType.isBuiltIn(id) || customTypes.any { it.id == id } ||
                    color == null || order == null || problem != null || customTypes.size >= MAX_EVENT_TYPES
                ) {
                    return ShareCodeResult.Invalid(DAMAGED)
                }
                customTypes.add(EventType(id, name, color, order))
            }
            "D" -> {
                if (version < CALENDAR_VERSION || f.size != 4) return ShareCodeResult.Invalid(DAMAGED)
                val date = runCatching { LocalDate.parse(f[1]) }.getOrNull()
                val order = f[2].toIntOrNull()
                val holiday = f[3].trim()
                if (date == null || order == null || order !in 0..5 || holiday.length > MAX_HOLIDAY_NAME_LENGTH ||
                    days.size >= MAX_SHARED_DAYS
                ) {
                    return ShareCodeResult.Invalid(DAMAGED)
                }
                val day = buildCalendarDay(date, holiday, if (order == 0) null else DayOfWeek.of(order), "")
                if (day != null) days[date] = day
            }
            "V" -> {
                if (version < CALENDAR_VERSION || f.size != 4) return ShareCodeResult.Invalid(DAMAGED)
                val date = runCatching { LocalDate.parse(f[1]) }.getOrNull()
                val typeId = f[2].trim()
                val type = EventType.defaultsById[typeId] ?: customTypes.firstOrNull { it.id == typeId }
                val eventText = f[3].trim()
                if (date == null || type == null || validateEvent(eventText) != null || events.size >= MAX_SHARED_EVENTS) {
                    return ShareCodeResult.Invalid(DAMAGED)
                }
                events.add(CalendarEvent(0, date, type, eventText, EventSource.USER))
            }
            else -> return ShareCodeResult.Invalid(DAMAGED)
        }
    }

    if (entries.isEmpty()) return ShareCodeResult.Invalid("This code has no classes in it.")
    return ShareCodeResult.Valid(
        SharedTimetable(entries, names, days.values.toList(), events, customTypes)
    )
}

/** A one-line summary for the import screen, e.g. "29 classes · 11 courses · 4 events". */
fun describeShared(shared: SharedTimetable): String {
    val classes = shared.entries.size
    val courses = shared.entries.map { it.courseCode }.distinct().size
    val c = if (classes == 1) "class" else "classes"
    val k = if (courses == 1) "course" else "courses"
    val extra = buildString {
        val e = shared.events.size
        val d = shared.calendarDays.size
        if (e > 0) append(" · $e ${if (e == 1) "event" else "events"}")
        if (d > 0) append(" · $d calendar ${if (d == 1) "change" else "changes"}")
    }
    return "$classes $c · $courses $k$extra"
}

private fun deflate(bytes: ByteArray): ByteArray {
    val deflater = Deflater(Deflater.BEST_COMPRESSION)
    try {
        deflater.setInput(bytes)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        while (!deflater.finished()) {
            out.write(buffer, 0, deflater.deflate(buffer))
        }
        return out.toByteArray()
    } finally {
        deflater.end()
    }
}

/** Null when the data is damaged, cut short, or would grow past MAX_TEXT_BYTES. */
private fun inflate(bytes: ByteArray): ByteArray? {
    val inflater = Inflater()
    try {
        inflater.setInput(bytes)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        while (!inflater.finished()) {
            val n = inflater.inflate(buffer)
            if (n == 0 && !inflater.finished() && (inflater.needsInput() || inflater.needsDictionary())) return null
            out.write(buffer, 0, n)
            if (out.size() > MAX_TEXT_BYTES) return null
        }
        return out.toByteArray()
    } catch (e: DataFormatException) {
        return null
    } finally {
        inflater.end()
    }
}
