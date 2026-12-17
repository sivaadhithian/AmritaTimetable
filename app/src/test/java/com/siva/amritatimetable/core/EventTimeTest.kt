package com.siva.amritatimetable.core

import com.siva.amritatimetable.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Event times, "time left" on the day, and the settings that hide the venue / widen the widget events. */
class EventTimeTest {

    private val day = LocalDate.of(2026, 12, 18)
    private fun at(h: Int, m: Int = 0, s: Int = 0) = LocalDateTime.of(day, LocalTime.of(h, m, s))
    private fun event(h: Int? = 14, m: Int = 30, date: LocalDate = day, source: EventSource = EventSource.USER) =
        CalendarEvent(1, date, EventType.TEST, "DBMS quiz", source, h?.let { LocalTime.of(it, m) })

    // ---- time left -------------------------------------------------------------------

    @Test
    fun durationsReadShort() {
        assertEquals("0 min", formatShortDuration(0))
        assertEquals("45 min", formatShortDuration(45))
        assertEquals("1h", formatShortDuration(60))
        assertEquals("3h 20m", formatShortDuration(200))
    }

    @Test
    fun beforeTheTimeItCountsDown() {
        assertEquals("in 3h 30m", eventTimeLeftText(event(), at(11, 0)))
        assertEquals("in 45 min", eventTimeLeftText(event(), at(13, 45)))
        assertEquals("in 1 min", eventTimeLeftText(event(), at(14, 29, 10)))
    }

    @Test
    fun atAndAfterTheTimeItSaysSo() {
        assertEquals("Starting now", eventTimeLeftText(event(), at(14, 30)))
        assertEquals("Starting now", eventTimeLeftText(event(), at(14, 30, 30)))
        assertEquals("Started 20 min ago", eventTimeLeftText(event(), at(14, 50)))
        assertEquals("Started 2h 30m ago", eventTimeLeftText(event(), at(17, 0)))
        assertEquals("Earlier today", eventTimeLeftText(event(), at(22, 0)))
    }

    @Test
    fun noTimeLeftWithoutATimeOrOnAnotherDay() {
        assertNull(eventTimeLeftText(event(h = null), at(11, 0)))
        assertNull(eventTimeLeftText(event(date = day.plusDays(1)), at(11, 0)))
        assertNull(eventTimeLeftText(event(date = day.minusDays(1)), at(11, 0)))
    }

    // ---- showing the time ----------------------------------------------------------------

    @Test
    fun theLabelShowsTheTime() {
        val items = upcomingItems(emptyMap(), listOf(event(), event(h = null).copy(id = 2, text = "Notes")), day, 5)
        assertEquals("Test: DBMS quiz · 2:30 PM", upcomingItemLabel(items.first { it.text == "DBMS quiz" }))
        assertEquals("Test: Notes", upcomingItemLabel(items.first { it.text == "Notes" }))
    }

    @Test
    fun eventsOfOneDayAreOrderedByTime() {
        val events = listOf(
            event(h = 16, m = 0).copy(id = 1, text = "late"),
            event(h = null).copy(id = 2, text = "no time"),
            event(h = 9, m = 15).copy(id = 3, text = "early")
        )
        val order = upcomingItems(emptyMap(), events, day, 5).map { it.text }
        assertEquals(listOf("early", "late", "no time"), order)
    }

    // ---- the widget's Events section -----------------------------------------------------

    private val calendar = mapOf(
        LocalDate.of(2026, 12, 25) to CalendarDay(LocalDate.of(2026, 12, 25), holidayName = "Christmas")
    )
    private val imported = event(h = null, date = LocalDate.of(2026, 12, 21), source = EventSource.IMPORTED)
        .copy(id = 5, type = EventType.NOTE, text = "Exam week")

    @Test
    fun theWidgetShowsOnlyMyEventsByDefault() {
        val rows = buildWidgetEvents(calendar, listOf(event(), imported), day)
        assertEquals(listOf(ItemKind.EVENT), rows.map { it.kind })
        assertTrue(rows.single().label.contains("DBMS quiz"))
    }

    @Test
    fun theWidgetCanShowAllEvents() {
        val rows = buildWidgetEvents(calendar, listOf(event(), imported), day, yourEventsOnly = false)
        assertEquals(3, rows.size)
        assertTrue(rows.any { it.kind == ItemKind.HOLIDAY })
        assertTrue(rows.any { it.label.contains("Exam week") })
    }

    @Test
    fun todaysTimedEventShowsTimeLeftInTheWidget() {
        val rows = buildWidgetEvents(emptyMap(), listOf(event()), day, now = at(11, 0))
        assertEquals("in 3h 30m", rows.single().daysLeft)
        // without `now`, or for an event on another day, it is the days left as before
        assertEquals("Today", buildWidgetEvents(emptyMap(), listOf(event()), day).single().daysLeft)
        val later = event(date = day.plusDays(3))
        assertEquals("3 days left", buildWidgetEvents(emptyMap(), listOf(later), day, now = at(11, 0)).single().daysLeft)
    }

    // ---- keeping the widget fresh ---------------------------------------------------------

    @Test
    fun theWidgetIsRefreshedEveryFiveMinutesAroundATimedEvent() {
        val events = listOf(event())            // 2:30 PM
        assertEquals(at(8, 30), nextEventTick(at(6, 0), events))     // window opens 6h before
        assertEquals(at(11, 5), nextEventTick(at(11, 1, 20), events))
        assertEquals(at(11, 10), nextEventTick(at(11, 5), events))
        assertEquals(at(14, 55), nextEventTick(at(14, 51), events))  // still counting "started … ago"
        assertNull(nextEventTick(at(21, 0), events))                  // more than 6h after
    }

    @Test
    fun noRefreshForEventsWithoutATimeOrFromTheAcademicCalendar() {
        assertNull(nextEventTick(at(11, 0), listOf(event(h = null))))
        assertNull(nextEventTick(at(11, 0), listOf(event(source = EventSource.IMPORTED))))
        assertNull(nextEventTick(at(11, 0), listOf(event(date = day.plusDays(1)))))
        assertNull(nextEventTick(at(11, 0), emptyList()))
    }

    // ---- venue on/off ----------------------------------------------------------------------

    private val withRooms = Timetable(AmritaSlots.default, SampleData.entriesWithRooms)
    private val monday = LocalDate.of(2026, 12, 7)

    @Test
    fun theNotificationCanLeaveOutTheVenue() {
        val now = LocalDateTime.of(monday, LocalTime.of(11, 0))
        val status = computeStatus(now, withRooms, emptyMap())
        val on = planNotification(status, now).content!!
        val off = planNotification(status, now, showRoom = false).content!!
        assertEquals("Now: 23MAT216 · AB III - C102", on.title)
        assertEquals("Now: 23MAT216", off.title)
        assertTrue(on.text.contains("AB III - C102"))
        assertTrue(!off.text.contains("AB III"))
        assertTrue(!off.bigText.contains("AB III"))
    }

    @Test
    fun theWidgetCanLeaveOutTheVenue() {
        val now = LocalDateTime.of(monday, LocalTime.of(11, 0))
        val on = buildWidgetDay(monday, now, withRooms, emptyMap(), emptyMap(), emptyMap())
        val off = buildWidgetDay(monday, now, withRooms, emptyMap(), emptyMap(), emptyMap(), showRoom = false)
        assertEquals("AB III - C102", on.rows.first { it.title == "23MAT216" }.room)
        assertTrue(off.rows.all { it.room.isEmpty() })
    }

    // ---- built-in events the student removed or changed -----------------------------------

    @Test
    fun aDismissedBuiltInEventIsNotLoadedAgain() {
        val midSem = CalendarEvent(0, LocalDate.of(2027, 1, 27), EventType.TEST, "Mid-terms", EventSource.IMPORTED)
        val other = CalendarEvent(0, LocalDate.of(2027, 2, 15), EventType.TEST, "Mid-terms: I yr", EventSource.IMPORTED)
        val dismissed = setOf(calendarEventKey("2027-01-27", "TEST", "Mid-terms"))
        assertEquals(listOf(other), listOf(midSem, other).withoutDismissed(dismissed))
        assertEquals(listOf(midSem, other), listOf(midSem, other).withoutDismissed(emptySet()))
    }

    @Test
    fun theKeyTellsSameDateTypeAndTextApart() {
        val a = calendarEventKey("2027-01-27", "TEST", "Mid-terms")
        assertEquals(a, calendarEventKey("2027-01-27", "TEST", "Mid-terms"))
        assertTrue(a != calendarEventKey("2027-01-28", "TEST", "Mid-terms"))
        assertTrue(a != calendarEventKey("2027-01-27", "NOTE", "Mid-terms"))
        assertTrue(a != calendarEventKey("2027-01-27", "TEST", "Mid-terms 2"))
    }
}
