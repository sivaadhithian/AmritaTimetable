package com.siva.amritatimetable.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class TimetableDao {
    @Query("SELECT * FROM entries ORDER BY id")
    abstract fun observeEntries(): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries ORDER BY id")
    abstract suspend fun getEntries(): List<EntryEntity>

    @Insert
    abstract suspend fun insertEntry(entry: EntryEntity): Long

    @Insert
    abstract suspend fun insertEntries(entries: List<EntryEntity>)

    @Update
    abstract suspend fun updateEntry(entry: EntryEntity)

    @Delete
    abstract suspend fun deleteEntry(entry: EntryEntity)

    @Query("DELETE FROM entries")
    abstract suspend fun clearEntries()

    /** Replaces the whole timetable in one step (used when importing a share code). */
    @Transaction
    open suspend fun replaceAll(entries: List<EntryEntity>) {
        clearEntries()
        insertEntries(entries)
    }
}

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses ORDER BY code")
    fun observeAll(): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses ORDER BY code")
    suspend fun getAll(): List<CourseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(course: CourseEntity)

    @Query("DELETE FROM courses WHERE code = :code")
    suspend fun delete(code: String)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY id")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY id")
    suspend fun getAll(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getById(id: Long): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE courseCode = :code ORDER BY id")
    suspend fun forCourse(code: String): List<ReminderEntity>

    @Insert
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Delete
    suspend fun delete(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM reminders WHERE courseCode = :code")
    suspend fun deleteForCourse(code: String)
}

@Dao
abstract class CalendarDao {
    @Query("SELECT * FROM calendar_days ORDER BY date")
    abstract fun observeAll(): Flow<List<CalendarDayEntity>>

    @Query("SELECT * FROM calendar_days ORDER BY date")
    abstract suspend fun getAll(): List<CalendarDayEntity>

    @Query("SELECT * FROM calendar_days WHERE date = :date")
    abstract suspend fun get(date: String): CalendarDayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(day: CalendarDayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertAll(days: List<CalendarDayEntity>)

    @Query("DELETE FROM calendar_days WHERE date = :date")
    abstract suspend fun delete(date: String)

    @Query("DELETE FROM calendar_days")
    abstract suspend fun clear()

    /** Replaces every saved calendar day in one step (used when importing the calendar PDF). */
    @Transaction
    open suspend fun replaceAll(days: List<CalendarDayEntity>) {
        clear()
        upsertAll(days)
    }
}

@Dao
interface CalendarEventDao {
    @Query("SELECT * FROM calendar_events ORDER BY date, id")
    fun observeAll(): Flow<List<CalendarEventEntity>>

    @Query("SELECT * FROM calendar_events ORDER BY date, id")
    suspend fun getAll(): List<CalendarEventEntity>

    @Insert
    suspend fun insert(event: CalendarEventEntity): Long

    @Insert
    suspend fun insertAll(events: List<CalendarEventEntity>)

    @Query("DELETE FROM calendar_events WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Only the student's own events can be changed; the ones from the academic calendar cannot. */
    @Query("UPDATE calendar_events SET type = :typeId, text = :text, startTime = :startTime WHERE id = :id AND source = 'USER'")
    suspend fun updateUserEvent(id: Long, typeId: String, text: String, startTime: String?)

    @Query("DELETE FROM calendar_events WHERE source = 'IMPORTED'")
    suspend fun deleteImported()

    @Query("SELECT * FROM calendar_events WHERE id = :id")
    suspend fun getById(id: Long): CalendarEventEntity?

    /** When a type is deleted, its events stay and become notes. */
    @Query("UPDATE calendar_events SET type = 'NOTE' WHERE type = :typeId")
    suspend fun moveToNote(typeId: String)
}

@Dao
interface EventTypeDao {
    @Query("SELECT * FROM event_types ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<EventTypeEntity>>

    @Query("SELECT * FROM event_types ORDER BY sortOrder, name")
    suspend fun getAll(): List<EventTypeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(type: EventTypeEntity)

    @Query("DELETE FROM event_types WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface DayOverrideDao {
    @Query("SELECT * FROM day_overrides ORDER BY date, startSlot")
    fun observeAll(): Flow<List<DayOverrideEntity>>

    @Query("SELECT * FROM day_overrides ORDER BY date, startSlot")
    suspend fun getAll(): List<DayOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(override: DayOverrideEntity)

    @Query("DELETE FROM day_overrides WHERE date = :date AND startSlot = :startSlot")
    suspend fun delete(date: String, startSlot: Int)

    /** ISO dates sort like text, so this removes every date before `date`. */
    @Query("DELETE FROM day_overrides WHERE date < :date")
    suspend fun deleteBefore(date: String)
}

@Dao
interface DismissedEventDao {
    @Query("SELECT `key` FROM dismissed_events")
    suspend fun getAll(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: DismissedEventEntity)

    @Query("DELETE FROM dismissed_events")
    suspend fun clear()
}
