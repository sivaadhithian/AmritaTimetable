package com.siva.amritatimetable.data

import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.CalendarEvent
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.EntryType
import com.siva.amritatimetable.core.EventSource
import com.siva.amritatimetable.core.EventType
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
    fun theRoomIsStoredCleanedAndReadBack() {
        val entity = Entry(DayOfWeek.MONDAY, 4, 1, "23MAT216", EntryType.CLASS, "  AB III - C102 ").toEntity()
        assertEquals("AB III - C102", entity.room)
        assertEquals("AB III - C102", entity.toCore().room)
    }

    @Test
    fun aClassWithoutARoomHasANullRoom() {
        val entity = Entry(DayOfWeek.MONDAY, 4, 1, "23MAT216").toEntity()
        org.junit.Assert.assertNull(entity.room)
        org.junit.Assert.assertNull(EntryEntity(1, 1, 1, 1, "X", "CLASS", "   ").toCore().room)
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

    // ---- calendar events ----------------------------------------------------

    @Test
    fun eventRoundTripKeepsEveryField() {
        val event = CalendarEvent(7, LocalDate.of(2026, 12, 14), EventType.LAB_EVALUATION, "OS lab", EventSource.USER)
        val entity = event.toEntity()
        assertEquals("2026-12-14", entity.date)
        assertEquals("LAB_EVALUATION", entity.type)
        assertEquals("USER", entity.source)
        assertEquals(event, entity.toCore())
    }

    @Test
    fun importedEventsKeepTheirSource() {
        val event = CalendarEvent(0, LocalDate.of(2026, 10, 29), EventType.NOTE, "Last Instruction Day", EventSource.IMPORTED)
        assertEquals(EventSource.IMPORTED, event.toEntity().toCore()!!.source)
    }

    @Test
    fun anUnknownEventTypeBecomesANoteAndAnUnknownSourceBecomesUser() {
        val core = CalendarEventEntity(1, "2026-12-14", "SOMETHING_NEW", "text", "ELSEWHERE").toCore()!!
        assertEquals(EventType.NOTE, core.type)
        assertEquals(EventSource.USER, core.source)
    }

    @Test
    fun anEventRowWithABadDateIsSkipped() {
        assertNull(CalendarEventEntity(1, "garbage", "TEST", "x", "USER").toCore())
        val rows = listOf(
            CalendarEventEntity(1, "2026-12-14", "TEST", "good", "USER"),
            CalendarEventEntity(2, "not-a-date", "TEST", "bad", "USER")
        )
        assertEquals(listOf("good"), rows.toCoreEvents().map { it.text })
    }

    // ---- event types ------------------------------------------------------------

    @Test
    fun eventTypeRoundTripKeepsEveryField() {
        val type = EventType("custom_quiz", "Quiz", 0xFFBBDEFB.toInt(), 4)
        assertEquals(type, type.toEntity().toCore())
    }

    @Test
    fun anEventTakesItsTypeFromTheSavedTypes() {
        val quiz = EventType("custom_quiz", "Quiz", 0xFFBBDEFB.toInt(), 4)
        val types = listOf(quiz.toEntity()).toTypeMap()
        val event = CalendarEvent(1, LocalDate.of(2026, 12, 14), quiz, "unit 2", EventSource.USER)
        assertEquals("custom_quiz", event.toEntity().type)
        assertEquals(event, event.toEntity().toCore(types))
        // a renamed type shows its new name on events saved earlier
        val renamed = listOf(quiz.copy(name = "Mini test").toEntity()).toTypeMap()
        assertEquals("Mini test", event.toEntity().toCore(renamed)!!.type.name)
    }

    @Test
    fun anEventOfADeletedTypeBecomesANote() {
        val row = CalendarEventEntity(1, "2026-12-14", "custom_gone", "text", "USER")
        assertEquals(EventType.NOTE, row.toCore(emptyMap())!!.type)
    }
}
