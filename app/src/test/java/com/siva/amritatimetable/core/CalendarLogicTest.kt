package com.siva.amritatimetable.core

import com.siva.amritatimetable.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth

class CalendarLogicTest {

    private val monday = LocalDate.of(2026, 12, 7)
    private val wednesday = LocalDate.of(2026, 12, 9)
    private val saturday = LocalDate.of(2026, 12, 12)

    // ---- month grid ------------------------------------------------------------

    @Test
    fun december2026HasFiveRowsStartingOnTuesday() {
        val grid = monthGrid(YearMonth.of(2026, 12))
        assertEquals(35, grid.size)
        assertNull(grid[0])                                  // Monday column is empty
        assertEquals(LocalDate.of(2026, 12, 1), grid[1])     // 1 Dec 2026 is a Tuesday
        assertEquals(LocalDate.of(2026, 12, 31), grid[31])   // Thursday column
        assertNull(grid[32])
        assertNull(grid[34])
    }

    @Test
    fun aMonthStartingOnMondayHasNoLeadingBlanks() {
        val grid = monthGrid(YearMonth.of(2027, 2))          // 1 Feb 2027 is a Monday, 28 days
        assertEquals(28, grid.size)
        assertEquals(LocalDate.of(2027, 2, 1), grid[0])
        assertEquals(LocalDate.of(2027, 2, 28), grid[27])
    }

    @Test
    fun everyMonthFillsWholeWeeksAndKeepsEachDateInItsWeekdayColumn() {
        for (month in Month.entries) {
            val ym = YearMonth.of(2026, month)
            val grid = monthGrid(ym)
            assertEquals(0, grid.size % 7)
            assertEquals(ym.lengthOfMonth(), grid.filterNotNull().size)
            grid.forEachIndexed { index, date ->
                if (date != null) assertEquals(date.dayOfWeek.value - 1, index % 7)
            }
        }
    }

    // ---- describing a day ------------------------------------------------------

    @Test
    fun describeDayTypeCoversEveryKind() {
        assertEquals("Holiday: Diwali", describeDayType(DayType.Holiday("Diwali"), monday))
        assertEquals("Weekend · no classes", describeDayType(DayType.Weekend, saturday))
        assertEquals("Regular Monday timetable", describeDayType(DayType.Working(MONDAY), monday))
        assertEquals("Follows Monday timetable", describeDayType(DayType.Working(MONDAY), saturday))
    }

    @Test
    fun noClassesDaysAreNotCalledHolidays() {
        assertEquals("No classes", describeDayType(DayType.Holiday("No classes"), monday))
        assertEquals("No classes (exam)", describeDayType(DayType.Holiday("No classes (exam)"), monday))
    }

    // ---- building a calendar day -----------------------------------------------

    @Test
    fun nothingSetMeansRemoveTheDate() {
        assertNull(buildCalendarDay(saturday, "", null, ""))
        assertNull(buildCalendarDay(saturday, "   ", null, "  "))
    }

    @Test
    fun aSaturdayThatFollowsMonday() {
        val day = buildCalendarDay(saturday, "", MONDAY, "")!!
        assertEquals(MONDAY, day.dayOrder)
        assertNull(day.holidayName)
        assertNull(day.importantNote)
    }

    @Test
    fun aHolidayCancelsTheTimetableChoice() {
        val day = buildCalendarDay(saturday, "Special Holiday", MONDAY, "")!!
        assertEquals("Special Holiday", day.holidayName)
        assertNull(day.dayOrder)
    }

    @Test
    fun followingYourOwnWeekdayIsTheSameAsNormal() {
        assertNull(buildCalendarDay(wednesday, "", WEDNESDAY, ""))
    }

    @Test
    fun weekendIsNotAValidTimetableChoice() {
        assertNull(buildCalendarDay(monday, "", SATURDAY, ""))
    }

    @Test
    fun textIsTrimmed() {
        val day = buildCalendarDay(monday, "  Test Holiday ", null, "  Bring ID card  ")!!
        assertEquals("Test Holiday", day.holidayName)
        assertEquals("Bring ID card", day.importantNote)
    }

    @Test
    fun aNoteAloneIsKept() {
        val day = buildCalendarDay(monday, "", null, "Internal exam")!!
        assertEquals("Internal exam", day.importantNote)
        assertNull(day.holidayName)
        assertNull(day.dayOrder)
    }

    // ---- end to end with the schedule logic ------------------------------------

    @Test
    fun aSavedOverrideMakesSaturdayFollowMonday() {
        val day = buildCalendarDay(saturday, "", MONDAY, "")!!
        val calendar = mapOf(day.date to day)
        val status = computeStatus(
            LocalDateTime.of(saturday, LocalTime.of(11, 0)),
            SampleData.timetable,
            calendar
        )
        assertEquals(Phase.IN_CLASS, status.phase)
        assertEquals("23MAT216", status.current!!.courseCode)
    }

    @Test
    fun aSavedHolidayRemovesTheClasses() {
        val day = buildCalendarDay(monday, "Test Holiday", null, "")!!
        val calendar = mapOf(day.date to day)
        val status = computeStatus(
            LocalDateTime.of(monday, LocalTime.of(11, 0)),
            SampleData.timetable,
            calendar
        )
        assertEquals(Phase.NO_CLASSES_TODAY, status.phase)
        assertEquals("Holiday: Test Holiday", describeStatus(status, LocalDateTime.of(monday, LocalTime.of(11, 0))).title)
        assertNotNull(status.next)
    }
}
