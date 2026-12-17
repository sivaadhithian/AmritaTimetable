package com.siva.amritatimetable.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class AcademicCalendarTest {

    private val calendar = AcademicCalendar.days.associateBy { it.date }

    @Test
    fun everyDateIsListedOnce() {
        assertEquals(AcademicCalendar.days.size, calendar.size)
    }

    @Test
    fun aDateIsEitherAHolidayOrASwapNeverBoth() {
        AcademicCalendar.days.forEach { day ->
            assertTrue("${day.date}", (day.holidayName != null) != (day.dayOrder != null))
        }
    }

    @Test
    fun swapsOnlyFollowWeekdaysOtherThanTheirOwn() {
        AcademicCalendar.days.mapNotNull { day -> day.dayOrder?.let { day.date to it } }.forEach { (date, order) ->
            assertTrue("$date", order.value <= 5 && order != date.dayOfWeek)
        }
    }

    @Test
    fun thereAre22SwapsAnd38Holidays() {
        assertEquals(22, AcademicCalendar.days.count { it.dayOrder != null })
        assertEquals(38, AcademicCalendar.days.count { it.holidayName != null })
    }

    @Test
    fun december5thFollowsTuesdayAndChristmasIsAHoliday() {
        assertEquals(DayType.Working(DayOfWeek.TUESDAY), resolveDayType(LocalDate.of(2026, 12, 5), calendar))
        assertEquals(DayType.Holiday("Christmas"), resolveDayType(LocalDate.of(2026, 12, 25), calendar))
    }

    @Test
    fun winterBreakHasNoClasses() {
        val classDays = (11..25).map { LocalDate.of(2027, 1, it) }
            .filter { resolveDayType(it, calendar) is DayType.Working }
        assertEquals(emptyList<LocalDate>(), classDays)
        assertEquals(DayType.Working(DayOfWeek.WEDNESDAY), resolveDayType(LocalDate.of(2027, 1, 27), calendar))
    }

    @Test
    fun eventTextsFitTheEventLimit() {
        AcademicCalendar.events.forEach { assertTrue(it.text, validateEvent(it.text) == null) }
        assertTrue(AcademicCalendar.events.all { it.source == EventSource.IMPORTED })
    }

    @Test
    fun onlyBTechDatesAreIncluded() {
        val others = listOf("AISL", "MSc", "M.Sc", "MTech", "M Tech", "BSc", "Int ")
        AcademicCalendar.events.forEach { event ->
            assertTrue(event.text, others.none { event.text.contains(it) })
        }
    }

    @Test
    fun exams2ndYearBTechAreMarkedAsTests() {
        val secondYearExams = AcademicCalendar.events
            .filter { it.type == EventType.TEST && it.text.contains("II yr") && !it.text.contains("III") }
            .map { it.date }
        assertTrue(LocalDate.of(2027, 4, 5) in secondYearExams)
        assertTrue(LocalDate.of(2026, 10, 30) in secondYearExams)
    }

    // ---- how the widget shows it -------------------------------------------------

    private fun cell(date: LocalDate): WidgetCell =
        buildWidgetMonth(YearMonth.from(date), date, calendar, emptyList())
            .weeks.flatten().filterNotNull().first { it.date == date }

    @Test
    fun aWorkingSaturdayShowsTheDayItFollows() {
        val saturday = cell(LocalDate.of(2026, 12, 5))
        assertEquals("TUE", saturday.label)
        assertEquals(CellShade.OVERRIDE, saturday.shade)
    }

    @Test
    fun aSaturdayOffIsShadedDifferentlyFromASunday() {
        assertEquals(CellShade.SATURDAY_OFF, cell(LocalDate.of(2026, 12, 12)).shade)
        assertEquals(CellShade.WEEKEND, cell(LocalDate.of(2026, 12, 13)).shade)
    }
}