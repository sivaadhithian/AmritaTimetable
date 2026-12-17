package com.siva.amritatimetable.data

import com.siva.amritatimetable.core.AcademicCalendar
import com.siva.amritatimetable.core.AmritaSlots
import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.CalendarEvent
import com.siva.amritatimetable.core.DayOverride
import com.siva.amritatimetable.core.OverrideKind
import com.siva.amritatimetable.core.EventSource
import com.siva.amritatimetable.core.EventType
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.ReminderItem
import com.siva.amritatimetable.core.SharedTimetable
import com.siva.amritatimetable.core.Timetable
import com.siva.amritatimetable.core.calendarEventKey
import com.siva.amritatimetable.core.courseInUse
import com.siva.amritatimetable.core.encodeShareCode
import com.siva.amritatimetable.core.validateCourse
import com.siva.amritatimetable.core.MAX_EVENT_TYPES
import com.siva.amritatimetable.core.validateEvent
import com.siva.amritatimetable.core.validateEventTypeName
import com.siva.amritatimetable.core.validateReminder
import com.siva.amritatimetable.core.validateReminderEnd
import com.siva.amritatimetable.core.withoutDismissed
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** The one place the screens talk to. It hides the database details. */
class TimetableRepository(private val db: AppDatabase) {

    fun observeTimetable(): Flow<Timetable> =
        db.timetableDao().observeEntries()
            .map { Timetable(AmritaSlots.default, it.toCoreEntries()) }

    fun observeCalendar(): Flow<Map<LocalDate, CalendarDay>> =
        db.calendarDao().observeAll().map { it.toCalendarMap() }

    /** Events with their type filled in, so renaming or recolouring a type shows up everywhere. */
    fun observeEvents(): Flow<List<CalendarEvent>> =
        combine(db.calendarEventDao().observeAll(), db.eventTypeDao().observeAll()) { rows, types ->
            rows.toCoreEvents(types.toTypeMap())
        }

    /** Every event type, built-in ones first. The built-in four are always present. */
    fun observeEventTypes(): Flow<List<EventType>> =
        db.eventTypeDao().observeAll().map { rows ->
            val saved = rows.map { it.toCore() }
            (saved + EventType.defaults.filter { d -> saved.none { it.id == d.id } })
                .sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
        }

    /** course code -> readable name */
    fun observeCourseNames(): Flow<Map<String, String>> =
        db.courseDao().observeAll().map { rows -> rows.associate { it.code to it.displayName } }

    /**
     * course code -> every saved reminder, with its id and how long it repeats. Reminders whose time
     * is over may still be in the list until they are cleaned up, so callers pick the ones that
     * apply to a date with `isActiveOn` / `remindersOn`.
     */
    fun observeReminderItems(): Flow<Map<String, List<ReminderItem>>> =
        db.reminderDao().observeAll().map { rows ->
            rows.map { it.toItem() }.groupBy { it.courseCode }
        }

    // ---- a class changed for one date ----------------------------------------

    fun observeDayOverrides(): Flow<List<DayOverride>> =
        db.dayOverrideDao().observeAll().map { rows -> rows.mapNotNull { it.toCore() } }

    /** Cancels the class whose entry starts at `startSlot` on `date` only. */
    suspend fun cancelClassOn(date: LocalDate, startSlot: Int) {
        db.dayOverrideDao().upsert(DayOverride(date, startSlot, OverrideKind.CANCELLED).toEntity())
    }

    /** Puts `courseCode` in the place of that class on `date` only. */
    suspend fun replaceClassOn(date: LocalDate, startSlot: Int, courseCode: String) {
        db.dayOverrideDao().upsert(DayOverride(date, startSlot, OverrideKind.REPLACED, courseCode).toEntity())
    }

    /** Goes back to the normal timetable for that class on that date. */
    suspend fun restoreClassOn(date: LocalDate, startSlot: Int) {
        db.dayOverrideDao().delete(date.toString(), startSlot)
    }

    /** Changes for dates that are over are no use any more. */
    suspend fun purgeOldDayOverrides(today: LocalDate = LocalDate.now()) {
        db.dayOverrideDao().deleteBefore(today.toString())
    }

    // ---- reminders -----------------------------------------------------------

    /**
     * Saves a reminder that shows until `lastDay` (null = always). Reminders of this course whose
     * time is already over are cleaned up first, so they never use up the two places.
     * Returns null when saved, otherwise the reason it was refused.
     */
    suspend fun addReminder(
        courseCode: String,
        text: String,
        lastDay: LocalDate? = null,
        today: LocalDate = LocalDate.now()
    ): String? {
        val (live, over) = db.reminderDao().forCourse(courseCode).partition { it.toItem().isActiveOn(today) }
        val problem = validateReminder(text, live.map { it.text }) ?: validateReminderEnd(lastDay, today)
        if (problem != null) return problem
        over.forEach { db.reminderDao().deleteById(it.id) }
        db.reminderDao().insert(
            ReminderEntity(
                courseCode = courseCode,
                text = text.trim(),
                createdOn = today.toString(),
                lastDay = lastDay?.toString()
            )
        )
        return null
    }

    /**
     * Changes the text and the last day of a reminder (null = always). The reminder keeps its place,
     * so editing never counts against the two a class may have. Returns null when saved, otherwise
     * the reason it was refused.
     */
    suspend fun updateReminder(
        id: Long,
        text: String,
        lastDay: LocalDate?,
        today: LocalDate = LocalDate.now()
    ): String? {
        val row = db.reminderDao().getById(id) ?: return "This reminder no longer exists"
        val others = db.reminderDao().forCourse(row.courseCode)
            .filter { it.id != id && it.toItem().isActiveOn(today) }
            .map { it.text }
        val problem = validateReminder(text, others) ?: validateReminderEnd(lastDay, today)
        if (problem != null) return problem
        db.reminderDao().update(row.copy(text = text.trim(), lastDay = lastDay?.toString()))
        return null
    }

    /**
     * Makes a reminder last until `newLastDay` (null = always). It can only be made longer: a date
     * that is not after the current last day is ignored, and an "always" reminder is left as it is.
     */
    suspend fun extendReminder(id: Long, newLastDay: LocalDate?) {
        val row = db.reminderDao().getById(id) ?: return
        val current = row.toItem().lastDay ?: return
        if (newLastDay != null && !newLastDay.isAfter(current)) return
        db.reminderDao().update(row.copy(lastDay = newLastDay?.toString()))
    }

    /** Deletes every reminder whose repeat time is over. */
    suspend fun purgeExpiredReminders(today: LocalDate = LocalDate.now()) {
        db.reminderDao().getAll()
            .filterNot { it.toItem().isActiveOn(today) }
            .forEach { db.reminderDao().deleteById(it.id) }
    }

    suspend fun removeReminder(id: Long) {
        db.reminderDao().deleteById(id)
    }

    // ---- courses -------------------------------------------------------------

    /**
     * Saves a course (new, or a new name for an existing code).
     * Returns null when saved, otherwise the reason it was refused.
     */
    suspend fun saveCourse(code: String, name: String, isNew: Boolean): String? {
        val existingCodes = db.courseDao().getAll().map { it.code }
        val problem = validateCourse(code, name, existingCodes, editingCode = if (isNew) null else code)
        if (problem != null) return problem
        db.courseDao().upsert(CourseEntity(code.trim(), name.trim()))
        return null
    }

    /**
     * Deletes a course and its reminders, unless a timetable slot still uses it.
     * Returns null when deleted, otherwise the reason it was refused.
     */
    suspend fun deleteCourse(code: String): String? {
        val entries = db.timetableDao().getEntries().toCoreEntries()
        if (courseInUse(code, entries)) return "This course is used in the timetable. Remove its classes first."
        db.reminderDao().deleteForCourse(code)
        db.courseDao().delete(code)
        return null
    }

    // ---- important dates -----------------------------------------------------

    /** Returns null when saved, otherwise the reason it was refused. */
    suspend fun addEvent(date: LocalDate, type: EventType, text: String, time: java.time.LocalTime? = null): String? {
        val problem = validateEvent(text)
        if (problem != null) return problem
        val event = CalendarEvent(0, date, type, text.trim(), EventSource.USER, time)
        db.calendarEventDao().insert(event.toEntity())
        return null
    }

    /**
     * Changes the type, text and time of an event. Returns null when saved, otherwise the reason.
     * An event of the built-in academic calendar (like a mid-term) can be changed too: the student gets
     * their own copy with the new values, and the built-in one is remembered as changed so it does not come back.
     */
    suspend fun updateEvent(id: Long, type: EventType, text: String, time: java.time.LocalTime? = null): String? {
        val problem = validateEvent(text)
        if (problem != null) return problem
        db.withTransaction {
            val saved = db.calendarEventDao().getById(id) ?: return@withTransaction
            if (saved.source == EventSource.IMPORTED.name) {
                dismissBuiltIn(saved)
                db.calendarEventDao().deleteById(id)
                db.calendarEventDao().insertAll(
                    listOf(
                        CalendarEventEntity(
                            date = saved.date,
                            type = type.id,
                            text = text.trim(),
                            source = EventSource.USER.name,
                            startTime = time?.toString()
                        )
                    )
                )
            } else {
                db.calendarEventDao().updateUserEvent(id, type.id, text.trim(), time?.toString())
            }
        }
        return null
    }

    /** Removes an event. A built-in calendar event is remembered as removed, so it does not come back. */
    suspend fun removeEvent(id: Long) {
        db.withTransaction {
            val saved = db.calendarEventDao().getById(id)
            if (saved != null && saved.source == EventSource.IMPORTED.name) dismissBuiltIn(saved)
            db.calendarEventDao().deleteById(id)
        }
    }

    private suspend fun dismissBuiltIn(saved: CalendarEventEntity) {
        db.dismissedEventDao().insert(DismissedEventEntity(calendarEventKey(saved.date, saved.type, saved.text)))
    }

    // ---- event types -----------------------------------------------------------

    /**
     * Saves a new type, or changes the name and colour of an existing one (found by its id).
     * Returns null when saved, otherwise the reason it was refused.
     */
    suspend fun saveEventType(type: EventType): String? {
        val all = db.eventTypeDao().getAll().map { it.toCore() }
        val existing = all.firstOrNull { it.id == type.id }
        val problem = validateEventTypeName(type.name, all, type.id)
        if (problem != null) return problem
        if (existing == null && all.size >= MAX_EVENT_TYPES) return "At most $MAX_EVENT_TYPES types"
        val order = existing?.sortOrder
            ?: EventType.defaultsById[type.id]?.sortOrder
            ?: ((all.maxOfOrNull { it.sortOrder } ?: 0) + 1)
        db.eventTypeDao().upsert(type.copy(name = type.name.trim(), sortOrder = order).toEntity())
        return null
    }

    /** Built-in types cannot be deleted. Events of a deleted type are kept and become notes. */
    suspend fun removeEventType(id: String): String? {
        if (EventType.isBuiltIn(id)) return "Built-in types can't be deleted"
        db.withTransaction {
            db.calendarEventDao().moveToNote(id)
            db.eventTypeDao().delete(id)
        }
        return null
    }

    // ---- timetable and calendar ----------------------------------------------

    /** Saves the whole edited timetable in one step. */
    suspend fun saveTimetable(entries: List<Entry>) {
        db.timetableDao().replaceAll(entries.map { it.toEntity() })
    }

    /** Saves one calendar date. Passing null removes the date from the calendar. */
    suspend fun saveCalendarDay(date: LocalDate, day: CalendarDay?) {
        if (day == null) {
            db.calendarDao().delete(date.toString())
        } else {
            db.calendarDao().upsert(day.toEntity())
        }
    }

    // ---- built-in academic calendar --------------------------------------------

    /**
     * Saves the built-in academic calendar: its holidays and timetable swaps, and its events
     * (which replace any events loaded from an earlier copy). Dates the student set themselves
     * that the calendar does not mention are kept. Their own events are never touched.
     */
    suspend fun loadAcademicCalendar() {
        db.withTransaction {
            db.calendarDao().upsertAll(AcademicCalendar.days.map { it.toEntity() })
            db.calendarEventDao().deleteImported()
            // Built-in events the student removed or changed stay gone.
            val dismissed = db.dismissedEventDao().getAll().toSet()
            db.calendarEventDao().insertAll(AcademicCalendar.events.withoutDismissed(dismissed).map { it.toEntity() })
        }
    }

    /** Brings back every built-in calendar event that was removed or changed (the student's own events stay). */
    suspend fun restoreCalendarEvents() {
        db.withTransaction {
            db.dismissedEventDao().clear()
            db.calendarEventDao().deleteImported()
            db.calendarEventDao().insertAll(AcademicCalendar.events.map { it.toEntity() })
        }
    }

    // ---- sharing ---------------------------------------------------------------

    /**
     * The share code for the saved timetable and calendar, or null when there is nothing to share yet.
     * The calendar part is only the dates that differ from the built-in academic calendar (everyone already
     * has that one). The student's own events and reminders are personal and are not shared.
     */
    suspend fun createShareCode(): String? {
        val entries = db.timetableDao().getEntries().toCoreEntries()
        if (entries.isEmpty()) return null
        val names = db.courseDao().getAll().associate { it.code to it.displayName }

        val builtIn = AcademicCalendar.days.associateBy { it.date }
        val changedDays = db.calendarDao().getAll().toCalendarMap().values.filter { day ->
            val original = builtIn[day.date]
            original == null || original.dayOrder != day.dayOrder || original.holidayName != day.holidayName
        }
        // The student's own events are personal, so they are never put in a share code.
        return encodeShareCode(entries, names, changedDays, emptyList())
    }

    /**
     * Replaces the timetable with a shared one and saves its course names, in one step.
     * Names from the code win over names already saved for the same code. Reminders are left alone.
     *
     * With `includeCalendar`, the sender's calendar is added too: their changed dates replace the
     * same dates here, their event types are added (or matched by name to ones already here), and
     * their events are added next to yours, skipping any you already have. Nothing of yours is deleted.
     */
    suspend fun importSharedTimetable(shared: SharedTimetable, includeCalendar: Boolean = false) {
        db.withTransaction {
            db.timetableDao().replaceAll(shared.entries.map { it.toEntity() })
            shared.courseNames.forEach { (code, name) -> db.courseDao().upsert(CourseEntity(code, name)) }
            if (includeCalendar) importCalendar(shared)
        }
    }

    private suspend fun importCalendar(shared: SharedTimetable) {
        // sender's type id -> the id used here
        val saved = db.eventTypeDao().getAll().map { it.toCore() }.toMutableList()
        val idMap = mutableMapOf<String, String>()
        shared.eventTypes.forEach { t ->
            val local = saved.firstOrNull { it.id == t.id }
                ?: saved.firstOrNull { it.name.equals(t.name, ignoreCase = true) }
            if (local != null) {
                idMap[t.id] = local.id
            } else if (saved.size < MAX_EVENT_TYPES) {
                val created = t.copy(sortOrder = (saved.maxOfOrNull { it.sortOrder } ?: 0) + 1)
                db.eventTypeDao().upsert(created.toEntity())
                saved.add(created)
                idMap[t.id] = created.id
            } // no room for another type: its events become notes below
        }

        db.calendarDao().upsertAll(shared.calendarDays.map { it.toEntity() })

        val have = db.calendarEventDao().getAll().map { Triple(it.date, it.type, it.text) }.toHashSet()
        val added = shared.events.mapNotNull { e ->
            val typeId = if (EventType.isBuiltIn(e.type.id)) e.type.id else idMap[e.type.id] ?: EventType.NOTE.id
            if (!have.add(Triple(e.date.toString(), typeId, e.text))) {
                null
            } else {
                CalendarEventEntity(date = e.date.toString(), type = typeId, text = e.text, source = EventSource.USER.name)
            }
        }
        db.calendarEventDao().insertAll(added)
    }
}