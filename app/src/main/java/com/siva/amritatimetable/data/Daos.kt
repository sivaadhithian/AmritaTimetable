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

    @Query("SELECT * FROM reminders WHERE courseCode = :code ORDER BY id")
    suspend fun forCourse(code: String): List<ReminderEntity>

    @Insert
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Delete
    suspend fun delete(reminder: ReminderEntity)
}

@Dao
interface CalendarDao {
    @Query("SELECT * FROM calendar_days ORDER BY date")
    fun observeAll(): Flow<List<CalendarDayEntity>>

    @Query("SELECT * FROM calendar_days ORDER BY date")
    suspend fun getAll(): List<CalendarDayEntity>

    @Query("SELECT * FROM calendar_days WHERE date = :date")
    suspend fun get(date: String): CalendarDayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(day: CalendarDayEntity)

    @Query("DELETE FROM calendar_days WHERE date = :date")
    suspend fun delete(date: String)
}
