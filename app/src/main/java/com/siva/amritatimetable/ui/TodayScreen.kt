package com.siva.amritatimetable.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.CalendarEvent
import com.siva.amritatimetable.core.ClassBlock
import com.siva.amritatimetable.core.DayType
import com.siva.amritatimetable.core.MAX_REMINDERS_PER_COURSE
import com.siva.amritatimetable.core.MAX_REMINDER_LENGTH
import com.siva.amritatimetable.core.ReminderItem
import com.siva.amritatimetable.core.SlotKind
import com.siva.amritatimetable.core.DaySlot
import com.siva.amritatimetable.core.daySlotsFor
import com.siva.amritatimetable.core.StatusText
import com.siva.amritatimetable.core.blockTitle
import com.siva.amritatimetable.core.blocksFor
import com.siva.amritatimetable.core.computeStatus
import com.siva.amritatimetable.core.describeUpcomingItem
import com.siva.amritatimetable.core.describeStatus
import com.siva.amritatimetable.core.formatTime
import com.siva.amritatimetable.core.eventTypeLabel
import com.siva.amritatimetable.core.eventsOn
import com.siva.amritatimetable.core.upcomingItems
import com.siva.amritatimetable.core.validateReminder
import com.siva.amritatimetable.data.TimetableRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)

@Composable
fun TodayScreen(repo: TimetableRepository, modifier: Modifier = Modifier) {
    val timetableFlow = remember { repo.observeTimetable() }
    val calendarFlow = remember { repo.observeCalendar() }
    val namesFlow = remember { repo.observeCourseNames() }
    val remindersFlow = remember { repo.observeReminderItems() }
    val eventsFlow = remember { repo.observeEvents() }

    val timetable by timetableFlow.collectAsState(initial = null)
    val calendar by calendarFlow.collectAsState(initial = emptyMap<LocalDate, CalendarDay>())
    val names by namesFlow.collectAsState(initial = emptyMap<String, String>())
    val reminders by remindersFlow.collectAsState(initial = emptyMap<String, List<ReminderItem>>())
    val events by eventsFlow.collectAsState(initial = emptyList<CalendarEvent>())

    // Refresh the clock every 15 seconds while this screen is open.
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(15_000)
        }
    }

    val scope = rememberCoroutineScope()
    var addForCourse by remember { mutableStateOf<String?>(null) }
    var removeTarget by remember { mutableStateOf<ReminderItem?>(null) }
    var showImport by remember { mutableStateOf(false) }

    val loaded = timetable

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text(
                text = "Today",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = now.toLocalDate().format(dateFormat),
                style = MaterialTheme.typography.headlineMedium
            )
        }

        if (loaded == null) {
            Text("Loading…")
        } else if (loaded.entries.isEmpty()) {
            EmptyState(
                onImport = { showImport = true },
                onLoadSample = { scope.launch { repo.loadSampleTimetable() } }
            )
        } else {
            val status = computeStatus(now, loaded, calendar)
            StatusCard(describeStatus(status, now, names))

            val todayEvents = eventsOn(now.toLocalDate(), events)
            if (todayEvents.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Important today", style = MaterialTheme.typography.titleMedium)
                        todayEvents.forEach { Text("${eventTypeLabel(it.type)}: ${it.text}") }
                    }
                }
            }

            val comingUp = upcomingItems(calendar, events, now.toLocalDate().plusDays(1), 7)
            if (comingUp.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Coming up this week", style = MaterialTheme.typography.titleMedium)
                        comingUp.forEach { Text(describeUpcomingItem(it)) }
                    }
                }
            }

            val dayType = status.dayType
            if (dayType is DayType.Working && dayType.dayOrder != now.dayOfWeek) {
                val dayName = dayType.dayOrder.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                Text("Today follows the $dayName timetable.")
            }

            if (dayType is DayType.Working) {
                // Every slot of the day: the class, "-" when free, plus lunch and the break.
                val slots = daySlotsFor(loaded, dayType.dayOrder, names)
                if (slots.isNotEmpty()) {
                    val time = now.toLocalTime()
                    Text("Today's timetable", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap a class to add a reminder. Tap a reminder to remove it.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    slots.forEach { slot ->
                        val code = slot.courseCode
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SlotRow(
                                slot = slot,
                                isCurrent = time >= slot.start && time < slot.end,
                                onClick = if (code != null) ({ addForCourse = code }) else null
                            )
                            if (slot.firstOfBlock && code != null) {
                                reminders[code].orEmpty().forEach { item ->
                                    ReminderBox(text = item.text, onClick = { removeTarget = item })
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showImport) {
        ImportTimetableDialog(
            currentClasses = 0,
            onDismiss = { showImport = false },
            onImport = { shared, withCalendar ->
                scope.launch { repo.importSharedTimetable(shared, withCalendar) }
                showImport = false
            }
        )
    }

    val addCode = addForCourse
    if (addCode != null) {
        AddReminderDialog(
            courseTitle = names[addCode] ?: addCode,
            existingTexts = reminders[addCode].orEmpty().map { it.text },
            onDismiss = { addForCourse = null },
            onSave = { text ->
                scope.launch { repo.addReminder(addCode, text) }
                addForCourse = null
            }
        )
    }

    val removing = removeTarget
    if (removing != null) {
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            title = { Text("Remove this reminder?") },
            text = { Text("“${removing.text}”") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repo.removeReminder(removing.id) }
                    removeTarget = null
                }) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { removeTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StatusCard(text: StatusText) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text.title, style = MaterialTheme.typography.titleLarge)
            text.detail?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            text.nextLine?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun SlotRow(slot: DaySlot, isCurrent: Boolean, onClick: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val isRest = slot.kind == SlotKind.LUNCH || slot.kind == SlotKind.BREAK
    val isFree = slot.kind == SlotKind.EMPTY && !isCurrent
    val color = when {
        isCurrent -> scheme.primaryContainer
        isRest -> scheme.tertiaryContainer
        slot.kind == SlotKind.EMPTY -> Color.Transparent
        else -> scheme.surfaceVariant
    }
    // A free slot is just an outline, so the classes stand out.
    val border = if (isFree) BorderStroke(1.dp, scheme.outlineVariant) else null
    val textColor = if (isFree) scheme.onSurfaceVariant.copy(alpha = 0.7f) else Color.Unspecified
    val vertical = if (isRest) 9.dp else 14.dp

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = vertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = slot.slotNumber?.toString().orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = if (isFree || isRest) textColor else scheme.primary,
                modifier = Modifier.width(28.dp)
            )
            Text(
                text = if (isCurrent) "▶  ${slot.title}" else slot.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (slot.kind == SlotKind.CLASS) FontWeight.SemiBold else FontWeight.Normal,
                color = textColor,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${formatTime(slot.start)} – ${formatTime(slot.end)}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isFree) textColor else scheme.onSurfaceVariant
            )
        }
    }
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = color),
            border = border
        ) { content() }
    } else {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = color),
            border = border
        ) { content() }
    }
}

@Composable
private fun ReminderBox(text: String, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "“$text”",
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun EmptyState(onImport: () -> Unit, onLoadSample: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("No timetable yet", style = MaterialTheme.typography.titleMedium)
            Text(
                "If a classmate has already set up your section's timetable, ask them for its code " +
                    "(Timetable › Share) and paste it here. Or build yours in the Timetable tab."
            )
            Button(onClick = onImport) { Text("Paste a timetable code") }
            TextButton(onClick = onLoadSample) { Text("Try the Semester IV Section D sample") }
        }
    }
}

@Composable
private fun AddReminderDialog(
    courseTitle: String,
    existingTexts: List<String>,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    val full = existingTexts.size >= MAX_REMINDERS_PER_COURSE
    val problem = validateReminder(text, existingTexts)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reminder for $courseTitle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (full) {
                    Text("This class already has $MAX_REMINDERS_PER_COURSE reminders. Tap a reminder to remove one first.")
                } else {
                    Text(
                        "It shows every time this class happens, until you remove it.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (it.length <= MAX_REMINDER_LENGTH) text = it },
                        label = { Text("e.g. bring cw note") },
                        singleLine = true,
                        supportingText = { Text("${text.length}/$MAX_REMINDER_LENGTH") }
                    )
                    if (problem != null && text.isNotBlank()) {
                        Text(problem, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }, enabled = !full && problem == null) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
