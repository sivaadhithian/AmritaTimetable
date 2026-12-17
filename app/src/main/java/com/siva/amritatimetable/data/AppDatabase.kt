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
        EventTypeEntity::class,
        DayOverrideEntity::class,
        DismissedEventEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun timetableDao(): TimetableDao
    abstract fun courseDao(): CourseDao
    abstract fun reminderDao(): ReminderDao
    abstract fun calendarDao(): CalendarDao
    abstract fun calendarEventDao(): CalendarEventDao
    abstract fun eventTypeDao(): EventTypeDao
    abstract fun dayOverrideDao(): DayOverrideDao
    abstract fun dismissedEventDao(): DismissedEventDao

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

        /**
         * Version 3 -> 4: a reminder now knows when it was added and for how many days it repeats.
         * Reminders saved before keep showing always (repeatDays = NULL), as they did before.
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reminders_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`courseCode` TEXT NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`createdOn` TEXT NOT NULL, " +
                        "`repeatDays` INTEGER)"
                )
                db.execSQL(
                    "INSERT INTO reminders_new (id, courseCode, text, createdOn, repeatDays) " +
                        "SELECT id, courseCode, text, '2000-01-01', NULL FROM reminders"
                )
                db.execSQL("DROP TABLE reminders")
                db.execSQL("ALTER TABLE reminders_new RENAME TO reminders")
            }
        }

        /**
         * Version 4 -> 5: a reminder now stores the date it ends (lastDay) instead of a number of
         * days. A reminder that lasted N days from its day of adding ends on that date + N - 1.
         */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reminders_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`courseCode` TEXT NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`createdOn` TEXT NOT NULL, " +
                        "`lastDay` TEXT)"
                )
                db.execSQL(
                    "INSERT INTO reminders_new (id, courseCode, text, createdOn, lastDay) " +
                        "SELECT id, courseCode, text, createdOn, " +
                        "CASE WHEN repeatDays IS NULL THEN NULL " +
                        "ELSE date(createdOn, '+' || (repeatDays - 1) || ' days') END " +
                        "FROM reminders"
                )
                db.execSQL("DROP TABLE reminders")
                db.execSQL("ALTER TABLE reminders_new RENAME TO reminders")
            }
        }

        /** Version 5 -> 6: adds the table for a class changed on one date only. */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `day_overrides` (" +
                        "`date` TEXT NOT NULL, " +
                        "`startSlot` INTEGER NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`courseCode` TEXT, " +
                        "PRIMARY KEY(`date`, `startSlot`))"
                )
            }
        }

        /** Version 6 -> 7: a timetable class can have a classroom. Existing classes simply have none. */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN room TEXT")
            }
        }

        /** Version 7 -> 8: an event can have a time of day. Existing events simply have none. */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE calendar_events ADD COLUMN startTime TEXT")
            }
        }

        /** Version 8 -> 9: remembers built-in calendar events the student removed or changed. */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `dismissed_events` (`key` TEXT NOT NULL, PRIMARY KEY(`key`))")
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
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
