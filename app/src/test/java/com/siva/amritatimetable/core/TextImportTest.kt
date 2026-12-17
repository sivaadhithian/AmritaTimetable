package com.siva.amritatimetable.core

import com.siva.amritatimetable.data.SampleData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class TextImportTest {

    private fun valid(text: String): SharedTimetable {
        val result = decodeTimetableInput(text)
        assertTrue("expected valid, got $result", result is ShareCodeResult.Valid)
        return (result as ShareCodeResult.Valid).timetable
    }

    private fun reason(text: String): String {
        val result = decodeTimetableInput(text)
        assertTrue("expected invalid, got $result", result is ShareCodeResult.Invalid)
        return (result as ShareCodeResult.Invalid).reason
    }

    /** What a well-behaved AI reply to the prompt looks like, made from the sample timetable. */
    private fun asReply(entries: List<Entry>): String = entries.joinToString("\n") { e ->
        "CLASS | ${e.dayOrder.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} | " +
            "${e.startSlot} | ${e.spanSlots} | ${e.courseCode} | ${e.type.name} | ${e.room.orEmpty()}"
    }

    @Test
    fun aCleanReplyGivesTheWholeTimetable() {
        val shared = valid(asReply(SampleData.entriesWithRooms))
        assertEquals(SampleData.entriesWithRooms.toSet(), shared.entries.toSet())
    }

    @Test
    fun aReplyInACodeFenceWithChatterIsRead() {
        val reply = "Sure! Here is the timetable:\n```\n" + asReply(SampleData.entriesWithRooms) +
            "\n```\nLet me know if anything is wrong."
        assertEquals(SampleData.entriesWithRooms.toSet(), valid(reply).entries.toSet())
    }

    @Test
    fun aMarkdownTableAndBulletsAreRead() {
        val table = """
            | Line | Day | Slot | Span | Code | Type | Room |
            |---|---|---|---|---|---|---|
            | CLASS | Monday | 4 | 1 | 23MAT216 | CLASS | AB III - C102 |
            - **CLASS** | Tuesday | 5 | 2 | 23CSE211 | Lab |
            1. CLASS | 3 | 8 | 1 | 23MAT216 | theory | C110
        """.trimIndent()
        val e = valid(table).entries
        assertEquals(3, e.size)
        assertEquals(DayOfWeek.MONDAY, e[0].dayOrder)
        assertEquals("AB III - C102", e[0].room)
        assertEquals(EntryType.LAB, e[1].type)
        assertNull(e[1].room)
        assertEquals(DayOfWeek.WEDNESDAY, e[2].dayOrder)
        assertEquals(EntryType.CLASS, e[2].type)
        assertEquals("C110", e[2].room)
    }

    @Test
    fun courseNamesAreKeptAndShortenedForUsedCodesOnly() {
        val text = """
            CLASS | Mon | 4 | 1 | 23MAT216 | CLASS | C102
            COURSE | 23MAT216 | Probability and Random Processes
            COURSE | 23cse212 | Principles of Functional Languages
            COURSE | 99XXX999 | Not In The Timetable
            CLASS | Mon | 6 | 1 | 23CSE212 | CLASS | C102
        """.trimIndent()
        val names = valid(text).courseNames
        assertEquals(mapOf("23MAT216" to "PRP", "23CSE212" to "PFL"), names)
    }

    @Test
    fun shortNames() {
        assertEquals("Maths", shortCourseName("Maths"))
        assertEquals("DAA", shortCourseName("Design and Analysis of Algorithms"))
        assertEquals("OS", shortCourseName("Operating Systems"))
        assertEquals("LSEII", shortCourseName("Life Skills for Engineers II"))
        assertEquals("COA", shortCourseName("Computer Organization and Architecture"))
        assertEquals("PRP", shortCourseName("ProbabilityandRandomProcesses"))
        assertEquals("Supercalifragil", shortCourseName("Supercalifragilistic"))
    }

    @Test
    fun badLinesAreNamedByLineNumber() {
        val text = """
            Here you go
            CLASS | Sun | 4 | 1 | 23MAT216 | CLASS | C102
            CLASS | Mon | 12 | 1 | 23MAT216 | CLASS | C102
            CLASS | Mon | 4 | 1 | 23MAT216 | THING | C102
        """.trimIndent()
        val why = reason(text)
        assertTrue(why.contains("Line 2"))
        assertTrue(why.contains("Line 3"))
        assertTrue(why.contains("Line 4"))
        assertTrue(why.contains("Mon to Fri"))
    }

    @Test
    fun overlapsAndTheLunchBreakAreRefused() {
        assertTrue(reason("CLASS | Mon | 4 | 2 | A1 | LAB |\nCLASS | Mon | 5 | 1 | B2 | CLASS |").contains("Overlaps"))
        assertTrue(reason("CLASS | Mon | 7 | 1 | A1 | CLASS |").contains("break"))
        assertTrue(reason("CLASS | Mon | 11 | 2 | A1 | LAB |").contains("past the last slot"))
    }

    @Test
    fun aShortLineGivesTheFormat() {
        assertTrue(reason("CLASS | Mon | 4").contains("expected CLASS | day"))
    }

    @Test
    fun aReplyWithNoClassesSaysSo() {
        assertTrue(reason("Sorry, I can't read that image.").contains("No classes found"))
        assertTrue(reason("").contains("No classes found"))
    }

    @Test
    fun shareCodesStillGoThroughTheCodeReader() {
        val code = encodeShareCode(SampleData.entriesWithRooms, emptyMap())
        assertEquals(SampleData.entriesWithRooms.toSet(), valid(code).entries.toSet())
        assertTrue(reason("AMRT1-notacode").isNotEmpty())
    }

    @Test
    fun thePromptHasTheSlotsTheFormatAndTheRules() {
        val prompt = aiImportPrompt()
        assertTrue(prompt.contains("Slot 4: 10:45 AM - 11:35 AM"))
        assertTrue(prompt.contains("Slot 7: 1:15 PM - 2:05 PM (lunch break"))
        assertTrue(prompt.contains("CLASS | day | first slot | number of slots | course code | type | room"))
        assertTrue(prompt.contains("COURSE | course code"))
        // the example in the prompt is itself valid
        val example = prompt.substringAfter("Example:\n")
        assertEquals(2, valid(example).entries.size)
    }
}
