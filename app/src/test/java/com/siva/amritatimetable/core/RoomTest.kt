package com.siva.amritatimetable.core

import com.siva.amritatimetable.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** The classroom of a class: stored, shown in the day grid, notification, widget, and share codes. */
class RoomTest {

    private val monday = LocalDate.of(2026, 12, 7)
    private val tuesday = LocalDate.of(2026, 12, 8)
    private val none = emptyMap<LocalDate, CalendarDay>()
    private val c102 = "AB III - C102"
    private val withRooms = Timetable(AmritaSlots.default, SampleData.entriesWithRooms)

    private fun at(date: LocalDate, h: Int, m: Int = 0) = LocalDateTime.of(date, LocalTime.of(h, m))

    // ---- cleaning and suggestions ------------------------------------------------

    @Test
    fun aBlankRoomIsNoRoom() {
        assertNull(cleanRoom(null))
        assertNull(cleanRoom(""))
        assertNull(cleanRoom("   "))
        assertEquals("C102", cleanRoom("  C102 "))
    }

    @Test
    fun aRoomIsOneLineAndNotTooLong() {
        assertEquals("AB III C102", cleanRoom("AB III\nC102"))
        assertEquals(MAX_ROOM_LENGTH, cleanRoom("X".repeat(50))!!.length)
    }

    @Test
    fun theMostUsedRoomOfACourseAndTypeIsSuggested() {
        val entries = listOf(
            Entry(MONDAY, 4, 1, "23CSE211", EntryType.CLASS, "C102"),
            Entry(TUESDAY, 3, 1, "23CSE211", EntryType.CLASS, "C102"),
            Entry(TUESDAY, 8, 1, "23CSE211", EntryType.CLASS, "C110"),
            Entry(TUESDAY, 5, 2, "23CSE211", EntryType.LAB, "Lab 2")
        )
        assertEquals("C102", commonRoomFor(entries, "23CSE211", EntryType.CLASS))
        assertEquals("Lab 2", commonRoomFor(entries, "23cse211", EntryType.LAB))
        assertNull(commonRoomFor(entries, "23CSE211", EntryType.MENTORING))
        assertNull(commonRoomFor(entries, "OTHER", EntryType.CLASS))
    }

    @Test
    fun roomSuggestionsListTheMostUsedFirst() {
        val suggestions = roomSuggestions(SampleData.entriesWithRooms)
        assertEquals(listOf(c102, "Respective Cabin"), suggestions)
        assertTrue(roomSuggestions(SampleData.entries).isEmpty())
        assertEquals(1, roomSuggestions(SampleData.entriesWithRooms, limit = 1).size)
    }

    // ---- the sample timetable ------------------------------------------------------

    @Test
    fun theSampleHasTheSameClassesWithAndWithoutRooms() {
        assertEquals(SampleData.entries.size, SampleData.entriesWithRooms.size)
        assertEquals(
            SampleData.entries,
            SampleData.entriesWithRooms.map { it.copy(room = null) }
        )
    }

    @Test
    fun theSampleRoomsFollowThePublishedTimetable() {
        SampleData.entriesWithRooms.forEach { e ->
            when (e.type) {
                EntryType.CLASS -> assertEquals(c102, e.room)
                EntryType.MENTORING -> assertEquals("Respective Cabin", e.room)
                else -> assertNull(e.room)
            }
        }
        assertTrue(SampleData.entriesWithRooms.all { validatePlacement(emptyList(), AmritaSlots.default, it) == null })
    }

    // ---- blocks and the day grid -----------------------------------------------------

    @Test
    fun aBlockCarriesTheRoomOfItsClass() {
        val blocks = blocksFor(withRooms, MONDAY)
        assertEquals(c102, blocks.first { it.courseCode == "23MAT216" }.room)
        assertNull(blocks.first { it.courseCode == "Free Elective 1" }.room)
    }

    @Test
    fun backToBackClassesInTheSameRoomStillMerge() {
        // Tuesday 8, 9 and 10 are one course in one room: one block
        val block = blocksFor(withRooms, TUESDAY).filter { it.courseCode == "23LSE211" }
        assertEquals(1, block.size)
        assertEquals(c102, block.single().room)
    }

    @Test
    fun backToBackClassesInDifferentRoomsDoNotMerge() {
        val entries = listOf(
            Entry(MONDAY, 4, 1, "23CSE211", EntryType.CLASS, "C102"),
            Entry(MONDAY, 5, 1, "23CSE211", EntryType.CLASS, "C103")
        )
        val blocks = blocksFor(Timetable(AmritaSlots.default, entries), MONDAY)
        assertEquals(listOf("C102", "C103"), blocks.map { it.room })
    }

    @Test
    fun theDayGridShowsRoomsOnClassesOnly() {
        val slots = daySlotsFor(withRooms, MONDAY)
        slots.filter { it.kind == SlotKind.CLASS && it.courseCode != "Free Elective 1" }
            .forEach { assertEquals(c102, it.room) }
        slots.filter { it.kind != SlotKind.CLASS }.forEach { assertNull(it.room) }
    }

    @Test
    fun aReplacedClassKeepsTheRoomAndACancelledOneShowsNone() {
        val replaced = daySlotsFor(
            withRooms, MONDAY,
            overrides = listOf(DayOverride(monday, 4, OverrideKind.REPLACED, "23CSE999"))
        ).first { it.slotNumber == 4 }
        assertEquals("23CSE999", replaced.courseCode)
        assertEquals(c102, replaced.room)

        val cancelled = daySlotsFor(
            withRooms, MONDAY,
            overrides = listOf(DayOverride(monday, 4, OverrideKind.CANCELLED))
        ).first { it.slotNumber == 4 }
        assertEquals(SlotKind.CANCELLED, cancelled.kind)
        assertNull(cancelled.room)
    }

    // ---- words, notification and widget -------------------------------------------------

    @Test
    fun theStatusTextNamesTheRoom() {
        val now = at(monday, 11, 0)
        val text = describeStatus(computeStatus(now, withRooms, none), now)
        assertEquals("Now: 23MAT216 · $c102", text.title)
        assertEquals("Next: 23CSE213 at 11:35 AM · $c102", text.nextLine)
    }

    @Test
    fun theFirstClassNamesTheRoom() {
        val now = at(tuesday, 7, 30)
        val text = describeStatus(computeStatus(now, withRooms, none), now)
        assertEquals("First class: 23CSE211 · $c102", text.title)
    }

    @Test
    fun aClassWithoutARoomReadsAsBefore() {
        val now = at(monday, 11, 0)
        val text = describeStatus(computeStatus(now, SampleData.timetable, none), now)
        assertEquals("Now: 23MAT216", text.title)
        assertEquals("Next: 23CSE213 at 11:35 AM", text.nextLine)
    }

    @Test
    fun theNotificationShowsTheRoom() {
        val now = at(monday, 11, 0)
        val plan = planNotification(computeStatus(now, withRooms, none), now)
        val content = plan.content!!
        assertEquals("Now: 23MAT216 · $c102", content.title)
        assertTrue(content.text.contains(c102))
        assertTrue(content.bigText.contains(c102))
    }

    @Test
    fun theNotificationOnABetweenClassGapNamesTheNextRoom() {
        // 10:35 is the interval; the next class is Monday slot 4 (23MAT216 at 10:45)
        val now = at(monday, 10, 35)
        val content = planNotification(computeStatus(now, withRooms, none), now).content!!
        assertTrue(content.text.contains("23MAT216"))
        assertTrue(content.text.contains(c102))
    }

    @Test
    fun theWidgetRowCarriesTheRoom() {
        val day = buildWidgetDay(monday, at(monday, 11, 0), withRooms, none, emptyMap(), emptyMap())
        val maths = day.rows.first { it.title == "23MAT216" }
        assertEquals(c102, maths.room)
        // free slots, lunch and the break have no room
        day.rows.filter { it.kind != SlotKind.CLASS }.forEach { assertEquals("", it.room) }
        assertEquals("", day.rows.first { it.title == "Free Elective 1" }.room)
    }

    // ---- share codes ---------------------------------------------------------------------

    private val names = mapOf("23MAT216" to "Maths")

    private fun decodeLines(code: String): List<String> {
        val body = code.substringAfter('-').trimEnd('.')
        val inflater = java.util.zip.Inflater()
        inflater.setInput(java.util.Base64.getUrlDecoder().decode(body))
        val buffer = ByteArray(64 * 1024)
        val n = inflater.inflate(buffer)
        inflater.end()
        return String(buffer, 0, n, Charsets.UTF_8).split('\n')
    }

    private fun rebuild(lines: List<String>, version: Int): String {
        val deflater = java.util.zip.Deflater()
        deflater.setInput(lines.joinToString("\n").toByteArray(Charsets.UTF_8))
        deflater.finish()
        val buffer = ByteArray(64 * 1024)
        val n = deflater.deflate(buffer)
        deflater.end()
        return "AMRT$version-" + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.copyOf(n)) + "."
    }

    private fun valid(code: String): SharedTimetable {
        val result = decodeShareCode(code)
        assertTrue("expected a valid code, got $result", result is ShareCodeResult.Valid)
        return (result as ShareCodeResult.Valid).timetable
    }

    private fun isInvalid(code: String) = decodeShareCode(code) is ShareCodeResult.Invalid

    @Test
    fun roomsSurviveAShareCodeRoundTrip() {
        val code = encodeShareCode(SampleData.entriesWithRooms, names)
        assertTrue(code.startsWith("AMRT3-"))
        assertEquals(SampleData.entriesWithRooms.toSet(), valid(code).entries.toSet())
    }

    @Test
    fun aTimetableWithoutRoomsStillMakesAnOldFormatCode() {
        assertTrue(encodeShareCode(SampleData.entries, names).startsWith("AMRT1-"))
    }

    @Test
    fun roomsAndACalendarTravelTogether() {
        val days = listOf(CalendarDay(LocalDate.of(2026, 12, 30), holidayName = "Break"))
        val events = listOf(CalendarEvent(1, LocalDate.of(2026, 12, 21), EventType.TEST, "quiz"))
        val code = encodeShareCode(SampleData.entriesWithRooms, names, days, events)
        assertTrue(code.startsWith("AMRT3-"))
        val shared = valid(code)
        assertEquals(SampleData.entriesWithRooms.toSet(), shared.entries.toSet())
        assertEquals(days, shared.calendarDays)
        assertEquals(listOf("quiz"), shared.events.map { it.text })
    }

    @Test
    fun aSomeRoomsOnlyTimetableKeepsTheEmptyOnesEmpty() {
        val entries = listOf(
            Entry(MONDAY, 4, 1, "23MAT216", EntryType.CLASS, "C102"),
            Entry(MONDAY, 5, 1, "23MAT216", EntryType.CLASS)
        )
        val decoded = valid(encodeShareCode(entries, names)).entries
        assertEquals(entries.toSet(), decoded.toSet())
        assertNull(decoded.first { it.startSlot == 5 }.room)
    }

    @Test
    fun aVersionThreeCodeNeedsTheRoomField() {
        val lines = decodeLines(encodeShareCode(SampleData.entriesWithRooms, names))
        // drop the room field of the first class line
        val broken = lines.toMutableList()
        val i = broken.indexOfFirst { it.startsWith("E\t") }
        broken[i] = broken[i].substringBeforeLast('\t')
        assertTrue(isInvalid(rebuild(broken, 3)))
    }

    @Test
    fun anOldCodeMayNotCarryTheRoomField() {
        val lines = decodeLines(encodeShareCode(SampleData.entriesWithRooms, names))
        assertTrue(isInvalid(rebuild(lines, 1)))
        assertTrue(isInvalid(rebuild(lines, 2)))
    }

    @Test
    fun aTooLongRoomInACodeIsRejected() {
        val lines = decodeLines(encodeShareCode(SampleData.entriesWithRooms, names)).toMutableList()
        val i = lines.indexOfFirst { it.startsWith("E\t") }
        lines[i] = lines[i].substringBeforeLast('\t') + "\t" + "X".repeat(MAX_ROOM_LENGTH + 1)
        assertTrue(isInvalid(rebuild(lines, 3)))
        assertFalse(isInvalid(rebuild(decodeLines(encodeShareCode(SampleData.entriesWithRooms, names)), 3)))
    }
}
