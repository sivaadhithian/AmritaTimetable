package com.siva.amritatimetable.core

import java.time.LocalDateTime
import java.time.LocalTime

/** The notification appears from this time on class days (earlier only if class starts earlier). */
val NOTIFICATION_START: LocalTime = LocalTime.of(8, 0)

/**
 * What the "now and next" notification should say.
 * countdownTo: when set, the notification shows a countdown that Android ticks by itself.
 * (So the text must NOT contain "35 min left" - it would go out of date.)
 */
data class NotificationContent(
    val title: String,
    val text: String,
    val bigText: String,
    val countdownTo: LocalDateTime?
)

/**
 * content = null means "show no notification right now".
 * nextWake = when the app must look at the schedule again (it sets an alarm for this moment).
 */
data class NotificationPlan(
    val content: NotificationContent?,
    val nextWake: LocalDateTime
)

/**
 * Decides what to show and when to wake up next.
 * The notification is shown on class days only: from `startTime` (8:00 AM) until the last class
 * ends. After that it is hidden, and it comes back at `startTime` on the next class day. The
 * schedule is also checked at least once a day, so edits and calendar changes are never missed.
 * showCountdown = false removes the live countdown; the notification then shows times only.
 */
fun planNotification(
    status: ScheduleStatus,
    now: LocalDateTime,
    courseNames: Map<String, String> = emptyMap(),
    reminders: Map<String, List<String>> = emptyMap(),
    showCountdown: Boolean = true,
    startTime: LocalTime = NOTIFICATION_START
): NotificationPlan {
    val midnight = now.toLocalDate().plusDays(1).atStartOfDay()

    return when (status.phase) {
        Phase.IN_CLASS, Phase.BETWEEN_CLASSES ->
            NotificationPlan(buildContent(status, now, courseNames, reminders, showCountdown), status.nextChange)

        Phase.BEFORE_FIRST_CLASS -> {
            val firstStart = status.nextChange
            val showFrom = LocalDateTime.of(
                firstStart.toLocalDate(),
                minOf(startTime, firstStart.toLocalTime())
            )
            if (now.isBefore(showFrom)) {
                NotificationPlan(null, showFrom)
            } else {
                NotificationPlan(buildContent(status, now, courseNames, reminders, showCountdown), firstStart)
            }
        }

        Phase.DAY_FINISHED, Phase.NO_CLASSES_TODAY -> {
            val next = status.next
            val comeBackAt = next?.let {
                LocalDateTime.of(it.date, minOf(startTime, it.block.start))
            }
            val wake = if (comeBackAt != null && comeBackAt.isAfter(now)) minOf(comeBackAt, midnight) else midnight
            NotificationPlan(null, wake)
        }
    }
}

private fun quoted(texts: List<String>): String = texts.joinToString(", ") { "“$it”" }

private fun buildContent(
    status: ScheduleStatus,
    now: LocalDateTime,
    courseNames: Map<String, String>,
    reminders: Map<String, List<String>>,
    showCountdown: Boolean
): NotificationContent {
    val words = describeStatus(status, now, courseNames)

    // Text that stays true until the next wake-up (no "x min left").
    val fixedDetail: String? = when (status.phase) {
        Phase.IN_CLASS -> status.current?.let { "Ends at ${formatTime(it.end)}" }
        Phase.BEFORE_FIRST_CLASS -> status.next?.let { "Starts at ${formatTime(it.block.start)}" }
        else -> null
    }

    val currentReminders = status.current?.let { reminders[it.courseCode] }.orEmpty()
    val nextReminders = status.next?.block?.let { reminders[it.courseCode] }.orEmpty()

    val baseLine = words.nextLine ?: fixedDetail ?: ""
    val shortText = if (nextReminders.isEmpty()) baseLine else "$baseLine · ${quoted(nextReminders)}"

    val bigLines = mutableListOf<String>()
    fixedDetail?.let { bigLines.add(it) }
    if (status.phase == Phase.IN_CLASS && currentReminders.isNotEmpty()) bigLines.add(quoted(currentReminders))
    words.nextLine?.let { bigLines.add(it) }
    if (nextReminders.isNotEmpty()) bigLines.add(quoted(nextReminders))

    return NotificationContent(
        title = words.title,
        text = shortText,
        bigText = bigLines.joinToString("\n"),
        countdownTo = if (showCountdown) status.nextChange else null
    )
}
