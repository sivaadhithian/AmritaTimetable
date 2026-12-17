package com.siva.amritatimetable.core

import com.siva.amritatimetable.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class WidgetLogicTest {

    private val monday = LocalDate.of(2026, 12, 7)
    private val tuesday = LocalDate.of(2026, 12, 8)
    private val saturday = LocalDate.of(2026, 12, 12)
    private val noCalendar = emptyMap<LocalDate, CalendarDay>()
    private val noReminders = emptyMap<String, List<String>>()

    private fun at(date: LocalDate, h: Int, m: Int = 0) = LocalDateTime.of(date, LocalTime.of(h, m))

    private fun day(
        date: LocalDate,
        now: LocalDateTime,
        calendar: Map<LocalDate, CalendarDay> = noCalendar,
        names: Map<String, String> = emptyMap(),
        reminders: Map<String, List<String>> = noReminders,
        timetable: Timetable = SampleData.timetable
    ) = buildWidgetDay(date, now, timetable, calendar, names, reminders)

    // ---- what is shown -----------------------------------------------------------

    @Test
    fun mondayListsEverySlotInOrderWithTimes() {
        val result = day(monday, at(monday, 7, 0))
        assertEquals("Dec 7, Mon", result.dateLabel)
        // 11 slots + the interval break = 12 boxes
        assertEquals(12, result.rows.size)
        assertEquals(SlotKind.EMPTY, result.rows[0].kind)
        assertEquals("-", result.rows[0].title)
        assertEquals("8:00 AM – 8:50 AM", result.rows[0].timeText)
        assertEquals("Free Elective 1", result.rows[2].title)
        assertEquals("9:40 AM – 10:30 AM", result.rows[2].timeText)
        assertEquals("23CSE214", result.rows[10].title)
        assertEquals("3:45 PM – 4:35 PM", result.rows[10].timeText)
        assertNull(result.message)
        assertNull(result.note)
    }

    @Test
    fun everyBoxCarriesItsSlotNumber() {
        val result = day(monday, at(monday, 7, 0))
        assertEquals(
            listOf("1", "2", "3", "", "4", "5", "6", "7", "8", "9", "10", "11"),
            result.rows.map { it.slotNumber }
        )
    }

    @Test
    fun theBreakAndLunchAreShownAsBoxes() {
        val result = day(monday, at(monday, 7, 0))
        val brk = result.rows[3]
        assertEquals(SlotKind.BREAK, brk.kind)
        assertEquals("Break", brk.title)
        assertEquals("10:30 AM – 10:45 AM", brk.timeText)
        val lunch = result.rows[7]
        assertEquals(SlotKind.LUNCH, lunch.kind)
        assertEquals("Lunch", lunch.title)
        assertEquals("1:15 PM – 2:05 PM", lunch.timeText)
    }

    @Test
    fun theCurrentClassIsHighlightedOnTodayOnly() {
        val result = day(monday, at(monday, 11, 0))
        assertTrue(result.isToday)
        assertEquals(listOf("23MAT216"), result.rows.filter { it.isCurrent }.map { it.title })
    }

    @Test
    fun theCurrentBoxIsHighlightedEvenForLunchAndNothingOnOtherDays() {
        assertEquals(listOf("Lunch"), day(monday, at(monday, 13, 30)).rows.filter { it.isCurrent }.map { it.title })
        val tomorrow = day(tuesday, at(monday, 11, 0))                                 // viewing tomorrow
        assertFalse(tomorrow.isToday)
        assertTrue(tomorrow.rows.none { it.isCurrent })
    }

    @Test
    fun aLabFillsEachOfItsSlotsWithItsLabSuffix() {
        val result = day(tuesday, at(tuesday, 7, 0))
        val lab = result.rows.filter { it.title.endsWith("(Lab)") }
        assertEquals(listOf("23CSE211 (Lab)", "23CSE211 (Lab)"), lab.map { it.title })
        assertEquals(listOf("11:35 AM – 12:25 PM", "12:25 PM – 1:15 PM"), lab.map { it.timeText })
    }

    @Test
    fun courseNamesReplaceCodes() {
        val result = day(monday, at(monday, 7, 0), names = mapOf("23MAT216" to "Maths"))
        assertTrue(result.rows.any { it.title == "Maths" })
        assertTrue(result.rows.none { it.title == "23MAT216" })
    }

    @Test
    fun remindersAreInQuotesUnderTheirOwnClass() {
        val reminders = mapOf("23MAT216" to listOf("bring cw note", "submit record"))
        val result = day(monday, at(monday, 7, 0), reminders = reminders)
        val maths = result.rows.first { it.title == "23MAT216" }
        assertEquals(listOf("“bring cw note”", "“submit record”"), maths.reminders)
        assertTrue(result.rows.filter { it.title != "23MAT216" }.all { it.reminders.isEmpty() })
    }

    @Test
    fun aClassThatRepeatsShowsItsRemindersEachTime() {
        val reminders = mapOf("23MAT216" to listOf("bring cw note"))
        val wednesday = LocalDate.of(2026, 12, 9)
        val result = day(wednesday, at(wednesday, 7, 0), reminders = reminders)
        assertEquals(listOf("“bring cw note”"), result.rows.first { it.title == "23MAT216" }.reminders)
    }

    // ---- days without a list -------------------------------------------------------

    @Test
    fun aHolidayShowsItsNameInsteadOfAList() {
        val calendar = mapOf(monday to CalendarDay(monday, holidayName = "Test Holiday"))
        val result = day(monday, at(monday, 11, 0), calendar)
        assertEquals("Holiday: Test Holiday", result.message)
        assertTrue(result.rows.isEmpty())
    }

    @Test
    fun aWeekendShowsNoClasses() {
        val result = day(saturday, at(saturday, 11, 0))
        assertEquals("Weekend · no classes", result.message)
        assertTrue(result.rows.isEmpty())
    }

    @Test
    fun aSaturdayFollowingMondayShowsMondaysClassesAndANote() {
        val calendar = mapOf(saturday to CalendarDay(saturday, dayOrder = DayOfWeek.MONDAY))
        val result = day(saturday, at(saturday, 11, 0), calendar)
        assertEquals("Follows Monday timetable", result.note)
        assertEquals(12, result.rows.size)
        assertEquals(listOf("23MAT216"), result.rows.filter { it.isCurrent }.map { it.title })
        assertEquals("Dec 12, Sat", result.dateLabel)
    }

    @Test
    fun anEmptyTimetableAsksToSetUp() {
        val empty = Timetable(AmritaSlots.default, emptyList())
        val result = day(monday, at(monday, 11, 0), timetable = empty)
        assertEquals("Open the app to set up your timetable", result.message)
    }

    @Test
    fun aWorkingDayWithNoClassesShowsDashesInEverySlot() {
        val onlyTuesday = Timetable(
            AmritaSlots.default,
            SampleData.entries.filter { it.dayOrder == DayOfWeek.TUESDAY }
        )
        val result = day(monday, at(monday, 11, 0), timetable = onlyTuesday)
        assertNull(result.message)
        assertEquals(12, result.rows.size)
        assertTrue(result.rows.none { it.kind == SlotKind.CLASS })
        assertEquals(10, result.rows.count { it.kind == SlotKind.EMPTY && it.title == "-" })
    }

    // ---- navigation ---------------------------------------------------------------

    @Test
    fun withNothingSavedTheWidgetShowsToday() {
        assertEquals(monday, resolveWidgetDate(null, monday))
    }

    @Test
    fun arrowsMoveOneDayAtATime() {
        val forward = shiftWidgetNav(null, monday, +1)
        assertEquals(tuesday, resolveWidgetDate(forward, monday))
        val again = shiftWidgetNav(forward, monday, +1)
        assertEquals(LocalDate.of(2026, 12, 9), resolveWidgetDate(again, monday))
        val back = shiftWidgetNav(again, monday, -2)
        assertEquals(monday, resolveWidgetDate(back, monday))
        val earlier = shiftWidgetNav(back, monday, -1)
        assertEquals(LocalDate.of(2026, 12, 6), resolveWidgetDate(earlier, monday))
    }

    @Test
    fun aNewDayResetsTheWidgetToToday() {
        val savedYesterday = shiftWidgetNav(null, monday, +3)
        assertEquals(tuesday, resolveWidgetDate(savedYesterday, tuesday))
    }

    @Test
    fun shiftingFromAStaleChoiceStartsFromToday() {
        val stale = shiftWidgetNav(null, monday, +3)           // chosen on Monday
        val fresh = shiftWidgetNav(stale, tuesday, +1)          // pressed on Tuesday
        assertEquals(LocalDate.of(2026, 12, 9), resolveWidgetDate(fresh, tuesday))
    }

    @Test
    fun theWidgetCannotGoMoreThanSixtyDaysAway() {
        var nav: WidgetNav? = null
        repeat(100) { nav = shiftWidgetNav(nav, monday, +1) }
        assertEquals(monday.plusDays(60), resolveWidgetDate(nav, monday))
        repeat(200) { nav = shiftWidgetNav(nav, monday, -1) }
        assertEquals(monday.minusDays(60), resolveWidgetDate(nav, monday))
    }
}