package com.siva.amritatimetable.core

import java.time.DayOfWeek
import java.time.format.DateTimeFormatter

/*
 * Importing a timetable from plain text, so a student can photograph the timetable, let an AI app
 * (ChatGPT, Gemini, Claude ...) read it, and paste the answer back. An AI app cannot make the
 * compressed AMRT share code, so it is asked for this simple line format instead:
 *
 *   CLASS  | Mon | 4 | 1 | 23MAT216 | CLASS | AB III - C102      day | first slot | slots | code | type | room
 *   COURSE | 23MAT216 | Probability                               code | name   (optional)
 *
 * Reading is forgiving about the way the AI wraps its answer (code fences, bullets, a markdown table,
 * a sentence before or after) and strict about the classes themselves: every CLASS line has to fit the
 * timetable, and the first problems are named by line so they can be pasted back to the AI to fix.
 */

private val dayNames = mapOf(
    "MON" to DayOfWeek.MONDAY, "TUE" to DayOfWeek.TUESDAY, "WED" to DayOfWeek.WEDNESDAY,
    "THU" to DayOfWeek.THURSDAY, "FRI" to DayOfWeek.FRIDAY
)

private val typeNames = mapOf(
    "CLASS" to EntryType.CLASS, "THEORY" to EntryType.CLASS,
    "LAB" to EntryType.LAB,
    "ELECTIVE" to EntryType.ELECTIVE,
    "MENTORING" to EntryType.MENTORING
)

private val smallWords = setOf("a", "an", "and", "of", "for", "to", "the", "in", "on", "from", "with")
private const val MAX_PROBLEMS_SHOWN = 3

/** Reads a share code (AMRT…) or the plain text from an AI app, whichever the person pasted. */
fun decodeTimetableInput(input: String, slots: List<SlotTime> = AmritaSlots.default): ShareCodeResult =
    if (input.contains("AMRT", ignoreCase = true)) decodeShareCode(input, slots) else parseTimetableText(input, slots)

/** The lines of one reply, with the decoration an AI app adds around them removed. */
private fun cleanLine(raw: String): List<String> {
    var line = raw.trim().replace("`", "").replace("*", "").replace('\u00A0', ' ').trim()
    line = line.replace(Regex("^(?:[-•–]\\s+|\\d+[.)]\\s+)"), "").trim()
    line = line.trim('|').trim()
    if (line.isEmpty() || line.all { it == '-' || it == '|' || it == ':' || it == ' ' }) return emptyList()
    return line.split('|').map { it.trim() }
}

fun parseTimetableText(input: String, slots: List<SlotTime> = AmritaSlots.default): ShareCodeResult {
    val entries = mutableListOf<Entry>()
    val names = linkedMapOf<String, String>()
    val problems = mutableListOf<String>()
    var classLines = 0

    input.lines().forEachIndexed { index, raw ->
        val fields = cleanLine(raw)
        if (fields.isEmpty()) return@forEachIndexed
        val label = "Line ${index + 1}"
        when (fields[0].uppercase()) {
            "CLASS" -> {
                classLines++
                if (fields.size < 6) {
                    problems.add("$label: expected CLASS | day | slot | slots | course code | type | room")
                    return@forEachIndexed
                }
                val day = parseDay(fields[1])
                val slot = fields[2].toIntOrNull()
                val span = fields[3].toIntOrNull()
                val code = fields[4].trim()
                val type = typeNames[fields[5].trim().uppercase()]
                val room = if (fields.size > 6) cleanRoom(fields.drop(6).joinToString(" | ")) else null
                val problem = when {
                    day == null -> "\"${fields[1]}\" isn't a day from Mon to Fri"
                    slot == null -> "\"${fields[2]}\" isn't a slot number"
                    span == null -> "\"${fields[3]}\" isn't a number of slots"
                    code.isEmpty() || code.length > MAX_COURSE_CODE_LENGTH -> "the course code is missing or too long"
                    type == null -> "\"${fields[5]}\" isn't a type. Use CLASS, LAB, ELECTIVE or MENTORING"
                    else -> null
                }
                if (problem != null) {
                    problems.add("$label: $problem")
                    return@forEachIndexed
                }
                val entry = Entry(day!!, slot!!, span!!, code, type!!, room)
                val clash = validatePlacement(entries, slots, entry)
                if (clash != null) {
                    problems.add("$label: ${code} on ${day.shortName()} slot $slot - $clash")
                } else {
                    entries.add(entry)
                }
            }
            "COURSE" -> {
                if (fields.size >= 3 && fields[1].isNotBlank() && fields[2].isNotBlank()) {
                    names[fields[1].trim()] = shortCourseName(fields[2])
                }
            }
            else -> Unit // a sentence, a heading or a table header: ignore
        }
    }

    if (problems.isNotEmpty()) {
        val shown = problems.take(MAX_PROBLEMS_SHOWN).joinToString("\n")
        val more = if (problems.size > MAX_PROBLEMS_SHOWN) "\n…and ${problems.size - MAX_PROBLEMS_SHOWN} more" else ""
        return ShareCodeResult.Invalid("Some classes couldn't be read:\n$shown$more")
    }
    if (entries.isEmpty()) {
        return ShareCodeResult.Invalid(
            if (classLines == 0) {
                "No classes found. The reply should contain lines like:\nCLASS | Mon | 4 | 1 | 23MAT216 | CLASS | AB III - C102"
            } else {
                "No classes could be read from this text."
            }
        )
    }
    if (entries.size > MAX_ENTRIES) return ShareCodeResult.Invalid("That's more classes than a week can hold.")

    val used = entries.map { it.courseCode }
    val usedNames = names.filterKeys { code -> used.any { it.equals(code, ignoreCase = true) } }
        .mapKeys { (code, _) -> used.first { it.equals(code, ignoreCase = true) } }
    return ShareCodeResult.Valid(SharedTimetable(entries, usedNames))
}

private fun parseDay(text: String): DayOfWeek? {
    val clean = text.trim()
    clean.toIntOrNull()?.let { return if (it in 1..5) DayOfWeek.of(it) else null }
    return dayNames[clean.take(3).uppercase()]
}

private fun DayOfWeek.shortName(): String = getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)

/**
 * A course name that fits the app's limit. Short names stay as they are; a long one becomes the
 * initials of its main words ("Design and Analysis of Algorithms" -> "DAA"), which is how students
 * already say them.
 */
fun shortCourseName(name: String): String {
    // "ProbabilityandRandomProcesses" (spaces lost) -> "Probabilityand Random Processes"
    val spaced = name.trim().replace(Regex("(?<=[a-z])(?=[A-Z])"), " ").replace(Regex("\\s+"), " ")
    if (spaced.length <= MAX_COURSE_NAME_LENGTH) return spaced
    val words = spaced.split(' ').filter { it.isNotEmpty() && it.lowercase() !in smallWords }
    if (words.size < 2) return spaced.take(MAX_COURSE_NAME_LENGTH).trim()
    val initials = words.joinToString("") { word ->
        if (word.all { it == 'I' || it == 'V' || it == 'X' }) word else word.first().uppercase()
    }
    return if (initials.length in 2..MAX_COURSE_NAME_LENGTH) initials else spaced.take(MAX_COURSE_NAME_LENGTH).trim()
}

/**
 * The message the app sends along with the photo of the timetable. The slot numbers come from the
 * app's own slot list, so the AI numbers the columns the way this app does.
 */
fun aiImportPrompt(slots: List<SlotTime> = AmritaSlots.default): String {
    val time = DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH)
    val slotList = slots.joinToString("\n") {
        val label = if (it.isBreak) " (lunch break - never has a class)" else ""
        "Slot ${it.index}: ${it.start.format(time)} - ${it.end.format(time)}$label"
    }
    return """
Read this college timetable (a photo, PDF or file) and turn it into plain text lines in the exact format below. Reply with ONLY the lines inside one code block. No explanation.

Slot numbers (use the numbers written in the header row of the timetable; the interval break column has no number):
$slotList

Format, one class per line (day is Mon, Tue, Wed, Thu or Fri):
CLASS | day | first slot | number of slots | course code | type | room

Rules:
- A class that spans 2 columns (a lab) is ONE line: first slot = its left column, number of slots = 2.
- Type is CLASS for normal theory classes, LAB for labs, ELECTIVE for "Free Elective", MENTORING for mentoring.
- Course code is only the code, like 23MAT216 (no "Lab", no names). For mentoring write the code Mentoring, for a free elective write Free Elective 1.
- Room is the classroom from the venue table or header (for example AB III - C102). Leave it empty if the timetable does not show it.
- Skip empty cells, breaks and cells that only say "Occupied".
- Then add one line per course so the app can show names: COURSE | course code | short name (at most 15 characters).

Example:
CLASS | Mon | 4 | 1 | 23MAT216 | CLASS | AB III - C102
CLASS | Tue | 5 | 2 | 23CSE211 | LAB |
COURSE | 23MAT216 | Probability
""".trimIndent()
}
