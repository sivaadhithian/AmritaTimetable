package com.siva.amritatimetable.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate

class CalendarEventsTest {

    private fun d(month: Int, day: Int, year: Int = 2026) = LocalDate.of(year, month, day)

    private fun event(date: LocalDate, type: EventType, text: String, id: Long = 0, source: EventSource = EventSource.USER) =
        CalendarEvent(id, date, type, text, source)

    // ---- labels and validation -------------------------------------------------

    @Test
    fun everyTypeHasAReadableLabel() {
        assertEquals("Test", eventTypeLabel(EventType.TEST))
        assertEquals("Submission", eventTypeLabel(EventType.SUBMISSION))
        assertEquals("Lab evaluation", eventTypeLabel(EventType.LAB_EVALUATION))
        assertEquals("Note", eventTypeLabel(EventType.NOTE))
    }

    @Test
    fun eventTextMustBeFilledAndAtMostSixtyCharacters() {
        assertNotNull(validateEvent("   "))
        assertNull(validateEvent("DBMS unit 1"))
        assertNull(validateEvent("a".repeat(60)))
        assertNotNull(validateEvent("a".repeat(61)))
    }

    // ---- colouring -------------------------------------------------------------

    @Test
    fun notesNeverColourADate() {
        val day = d(12, 14)
        assertNull(cellEventType(day, listOf(event(day, EventType.NOTE, "bring ID"))))
        assertNull(cellEventType(day, emptyList()))
    }

    @Test
    fun eachColouredTypeColoursItsDate() {
        val day = d(12, 14)
        assertEquals(EventType.TEST, cellEventType(day, listOf(event(day, EventType.TEST, "x"))))
        assertEquals(EventType.SUBMISSION, cellEventType(day, listOf(event(day, EventType.SUBMISSION, "x"))))
        assertEquals(EventType.LAB_EVALUATION, cellEventType(day, listOf(event(day, EventType.LAB_EVALUATION, "x"))))
    }

    @Test
    fun whenSeveralTypesShareADayTestBeatsLabBeatsSubmission() {
        val day = d(12, 14)
        fun types(vararg t: EventType) = t.map { event(day, it, "x") }
        assertEquals(EventType.TEST, cellEventType(day, types(EventType.SUBMISSION, EventType.TEST, EventType.NOTE)))
        assertEquals(EventType.LAB_EVALUATION, cellEventType(day, types(EventType.SUBMISSION, EventType.LAB_EVALUATION)))
    }

    @Test
    fun eventsOfOtherDatesDoNotColourThisOne() {
        val events = listOf(event(d(12, 15), EventType.TEST, "x"))
        assertNull(cellEventType(d(12, 14), events))
    }

    @Test
    fun eventsOnADateAreListedColouredTypesFirstThenNotes() {
        val day = d(12, 14)
        val events = listOf(
            event(day, EventType.NOTE, "bring ID"),
            event(day, EventType.SUBMISSION, "record"),
            event(day, EventType.TEST, "unit 1"),
            event(d(12, 15), EventType.TEST, "other day")
        )
        assertEquals(
            listOf("unit 1", "record", "bring ID"),
            eventsOn(day, events).map { it.text }
        )
    }

    // ---- the upcoming list -----------------------------------------------------

    private val noEvents = emptyList<CalendarEvent>()

    @Test
    fun consecutiveDaysWithTheSameHolidayBecomeOneItem() {
        val calendar = listOf(
            CalendarDay(d(1, 11, 2027), holidayName = "Winter Break"),
            CalendarDay(d(1, 12, 2027), holidayName = "Winter Break"),
            CalendarDay(d(1, 13, 2027), holidayName = "Winter Break"),
            CalendarDay(d(1, 14, 2027), holidayName = "Winter Break"),
            CalendarDay(d(1, 15, 2027), holidayName = "Pongal")
        ).associateBy { it.date }

        val items = upcomingItems(calendar, noEvents, d(1, 1, 2027), 90)
        assertEquals(2, items.size)
        assertEquals(d(1, 11, 2027), items[0].start)
        assertEquals(d(1, 14, 2027), items[0].end)
        assertEquals("Winter Break", items[0].text)
        assertEquals("Pongal", items[1].text)
        assertEquals(items[1].start, items[1].end)
    }

    @Test
    fun aWeekendDoesNotBreakARunOfTheSameHoliday() {
        // Fri 6 Nov, (Sat 7, Sun 8 have nothing), Mon 9 Nov
        val calendar = listOf(
            CalendarDay(d(11, 6), holidayName = "No classes"),
            CalendarDay(d(11, 9), holidayName = "No classes")
        ).associateBy { it.date }
        val items = upcomingItems(calendar, noEvents, d(11, 1), 30)
        assertEquals(1, items.size)
        assertEquals(d(11, 6), items[0].start)
        assertEquals(d(11, 9), items[0].end)
    }

    @Test
    fun aWeekendDayWithItsOwnEntryBreaksTheRun() {
        val calendar = listOf(
            CalendarDay(d(11, 6), holidayName = "No classes"),
            CalendarDay(d(11, 7), holidayName = "Special day"),
            CalendarDay(d(11, 9), holidayName = "No classes")
        ).associateBy { it.date }
        val items = upcomingItems(calendar, noEvents, d(11, 1), 30)
        assertEquals(listOf("No classes", "Special day", "No classes"), items.map { it.text })
    }

    @Test
    fun differentHolidaysAreNeverJoined() {
        val calendar = listOf(
            CalendarDay(d(10, 19), holidayName = "Ayudha Pooja"),
            CalendarDay(d(10, 20), holidayName = "Vijayadashami")
        ).associateBy { it.date }
        assertEquals(2, upcomingItems(calendar, noEvents, d(10, 1), 60).size)
    }

    @Test
    fun timetableChangesAreListedButHolidaysHideThem() {
        val saturday = d(12, 19)
        val calendar = mapOf(
            saturday to CalendarDay(saturday, dayOrder = WEDNESDAY),
            d(12, 5) to CalendarDay(d(12, 5), dayOrder = MONDAY, holidayName = "Cancelled")
        )
        val items = upcomingItems(calendar, noEvents, d(12, 1), 60)
        assertEquals(
            listOf(ItemKind.HOLIDAY, ItemKind.TIMETABLE_CHANGE),
            items.map { it.kind }
        )
        assertEquals("Follows Wednesday timetable", items[1].text)
    }

    @Test
    fun eventsAreListedWithTheirTypes() {
        val events = listOf(
            event(d(12, 14), EventType.SUBMISSION, "DBMS record"),
            event(d(12, 10), EventType.LAB_EVALUATION, "OS lab"),
            event(d(12, 24), EventType.TEST, "Maths"),
            event(d(12, 20), EventType.NOTE, "Bring ID")
        )
        val items = upcomingItems(emptyMap(), events, d(12, 1), 90)
        assertTrue(items.all { it.kind == ItemKind.EVENT })
        assertEquals(
            listOf(EventType.LAB_EVALUATION, EventType.SUBMISSION, EventType.NOTE, EventType.TEST),
            items.map { it.type }
        )
    }

    @Test
    fun onlyTheRequestedWindowIsListed() {
        val events = listOf(
            event(d(12, 1), EventType.TEST, "before"),
            event(d(12, 2), EventType.TEST, "first day"),
            event(d(12, 8), EventType.TEST, "last day"),
            event(d(12, 9), EventType.TEST, "after")
        )
        val items = upcomingItems(emptyMap(), events, d(12, 2), 7)
        assertEquals(listOf("first day", "last day"), items.map { it.text })
    }

    @Test
    fun sameDayItemsAreOrderedHolidayThenTimetableThenTypes() {
        val day = d(12, 12)
        val calendar = mapOf(day to CalendarDay(day, holidayName = "Special"))
        val events = listOf(
            event(day, EventType.NOTE, "n"),
            event(day, EventType.TEST, "t")
        )
        val items = upcomingItems(calendar, events, d(12, 1), 30)
        assertEquals(listOf(ItemKind.HOLIDAY, ItemKind.EVENT, ItemKind.EVENT), items.map { it.kind })
        assertEquals(listOf(null, EventType.TEST, EventType.NOTE), items.map { it.type })
    }

    // ---- wording ---------------------------------------------------------------

    @Test
    fun linesReadNicely() {
        fun line(kind: ItemKind, text: String, start: LocalDate = d(12, 14), end: LocalDate = start) =
            describeUpcomingItem(UpcomingItem(start, end, kind, text))
        fun eventLine(type: EventType, text: String) =
            describeUpcomingItem(UpcomingItem(d(12, 14), d(12, 14), ItemKind.EVENT, text, type))

        assertEquals("Mon 14 Dec · Holiday: Christmas", line(ItemKind.HOLIDAY, "Christmas"))
        assertEquals("Mon 14 Dec · No classes", line(ItemKind.HOLIDAY, "No classes"))
        assertEquals("Mon 14 Dec · Follows Monday timetable", line(ItemKind.TIMETABLE_CHANGE, "Follows Monday timetable"))
        assertEquals("Mon 14 Dec · Test: DBMS unit 1", eventLine(EventType.TEST, "DBMS unit 1"))
        assertEquals("Mon 14 Dec · Submission: record", eventLine(EventType.SUBMISSION, "record"))
        assertEquals("Mon 14 Dec · Lab evaluation: OS lab", eventLine(EventType.LAB_EVALUATION, "OS lab"))
        assertEquals("Mon 14 Dec · Note: bring ID", eventLine(EventType.NOTE, "bring ID"))
        assertEquals("Mon 14 Dec · Quiz: unit 2", eventLine(quiz, "unit 2"))
    }

    @Test
    fun aRunShowsBothEndDates() {
        val text = describeUpcomingItem(
            UpcomingItem(d(1, 11, 2027), d(1, 14, 2027), ItemKind.HOLIDAY, "Winter Break")
        )
        assertEquals("Mon 11 Jan – Thu 14 Jan · Holiday: Winter Break", text)
    }

    @Test
    fun everyDateInTheListIsInsideTheWindow() {
        val calendar = (0 until 40).associate {
            val date = d(12, 1).plusDays(it.toLong())
            date to CalendarDay(date, holidayName = "H$it")
        }
        val from = d(12, 10)
        upcomingItems(calendar, noEvents, from, 10).forEach {
            assertTrue(!it.start.isBefore(from) && it.end.isBefore(from.plusDays(10)))
        }
    }

    // ---- types the student adds ---------------------------------------------------

    private val quiz = EventType("custom_quiz", "Quiz", 0xFFBBDEFB.toInt(), 4)

    @Test
    fun aCustomTypeColoursItsDates() {
        val day = d(12, 14)
        assertEquals(quiz, cellEventType(day, listOf(event(day, quiz, "x"))))
    }

    @Test
    fun builtInTypesWinOverCustomOnesWhenADateHasSeveral() {
        val day = d(12, 14)
        assertEquals(EventType.SUBMISSION, cellEventType(day, listOf(event(day, quiz, "a"), event(day, EventType.SUBMISSION, "b"))))
        assertEquals(quiz, cellEventType(day, listOf(event(day, quiz, "a"), event(day, EventType.NOTE, "b"))))
    }

    @Test
    fun customTypesSortAfterTheBuiltInOnesOnADate() {
        val day = d(12, 14)
        val list = eventsOn(day, listOf(event(day, quiz, "q"), event(day, EventType.NOTE, "n"), event(day, EventType.TEST, "t")))
        assertEquals(listOf(EventType.TEST, EventType.NOTE, quiz), list.map { it.type })
    }

    @Test
    fun yourEventsOnlyLeavesOutHolidaysTimetableChangesAndCalendarEntries() {
        val holiday = d(12, 25)
        val swap = d(12, 19)
        val calendar = mapOf(
            holiday to CalendarDay(holiday, holidayName = "Christmas"),
            swap to CalendarDay(swap, dayOrder = WEDNESDAY)
        )
        val events = listOf(
            event(d(12, 20), quiz, "mine"),
            event(d(12, 21), EventType.TEST, "from the calendar", source = EventSource.IMPORTED)
        )
        val all = upcomingItems(calendar, events, d(12, 1), 60)
        assertEquals(4, all.size)
        val mine = upcomingItems(calendar, events, d(12, 1), 60, yourEventsOnly = true)
        assertEquals(listOf("mine"), mine.map { it.text })
        assertEquals(quiz, mine.single().type)
    }

    @Test
    fun typeNamesAreValidated() {
        val existing = listOf(EventType.TEST, quiz)
        assertNull(validateEventTypeName("Viva", existing))
        assertNotNull(validateEventTypeName("   ", existing))
        assertNotNull(validateEventTypeName("x".repeat(MAX_EVENT_TYPE_NAME_LENGTH + 1), existing))
        assertNotNull(validateEventTypeName("quiz", existing))       // same name, any capitals
        assertNull(validateEventTypeName("Quiz", existing, editingId = quiz.id)) // keeping its own name
    }

    @Test
    fun theDefaultsAreBuiltInAndCustomIdsAreNot() {
        assertTrue(EventType.isBuiltIn("TEST"))
        assertTrue(EventType.isBuiltIn("NOTE"))
        assertTrue(!EventType.isBuiltIn(newEventTypeId()))
        assertTrue(EVENT_TYPE_PALETTE.containsAll(EventType.defaults.map { it.colorArgb }))
    }

    @Test
    fun anEventItemCarriesItsEventSoItCanBeEditedOrRemoved() {
        val mine = CalendarEvent(7, d(12, 20), EventType.TEST, "DBMS quiz", EventSource.USER)
        val imported = CalendarEvent(8, d(12, 21), EventType.NOTE, "Exam week", EventSource.IMPORTED)
        val items = upcomingItems(emptyMap(), listOf(mine, imported), d(12, 16), 30)
        assertEquals(mine, items.first { it.text == "DBMS quiz" }.event)
        assertEquals(EventSource.IMPORTED, items.first { it.text == "Exam week" }.event?.source)
        // only the student's own events are listed under "My events"
        val onlyMine = upcomingItems(emptyMap(), listOf(mine, imported), d(12, 16), 30, yourEventsOnly = true)
        assertEquals(listOf(7L), onlyMine.map { it.event?.id })
    }

    @Test
    fun holidaysAndTimetableChangesHaveNoEventToEdit() {
        val calendar = mapOf(d(12, 25) to CalendarDay(d(12, 25), holidayName = "Christmas"))
        val items = upcomingItems(calendar, emptyList(), d(12, 16), 30)
        assertTrue(items.all { it.event == null })
    }
}
