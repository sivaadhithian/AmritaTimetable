package com.siva.amritatimetable.notify

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.siva.amritatimetable.MainActivity
import com.siva.amritatimetable.core.CalendarEvent
import com.siva.amritatimetable.core.EventSource
import com.siva.amritatimetable.data.AppDatabase
import com.siva.amritatimetable.data.toCoreEvents
import com.siva.amritatimetable.data.toTypeMap
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** When the evening reminder is sent: the day before the event, at 5 PM. */
val EVENT_REMINDER_TIME: LocalTime = LocalTime.of(17, 0)

/** A reminder that was missed is still sent when the phone is back before this time (10 PM). */
val EVENT_REMINDER_LATEST: LocalTime = LocalTime.of(22, 0)

/**
 * When the alarm should go off. Normally that is the next 5 PM. If it is already past 5 PM (but
 * before 10 PM) and today's reminder was not handled yet, it is sent right away, so a delayed alarm,
 * a phone that was switched off, or an app restart at 5:03 PM never loses it.
 */
fun eventReminderAlarmTime(now: LocalDateTime, lastHandled: LocalDate?): LocalDateTime {
    val time = now.toLocalTime()
    val missed = !time.isBefore(EVENT_REMINDER_TIME) && time.isBefore(EVENT_REMINDER_LATEST) &&
        lastHandled != now.toLocalDate()
    return if (missed) now.plusSeconds(5) else nextEventReminderTime(now)
}

/** The moment of the next 5 PM that is still in the future. */
fun nextEventReminderTime(now: LocalDateTime): LocalDateTime {
    val today = now.toLocalDate().atTime(EVENT_REMINDER_TIME)
    return if (today.isAfter(now)) today else today.plusDays(1)
}

/** Only events the student typed in themselves, never holidays or calendar entries. */
fun eventsForReminder(events: List<CalendarEvent>, date: LocalDate): List<CalendarEvent> =
    events.filter { it.date == date && it.source == EventSource.USER }

/** One line per event, like "Test: DSA unit 3". */
fun eventReminderLine(event: CalendarEvent): String =
    "${event.type.name}: ${event.text}" + (event.time?.let { " · ${com.siva.amritatimetable.core.formatTime(it)}" } ?: "")

/**
 * A separate notification, sent at 5 PM the day before one of the student's own events:
 * "Tomorrow: Test: DSA unit 3". It has its own channel, so it can be silenced on its own.
 */
object EventReminderNotifier {
    private const val CHANNEL_ID = "event_reminder"
    private const val NOTIFICATION_ID = 1002
    private const val ALARM_REQUEST_CODE = 2002
    const val ACTION_EVENT_REMINDER = "com.siva.amritatimetable.ACTION_EVENT_REMINDER"

    /** Sets (or sets again) the alarm for the next 5 PM. Safe to call as often as needed. */
    fun schedule(context: Context) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(AlarmManager::class.java)
        val pending = alarmIntent(app)
        if (!NotificationSettings.isEventReminderEnabled(app)) {
            alarmManager.cancel(pending)
            return
        }
        val at = eventReminderAlarmTime(LocalDateTime.now(), NotificationSettings.lastEventReminderDate(app))
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        try {
            if (ScheduleNotifier.canScheduleExactAlarms(app)) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
            }
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
        }
    }

    /** Called by the alarm: posts tomorrow's reminder (if any) and sets the alarm for the next day. */
    suspend fun onAlarm(context: Context) {
        val app = context.applicationContext
        try {
            if (NotificationSettings.isEventReminderEnabled(app)) {
                val db = AppDatabase.get(app)
                val types = db.eventTypeDao().getAll().toTypeMap()
                val tomorrow = LocalDate.now().plusDays(1)
                val events = eventsForReminder(db.calendarEventDao().getAll().toCoreEvents(types), tomorrow)
                if (events.isNotEmpty() && ScheduleNotifier.canPostNotifications(app)) show(app, events)
            }
        } finally {
            NotificationSettings.setLastEventReminderDate(app, LocalDate.now())
            schedule(app)
        }
    }

    @SuppressLint("MissingPermission")
    private fun show(context: Context, events: List<CalendarEvent>) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Event reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "The evening before a test, submission or other event you added"
            }
        )

        val openApp = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val lines = events.map { eventReminderLine(it) }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentTitle("Tomorrow")
            .setContentText(lines.first())
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp)
        if (lines.size > 1) {
            builder.setContentText("${lines.size} events")
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
        }
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
    }

    private fun alarmIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            Intent(context, EventReminderReceiver::class.java).setAction(ACTION_EVENT_REMINDER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
}
