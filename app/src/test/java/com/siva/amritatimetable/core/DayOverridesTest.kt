package com.siva.amritatimetable.core

import com.siva.amritatimetable.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDate
import java.time.LocalDateTime

class DayOverridesTest {

    private val timetable = SampleData.timetable
    private val monday = LocalDate.of(2026, 12, 14)
    private val tuesday = monday.plusDays(1)
    private fun at(date: LocalDate, h: Int, m: Int) = LocalDateTime.of(date, java.time.LocalTime.of(h, m))

    // Sample Monday: slot 4 = 23MAT216 (10:45-11:35), slot 5 = 23CSE213 (11:35-12:25)
    private val cancelMat = DayOverride(monday, 4, OverrideKind.CANCELLED)
    private val replaceMat = DayOverride(monday, 4, OverrideKind.REPLACED, "23CSE212")

    @Test
    fun aCancelledClassIsRemovedFromTheDay() {
        val changed = applyOverrides(timetable, MONDAY, listOf(cancelMat))
        assertEquals(timetable.entries.size - 1, changed.entries.size)
        assertTrue(blocksFor(changed, MONDAY).none { it.courseCode == "23MAT216" })
    }

    @Test
    fun aReplacedClassKeepsItsSlotWithTheNewCourse() {
        val changed = blocksFor(applyOverrides(timetable, MONDAY, listOf(replaceMat)), MONDAY)
        val slot4 = changed.first { it.start == java.time.LocalTime.of(10, 45) }
        assertEquals("23CSE212", slot4.courseCode)
    }

    @Test
    fun theWeeklyTimetableItselfIsNeverChanged() {
        val before = timetable.entries
        applyOverrides(timetable, MONDAY, listOf(cancelMat))
        assertEquals(before, timetable.entries)
    }

    @Test
    fun otherWeekdaysAreNotTouchedByAMondayChange() {
        val tuesdayBefore = blocksFor(timetable, TUESDAY)
        val tuesdayAfter = blocksFor(applyOverrides(timetable, MONDAY, listOf(cancelMat)), TUESDAY)
        assertEquals(tuesdayBefore, tuesdayAfter)
    }

    @Test
    fun aCancelledClassStillShowsInTheDayAsCancelled() {
        val slot = daySlotsFor(timetable, MONDAY, overrides = listOf(cancelMat)).first { it.slotNumber == 4 }
        assertEquals(SlotKind.CANCELLED, slot.kind)
        assertEquals("23MAT216", slot.title)
        assertEquals("Cancelled", slot.tag)
        assertFalse(slot.firstOfBlock)
    }

    @Test
    fun aReplacedClassIsTaggedChanged() {
        val slot = daySlotsFor(timetable, MONDAY, overrides = listOf(replaceMat)).first { it.slotNumber == 4 }
        assertEquals(SlotKind.CLASS, slot.kind)
        assertEquals("23CSE212", slot.courseCode)
        assertEquals("Changed", slot.tag)
    }

    @Test
    fun aDayWithNoChangesHasNoTags() {
        assertTrue(daySlotsFor(timetable, MONDAY).all { it.tag == null })
    }

    @Test
    fun aCancelledLabIsCancelledInBothSlots() {
        val cancelLab = DayOverride(tuesday, 5, OverrideKind.CANCELLED)
        val slots = daySlotsFor(timetable, TUESDAY, overrides = listOf(cancelLab))
        assertEquals(listOf(5, 6), slots.filter { it.kind == SlotKind.CANCELLED }.mapNotNull { it.slotNumber })
    }

    @Test
    fun theEntryCoveringALabsSecondSlotIsTheOneThatStartsEarlier() {
        val entry = entryCovering(timetable, TUESDAY, 6)
        assertNotNull(entry)
        assertEquals(5, entry!!.startSlot)
        assertNull(entryCovering(timetable, MONDAY, 1))
    }

    @Test
    fun overridesOnPicksOnlyThatDate() {
        val all = listOf(cancelMat, DayOverride(tuesday, 3, OverrideKind.CANCELLED))
        assertEquals(listOf(cancelMat), overridesOn(monday, all))
    }

    @Test
    fun aCancelledClassIsNotCurrentAndTheNextClassMovesOn() {
        // 11:00 on Monday would be 23MAT216; with it cancelled nothing is on and 23CSE213 is next.
        val status = computeStatus(at(monday, 11, 0), timetable, emptyMap(), listOf(cancelMat))
        assertNull(status.current)
        assertEquals(Phase.BETWEEN_CLASSES, status.phase)
        assertEquals("23CSE213", status.next!!.block.courseCode)
    }

    @Test
    fun aReplacedClassIsCurrentWithTheNewCourse() {
        val status = computeStatus(at(monday, 11, 0), timetable, emptyMap(), listOf(replaceMat))
        assertEquals("23CSE212", status.current!!.courseCode)
    }

    @Test
    fun aChangeOnOneDateDoesNotAffectTheSameWeekdayNextWeek() {
        val nextMonday = monday.plusDays(7)
        val status = computeStatus(at(nextMonday, 11, 0), timetable, emptyMap(), listOf(cancelMat))
        assertEquals("23MAT216", status.current!!.courseCode)
    }

    @Test
    fun theNextDaysFirstClassSkipsAClassCancelledThatDay() {
        // Tuesday starts with 23CSE211 in slot 3. Cancel it for that Tuesday only.
        val cancelFirst = DayOverride(tuesday, 3, OverrideKind.CANCELLED)
        val normal = computeStatus(at(monday, 18, 0), timetable, emptyMap())
        val changed = computeStatus(at(monday, 18, 0), timetable, emptyMap(), listOf(cancelFirst))
        assertEquals("23CSE211", normal.next!!.block.courseCode)
        assertEquals("23CSE214", changed.next!!.block.courseCode)
    }

    @Test
    fun theWidgetShowsWhatWasChanged() {
        val day = buildWidgetDay(
            monday, at(monday, 9, 0), timetable, emptyMap(), emptyMap(), emptyMap(), listOf(cancelMat)
        )
        assertTrue(day.rows.any { it.title == "23MAT216 · Cancelled" })
    }
}
