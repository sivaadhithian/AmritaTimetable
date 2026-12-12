package com.siva.amritatimetable.core

import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate

/**
 * The official Amrita academic calendar, AY 2026-27 (June 2026 - June 2027), built into the app
 * so nobody has to type it in, for B.Tech students (ASC, ASE, ASAI): holidays, working days that
 * follow another weekday's timetable, B.Tech semester dates and exams, and campus events.
 *
 * Saturdays and Sundays with no classes are NOT listed: the app already treats them as days off.
 * Bump VERSION whenever this data changes, so phones that already have it load the new copy.
 */
object AcademicCalendar {
    const val VERSION = 2
    const val NAME = "Academic Calendar AY 2026-27"

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)
    private fun holiday(date: LocalDate, name: String) = CalendarDay(date, holidayName = name)
    private fun follows(date: LocalDate, order: DayOfWeek) = CalendarDay(date, dayOrder = order)

    private val holidays = listOf(
        holiday(d(2026, 6, 26), "Muharram"),
        holiday(d(2026, 8, 15), "Independence Day"),
        holiday(d(2026, 8, 25), "First Onam"),
        holiday(d(2026, 8, 26), "Thiruvonam / Milad-un-Nabi"),
        holiday(d(2026, 9, 4), "Janmashtami"),
        holiday(d(2026, 9, 14), "Ganesh Chaturthi"),
        holiday(d(2026, 9, 27), "Amma's Jayanthi"),
        holiday(d(2026, 10, 2), "Gandhi Jayanthi"),
        holiday(d(2026, 10, 11), "Navarathri begins"),
        holiday(d(2026, 10, 19), "Ayudha Pooja / Saraswati Pooja"),
        holiday(d(2026, 10, 20), "Vijayadashami"),
        holiday(d(2026, 11, 7), "Diwali Eve"),
        holiday(d(2026, 11, 8), "Diwali"),
        holiday(d(2026, 11, 9), "No classes"),
        holiday(d(2026, 12, 25), "Christmas"),

        holiday(d(2027, 1, 1), "New Year"),
        holiday(d(2027, 1, 11), "Winter Break"),
        holiday(d(2027, 1, 12), "Winter Break"),
        holiday(d(2027, 1, 13), "Winter Break"),
        holiday(d(2027, 1, 14), "Winter Break"),
        holiday(d(2027, 1, 15), "Pongal"),
        holiday(d(2027, 1, 16), "Uzhavar Thirunal"),
        holiday(d(2027, 1, 18), "Winter Break"),
        holiday(d(2027, 1, 19), "Winter Break"),
        holiday(d(2027, 1, 20), "Winter Break"),
        holiday(d(2027, 1, 21), "Winter Break"),
        holiday(d(2027, 1, 22), "Winter Break"),
        holiday(d(2027, 1, 23), "Thaipoosam"),
        holiday(d(2027, 1, 25), "Winter Break"),
        holiday(d(2027, 1, 26), "Republic Day"),
        holiday(d(2027, 3, 10), "Ramzan"),
        holiday(d(2027, 3, 26), "Good Friday"),
        holiday(d(2027, 4, 8), "Ugadi"),
        holiday(d(2027, 4, 14), "Tamil New Year"),
        holiday(d(2027, 4, 15), "Vishu"),
        holiday(d(2027, 4, 19), "Mahavir Jayanthi"),
        holiday(d(2027, 5, 17), "Bakrid"),
        holiday(d(2027, 6, 15), "Muharram")
    )

    /** Working Saturdays (and two weekdays) that follow another day's timetable. */
    private val swaps = listOf(
        follows(d(2026, 6, 20), MONDAY),
        follows(d(2026, 7, 11), TUESDAY),
        follows(d(2026, 7, 18), WEDNESDAY),
        follows(d(2026, 8, 1), THURSDAY),
        follows(d(2026, 8, 14), MONDAY),     // a Friday
        follows(d(2026, 8, 29), FRIDAY),
        follows(d(2026, 9, 5), MONDAY),
        follows(d(2026, 9, 19), TUESDAY),
        follows(d(2026, 10, 10), WEDNESDAY),
        follows(d(2026, 10, 17), THURSDAY),
        follows(d(2026, 10, 31), FRIDAY),
        follows(d(2026, 11, 21), MONDAY),
        follows(d(2026, 12, 5), TUESDAY),
        follows(d(2026, 12, 19), WEDNESDAY),
        follows(d(2027, 1, 9), THURSDAY),
        follows(d(2027, 1, 30), FRIDAY),
        follows(d(2027, 2, 6), MONDAY),
        follows(d(2027, 2, 20), TUESDAY),
        follows(d(2027, 3, 6), WEDNESDAY),
        follows(d(2027, 3, 20), THURSDAY),
        follows(d(2027, 3, 31), FRIDAY),     // a Wednesday
        follows(d(2027, 4, 17), TUESDAY)
    )

    val days: List<CalendarDay> = holidays + swaps

    private fun note(date: LocalDate, text: String) =
        CalendarEvent(0, date, EventType.NOTE, text, EventSource.IMPORTED)
    private fun exam(date: LocalDate, text: String) =
        CalendarEvent(0, date, EventType.TEST, text, EventSource.IMPORTED)

    /** B.Tech semester dates and exams. Exam starts are tests, so their dates show yellow. */
    private val btech = listOf(
        // Odd semester
        note(d(2026, 6, 17), "IV yr B.Tech: classes begin"),
        note(d(2026, 6, 22), "III yr B.Tech: classes begin"),
        note(d(2026, 6, 29), "II yr B.Tech: classes begin"),
        note(d(2026, 7, 15), "I yr B.Tech: classes begin"),
        exam(d(2026, 8, 17), "Mid-terms: II, III & IV yr B.Tech"),
        exam(d(2026, 9, 15), "Mid-terms: I yr B.Tech"),
        note(d(2026, 10, 16), "IV yr B.Tech: last instruction day"),
        exam(d(2026, 10, 21), "End-sem exams: IV yr B.Tech"),
        note(d(2026, 10, 23), "III yr B.Tech: last instruction day"),
        exam(d(2026, 10, 26), "End-sem exams: III yr B.Tech"),
        note(d(2026, 10, 29), "II yr B.Tech: last instruction day"),
        exam(d(2026, 10, 30), "End-sem exams: II yr B.Tech"),
        note(d(2026, 11, 17), "I yr B.Tech: last instruction day"),
        exam(d(2026, 11, 18), "End-sem exams: I yr B.Tech"),

        // Even semester
        note(d(2026, 11, 16), "III & IV yr B.Tech: even sem begins"),
        note(d(2026, 11, 20), "II yr B.Tech: even sem begins"),
        note(d(2026, 12, 7), "I yr B.Tech: even sem begins"),
        exam(d(2027, 1, 27), "Mid-terms: II, III & IV yr B.Tech"),
        exam(d(2027, 2, 15), "Mid-terms: I yr B.Tech"),
        note(d(2027, 3, 30), "III & IV yr B.Tech: last instruction day"),
        exam(d(2027, 3, 31), "End-sem exams: III & IV yr B.Tech"),
        note(d(2027, 4, 3), "II yr B.Tech: last instruction day"),
        exam(d(2027, 4, 5), "End-sem exams: II yr B.Tech"),
        note(d(2027, 4, 26), "I yr B.Tech: last instruction day"),
        exam(d(2027, 4, 27), "End-sem exams: I yr B.Tech")
    )

    /** Campus-wide events. */
    private val campus = listOf(
        note(d(2026, 6, 15), "Sadgamaya"),
        note(d(2026, 6, 16), "Sadgamaya"),
        note(d(2026, 7, 11), "Alumni Day"),
        note(d(2026, 7, 29), "Guru Poornima"),
        note(d(2026, 7, 30), "Talent Search"),
        note(d(2026, 7, 31), "Talent Search"),
        note(d(2026, 8, 1), "Talent Search"),
        note(d(2026, 8, 7), "Sargamritam"),
        note(d(2026, 8, 13), "Onam celebration (culturals)"),
        note(d(2026, 8, 14), "Onam celebration (feast)"),
        note(d(2026, 9, 11), "Gokulashtami celebration"),
        note(d(2026, 9, 15), "Ganesh Chaturthi celebration"),
        note(d(2026, 9, 16), "Ganesh Chaturthi celebration"),
        note(d(2027, 1, 8), "Pongal celebration (culturals)"),
        note(d(2027, 1, 9), "Pongal celebration (feast)"),
        note(d(2027, 2, 4), "Anokha"),
        note(d(2027, 2, 5), "Anokha"),
        note(d(2027, 2, 6), "Anokha"),
        note(d(2027, 3, 4), "Amritotsavam"),
        note(d(2027, 3, 5), "Amritotsavam"),
        note(d(2027, 3, 6), "Maha Sivarathri"),
        note(d(2027, 3, 12), "Institution Day"),
        note(d(2027, 3, 19), "Ugadi celebration (culturals)"),
        note(d(2027, 3, 20), "Ugadi celebration (feast)"),
        note(d(2027, 3, 22), "Holi celebration")
    )

    val events: List<CalendarEvent> = (btech + campus).sortedBy { it.date }
}