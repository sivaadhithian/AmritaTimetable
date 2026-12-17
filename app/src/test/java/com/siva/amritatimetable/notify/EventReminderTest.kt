package com.siva.amritatimetable.notify

import com.siva.amritatimetable.core.CalendarEvent
import com.siva.amritatimetable.core.EventSource
import com.siva.amritatimetable.core.EventType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class EventReminderTest {

    private val tomorrow = LocalDate.of(2026, 12, 15)

    private fun event(id: Long, date: LocalDate, text: String, source: EventSource, type: EventType = EventType.TEST) =
        CalendarEvent(id, date, type, text, source)

    @Test
    fun onlyEventsTheStudentAddedAreRemindedAbout() {
        val events = listOf(
            event(1, tomorrow, "DSA unit 3", EventSource.USER),
            event(2, tomorrow, "Founders Day", EventSource.IMPORTED)
        )
        assertEquals(listOf("DSA unit 3"), eventsForReminder(events, tomorrow).map { it.text })
    }

    @Test
    fun onlyTomorrowsEventsAreIncluded() {
        val events = listOf(
            event(1, tomorrow, "tomorrow", EventSource.USER),
            event(2, tomorrow.plusDays(1), "day after", EventSource.USER),
            event(3, tomorrow.minusDays(1), "today", EventSource.USER)
        )
        assertEquals(listOf("tomorrow"), eventsForReminder(events, tomorrow).map { it.text })
    }

    @Test
    fun aReminderLineNamesTheTypeAndTheText() {
        assertEquals("Test: DSA unit 3", eventReminderLine(event(1, tomorrow, "DSA unit 3", EventSource.USER)))
        assertEquals(
            "Submission: Record",
            eventReminderLine(event(2, tomorrow, "Record", EventSource.USER, EventType.SUBMISSION))
        )
    }

    @Test
    fun theReminderIsSentAtFivePmTodayWhenItIsStillComing() {
        val now = LocalDateTime.of(2026, 12, 14, 9, 0)
        assertEquals(LocalDateTime.of(2026, 12, 14, 17, 0), nextEventReminderTime(now))
    }

    @Test
    fun aReminderNotYetSentAfterFivePmIsSentRightAway() {
        val now = LocalDateTime.of(2026, 12, 14, 17, 3)
        assertEquals(now.plusSeconds(5), eventReminderAlarmTime(now, lastHandled = LocalDate.of(2026, 12, 13)))
        assertEquals(now.plusSeconds(5), eventReminderAlarmTime(now, lastHandled = null))
    }

    @Test
    fun aReminderAlreadySentTodayWaitsForTomorrow() {
        val now = LocalDateTime.of(2026, 12, 14, 17, 3)
        assertEquals(
            LocalDateTime.of(2026, 12, 15, 17, 0),
            eventReminderAlarmTime(now, lastHandled = LocalDate.of(2026, 12, 14))
        )
    }

    @Test
    fun aMissedReminderIsNotSentLateAtNight() {
        val now = LocalDateTime.of(2026, 12, 14, 22, 30)
        assertEquals(LocalDateTime.of(2026, 12, 15, 17, 0), eventReminderAlarmTime(now, lastHandled = null))
    }

    @Test
    fun beforeFivePmTheAlarmIsSetForFiveToday() {
        val now = LocalDateTime.of(2026, 12, 14, 9, 0)
        assertEquals(LocalDateTime.of(2026, 12, 14, 17, 0), eventReminderAlarmTime(now, lastHandled = null))
    }

    @Test
    fun afterFivePmTheNextReminderIsTomorrowAtFive() {
        val now = LocalDateTime.of(2026, 12, 14, 17, 0)
        assertEquals(LocalDateTime.of(2026, 12, 15, 17, 0), nextEventReminderTime(now))
        assertEquals(
            LocalDateTime.of(2026, 12, 15, 17, 0),
            nextEventReminderTime(LocalDateTime.of(2026, 12, 14, 22, 30))
        )
    }
}
