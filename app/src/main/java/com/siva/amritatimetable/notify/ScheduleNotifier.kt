package com.siva.amritatimetable.notify

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.siva.amritatimetable.MainActivity
import com.siva.amritatimetable.core.AmritaSlots
import com.siva.amritatimetable.core.NotificationContent
import com.siva.amritatimetable.core.Timetable
import com.siva.amritatimetable.core.computeStatus
import com.siva.amritatimetable.core.nextEventTick
import com.siva.amritatimetable.core.planNotification
import com.siva.amritatimetable.data.AppDatabase
import com.siva.amritatimetable.data.toCalendarMap
import com.siva.amritatimetable.data.toCore
import com.siva.amritatimetable.data.toCoreEntries
import com.siva.amritatimetable.data.toCoreEvents
import com.siva.amritatimetable.widget.TimetableWidget
import java.time.LocalDateTime
import java.time.ZoneId

/** The notification switches the person can change in the app's Settings. */
object NotificationSettings {
    private const val PREFS = "settings"
    private const val KEY_ENABLED = "status_notification_enabled"
    private const val KEY_COUNTDOWN = "status_notification_countdown"
    private const val KEY_VENUE = "status_notification_venue"
    private const val KEY_EVENT_REMINDER = "event_reminder_enabled"
    private const val KEY_EVENT_REMINDER_LAST = "event_reminder_last_date"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Show the class status notification at all. */
    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    /** Show the live "time remaining" countdown inside the notification. */
    fun isCountdownEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_COUNTDOWN, true)

    fun setCountdownEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_COUNTDOWN, enabled).apply()
    }

    /** Name the classroom of the class in the notification. */
    fun isVenueEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_VENUE, true)

    fun setVenueEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_VENUE, enabled).apply()
    }

    /** The "Tomorrow: ..." notification the evening before an event the student added. */
    fun isEventReminderEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_EVENT_REMINDER, true)

    fun setEventReminderEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_EVENT_REMINDER, enabled).apply()
    }

    /** The last date the evening reminder was handled, so a late or missed one is not sent twice or lost. */
    fun lastEventReminderDate(context: Context): java.time.LocalDate? =
        prefs(context).getString(KEY_EVENT_REMINDER_LAST, null)
            ?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }

    fun setLastEventReminderDate(context: Context, date: java.time.LocalDate) {
        prefs(context).edit().putString(KEY_EVENT_REMINDER_LAST, date.toString()).apply()
    }
}

/**
 * Looks at the saved timetable and calendar, shows or hides the "now and next" notification,
 * and sets an alarm for the next moment it needs to change.
 * Call refresh() whenever something might have changed.
 */
object ScheduleNotifier {
    private const val CHANNEL_ID = "class_status_v2"
    private const val OLD_CHANNEL_ID = "class_status"
    private const val NOTIFICATION_ID = 1001
    private const val ALARM_REQUEST_CODE = 2001
    const val ACTION_TICK = "com.siva.amritatimetable.ACTION_TICK"

    fun canPostNotifications(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        return alarmManager.canScheduleExactAlarms()
    }

    suspend fun refresh(context: Context) {
        val app = context.applicationContext

        val db = AppDatabase.get(app)
        val timetable = Timetable(AmritaSlots.default, db.timetableDao().getEntries().toCoreEntries())
        val calendar = db.calendarDao().getAll().toCalendarMap()
        val names = db.courseDao().getAll().associate { it.code to it.displayName }
        val overrides = db.dayOverrideDao().getAll().mapNotNull { it.toCore() }

        val now = LocalDateTime.now()
        val status = computeStatus(now, timetable, calendar, overrides)
        val plan = planNotification(
            status,
            now,
            names,
            showCountdown = NotificationSettings.isCountdownEnabled(app),
            showRoom = NotificationSettings.isVenueEnabled(app)
        )

        val content = if (NotificationSettings.isEnabled(app)) plan.content else null
        if (content != null && canPostNotifications(app)) {
            show(app, content)
        } else {
            NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID)
        }

        // The home-screen widget shows the same schedule, so refresh it at the same moments.
        TimetableWidget().refreshAll(app)

        // Wake up at the next notification change OR the next class start/end, whichever is first,
        // so the widget's highlighted class stays right even when the notification is switched off.
        // Also every few minutes around a timed event of today, so its "time left" in the widget stays right.
        val events = db.calendarEventDao().getAll().toCoreEvents()
        scheduleAlarm(app, listOfNotNull(plan.nextWake, status.nextChange, nextEventTick(now, events)).min())
    }

    @SuppressLint("MissingPermission")
    private fun show(context: Context, content: NotificationContent) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // The first version of this channel hid its content on the lock screen. A channel's
        // lock-screen setting cannot be changed once created, so it was replaced by a new one.
        manager.deleteNotificationChannel(OLD_CHANNEL_ID)
        val channel = NotificationChannel(CHANNEL_ID, "Class status", NotificationManager.IMPORTANCE_LOW)
        channel.description = "Shows your current class with a countdown and the next class"
        channel.setShowBadge(false)
        channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        manager.createNotificationChannel(channel)

        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.bigText))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openApp)

        val countdownTo = content.countdownTo
        if (countdownTo != null) {
            val millis = countdownTo.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            builder.setShowWhen(true)
                .setWhen(millis)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            builder.setShowWhen(false)
        }

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
    }

    private fun alarmIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            Intent(context, ScheduleReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun scheduleAlarm(context: Context, at: LocalDateTime) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pending = alarmIntent(context)
        try {
            if (canScheduleExactAlarms(context)) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
            }
        } catch (e: SecurityException) {
            // The exact-alarm permission was taken away a moment ago: use an approximate alarm.
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
        }
    }
}
