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
