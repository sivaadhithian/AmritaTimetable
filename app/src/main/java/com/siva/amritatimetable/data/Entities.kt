package com.siva.amritatimetable.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One cell of the weekly timetable.
 * dayOrder: 1 = Monday ... 7 = Sunday (same numbers as java.time.DayOfWeek).
 * type: the name of an EntryType, e.g. "CLASS" or "LAB".
 */
@Entity(tableName = "entries")
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayOrder: Int,
    val startSlot: Int,
    val spanSlots: Int,
    val courseCode: String,
    val type: String
)

/** Gives a course code like 23CSE211 a readable name. */
@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey val code: String,
    val displayName: String
)

/** A personal note attached to a course. It is shown when that course is the next class. */
@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseCode: String,
    val text: String
)

/**
 * Calendar information for one date.
 * date: ISO text such as "2026-12-12".
 * dayOrder: if set, this date follows that weekday's timetable (1 = Monday ... 7 = Sunday).
 */
@Entity(tableName = "calendar_days")
data class CalendarDayEntity(
    @PrimaryKey val date: String,
    val dayOrder: Int? = null,
    val holidayName: String? = null,
    val importantNote: String? = null
)

/**
 * An important date.
 * type: the id of an EventTypeEntity (the old built-in names TEST, SUBMISSION, LAB_EVALUATION and NOTE
 * are ids too). source: "USER" or "IMPORTED" (from the built-in academic calendar).
 */
@Entity(tableName = "calendar_events")
data class CalendarEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val type: String,
    val text: String,
    val source: String
)

/** A kind of event the student can pick: its name and colour (an ARGB number). Four are built in. */
@Entity(tableName = "event_types")
data class EventTypeEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorArgb: Int,
    val sortOrder: Int
)
