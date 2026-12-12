package com.siva.amritatimetable.core

const val MAX_COURSE_CODE_LENGTH = 20
const val MAX_COURSE_NAME_LENGTH = 15
const val MAX_REMINDER_LENGTH = 20
const val MAX_REMINDERS_PER_COURSE = 2

/** A saved reminder. It belongs to a course and repeats every time that class happens. */
data class ReminderItem(
    val id: Long,
    val courseCode: String,
    val text: String
)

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
