package com.siva.amritatimetable.core

import com.siva.amritatimetable.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class DaySlotsTest {

    private val timetable = SampleData.timetable

    @Test
    fun everyDayHasAllElevenSlotsPlusTheIntervalBreak() {
        DayOfWeek.values().filter { it != DayOfWeek.SATURDAY && it != DayOfWeek.SUNDAY }.forEach { day ->
            val slots = daySlotsFor(timetable, day)
            assertEquals(12, slots.size)
            assertEquals(1, slots.count { it.kind == SlotKind.BREAK })
            assertEquals(1, slots.count { it.kind == SlotKind.LUNCH })
        }
    }

    @Test
    fun boxesAreInTimeOrderAndNeverOverlap() {
        val slots = daySlotsFor(timetable, DayOfWeek.MONDAY)
        slots.zipWithNext().forEach { (a, b) -> assertTrue(a.end <= b.start) }
        assertEquals(LocalTime.of(8, 0), slots.first().start)
        assertEquals(LocalTime.of(17, 25), slots.last().end)
    }

    @Test
    fun slotsAreNumberedOneToElevenAndTheBreakHasNoNumber() {
        val slots = daySlotsFor(timetable, DayOfWeek.MONDAY)
        assertEquals((1..11).toList(), slots.mapNotNull { it.slotNumber })
        assertEquals(null, slots.first { it.kind == SlotKind.BREAK }.slotNumber)
        assertEquals(7, slots.first { it.kind == SlotKind.LUNCH }.slotNumber)
    }

    @Test
    fun aFreeSlotIsADash() {
        val first = daySlotsFor(timetable, DayOfWeek.MONDAY).first()
        assertEquals(SlotKind.EMPTY, first.kind)
        assertEquals("-", first.title)
        assertEquals(null, first.courseCode)
    }

    @Test
    fun aLabShowsInBothSlotsButRemindersAreForTheFirstOnly() {
        val lab = daySlotsFor(timetable, DayOfWeek.TUESDAY).filter { it.title.endsWith("(Lab)") }
        assertEquals(2, lab.size)
        assertTrue(lab[0].firstOfBlock)
        assertFalse(lab[1].firstOfBlock)
        assertEquals(lab[0].courseCode, lab[1].courseCode)
    }

    @Test
    fun courseNamesReplaceCodes() {
        val slots = daySlotsFor(timetable, DayOfWeek.MONDAY, mapOf("23MAT216" to "Maths"))
        assertTrue(slots.any { it.title == "Maths" })
    }
}