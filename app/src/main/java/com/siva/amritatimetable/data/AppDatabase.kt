package com.siva.amritatimetable.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        EntryEntity::class,
        CourseEntity::class,
        ReminderEntity::class,
        CalendarDayEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun timetableDao(): TimetableDao
    abstract fun courseDao(): CourseDao
    abstract fun reminderDao(): ReminderDao
    abstract fun calendarDao(): CalendarDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /** One shared database for the whole app. */
        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "amrita_timetable.db"
                ).build().also { instance = it }
            }
    }
}
