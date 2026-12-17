package com.siva.amritatimetable.core

import com.siva.amritatimetable.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.TUESDAY

class ShareCodeTest {

    private val names = mapOf("23CSE211" to "DSA", "23MAT216" to "Maths", "UNUSED" to "Not in timetable")

    private fun valid(result: ShareCodeResult): SharedTimetable {
        assertTrue("expected a valid code, got $result", result is ShareCodeResult.Valid)
        return (result as ShareCodeResult.Valid).timetable
    }

    private fun invalid(result: ShareCodeResult): String {
        assertTrue("expected an invalid code, got $result", result is ShareCodeResult.Invalid)
        return (result as ShareCodeResult.Invalid).reason
    }

    private fun sameEntries(expected: List<Entry>, actual: List<Entry>) =
        assertEquals(expected.toSet(), actual.toSet())

    // ---- round trip -------------------------------------------------------------

    @Test
    fun theSampleTimetableSurvivesARoundTrip() {
        val code = encodeShareCode(SampleData.entries, names)
        val shared = valid(decodeShareCode(code))
        sameEntries(SampleData.entries, shared.entries)
    }

    @Test
    fun labsKeepTheirSpanAndType() {
        val lab = Entry(TUESDAY, 5, 2, "23CSE211", EntryType.LAB)
        val shared = valid(decodeShareCode(encodeShareCode(listOf(lab), names)))
        assertEquals(listOf(lab), shared.entries)
    }

    @Test
    fun onlyNamesOfCoursesInTheTimetableAreShared() {
        val shared = valid(decodeShareCode(encodeShareCode(SampleData.entries, names)))
        assertEquals(mapOf("23CSE211" to "DSA", "23MAT216" to "Maths"), shared.courseNames)
    }

    @Test
    fun theSampleCodeIsShortEnoughToPaste() {
        val code = encodeShareCode(SampleData.entries, names)
        assertTrue("code is ${code.length} characters", code.length < 400)
    }

    @Test
    fun namesWithSpacesAndSymbolsSurvive() {
        val entry = Entry(MONDAY, 1, 1, "FE-1", EntryType.ELECTIVE)
        val shared = valid(decodeShareCode(encodeShareCode(listOf(entry), mapOf("FE-1" to "AI & ML (é)"))))
        assertEquals("AI & ML (é)", shared.courseNames["FE-1"])
    }

    // ---- what people actually paste ---------------------------------------------

    @Test
    fun theWholeSharedMessageCanBePasted() {
        val code = encodeShareCode(SampleData.entries, names)
        sameEntries(SampleData.entries, valid(decodeShareCode(shareMessage(code))).entries)
    }

    @Test
    fun aCodeSplitOverLinesByAChatAppStillWorks() {
        val code = encodeShareCode(SampleData.entries, names)
        val wrapped = code.chunked(30).joinToString("\n ")
        sameEntries(SampleData.entries, valid(decodeShareCode(wrapped)).entries)
    }

    @Test
    fun aCodeWithoutTheFinalDotStillWorks() {
        val code = encodeShareCode(SampleData.entries, names).removeSuffix(".")
        sameEntries(SampleData.entries, valid(decodeShareCode(code)).entries)
    }

    // ---- bad codes --------------------------------------------------------------

    @Test
    fun randomTextIsRejected() {
        assertTrue(invalid(decodeShareCode("hello there")).contains("isn't a timetable code"))
    }

    @Test
    fun aCutShortCodeIsRejected() {
        val code = encodeShareCode(SampleData.entries, names)
        invalid(decodeShareCode(code.take(code.length / 2)))
    }

    @Test
    fun aChangedCharacterIsRejected() {
        val code = encodeShareCode(SampleData.entries, names)
        val i = code.length / 2
        val swapped = code.substring(0, i) + (if (code[i] == 'A') 'B' else 'A') + code.substring(i + 1)
        invalid(decodeShareCode(swapped))
    }

    @Test
    fun aNewerVersionAsksForAnUpdate() {
        val code = encodeShareCode(SampleData.entries, names).replace("AMRT1-", "AMRT9-")
        assertTrue(invalid(decodeShareCode(code)).contains("newer version"))
    }

    @Test
    fun anEmptyTimetableCodeIsRejected() {
        assertTrue(invalid(decodeShareCode(encodeShareCode(emptyList(), names))).contains("no classes"))
    }

    @Test
    fun overlappingClassesAreRejected() {
        val clash = listOf(
            Entry(MONDAY, 5, 2, "23CSE211", EntryType.LAB),
            Entry(MONDAY, 6, 1, "23MAT216")
        )
        invalid(decodeShareCode(encodeShareCode(clash, names)))
    }

    @Test
    fun aClassOnTheLunchSlotIsRejected() {
        invalid(decodeShareCode(encodeShareCode(listOf(Entry(MONDAY, 7, 1, "23CSE211")), names)))
    }

    @Test
    fun aWeekendClassIsRejected() {
        invalid(decodeShareCode(encodeShareCode(listOf(Entry(SATURDAY, 1, 1, "23CSE211")), names)))
    }

    // ---- summary ----------------------------------------------------------------

    @Test
    fun theSummaryCountsClassesAndCourses() {
        val shared = SharedTimetable(SampleData.entries, emptyMap())
        val courses = SampleData.entries.map { it.courseCode }.distinct().size
        assertEquals("${SampleData.entries.size} classes · $courses courses", describeShared(shared))
    }

    // ---- calendar in the code ---------------------------------------------------

    private val quiz = EventType("custom_quiz", "Quiz", 0xFFBBDEFB.toInt(), 4)
    private val day = LocalDate.of(2026, 12, 19)
    private val holiday = LocalDate.of(2026, 12, 24)

    private val calendarDays = listOf(
        CalendarDay(day, dayOrder = WEDNESDAY),
        CalendarDay(holiday, holidayName = "Department day")
    )
    private val myEvents = listOf(
        CalendarEvent(1, LocalDate.of(2026, 12, 21), quiz, "unit 2"),
        CalendarEvent(2, LocalDate.of(2026, 12, 22), EventType.TEST, "DSA quiz"),
        CalendarEvent(3, LocalDate.of(2026, 12, 22), EventType.NOTE, "bring ID")
    )

    @Test
    fun theCalendarSurvivesTheRoundTrip() {
        val code = encodeShareCode(SampleData.entries, names, calendarDays, myEvents)
        assertTrue(code.startsWith("AMRT2-"))
        val shared = valid(decodeShareCode(code))
        sameEntries(SampleData.entries, shared.entries)
        assertEquals(calendarDays.toSet(), shared.calendarDays.toSet())
        assertEquals(myEvents.map { Triple(it.date, it.type, it.text) }.toSet(),
            shared.events.map { Triple(it.date, it.type, it.text) }.toSet())
        assertEquals(listOf(quiz), shared.eventTypes)
        assertTrue(shared.hasCalendar)
    }

    @Test
    fun aCodeWithoutACalendarStaysVersionOne() {
        val code = encodeShareCode(SampleData.entries, names)
        assertTrue(code.startsWith("AMRT1-"))
        assertTrue(!valid(decodeShareCode(code)).hasCalendar)
    }

    @Test
    fun importedEventsAreAlwaysTheReceiversOwn() {
        val code = encodeShareCode(SampleData.entries, names, emptyList(), myEvents)
        assertTrue(valid(decodeShareCode(code)).events.all { it.source == EventSource.USER })
    }

    @Test
    fun anEventOfAnUndeclaredTypeIsRejected() {
        // v2 code whose event names a custom type that has no T line
        val bad = encodeShareCode(SampleData.entries, names, emptyList(), myEvents)
        val text = decodeLines(bad).filterNot { it.startsWith("T\t") }
        invalid(decodeShareCode(rebuild(text, 2)))
    }

    @Test
    fun aVersionOneCodeMayNotCarryACalendar() {
        val lines = decodeLines(encodeShareCode(SampleData.entries, names, calendarDays, myEvents))
        invalid(decodeShareCode(rebuild(lines, 1)))
    }

    @Test
    fun aBrokenCalendarLineIsRejected() {
        val lines = decodeLines(encodeShareCode(SampleData.entries, names, calendarDays, myEvents))
        invalid(decodeShareCode(rebuild(lines + "D\tnot-a-date\t0\tHoliday", 2)))
        invalid(decodeShareCode(rebuild(lines + "V\t2026-12-30\tTEST\t   ", 2)))
        invalid(decodeShareCode(rebuild(lines + "D\t2026-12-30\t9\t", 2)))
    }

    @Test
    fun theSummaryMentionsTheCalendar() {
        val shared = SharedTimetable(SampleData.entries, emptyMap(), calendarDays, myEvents, listOf(quiz))
        val courses = SampleData.entries.map { it.courseCode }.distinct().size
        assertEquals(
            "${SampleData.entries.size} classes · $courses courses · 3 events · 2 calendar changes",
            describeShared(shared)
        )
    }

    /** The plain text inside a code, one entry per line (test helper). */
    private fun decodeLines(code: String): List<String> {
        val body = code.removePrefix("AMRT1-").removePrefix("AMRT2-").removePrefix("AMRT3-").trimEnd('.')
        val packed = java.util.Base64.getUrlDecoder().decode(body)
        val inflater = java.util.zip.Inflater()
        inflater.setInput(packed)
        val buffer = ByteArray(64 * 1024)
        val n = inflater.inflate(buffer)
        inflater.end()
        return String(buffer, 0, n, Charsets.UTF_8).split('\n')
    }

    /** Builds a code of the given version from plain lines (test helper). */
    private fun rebuild(lines: List<String>, version: Int): String {
        val deflater = java.util.zip.Deflater()
        deflater.setInput(lines.joinToString("\n").toByteArray(Charsets.UTF_8))
        deflater.finish()
        val buffer = ByteArray(64 * 1024)
        val n = deflater.deflate(buffer)
        deflater.end()
        val body = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.copyOf(n))
        return "AMRT$version-$body."
    }
}
