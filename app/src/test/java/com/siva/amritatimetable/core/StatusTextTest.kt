package com.siva.amritatimetable.core

import com.siva.amritatimetable.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class StatusTextTest {

    private val monday = LocalDate.of(2026, 12, 7)
    private val tuesday = LocalDate.of(2026, 12, 8)
    private val friday = LocalDate.of(2026, 12, 11)
    private val saturday = LocalDate.of(2026, 12, 12)

    private val noCalendar = emptyMap<LocalDate, CalendarDay>()

    private fun at(date: LocalDate, h: Int, m: Int = 0, s: Int = 0) =
        LocalDateTime.of(date, LocalTime.of(h, m, s))

    private fun textAt(
        now: LocalDateTime,
        calendar: Map<LocalDate, CalendarDay> = noCalendar,
        names: Map<String, String> = emptyMap(),
        timetable: Timetable = SampleData.timetable
    ): StatusText {
        val status = computeStatus(now, timetable, calendar)
        return describeStatus(status, now, names)
    }

    @Test
    fun duringAClass() {
        val text = textAt(at(monday, 11, 0))
        assertEquals("Now: 23MAT216", text.title)
        assertEquals("Ends at 11:35 AM · 35 min left", text.detail)
        assertEquals("Next: 23CSE213 at 11:35 AM", text.nextLine)
    }

    @Test
    fun labShowsLabSuffixAndHoursAndMinutes() {
        val text = textAt(at(tuesday, 12, 0))
        assertEquals("Now: 23CSE211 (Lab)", text.title)
        assertEquals("Ends at 1:15 PM · 1 h 15 min left", text.detail)
    }

    @Test
    fun beforeTheFirstClass() {
        val text = textAt(at(monday, 7, 30))
        assertEquals("First class: Free Elective 1", text.title)
        assertEquals("Starts at 9:40 AM · in 2 h 10 min", text.detail)
        assertNull(text.nextLine)
    }

    @Test
    fun lunchBreakIsFreeTime() {
        val text = textAt(at(monday, 13, 30))
        assertEquals("Free until 2:05 PM", text.title)
        assertEquals("35 min to go", text.detail)
        assertEquals("Next: 23CSE211 at 2:05 PM", text.nextLine)
    }

    @Test
    fun afterTheLastClassPointsAtTomorrow() {
        val text = textAt(at(monday, 17, 0))
        assertEquals("Classes are over for today", text.title)
        assertNull(text.detail)
        assertEquals("Next: 23CSE211 tomorrow at 9:40 AM", text.nextLine)
    }

    @Test
    fun fridayEveningPointsAtMondayByName() {
        val text = textAt(at(friday, 17, 0))
        assertEquals("Next: Free Elective 1 on Monday at 9:40 AM", text.nextLine)
    }

    @Test
    fun holidayShowsItsName() {
        val calendar = mapOf(monday to CalendarDay(monday, holidayName = "Test Holiday"))
        val text = textAt(at(monday, 11, 0), calendar)
        assertEquals("Holiday: Test Holiday", text.title)
        assertEquals("Next: 23CSE211 tomorrow at 9:40 AM", text.nextLine)
    }

    @Test
    fun weekendHasNoClasses() {
        val text = textAt(at(saturday, 10, 0))
        assertEquals("No classes today", text.title)
        assertEquals("Next: Free Elective 1 on Monday at 9:40 AM", text.nextLine)
    }

    @Test
    fun courseNamesReplaceCodes() {
        val names = mapOf("23MAT216" to "Maths", "23CSE213" to "Algorithms")
        val text = textAt(at(monday, 11, 0), names = names)
        assertEquals("Now: Maths", text.title)
        assertEquals("Next: Algorithms at 11:35 AM", text.nextLine)
    }

    @Test
    fun lastSecondsOfAMinuteStillShowOneMinute() {
        val text = textAt(at(monday, 11, 34, 30))
        assertEquals("Ends at 11:35 AM · 1 min left", text.detail)
    }

    @Test
    fun emptyTimetableSaysNoClassesScheduled() {
        val empty = Timetable(AmritaSlots.default, emptyList())
        val text = textAt(at(monday, 11, 0), timetable = empty)
        assertEquals("No classes scheduled today", text.title)
        assertNull(text.nextLine)
    }
}
