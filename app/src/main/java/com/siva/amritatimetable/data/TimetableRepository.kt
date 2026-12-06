package com.siva.amritatimetable.data

import com.siva.amritatimetable.core.AmritaSlots
import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.Timetable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** The one place the screens talk to. It hides the database details. */
class TimetableRepository(private val db: AppDatabase) {

    fun observeTimetable(): Flow<Timetable> =
        db.timetableDao().observeEntries()
            .map { Timetable(AmritaSlots.default, it.toCoreEntries()) }

    fun observeCalendar(): Flow<Map<LocalDate, CalendarDay>> =
        db.calendarDao().observeAll().map { it.toCalendarMap() }

    /** course code -> readable name */
    fun observeCourseNames(): Flow<Map<String, String>> =
        db.courseDao().observeAll().map { rows -> rows.associate { it.code to it.displayName } }

    /** course code -> list of reminder texts */
    fun observeReminders(): Flow<Map<String, List<String>>> =
        db.reminderDao().observeAll().map { rows -> rows.groupBy({ it.courseCode }, { it.text }) }

    suspend fun addReminder(courseCode: String, text: String) {
        val clean = text.trim()
        if (clean.isNotEmpty()) {
            db.reminderDao().insert(ReminderEntity(courseCode = courseCode, text = clean))
        }
    }

    /** Saves the whole edited timetable in one step. */
    suspend fun saveTimetable(entries: List<Entry>) {
        db.timetableDao().replaceAll(entries.map { it.toEntity() })
    }

    /** Gives a course code a readable name. Does nothing if either part is blank. */
    suspend fun saveCourseName(code: String, name: String) {
        val cleanCode = code.trim()
        val cleanName = name.trim()
        if (cleanCode.isNotEmpty() && cleanName.isNotEmpty()) {
            db.courseDao().upsert(CourseEntity(cleanCode, cleanName))
        }
    }

    suspend fun loadSampleTimetable() {
        db.timetableDao().replaceAll(SampleData.entries.map { it.toEntity() })
    }
}
