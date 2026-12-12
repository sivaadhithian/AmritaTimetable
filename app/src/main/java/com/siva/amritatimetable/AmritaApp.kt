package com.siva.amritatimetable

import android.app.Application
import com.siva.amritatimetable.core.AcademicCalendar
import com.siva.amritatimetable.data.AppDatabase
import com.siva.amritatimetable.data.TimetableRepository
import com.siva.amritatimetable.notify.ScheduleNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Lives as long as the app process. Whenever the timetable, calendar, course names or reminders
 * change (and once at start-up), the notification and its alarm are refreshed.
 */
class AmritaApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        val repo = TimetableRepository(AppDatabase.get(this))

        // Load the built-in academic calendar once (and again whenever a new copy ships).
        appScope.launch {
            val prefs = getSharedPreferences("settings", MODE_PRIVATE)
            if (prefs.getInt(KEY_CALENDAR_VERSION, 0) < AcademicCalendar.VERSION) {
                repo.loadAcademicCalendar()
                prefs.edit().putInt(KEY_CALENDAR_VERSION, AcademicCalendar.VERSION).apply()
            }
        }

        appScope.launch {
            combine(
                repo.observeTimetable(),
                repo.observeCalendar(),
                repo.observeCourseNames(),
                repo.observeReminders()
            ) { _, _, _, _ -> }
                .collect { ScheduleNotifier.refresh(this@AmritaApp) }
        }
    }

    private companion object {
        const val KEY_CALENDAR_VERSION = "academic_calendar_version"
    }
}