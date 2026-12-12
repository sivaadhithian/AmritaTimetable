package com.siva.amritatimetable.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.siva.amritatimetable.core.EventType

@Database(
    entities = [
        EntryEntity::class,
        CourseEntity::class,
        ReminderEntity::class,
        CalendarDayEntity::class,
        CalendarEventEntity::class,
        EventTypeEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun timetableDao(): TimetableDao
    abstract fun courseDao(): CourseDao
    abstract fun reminderDao(): ReminderDao
    abstract fun calendarDao(): CalendarDao
    abstract fun calendarEventDao(): CalendarEventDao
    abstract fun eventTypeDao(): EventTypeDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /** Version 1 -> 2: adds the events table, and turns each old single note into a Note event. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `calendar_events` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`date` TEXT NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`source` TEXT NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO calendar_events (date, type, text, source) " +
                        "SELECT date, 'NOTE', importantNote, 'USER' FROM calendar_days " +
                        "WHERE importantNote IS NOT NULL AND TRIM(importantNote) <> ''"
                )
                db.execSQL("UPDATE calendar_days SET importantNote = NULL")
            }
        }

        /** The four built-in event types. Safe to run twice. */
        private fun seedEventTypes(db: SupportSQLiteDatabase) {
            EventType.defaults.forEach { type ->
                db.execSQL(
                    "INSERT OR IGNORE INTO event_types (id, name, colorArgb, sortOrder) VALUES (?, ?, ?, ?)",
                    arrayOf<Any?>(type.id, type.name, type.colorArgb, type.sortOrder)
                )
            }
        }

        /**
         * Version 2 -> 3: event types become a table the student can add to. Saved events keep their
         * old type text (TEST, SUBMISSION, LAB_EVALUATION, NOTE), which are the ids of the built-in types.
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `event_types` (" +
                        "`id` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`colorArgb` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                seedEventTypes(db)
            }
        }

        /** One shared database for the whole app. */
        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "amrita_timetable.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .addCallback(object : RoomDatabase.Callback() {
                        // A brand-new database starts with the built-in types.
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            seedEventTypes(db)
                        }
                    })
                    .build()
                    .also { instance = it }
            }
    }
}
