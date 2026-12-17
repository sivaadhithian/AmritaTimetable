package com.siva.amritatimetable.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ScheduleLogicTest {

    // ---- helpers -------------------------------------------------------------

    private fun e(
        day: DayOfWeek,
        slot: Int,
        code: String,
        span: Int = 1,
        type: EntryType = EntryType.CLASS
    ) = Entry(day, slot, span, code, type)

    private fun time(h: Int, m: Int = 0) = LocalTime.of(h, m)
    private fun at(date: LocalDate, h: Int, m: Int = 0) = LocalDateTime.of(date, LocalTime.of(h, m))

    // Real dates in December 2026
    private val monday = LocalDate.of(2026, 12, 7)
    private val tuesday = LocalDate.of(2026, 12, 8)
    private val friday = LocalDate.of(2026, 12, 11)
    private val saturday = LocalDate.of(2026, 12, 12)
    private val nextMonday = LocalDate.of(2026, 12, 14)

    /** Semester IV, B.Tech CSE, Section D timetable. */
    private val timetable = Timetable(
        slots = AmritaSlots.default,
        entries = listOf(
            // Monday
            e(MONDAY, 3, "FREE-ELECTIVE-1", type = EntryType.ELECTIVE),
            e(MONDAY, 4, "23MAT216"),
            e(MONDAY, 5, "23CSE213"),
            e(MONDAY, 6, "23CSE212"),
            e(MONDAY, 8, "23CSE211"),
            e(MONDAY, 9, "22ADM201"),
            e(MONDAY, 10, "23CSE214"),
            // Tuesday
            e(TUESDAY, 3, "23CSE211"),
            e(TUESDAY, 4, "23CSE214"),
            e(TUESDAY, 5, "23CSE211", span = 2, type = EntryType.LAB),
            e(TUESDAY, 8, "23LSE211"),
            e(TUESDAY, 9, "23LSE211"),
            e(TUESDAY, 10, "23LSE211"),
            // Wednesday
            e(WEDNESDAY, 2, "23CSE211"),
            e(WEDNESDAY, 5, "23CSE212", span = 2, type = EntryType.LAB),
            e(WEDNESDAY, 8, "23MAT216"),
            e(WEDNESDAY, 9, "23CSE213"),
            // Thursday
            e(THURSDAY, 3, "FREE-ELECTIVE-1", type = EntryType.ELECTIVE),
            e(THURSDAY, 4, "23CSE213"),
            e(THURSDAY, 6, "MENTORING", type = EntryType.MENTORING),
            e(THURSDAY, 8, "23MAT216"),
            e(THURSDAY, 9, "23MAT216"),
            // Friday
            e(FRIDAY, 2, "23MAT216"),
            e(FRIDAY, 3, "23CSE211"),
            e(FRIDAY, 4, "23CSE214"),
            e(FRIDAY, 5, "23CSE212"),
            e(FRIDAY, 6, "23CSE213"),
            e(FRIDAY, 8, "23CSE214", span = 2, type = EntryType.LAB),
            e(FRIDAY, 10, "MENTORING", type = EntryType.MENTORING)
        )
    )

    private val noCalendar = emptyMap<LocalDate, CalendarDay>()

    // ---- blocks --------------------------------------------------------------

    @Test
    fun labSpanningTwoSlotsIsOneBlock() {
        val lab = blocksFor(timetable, TUESDAY).first { it.type == EntryType.LAB }
        assertEquals("23CSE211", lab.courseCode)
        assertEquals(time(11, 35), lab.start)
        assertEquals(time(13, 15), lab.end)
    }

    @Test
    fun backToBackSlotsOfSameCourseMergeIntoOneBlock() {
        val blocks = blocksFor(timetable, TUESDAY).filter { it.courseCode == "23LSE211" }
        assertEquals(1, blocks.size)
        assertEquals(time(14, 5), blocks[0].start)
        assertEquals(time(16, 35), blocks[0].end)
    }

    @Test
    fun thursdayMathsSlotsEightAndNineMerge() {
        val blocks = blocksFor(timetable, THURSDAY).filter { it.courseCode == "23MAT216" }
        assertEquals(1, blocks.size)
        assertEquals(time(14, 5), blocks[0].start)
        assertEquals(time(15, 45), blocks[0].end)
    }

    @Test
    fun differentCoursesBackToBackDoNotMerge() {
        val monday = blocksFor(timetable, MONDAY)
        val maths = monday.first { it.courseCode == "23MAT216" }
        val cse213 = monday.first { it.courseCode == "23CSE213" }
        assertEquals(time(11, 35), maths.end)
        assertEquals(time(11, 35), cse213.start)
    }

    @Test
    fun blocksAreSortedByStartTime() {
        val starts = blocksFor(timetable, FRIDAY).map { it.start }
        assertEquals(starts.sorted(), starts)
    }

    @Test
    fun anEntryOnTheLunchSlotIsIgnored() {
        val bad = Timetable(AmritaSlots.default, listOf(e(MONDAY, 7, "BAD")))
        assertTrue(blocksFor(bad, MONDAY).isEmpty())
    }

    @Test
    fun aSpanThatRunsThroughLunchIsIgnored() {
        val bad = Timetable(AmritaSlots.default, listOf(e(MONDAY, 6, "BAD", span = 2)))
        assertTrue(blocksFor(bad, MONDAY).isEmpty())
    }

    @Test
    fun entriesWithUnknownSlotOrBadSpanAreIgnored() {
        val bad = Timetable(
            AmritaSlots.default,
            listOf(
                e(MONDAY, 99, "NO-SUCH-SLOT"),
                e(MONDAY, 11, "TOO-LONG", span = 2),
                e(MONDAY, 1, "ZERO", span = 0)
            )
        )
        assertTrue(blocksFor(bad, MONDAY).isEmpty())
    }

    // ---- day type ------------------------------------------------------------

    @Test
    fun saturdayWithNoOverrideIsWeekend() {
        assertEquals(DayType.Weekend, resolveDayType(saturday, noCalendar))
    }

    @Test
    fun saturdayCanFollowMondayTimetable() {
        val calendar = mapOf(saturday to CalendarDay(saturday, dayOrder = MONDAY))
        assertEquals(DayType.Working(MONDAY), resolveDayType(saturday, calendar))
    }

    @Test
    fun holidayWinsOverDayOrderOverride() {
        val calendar = mapOf(
            saturday to CalendarDay(saturday, dayOrder = MONDAY, holidayName = "Special Holiday")
        )
        assertEquals(DayType.Holiday("Special Holiday"), resolveDayType(saturday, calendar))
    }

    // ---- status through the day ---------------------------------------------

    @Test
    fun beforeFirstClassPointsAtFirstClass() {
        val status = computeStatus(at(monday, 7, 30), timetable, noCalendar)
        assertEquals(Phase.BEFORE_FIRST_CLASS, status.phase)
        assertNull(status.current)
        assertEquals("FREE-ELECTIVE-1", status.next!!.block.courseCode)
        assertEquals(at(monday, 9, 40), status.nextChange)
    }

    @Test
    fun duringAClassShowsCurrentAndNext() {
        val status = computeStatus(at(monday, 11, 0), timetable, noCalendar)
        assertEquals(Phase.IN_CLASS, status.phase)
        assertEquals("23MAT216", status.current!!.courseCode)
        assertEquals("23CSE213", status.next!!.block.courseCode)
        assertEquals(at(monday, 11, 35), status.nextChange)
    }

    @Test
    fun atTheExactEndOfAClassTheNextOneBegins() {
        val status = computeStatus(at(monday, 11, 35), timetable, noCalendar)
        assertEquals(Phase.IN_CLASS, status.phase)
        assertEquals("23CSE213", status.current!!.courseCode)
    }

    @Test
    fun intervalBreakIsBetweenClasses() {
        val status = computeStatus(at(monday, 10, 35), timetable, noCalendar)
        assertEquals(Phase.BETWEEN_CLASSES, status.phase)
        assertNull(status.current)
        assertEquals("23MAT216", status.next!!.block.courseCode)
        assertEquals(at(monday, 10, 45), status.nextChange)
    }

    @Test
    fun lunchIsBetweenClassesAndNeverACurrentClass() {
        val status = computeStatus(at(monday, 13, 30), timetable, noCalendar)
        assertEquals(Phase.BETWEEN_CLASSES, status.phase)
        assertNull(status.current)
        assertEquals("23CSE211", status.next!!.block.courseCode)
        assertEquals(at(monday, 14, 5), status.nextChange)
    }

    @Test
    fun freeSlotInTheMiddleOfTheDayIsBetweenClasses() {
        // Wednesday: slot 2 class, then nothing until the slot 5-6 lab
        val wednesday = LocalDate.of(2026, 12, 9)
        val status = computeStatus(at(wednesday, 10, 0), timetable, noCalendar)
        assertEquals(Phase.BETWEEN_CLASSES, status.phase)
        assertEquals(EntryType.LAB, status.next!!.block.type)
        assertEquals(time(11, 35), status.next!!.block.start)
    }

    @Test
    fun afterTheLastClassNextIsTomorrowsFirstClass() {
        val status = computeStatus(at(monday, 17, 0), timetable, noCalendar)
        assertEquals(Phase.DAY_FINISHED, status.phase)
        assertEquals(tuesday, status.next!!.date)
        assertEquals("23CSE211", status.next!!.block.courseCode)
        assertEquals(time(9, 40), status.next!!.block.start)
        assertEquals(at(tuesday, 0, 0), status.nextChange)
    }

    @Test
    fun fridayEveningSkipsTheWeekendToMonday() {
        val status = computeStatus(at(friday, 17, 0), timetable, noCalendar)
        assertEquals(Phase.DAY_FINISHED, status.phase)
        assertEquals(nextMonday, status.next!!.date)
    }

    // ---- calendar overrides --------------------------------------------------

    @Test
    fun saturdayFollowingMondayShowsMondayClasses() {
        val calendar = mapOf(saturday to CalendarDay(saturday, dayOrder = MONDAY))
        val status = computeStatus(at(saturday, 11, 0), timetable, calendar)
        assertEquals(Phase.IN_CLASS, status.phase)
        assertEquals(DayType.Working(MONDAY), status.dayType)
        assertEquals("23MAT216", status.current!!.courseCode)
    }

    @Test
    fun saturdayWithoutOverrideHasNoClassesAndPointsAtMonday() {
        val status = computeStatus(at(saturday, 10, 0), timetable, noCalendar)
        assertEquals(Phase.NO_CLASSES_TODAY, status.phase)
        assertEquals(DayType.Weekend, status.dayType)
        assertNull(status.current)
        assertEquals(nextMonday, status.next!!.date)
        assertEquals(time(9, 40), status.next!!.block.start)
        assertEquals(at(LocalDate.of(2026, 12, 13), 0, 0), status.nextChange)
    }

    @Test
    fun holidayHasNoClassesAndPointsAtTheNextWorkingDay() {
        val calendar = mapOf(monday to CalendarDay(monday, holidayName = "Test Holiday"))
        val status = computeStatus(at(monday, 11, 0), timetable, calendar)
        assertEquals(Phase.NO_CLASSES_TODAY, status.phase)
        assertEquals(DayType.Holiday("Test Holiday"), status.dayType)
        assertNull(status.current)
        assertEquals(tuesday, status.next!!.date)
    }

    @Test
    fun nextClassSkipsAHolidayTomorrow() {
        val calendar = mapOf(tuesday to CalendarDay(tuesday, holidayName = "Test Holiday"))
        val status = computeStatus(at(monday, 17, 0), timetable, calendar)
        assertEquals(Phase.DAY_FINISHED, status.phase)
        assertEquals(LocalDate.of(2026, 12, 9), status.next!!.date) // Wednesday
    }

    @Test
    fun emptyTimetableNeverCrashesAndHasNoNextClass() {
        val empty = Timetable(AmritaSlots.default, emptyList())
        val status = computeStatus(at(monday, 11, 0), empty, noCalendar)
        assertEquals(Phase.NO_CLASSES_TODAY, status.phase)
        assertNull(status.next)
        assertNotNull(status.nextChange)
    }
}
