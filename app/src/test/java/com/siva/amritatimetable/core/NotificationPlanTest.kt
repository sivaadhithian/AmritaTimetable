package com.siva.amritatimetable.core

import com.siva.amritatimetable.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class NotificationPlanTest {

    private val monday = LocalDate.of(2026, 12, 7)
    private val tuesday = LocalDate.of(2026, 12, 8)
    private val saturday = LocalDate.of(2026, 12, 12)
    private val noCalendar = emptyMap<LocalDate, CalendarDay>()

    private fun at(date: LocalDate, h: Int, m: Int = 0) = LocalDateTime.of(date, LocalTime.of(h, m))

    private fun planAt(
        now: LocalDateTime,
        names: Map<String, String> = emptyMap(),
        reminders: Map<String, List<String>> = emptyMap(),
        calendar: Map<LocalDate, CalendarDay> = noCalendar,
        showCountdown: Boolean = true
    ): NotificationPlan {
        val status = computeStatus(now, SampleData.timetable, calendar)
        return planNotification(status, now, names, reminders, showCountdown = showCountdown)
    }

    @Test
    fun duringAClassShowsCountdownToItsEnd() {
        val plan = planAt(at(monday, 11, 0))
        val content = plan.content!!
        assertEquals("Now: 23MAT216", content.title)
        assertEquals("Next: 23CSE213 at 11:35 AM", content.text)
        assertTrue(content.bigText.contains("Ends at 11:35 AM"))
        assertEquals(at(monday, 11, 35), content.countdownTo)
        assertEquals(at(monday, 11, 35), plan.nextWake)
    }

    @Test
    fun theNotificationNeverContainsAMinutesLeftText() {
        val content = planAt(at(monday, 11, 0)).content!!
        assertFalse(content.title.contains("left"))
        assertFalse(content.text.contains("left"))
        assertFalse(content.bigText.contains("left"))
    }

    @Test
    fun labTitleHasTheLabSuffix() {
        val content = planAt(at(tuesday, 12, 0)).content!!
        assertEquals("Now: 23CSE211 (Lab)", content.title)
    }

    @Test
    fun lunchCountsDownToTheNextClass() {
        val plan = planAt(at(monday, 13, 30))
        val content = plan.content!!
        assertEquals("Free until 2:05 PM", content.title)
        assertEquals("Next: 23CSE211 at 2:05 PM", content.text)
        assertEquals(at(monday, 14, 5), content.countdownTo)
        assertEquals(at(monday, 14, 5), plan.nextWake)
    }

    @Test
    fun beforeEightInTheMorningShowsNothingAndWakesAtEight() {
        val plan = planAt(at(monday, 7, 30))
        assertNull(plan.content)
        assertEquals(at(monday, 8, 0), plan.nextWake)
    }

    @Test
    fun afterEightBeforeTheFirstClassTheNotificationShowsTheCountdown() {
        val plan = planAt(at(monday, 8, 45))
        val content = plan.content!!
        assertEquals("First class: Free Elective 1", content.title)
        assertEquals("Starts at 9:40 AM", content.text)
        assertEquals(at(monday, 9, 40), content.countdownTo)
        assertEquals(at(monday, 9, 40), plan.nextWake)
    }

    @Test
    fun appearsAtEightAndDisappearsWhenTheLastClassEnds() {
        assertNull(planAt(at(monday, 7, 59)).content)
        assertNotNull(planAt(at(monday, 8, 0)).content)
        assertNotNull(planAt(at(monday, 16, 34)).content)
        assertNull(planAt(at(monday, 16, 35)).content)
    }

    @Test
    fun itComesBackAtEightOnTheNextClassDay() {
        // Monday evening: nothing shown, and the very next check is midnight ...
        val evening = planAt(at(monday, 17, 0))
        assertNull(evening.content)
        assertEquals(at(tuesday, 0, 0), evening.nextWake)
        // ... and at midnight the next wake-up is 8:00 AM, when it appears again.
        val midnight = planAt(at(tuesday, 0, 0))
        assertNull(midnight.content)
        assertEquals(at(tuesday, 8, 0), midnight.nextWake)
        assertNotNull(planAt(at(tuesday, 8, 0)).content)
    }

    @Test
    fun aFirstClassBeforeEightShowsFromItsOwnStartTime() {
        val early = Timetable(
            AmritaSlots.default,
            listOf(Entry(java.time.DayOfWeek.MONDAY, 1, 1, "EARLY"))   // slot 1 starts at 8:00
        )
        val custom = listOf(SlotTime(1, LocalTime.of(7, 30), LocalTime.of(8, 20)))
        val timetable = Timetable(custom, early.entries)
        val before = LocalDateTime.of(monday, LocalTime.of(7, 0))
        val plan = planNotification(computeStatus(before, timetable, noCalendar), before)
        assertNull(plan.content)
        assertEquals(at(monday, 7, 30), plan.nextWake)
    }

    @Test
    fun afterTheLastClassNothingIsShownAndTheNextCheckIsMidnight() {
        val plan = planAt(at(monday, 17, 0))
        assertNull(plan.content)
        assertEquals(at(tuesday, 0, 0), plan.nextWake)
    }

    @Test
    fun weekendShowsNothing() {
        val plan = planAt(at(saturday, 10, 0))
        assertNull(plan.content)
        assertEquals(at(LocalDate.of(2026, 12, 13), 0, 0), plan.nextWake)
    }

    @Test
    fun aSaturdayFollowingMondayShowsTheNotification() {
        val calendar = mapOf(saturday to CalendarDay(saturday, dayOrder = java.time.DayOfWeek.MONDAY))
        val plan = planAt(at(saturday, 11, 0), calendar = calendar)
        assertEquals("Now: 23MAT216", plan.content!!.title)
    }

    @Test
    fun remindersForTheNextClassAreShown() {
        val reminders = mapOf("23CSE213" to listOf("Bring record book", "Submit assignment"))
        val content = planAt(at(monday, 11, 0), reminders = reminders).content!!
        assertEquals("Next: 23CSE213 at 11:35 AM · “Bring record book”, “Submit assignment”", content.text)
        assertTrue(content.bigText.contains("“Bring record book”, “Submit assignment”"))
    }

    @Test
    fun remindersOfTheCurrentClassShowOnlyInTheExpandedView() {
        val reminders = mapOf("23MAT216" to listOf("bring cw note"))
        val content = planAt(at(monday, 11, 0), reminders = reminders).content!!
        assertEquals("Next: 23CSE213 at 11:35 AM", content.text)
        assertTrue(content.bigText.contains("“bring cw note”"))
        assertEquals(
            listOf("Ends at 11:35 AM", "“bring cw note”", "Next: 23CSE213 at 11:35 AM"),
            content.bigText.lines()
        )
    }

    @Test
    fun remindersOfUnrelatedCoursesAreNotShown() {
        val reminders = mapOf("23CSE999" to listOf("not today"))
        val content = planAt(at(monday, 11, 0), reminders = reminders).content!!
        assertEquals("Next: 23CSE213 at 11:35 AM", content.text)
        assertFalse(content.bigText.contains("not today"))
    }

    @Test
    fun remindersOfTheFirstClassShowWhileWaitingForIt() {
        val reminders = mapOf("Free Elective 1" to listOf("bring laptop"))
        val content = planAt(at(monday, 8, 30), reminders = reminders).content!!
        assertEquals("Starts at 9:40 AM · “bring laptop”", content.text)
        assertEquals(listOf("Starts at 9:40 AM", "“bring laptop”"), content.bigText.lines())
    }

    @Test
    fun courseNamesAreUsed() {
        val content = planAt(at(monday, 11, 0), names = mapOf("23MAT216" to "Maths")).content!!
        assertEquals("Now: Maths", content.title)
    }

    @Test
    fun theNextWakeIsAlwaysInTheFutureAndWithinADay() {
        // every 5 minutes for a whole week, including weekends
        var now = at(monday, 0, 0)
        val end = now.plusDays(7)
        while (now.isBefore(end)) {
            val plan = planAt(now)
            assertTrue("wake must be after $now but was ${plan.nextWake}", plan.nextWake.isAfter(now))
            assertTrue(
                "wake must be within a day of $now but was ${plan.nextWake}",
                Duration.between(now, plan.nextWake) <= Duration.ofHours(24)
            )
            now = now.plusMinutes(5)
        }
    }

    @Test
    fun aCountdownTargetIsAlwaysInTheFuture() {
        var now = at(monday, 0, 0)
        val end = now.plusDays(7)
        while (now.isBefore(end)) {
            val target = planAt(now).content?.countdownTo
            if (target != null) assertTrue(target.isAfter(now))
            now = now.plusMinutes(5)
        }
    }

    // ---- "show remaining time" switched off --------------------------------

    @Test
    fun countdownOffDuringAClassKeepsTheTimesButHasNoCountdown() {
        val plan = planAt(at(monday, 11, 0), showCountdown = false)
        val content = plan.content!!
        assertNull(content.countdownTo)
        assertEquals("Now: 23MAT216", content.title)
        assertEquals("Next: 23CSE213 at 11:35 AM", content.text)
        assertTrue(content.bigText.contains("Ends at 11:35 AM"))
        assertEquals(at(monday, 11, 35), plan.nextWake)   // still wakes at the same moment
    }

    @Test
    fun countdownOffDuringABreakStillShowsWhenTheNextClassStarts() {
        val plan = planAt(at(monday, 13, 30), showCountdown = false)
        val content = plan.content!!
        assertNull(content.countdownTo)
        assertEquals("Free until 2:05 PM", content.title)
        assertEquals("Next: 23CSE211 at 2:05 PM", content.text)
        assertEquals(at(monday, 14, 5), plan.nextWake)
    }

    @Test
    fun countdownOffBeforeTheFirstClassStillShowsTheStartTime() {
        val content = planAt(at(monday, 8, 45), showCountdown = false).content!!
        assertNull(content.countdownTo)
        assertEquals("Starts at 9:40 AM", content.text)
    }

    @Test
    fun countdownSettingNeverChangesWhetherOrWhenTheNotificationShows() {
        var now = at(monday, 0, 0)
        val end = now.plusDays(7)
        while (now.isBefore(end)) {
            val on = planAt(now, showCountdown = true)
            val off = planAt(now, showCountdown = false)
            assertEquals(on.nextWake, off.nextWake)
            assertEquals(on.content == null, off.content == null)
            assertEquals(on.content?.title, off.content?.title)
            assertEquals(on.content?.text, off.content?.text)
            assertEquals(on.content?.bigText, off.content?.bigText)
            assertNull(off.content?.countdownTo)
            now = now.plusMinutes(5)
        }
    }

    @Test
    fun noTimetableMeansNoNotificationAndADailyCheck() {
        val empty = Timetable(AmritaSlots.default, emptyList())
        val now = at(monday, 11, 0)
        val plan = planNotification(computeStatus(now, empty, noCalendar), now)
        assertNull(plan.content)
        assertEquals(at(tuesday, 0, 0), plan.nextWake)
    }
}
