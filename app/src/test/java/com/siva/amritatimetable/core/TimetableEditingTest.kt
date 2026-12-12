package com.siva.amritatimetable.core

import com.siva.amritatimetable.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class TimetableEditingTest {

    private val entries = SampleData.entries
    private val slots = AmritaSlots.default

    private fun check(candidate: Entry, replacing: Entry? = null, list: List<Entry> = entries) =
        validatePlacement(list, slots, candidate, replacing)

    // ---- rows ------------------------------------------------------------------

    @Test
    fun tuesdayHasTenRowsWithTheLabAsOne() {
        val rows = daySlotRows(entries, slots, TUESDAY)
        assertEquals(10, rows.size)
        val lab = rows.first { it.entry?.type == EntryType.LAB }
        assertEquals(5, lab.startSlot)
        assertEquals(6, lab.endSlot)
        assertEquals(LocalTime.of(11, 35), lab.start)
        assertEquals(LocalTime.of(13, 15), lab.end)
    }

    @Test
    fun lunchIsABreakRowThatCannotBeEdited() {
        val rows = daySlotRows(entries, slots, TUESDAY)
        val lunch = rows.first { it.isBreak }
        assertEquals(7, lunch.startSlot)
        assertNull(lunch.entry)
    }

    @Test
    fun emptySlotsAreRowsWithoutAnEntry() {
        val rows = daySlotRows(entries, slots, MONDAY)
        assertEquals(1, rows[0].startSlot)
        assertNull(rows[0].entry)
        assertFalse(rows[0].isBreak)
        assertEquals(2, rows[1].startSlot)
        assertNull(rows[1].entry)
    }

    @Test
    fun anEmptyTimetableStillShowsEverySlot() {
        val rows = daySlotRows(emptyList(), slots, MONDAY)
        assertEquals(11, rows.size)
        assertEquals(1, rows.count { it.isBreak })
    }

    // ---- validation ------------------------------------------------------------

    @Test
    fun aNewClassInAnEmptySlotIsFine() {
        assertNull(check(Entry(MONDAY, 1, 1, "NEW")))
    }

    @Test
    fun aBlankCourseCodeIsRejected() {
        assertEquals("Enter a course code", check(Entry(MONDAY, 1, 1, "   ")))
    }

    @Test
    fun overlappingAnotherClassIsRejected() {
        val message = check(Entry(TUESDAY, 6, 1, "NEW"))
        assertNotNull(message)
        assertTrue(message!!.contains("23CSE211"))
        assertTrue(message.contains("slot 5"))
    }

    @Test
    fun aClassMayReplaceItself() {
        val lab = entries.first { it.dayOrder == TUESDAY && it.startSlot == 5 }
        assertNull(check(lab.copy(spanSlots = 1), replacing = lab))
    }

    @Test
    fun growingIntoTheNextOccupiedSlotIsRejected() {
        val maths = entries.first { it.dayOrder == MONDAY && it.startSlot == 4 }
        val message = check(maths.copy(spanSlots = 2), replacing = maths)
        assertTrue(message!!.contains("23CSE213"))
    }

    @Test
    fun movingToAFreeSlotIsFine() {
        val maths = entries.first { it.dayOrder == MONDAY && it.startSlot == 4 }
        assertNull(check(maths.copy(startSlot = 1), replacing = maths))
    }

    @Test
    fun theLunchSlotCannotHoldAClass() {
        val message = check(Entry(MONDAY, 7, 1, "NEW"))
        assertTrue(message!!.contains("break"))
    }

    @Test
    fun aClassCannotRunThroughLunch() {
        val message = check(Entry(MONDAY, 6, 2, "NEW"), list = emptyList())
        assertTrue(message!!.contains("break"))
    }

    @Test
    fun aClassCannotRunPastTheLastSlot() {
        val message = check(Entry(FRIDAY, 11, 2, "NEW"))
        assertTrue(message!!.contains("past the last slot"))
    }

    @Test
    fun aZeroSlotClassIsRejected() {
        assertEquals("A class needs at least 1 slot", check(Entry(MONDAY, 1, 0, "NEW")))
    }

    @Test
    fun otherDaysDoNotConflict() {
        // Wednesday has a lab in slots 5-6, Thursday slot 5 is free.
        assertNull(check(Entry(THURSDAY, 5, 1, "NEW")))
        assertNotNull(check(Entry(WEDNESDAY, 5, 1, "NEW")))
    }

    // ---- changing the list -----------------------------------------------------

    @Test
    fun applyPlacementAddsANewEntry() {
        val added = Entry(MONDAY, 1, 1, "NEW")
        val result = applyPlacement(entries, added)
        assertEquals(entries.size + 1, result.size)
        assertTrue(result.contains(added))
    }

    @Test
    fun applyPlacementReplacesTheEditedEntry() {
        val maths = entries.first { it.dayOrder == MONDAY && it.startSlot == 4 }
        val edited = maths.copy(courseCode = "CHANGED")
        val result = applyPlacement(entries, edited, replacing = maths)
        assertEquals(entries.size, result.size)
        assertFalse(result.contains(maths))
        assertTrue(result.contains(edited))
    }

    @Test
    fun removeEntryDeletesOnlyThatEntry() {
        val maths = entries.first { it.dayOrder == MONDAY && it.startSlot == 4 }
        val result = removeEntry(entries, maths)
        assertEquals(entries.size - 1, result.size)
        assertFalse(result.contains(maths))
    }

    @Test
    fun anEditedTimetableDrivesTheScheduleLogic() {
        val monday = LocalDate.of(2026, 12, 7)
        val early = Entry(MONDAY, 1, 1, "EARLY")
        assertNull(check(early))
        val edited = applyPlacement(entries, early)

        val status = computeStatus(
            LocalDateTime.of(monday, LocalTime.of(7, 30)),
            Timetable(slots, edited),
            emptyMap()
        )
        assertEquals(Phase.BEFORE_FIRST_CLASS, status.phase)
        assertEquals("EARLY", status.next!!.block.courseCode)
        assertEquals(LocalTime.of(8, 0), status.next!!.block.start)
    }
}
