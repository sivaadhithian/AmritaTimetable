package com.siva.amritatimetable.core

import java.time.LocalDate

const val MAX_COURSE_CODE_LENGTH = 20
const val MAX_COURSE_NAME_LENGTH = 15
const val MAX_REMINDER_LENGTH = 20
const val MAX_REMINDERS_PER_COURSE = 2
const val MAX_ROOM_LENGTH = 20

/**
 * A saved reminder. It belongs to a course and shows every time that class happens, from the day it
 * was added until `lastDay` (or always when `lastDay` is null).
 */
data class ReminderItem(
    val id: Long,
    val courseCode: String,
    val text: String,
    val createdOn: LocalDate = LocalDate.of(2000, 1, 1),
    val lastDay: LocalDate? = null
) {
    fun isActiveOn(date: LocalDate): Boolean {
        val last = lastDay ?: return true
        return !date.isBefore(createdOn) && !date.isAfter(last)
    }
}

/** The chosen last day must be today or later. A null last day means "always" and is fine. */
fun validateReminderEnd(lastDay: LocalDate?, today: LocalDate): String? =
    if (lastDay != null && lastDay.isBefore(today)) "Pick today or a later date" else null

/** course code -> the reminder texts that apply on `date`. Courses with none are left out. */
fun remindersOn(date: LocalDate, items: Map<String, List<ReminderItem>>): Map<String, List<String>> =
    items.mapValues { (_, list) -> list.filter { it.isActiveOn(date) }.map { it.text } }
        .filterValues { it.isNotEmpty() }

/**
 * Checks a course before saving. Returns null when it is fine, otherwise the reason.
 * editingCode = the code of the course being edited (it may keep its own code).
 */
fun validateCourse(
    code: String,
    name: String,
    existingCodes: Collection<String>,
    editingCode: String? = null
): String? {
    val cleanCode = code.trim()
    val cleanName = name.trim()
    if (cleanCode.isEmpty()) return "Enter a course code"
    if (cleanCode.length > MAX_COURSE_CODE_LENGTH) {
        return "The course code can be at most $MAX_COURSE_CODE_LENGTH characters"
    }
    if (cleanName.isEmpty()) return "Enter a course name"
    if (cleanName.length > MAX_COURSE_NAME_LENGTH) {
        return "The course name can be at most $MAX_COURSE_NAME_LENGTH characters"
    }
    val taken = existingCodes.any {
        it.equals(cleanCode, ignoreCase = true) && !it.equals(editingCode, ignoreCase = true)
    }
    if (taken) return "That course code already exists"
    return null
}

/**
 * Checks a reminder before saving. Returns null when it is fine, otherwise the reason.
 * existingForCourse = the texts already saved for the same course.
 */
fun validateReminder(text: String, existingForCourse: List<String>): String? {
    val clean = text.trim()
    if (clean.isEmpty()) return "Enter a reminder"
    if (clean.length > MAX_REMINDER_LENGTH) {
        return "A reminder can be at most $MAX_REMINDER_LENGTH characters"
    }
    if (existingForCourse.size >= MAX_REMINDERS_PER_COURSE) {
        return "This class already has $MAX_REMINDERS_PER_COURSE reminders. Remove one first."
    }
    if (existingForCourse.any { it.equals(clean, ignoreCase = true) }) {
        return "That reminder already exists"
    }
    return null
}

/** Course codes used in the timetable that still have no name. */
fun codesWithoutNames(entries: List<Entry>, names: Map<String, String>): List<String> =
    entries.map { it.courseCode }
        .distinct()
        .filter { names[it].isNullOrBlank() }
        .sorted()

/** True while at least one timetable slot uses this course. */
fun courseInUse(code: String, entries: List<Entry>): Boolean =
    entries.any { it.courseCode == code }

/** A classroom as typed by the student: trimmed, one line, and null when nothing was entered. */
fun cleanRoom(text: String?): String? =
    text?.replace(Regex("[\\t\\r\\n]"), " ")?.trim()?.take(MAX_ROOM_LENGTH)?.trim()?.ifEmpty { null }

/**
 * The classroom most often used by the classes of this course and type, or null when none has one.
 * Used to pre-fill the room when a class is added, so a whole timetable held in one room is quick to enter.
 */
fun commonRoomFor(entries: List<Entry>, courseCode: String, type: EntryType): String? =
    entries
        .filter { it.courseCode.equals(courseCode, ignoreCase = true) && it.type == type }
        .mapNotNull { cleanRoom(it.room) }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key

/** The rooms already used in the timetable, most used first, for one-tap choices in the editor. */
fun roomSuggestions(entries: List<Entry>, limit: Int = 6): List<String> =
    entries
        .mapNotNull { cleanRoom(it.room) }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(compareBy({ -it.value }, { it.key.lowercase() }))
        .take(limit)
        .map { it.key }
