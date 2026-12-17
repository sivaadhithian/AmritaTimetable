package com.siva.amritatimetable.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.siva.amritatimetable.core.AmritaSlots
import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.CalendarEvent
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.EntryType
import com.siva.amritatimetable.core.EventSource
import com.siva.amritatimetable.core.EventType
import com.siva.amritatimetable.core.Phase
import com.siva.amritatimetable.core.Timetable
import com.siva.amritatimetable.core.computeStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Runs on a phone or emulator, using a throw-away in-memory database. */
@RunWith(AndroidJUnit4::class)
class DatabaseTest {

    private lateinit var db: AppDatabase

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }

    @After
    fun closeDatabase() {
        db.close()
    }

    @Test
    fun entriesComeBackExactlyAsSaved() {
        runBlocking {
            val entries = listOf(
                Entry(DayOfWeek.MONDAY, 4, 1, "23MAT216", EntryType.CLASS),
                Entry(DayOfWeek.TUESDAY, 5, 2, "23CSE211", EntryType.LAB)
            )
            db.timetableDao().replaceAll(entries.map { it.toEntity() })

            val loaded = db.timetableDao().getEntries().toCoreEntries()
            assertEquals(entries, loaded)
        }
    }

    @Test
    fun replaceAllRemovesTheOldTimetable() {
        runBlocking {
            val dao = db.timetableDao()
            dao.replaceAll(listOf(Entry(DayOfWeek.MONDAY, 1, 1, "OLD").toEntity()))
            dao.replaceAll(listOf(Entry(DayOfWeek.FRIDAY, 2, 1, "NEW").toEntity()))

            val loaded = dao.getEntries().toCoreEntries()
            assertEquals(1, loaded.size)
            assertEquals("NEW", loaded[0].courseCode)
        }
    }

    @Test
    fun editingAndDeletingAnEntryWorks() {
        runBlocking {
            val dao = db.timetableDao()
            val id = dao.insertEntry(Entry(DayOfWeek.MONDAY, 3, 1, "23CSE212").toEntity())
            val saved = dao.getEntries().first { it.id == id }

            dao.updateEntry(saved.copy(courseCode = "23CSE213"))
            assertEquals("23CSE213", dao.getEntries().first { it.id == id }.courseCode)

            dao.deleteEntry(saved)
            assertEquals(0, dao.getEntries().size)
        }
    }

    @Test
    fun courseNameIsReplacedWhenSavedAgain() {
        runBlocking {
            val dao = db.courseDao()
            dao.upsert(CourseEntity("23CSE211", "Old name"))
            dao.upsert(CourseEntity("23CSE211", "Operating Systems"))

            val all = dao.getAll()
            assertEquals(1, all.size)
            assertEquals("Operating Systems", all[0].displayName)
        }
    }

    @Test
    fun remindersAreFoundByCourseCode() {
        runBlocking {
            val dao = db.reminderDao()
            dao.insert(ReminderEntity(courseCode = "23CSE211", text = "Bring record book"))
            dao.insert(ReminderEntity(courseCode = "23CSE211", text = "Submit assignment"))
            dao.insert(ReminderEntity(courseCode = "23MAT216", text = "Tutorial sheet"))

            val forOs = dao.forCourse("23CSE211")
            assertEquals(listOf("Bring record book", "Submit assignment"), forOs.map { it.text })
            assertEquals(0, dao.forCourse("NO-SUCH-COURSE").size)
        }
    }

    @Test
    fun calendarDaysCanBeSavedChangedAndRemoved() {
        runBlocking {
            val dao = db.calendarDao()
            val saturday = LocalDate.of(2026, 12, 12)

            dao.upsert(CalendarDay(saturday, dayOrder = DayOfWeek.MONDAY).toEntity())
            assertEquals(1, dao.get("2026-12-12")!!.dayOrder)

            dao.upsert(CalendarDay(saturday, holidayName = "Cancelled").toEntity())
            assertEquals("Cancelled", dao.get("2026-12-12")!!.holidayName)
            assertEquals(1, dao.getAll().size)

            dao.delete("2026-12-12")
            assertNull(dao.get("2026-12-12"))
        }
    }

    @Test
    fun savedDataDrivesTheScheduleLogic() {
        runBlocking {
            val saturday = LocalDate.of(2026, 12, 12)
            db.timetableDao().replaceAll(
                listOf(Entry(DayOfWeek.MONDAY, 4, 1, "23MAT216").toEntity())
            )
            db.calendarDao().upsert(CalendarDay(saturday, dayOrder = DayOfWeek.MONDAY).toEntity())

            val timetable = Timetable(
                AmritaSlots.default,
                db.timetableDao().getEntries().toCoreEntries()
            )
            val calendar = db.calendarDao().getAll().toCalendarMap()
            val now = LocalDateTime.of(saturday, LocalTime.of(11, 0))

            val status = computeStatus(now, timetable, calendar)
            assertEquals(Phase.IN_CLASS, status.phase)
            assertEquals("23MAT216", status.current!!.courseCode)
        }
    }

    @Test
    fun eventsCanBeAddedListedAndRemoved() {
        runBlocking {
            val dao = db.calendarEventDao()
            val day = LocalDate.of(2026, 12, 14)
            val id = dao.insert(
                CalendarEvent(0, day, EventType.SUBMISSION, "DBMS record", EventSource.USER).toEntity()
            )
            dao.insert(CalendarEvent(0, day, EventType.TEST, "Maths", EventSource.USER).toEntity())

            val all = dao.getAll().toCoreEvents()
            assertEquals(2, all.size)
            assertEquals(setOf("DBMS record", "Maths"), all.map { it.text }.toSet())

            dao.deleteById(id)
            assertEquals(listOf("Maths"), dao.getAll().toCoreEvents().map { it.text })
        }
    }

    @Test
    fun deletingImportedEventsKeepsTheStudentsOwn() {
        runBlocking {
            val dao = db.calendarEventDao()
            val day = LocalDate.of(2026, 10, 29)
            dao.insertAll(
                listOf(
                    CalendarEvent(0, day, EventType.NOTE, "from the PDF", EventSource.IMPORTED).toEntity(),
                    CalendarEvent(0, day, EventType.TEST, "my own test", EventSource.USER).toEntity()
                )
            )
            dao.deleteImported()
            assertEquals(listOf("my own test"), dao.getAll().toCoreEvents().map { it.text })
        }
    }

    @Test
    fun replacingTheCalendarRemovesOldDays() {
        runBlocking {
            val dao = db.calendarDao()
            dao.upsert(CalendarDay(LocalDate.of(2026, 12, 12), dayOrder = DayOfWeek.MONDAY).toEntity())
            dao.replaceAll(
                listOf(CalendarDay(LocalDate.of(2026, 12, 25), holidayName = "Christmas").toEntity())
            )
            val all = dao.getAll().toCalendarMap()
            assertEquals(setOf(LocalDate.of(2026, 12, 25)), all.keys)
        }
    }
}
