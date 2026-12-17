package com.siva.amritatimetable.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class WidgetTabsTest {

    private val monday = LocalDate.of(2026, 12, 7)
    private val tuesday = LocalDate.of(2026, 12, 8)
    private val noCalendar = emptyMap<LocalDate, CalendarDay>()

    // ---- tab + month memory -----------------------------------------------------

    @Test
    fun theWidgetStartsOnTheTimetableTabAndThisMonth() {
        assertEquals(WidgetTab.TIMETABLE, resolveWidgetTab(null, monday))
        assertEquals(YearMonth.of(2026, 12), resolveWidgetMonth(null, monday))
    }

    @Test
    fun aChosenTabIsRememberedOnTheSameDay() {
        val view = selectWidgetTab(null, monday, WidgetTab.EVENTS)
        assertEquals(WidgetTab.EVENTS, resolveWidgetTab(view, monday))
    }

    @Test
    fun theTabAndMonthResetOnANewDay() {
        val view = shiftWidgetMonth(null, monday, +2)
        assertEquals(YearMonth.of(2027, 2), resolveWidgetMonth(view, monday))
        assertEquals(YearMonth.of(2026, 12), resolveWidgetMonth(view, tuesday))
        assertEquals(WidgetTab.TIMETABLE, resolveWidgetTab(selectWidgetTab(view, monday, WidgetTab.CALENDAR), tuesday))
    }

    @Test
    fun switchingTabKeepsTheMonthYouWereLookingAt() {
        val shifted = shiftWidgetMonth(null, monday, +1)
        val other = selectWidgetTab(shifted, monday, WidgetTab.EVENTS)
        val back = selectWidgetTab(other, monday, WidgetTab.CALENDAR)
        assertEquals(YearMonth.of(2027, 1), resolveWidgetMonth(back, monday))
    }

    @Test
    fun monthArrowsStayWithinAYear() {
        var view: WidgetView? = null
        repeat(40) { view = shiftWidgetMonth(view, monday, +1) }
        assertEquals(YearMonth.of(2027, 12), resolveWidgetMonth(view, monday))
        repeat(80) { view = shiftWidgetMonth(view, monday, -1) }
        assertEquals(YearMonth.of(2025, 12), resolveWidgetMonth(view, monday))
    }

    @Test
    fun resettingTheMonthGoesBackToThisMonth() {
        val view = resetWidgetMonth(shiftWidgetMonth(null, monday, +3), monday)
        assertEquals(YearMonth.of(2026, 12), resolveWidgetMonth(view, monday))
        assertEquals(WidgetTab.CALENDAR, resolveWidgetTab(view, monday))
    }

    // ---- Events tab --------------------------------------------------------------

    @Test
    fun eventsTabListsOnlyYourEventsInDateOrder() {
        val calendar = mapOf(
            LocalDate.of(2026, 12, 25) to CalendarDay(LocalDate.of(2026, 12, 25), holidayName = "Christmas")
        )
        val events = listOf(
            CalendarEvent(1, LocalDate.of(2026, 12, 10), EventType.TEST, "DSA quiz"),
            CalendarEvent(2, LocalDate.of(2026, 12, 9), EventType.SUBMISSION, "OS record")
        )
        val rows = buildWidgetEvents(calendar, events, monday)
        assertEquals(listOf("Submission: OS record", "Test: DSA quiz"), rows.map { it.label })
        assertEquals(ItemKind.EVENT, rows.first().kind)
        assertEquals(EventType.SUBMISSION.colorArgb, rows.first().colorArgb)
        assertEquals("Wed 9 Dec", rows.first().dateText)
    }

    @Test
    fun eventsTabLeavesOutCalendarEntriesAndShowsCustomTypeColours() {
        val quiz = EventType("custom_quiz", "Quiz", 0xFFBBDEFB.toInt(), 4)
        val events = listOf(
            CalendarEvent(1, LocalDate.of(2026, 12, 10), quiz, "unit 2"),
            CalendarEvent(2, LocalDate.of(2026, 12, 11), EventType.TEST, "End sem", EventSource.IMPORTED)
        )
        val rows = buildWidgetEvents(noCalendar, events, monday)
        assertEquals(listOf("Quiz: unit 2"), rows.map { it.label })
        assertEquals(quiz.colorArgb, rows.single().colorArgb)
    }

    @Test
    fun eventsTabIsEmptyWhenNothingIsComingUp() {
        assertTrue(buildWidgetEvents(noCalendar, emptyList(), monday).isEmpty())
    }

    @Test
    fun eventsTabIgnoresPastEventsAndThoseBeyondSixtyDays() {
        val events = listOf(
            CalendarEvent(1, monday.minusDays(1), EventType.TEST, "old"),
            CalendarEvent(2, monday.plusDays(61), EventType.TEST, "far"),
            CalendarEvent(3, monday.plusDays(59), EventType.TEST, "near")
        )
        assertEquals(listOf("Test: near"), buildWidgetEvents(noCalendar, events, monday).map { it.label })
    }

    // ---- Calendar tab ------------------------------------------------------------

    private fun cellOf(month: WidgetMonth, date: LocalDate): WidgetCell =
        month.weeks.flatten().filterNotNull().first { it.date == date }

    @Test
    fun monthGridHasWholeWeeksAndATitle() {
        val month = buildWidgetMonth(YearMonth.of(2026, 12), monday, noCalendar, emptyList())
        assertEquals("December 2026", month.title)
        assertTrue(month.weeks.all { it.size == 7 })
        assertEquals(31, month.weeks.flatten().filterNotNull().size)
    }

    @Test
    fun todayIsMarked() {
        val month = buildWidgetMonth(YearMonth.of(2026, 12), monday, noCalendar, emptyList())
        assertTrue(cellOf(month, monday).isToday)
        assertTrue(!cellOf(month, tuesday).isToday)
    }

    @Test
    fun cellsAreShadedLikeTheCalendarScreen() {
        val holiday = LocalDate.of(2026, 12, 25)
        val calendar = mapOf(
            holiday to CalendarDay(holiday, holidayName = "Christmas"),
            LocalDate.of(2026, 12, 19) to CalendarDay(LocalDate.of(2026, 12, 19), dayOrder = DayOfWeek.WEDNESDAY)
        )
        val events = listOf(
            CalendarEvent(1, LocalDate.of(2026, 12, 10), EventType.TEST, "quiz"),
            CalendarEvent(2, LocalDate.of(2026, 12, 11), EventType.LAB_EVALUATION, "lab"),
            CalendarEvent(3, LocalDate.of(2026, 12, 14), EventType.SUBMISSION, "record"),
            CalendarEvent(4, holiday, EventType.TEST, "hidden by holiday")
        )
        val month = buildWidgetMonth(YearMonth.of(2026, 12), monday, calendar, events)
        assertEquals(CellShade.EVENT, cellOf(month, LocalDate.of(2026, 12, 10)).shade)
        assertEquals(EventType.TEST.colorArgb, cellOf(month, LocalDate.of(2026, 12, 10)).eventColorArgb)
        assertEquals(CellShade.EVENT, cellOf(month, LocalDate.of(2026, 12, 11)).shade)
        assertEquals(EventType.LAB_EVALUATION.colorArgb, cellOf(month, LocalDate.of(2026, 12, 11)).eventColorArgb)
        assertEquals(CellShade.EVENT, cellOf(month, LocalDate.of(2026, 12, 14)).shade)
        assertEquals(EventType.SUBMISSION.colorArgb, cellOf(month, LocalDate.of(2026, 12, 14)).eventColorArgb)
        assertEquals(
            listOf(EventType.TEST, EventType.LAB_EVALUATION, EventType.SUBMISSION),
            month.legend
        )
        assertEquals(CellShade.HOLIDAY, cellOf(month, holiday).shade)
        assertEquals(CellShade.WEEKEND, cellOf(month, LocalDate.of(2026, 12, 13)).shade)
        assertEquals(CellShade.NONE, cellOf(month, tuesday).shade)
    }

    @Test
    fun aSaturdayFollowingAWeekdayShowsThatDayName() {
        val saturday = LocalDate.of(2026, 12, 19)
        val calendar = mapOf(saturday to CalendarDay(saturday, dayOrder = DayOfWeek.WEDNESDAY))
        val cell = cellOf(buildWidgetMonth(YearMonth.of(2026, 12), monday, calendar, emptyList()), saturday)
        assertEquals(CellShade.OVERRIDE, cell.shade)
        assertEquals("WED", cell.label)
    }

    // ---- days left, picked date, day card ----------------------------------------

    @Test
    fun eventsShowHowManyDaysAreLeft() {
        val events = listOf(
            CalendarEvent(1, monday, EventType.TEST, "today"),
            CalendarEvent(2, monday.plusDays(1), EventType.TEST, "tomorrow"),
            CalendarEvent(3, monday.plusDays(5), EventType.TEST, "later")
        )
        val rows = buildWidgetEvents(noCalendar, events, monday)
        assertEquals(listOf("Today", "Tomorrow", "5 days left"), rows.map { it.daysLeft })
    }

    @Test
    fun theTimetableTabIsCalledTimetable() {
        assertEquals("Timetable", WidgetTab.TIMETABLE.label)
    }

    @Test
    fun theCalendarShowsTodayUntilAnotherDateIsPicked() {
        assertEquals(monday, resolveWidgetSelected(null, monday))
        val picked = selectWidgetDate(null, monday, LocalDate.of(2026, 12, 20))
        assertEquals(LocalDate.of(2026, 12, 20), resolveWidgetSelected(picked, monday))
        assertEquals(WidgetTab.CALENDAR, resolveWidgetTab(picked, monday))
        assertEquals(tuesday, resolveWidgetSelected(picked, tuesday))
    }

    @Test
    fun theSelectedDateSurvivesTabAndMonthChanges() {
        val picked = selectWidgetDate(null, monday, LocalDate.of(2026, 12, 20))
        val moved = shiftWidgetMonth(selectWidgetTab(picked, monday, WidgetTab.EVENTS), monday, +1)
        assertEquals(LocalDate.of(2026, 12, 20), resolveWidgetSelected(moved, monday))
    }

    @Test
    fun theSelectedCellIsMarked() {
        val picked = LocalDate.of(2026, 12, 20)
        val month = buildWidgetMonth(YearMonth.of(2026, 12), monday, noCalendar, emptyList(), picked)
        assertTrue(cellOf(month, picked).isSelected)
        assertTrue(!cellOf(month, monday).isSelected)
    }

    @Test
    fun theDayCardListsWhatIsOnThatDay() {
        val date = LocalDate.of(2026, 12, 10)
        val events = listOf(
            CalendarEvent(1, date, EventType.LAB_EVALUATION, "COA lab"),
            CalendarEvent(2, date, EventType.TEST, "DSA quiz"),
            CalendarEvent(3, date, EventType.NOTE, "bring ID"),
            CalendarEvent(4, date.plusDays(1), EventType.TEST, "other day")
        )
        val card = buildWidgetDayDetails(date, noCalendar, events)
        assertEquals("Thu, 10 Dec", card.title)
        assertEquals(listOf("Test: DSA quiz", "Lab evaluation: COA lab"), card.lines.map { it.label })
        assertEquals(1, card.hiddenCount)
    }

    @Test
    fun theDayCardSaysWhenNothingIsOn() {
        assertEquals("No events on this day", buildWidgetDayDetails(tuesday, noCalendar, emptyList()).emptyText)
        assertEquals(
            "Weekend · no classes",
            buildWidgetDayDetails(LocalDate.of(2026, 12, 13), noCalendar, emptyList()).emptyText
        )
    }
}