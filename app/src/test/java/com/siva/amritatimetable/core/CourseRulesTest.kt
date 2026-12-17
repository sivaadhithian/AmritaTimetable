package com.siva.amritatimetable.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.LocalDate

class CourseRulesTest {

    private val existing = listOf("23CSE211", "23MAT216")

    // ---- courses ---------------------------------------------------------------

    @Test
    fun aGoodCourseIsAccepted() {
        assertNull(validateCourse("23CSE212", "Algorithms", existing))
    }

    @Test
    fun aNameOfExactlyFifteenCharactersIsAccepted() {
        val name = "Free Elective 1"
        assertEquals(15, name.length)
        assertNull(validateCourse("FE1", name, existing))
    }

    @Test
    fun aNameOfSixteenCharactersIsRejected() {
        val message = validateCourse("23CSE212", "A".repeat(16), existing)
        assertNotNull(message)
        assertTrue(message!!.contains("15"))
    }

    @Test
    fun blankCodeOrNameIsRejected() {
        assertEquals("Enter a course code", validateCourse("  ", "Maths", existing))
        assertEquals("Enter a course name", validateCourse("23CSE212", "   ", existing))
    }

    @Test
    fun aVeryLongCodeIsRejected() {
        assertNotNull(validateCourse("X".repeat(21), "Maths", existing))
        assertNull(validateCourse("X".repeat(20), "Maths", existing))
    }

    @Test
    fun aDuplicateCodeIsRejectedEvenInADifferentCase() {
        assertEquals("That course code already exists", validateCourse("23CSE211", "OS", existing))
        assertEquals("That course code already exists", validateCourse("23cse211", "OS", existing))
    }

    @Test
    fun aCourseMayKeepItsOwnCodeWhenEdited() {
        assertNull(validateCourse("23CSE211", "Operating Sys", existing, editingCode = "23CSE211"))
    }

    @Test
    fun lettersAroundTheTextAreIgnoredWhenCounting() {
        assertNull(validateCourse("  23CSE212 ", "  Algorithms  ", existing))
    }

    // ---- reminders -------------------------------------------------------------

    @Test
    fun aGoodReminderIsAccepted() {
        assertNull(validateReminder("bring cw note", emptyList()))
        assertNull(validateReminder("bring cw note", listOf("submit record")))
    }

    @Test
    fun aReminderOfTwentyCharactersIsAcceptedAndTwentyOneIsRejected() {
        assertNull(validateReminder("a".repeat(20), emptyList()))
        val message = validateReminder("a".repeat(21), emptyList())
        assertNotNull(message)
        assertTrue(message!!.contains("20"))
    }

    @Test
    fun aThirdReminderIsRejected() {
        val message = validateReminder("third one", listOf("first", "second"))
        assertNotNull(message)
        assertTrue(message!!.contains("Remove one first"))
    }

    @Test
    fun aBlankReminderIsRejected() {
        assertEquals("Enter a reminder", validateReminder("   ", emptyList()))
    }

    @Test
    fun aDuplicateReminderIsRejected() {
        assertEquals("That reminder already exists", validateReminder("Bring CW note", listOf("bring cw note")))
    }

    // ---- until which date a reminder repeats -----------------------------------

    private val added = LocalDate.of(2026, 12, 14)

    private fun reminder(lastDay: LocalDate?, text: String = "bring cw note", code: String = "23CSE211") =
        ReminderItem(1, code, text, added, lastDay)

    @Test
    fun aReminderShowsFromTheDayItWasAddedThroughItsLastDay() {
        val r = reminder(added.plusDays(2))
        assertTrue(r.isActiveOn(added))
        assertTrue(r.isActiveOn(added.plusDays(2)))
        assertFalse(r.isActiveOn(added.plusDays(3)))
    }

    @Test
    fun aReminderWhoseLastDayIsTheDayItWasAddedShowsOnlyThatDay() {
        val r = reminder(added)
        assertTrue(r.isActiveOn(added))
        assertFalse(r.isActiveOn(added.plusDays(1)))
    }

    @Test
    fun anAlwaysReminderNeverEnds() {
        val r = reminder(null)
        assertTrue(r.isActiveOn(added))
        assertTrue(r.isActiveOn(added.plusYears(3)))
    }

    @Test
    fun aReminderWithALastDayDoesNotShowBeforeTheDayItWasAdded() {
        assertFalse(reminder(added.plusDays(3)).isActiveOn(added.minusDays(1)))
    }

    @Test
    fun theLastDayMustBeTodayOrLater() {
        assertNull(validateReminderEnd(null, added))
        assertNull(validateReminderEnd(added, added))
        assertNull(validateReminderEnd(added.plusDays(5), added))
        assertEquals("Pick today or a later date", validateReminderEnd(added.minusDays(1), added))
    }

    @Test
    fun remindersOnKeepsOnlyTheOnesRunningOnThatDate() {
        val items = mapOf(
            "23CSE211" to listOf(reminder(added, "today only"), reminder(null, "always")),
            "23MAT216" to listOf(reminder(added, "gone tomorrow", "23MAT216"))
        )
        assertEquals(
            mapOf("23CSE211" to listOf("today only", "always"), "23MAT216" to listOf("gone tomorrow")),
            remindersOn(added, items)
        )
        assertEquals(mapOf("23CSE211" to listOf("always")), remindersOn(added.plusDays(1), items))
    }

    // ---- helpers ---------------------------------------------------------------

    @Test
    fun codesWithoutNamesListsOnlyUsedCodesThatHaveNoName() {
        val entries = listOf(
            Entry(MONDAY, 1, 1, "23CSE212"),
            Entry(MONDAY, 2, 1, "23CSE211"),
            Entry(MONDAY, 3, 1, "23CSE212")
        )
        val names = mapOf("23CSE211" to "OS", "UNUSED" to "Not in timetable")
        assertEquals(listOf("23CSE212"), codesWithoutNames(entries, names))
    }

    @Test
    fun aBlankNameCountsAsMissing() {
        val entries = listOf(Entry(MONDAY, 1, 1, "23CSE212"))
        assertEquals(listOf("23CSE212"), codesWithoutNames(entries, mapOf("23CSE212" to "  ")))
    }

    @Test
    fun courseInUseDetectsTimetableSlots() {
        val entries = listOf(Entry(MONDAY, 1, 1, "23CSE212"))
        assertTrue(courseInUse("23CSE212", entries))
        assertFalse(courseInUse("23CSE211", entries))
    }
}
