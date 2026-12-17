package com.siva.amritatimetable.data

import com.siva.amritatimetable.core.AmritaSlots
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.EntryType
import com.siva.amritatimetable.core.Timetable
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY

/**
 * Semester IV, B.Tech CSE, Section D. Test data only; the app no longer ships a sample timetable.
 * `entries` / `timetable` have no rooms and are the fixed fixture the tests use.
 * `entriesWithRooms` is what the "Load sample timetable" button saves: the same classes with the
 * classrooms of the published timetable (theory classes in AB III - C102, mentoring in the
 * mentor's cabin). Labs and the free elective have no room in the sheet, so they are left empty.
 */
object SampleData {

    private fun e(
        day: DayOfWeek,
        slot: Int,
        code: String,
        span: Int = 1,
        type: EntryType = EntryType.CLASS
    ) = Entry(day, slot, span, code, type)

    val entries: List<Entry> = listOf(
        // Monday
        e(MONDAY, 3, "Free Elective 1", type = EntryType.ELECTIVE),
        e(MONDAY, 4, "23MAT216"),
        e(MONDAY, 5, "23CSE213"),
        e(MONDAY, 6, "23CSE212"),
        e(MONDAY, 8, "23CSE211"),
        e(MONDAY, 9, "22ADM201"),
        e(MONDAY, 10, "23CSE214"),
        // Tuesday
        e(TUESDAY, 3, "23CSE211"),
        e(TUESDAY, 4, "23CSE214"),
        e(TUESDAY, 5, "23CSE211", span = 2, type = EntryType.LAB),
        e(TUESDAY, 8, "23LSE211"),
        e(TUESDAY, 9, "23LSE211"),
        e(TUESDAY, 10, "23LSE211"),
        // Wednesday
        e(WEDNESDAY, 2, "23CSE211"),
        e(WEDNESDAY, 5, "23CSE212", span = 2, type = EntryType.LAB),
        e(WEDNESDAY, 8, "23MAT216"),
        e(WEDNESDAY, 9, "23CSE213"),
        // Thursday
        e(THURSDAY, 3, "Free Elective 1", type = EntryType.ELECTIVE),
        e(THURSDAY, 4, "23CSE213"),
        e(THURSDAY, 6, "Mentoring", type = EntryType.MENTORING),
        e(THURSDAY, 8, "23MAT216"),
        e(THURSDAY, 9, "23MAT216"),
        // Friday
        e(FRIDAY, 2, "23MAT216"),
        e(FRIDAY, 3, "23CSE211"),
        e(FRIDAY, 4, "23CSE214"),
        e(FRIDAY, 5, "23CSE212"),
        e(FRIDAY, 6, "23CSE213"),
        e(FRIDAY, 8, "23CSE214", span = 2, type = EntryType.LAB),
        e(FRIDAY, 10, "Mentoring", type = EntryType.MENTORING)
    )

    val timetable = Timetable(AmritaSlots.default, entries)

    const val THEORY_ROOM = "AB III - C102"
    const val MENTORING_ROOM = "Respective Cabin"

    val entriesWithRooms: List<Entry> = entries.map { entry ->
        entry.copy(
            room = when (entry.type) {
                EntryType.CLASS -> THEORY_ROOM
                EntryType.MENTORING -> MENTORING_ROOM
                EntryType.LAB, EntryType.ELECTIVE -> null
            }
        )
    }
}
