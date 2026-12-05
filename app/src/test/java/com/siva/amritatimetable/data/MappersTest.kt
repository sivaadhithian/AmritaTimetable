package com.siva.amritatimetable.data

import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.EntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class MappersTest {

    @Test
    fun entryRoundTripKeepsEveryField() {
        val original = Entry(DayOfWeek.TUESDAY, 5, 2, "23CSE211", EntryType.LAB)
        val back = original.toEntity().toCore()
        assertEquals(original, back)
    }

    @Test
    fun entryEntityStoresSimpleValues() {
        val entity = Entry(DayOfWeek.FRIDAY, 8, 2, "23CSE214", EntryType.LAB).toEntity()
        assertEquals(5, entity.dayOrder)
        assertEquals("LAB", entity.type)
        assertEquals(0L, entity.id)
    }

    @Test
    fun unknownTypeFallsBackToClass() {
        val entity = EntryEntity(1, 1, 1, 1, "X", "SOMETHING_NEW")
        assertEquals(EntryType.CLASS, entity.toCore().type)
    }

    @Test
    fun rowsWithABrokenDayNumberAreSkipped() {
        val rows = listOf(
            EntryEntity(1, 1, 3, 1, "GOOD", "CLASS"),
            EntryEntity(2, 99, 3, 1, "BAD-DAY", "CLASS")
        )
        val entries = rows.toCoreEntries()
        assertEquals(1, entries.size)
        assertEquals("GOOD", entries[0].courseCode)
    }

    @Test
    fun calendarOverrideRoundTrip() {
        val day = CalendarDay(LocalDate.of(2026, 12, 12), dayOrder = DayOfWeek.MONDAY)
        val entity = day.toEntity()
        assertEquals("2026-12-12", entity.date)
        assertEquals(1, entity.dayOrder)
        assertEquals(day, entity.toCore())
    }

    @Test
    fun calendarHolidayAndNoteRoundTrip() {
        val day = CalendarDay(
            LocalDate.of(2026, 12, 25),
            holidayName = "Christmas",
            importantNote = "Hostel closes at 6 pm"
        )
        assertEquals(day, day.toEntity().toCore())
    }

    @Test
    fun calendarRowWithABadDateIsSkipped() {
        assertNull(CalendarDayEntity("not-a-date").toCore())
        val rows = listOf(
            CalendarDayEntity("2026-12-12", dayOrder = 1),
            CalendarDayEntity("garbage")
        )
        val map = rows.toCalendarMap()
        assertEquals(1, map.size)
        assertTrue(map.containsKey(LocalDate.of(2026, 12, 12)))
    }

    @Test
    fun calendarMapIsReadyForComputeStatus() {
        val rows = listOf(
            CalendarDayEntity("2026-12-12", dayOrder = 1),
            CalendarDayEntity("2026-12-07", holidayName = "Test Holiday")
        )
        val map = rows.toCalendarMap()
        assertEquals(DayOfWeek.MONDAY, map.getValue(LocalDate.of(2026, 12, 12)).dayOrder)
        assertEquals("Test Holiday", map.getValue(LocalDate.of(2026, 12, 7)).holidayName)
    }
}
