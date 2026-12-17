package com.siva.amritatimetable.core

import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Ready-to-show words for the current status.
 * The Today screen uses this now, and the notification and widget will reuse it later.
 */
data class StatusText(
    val title: String,
    val detail: String?,
    val nextLine: String?
)

private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/** "9:40 AM" */
fun formatTime(time: java.time.LocalTime): String = time.format(timeFormat)

/** "35 min" or "1 h 5 min". Rounds up, so the last seconds of a minute still show "1 min". */
fun formatRemaining(from: LocalDateTime, to: LocalDateTime): String {
    val seconds = Duration.between(from, to).seconds.coerceAtLeast(0)
    val minutes = (seconds + 59) / 60
    val hours = minutes / 60
    val rest = minutes % 60
    return if (hours > 0) "$hours h $rest min" else "$minutes min"
}

/** Course name if known, otherwise the code. Labs get a "(Lab)" suffix. */
fun blockTitle(block: ClassBlock, courseNames: Map<String, String> = emptyMap()): String {
    val name = courseNames[block.courseCode] ?: block.courseCode
    return if (block.type == EntryType.LAB) "$name (Lab)" else name
}

/** " · AB III - C102" when the class has a room, otherwise nothing. */
private fun roomSuffix(room: String?, show: Boolean = true): String =
    if (!show || room.isNullOrBlank()) "" else " · $room"

private fun nextLine(
    next: UpcomingClass?,
    now: LocalDateTime,
    courseNames: Map<String, String>,
    showRoom: Boolean
): String? {
    if (next == null) return null
    val today = now.toLocalDate()
    val whenText = when (next.date) {
        today -> "at ${formatTime(next.block.start)}"
        today.plusDays(1) -> "tomorrow at ${formatTime(next.block.start)}"
        else -> {
            val day = next.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            "on $day at ${formatTime(next.block.start)}"
        }
    }
    return "Next: ${blockTitle(next.block, courseNames)} $whenText${roomSuffix(next.block.room, showRoom)}"
}

fun describeStatus(
    status: ScheduleStatus,
    now: LocalDateTime,
    courseNames: Map<String, String> = emptyMap(),
    /** Name the classroom after the course. The notification can switch this off in Settings. */
    showRoom: Boolean = true
): StatusText {
    val next = nextLine(status.next, now, courseNames, showRoom)
    return when (status.phase) {
        Phase.IN_CLASS -> {
            val current = status.current!!
            StatusText(
                title = "Now: ${blockTitle(current, courseNames)}${roomSuffix(current.room, showRoom)}",
                detail = "Ends at ${formatTime(current.end)} · ${formatRemaining(now, status.nextChange)} left",
                nextLine = next
            )
        }
        Phase.BEFORE_FIRST_CLASS -> {
            val first = status.next!!
            StatusText(
                title = "First class: ${blockTitle(first.block, courseNames)}${roomSuffix(first.block.room, showRoom)}",
                detail = "Starts at ${formatTime(first.block.start)} · in ${formatRemaining(now, status.nextChange)}",
                nextLine = null
            )
        }
        Phase.BETWEEN_CLASSES -> {
            val upcoming = status.next!!
            StatusText(
                title = "Free until ${formatTime(upcoming.block.start)}",
                detail = "${formatRemaining(now, status.nextChange)} to go",
                nextLine = next
            )
        }
        Phase.DAY_FINISHED -> StatusText("Classes are over for today", null, next)
        Phase.NO_CLASSES_TODAY -> {
            val title = when (val type = status.dayType) {
                is DayType.Holiday -> "Holiday: ${type.name}"
                is DayType.Weekend -> "No classes today"
                is DayType.Working -> "No classes scheduled today"
            }
            StatusText(title, null, next)
        }
    }
}
