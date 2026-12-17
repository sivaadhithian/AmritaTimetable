package com.siva.amritatimetable.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.ClassBlock
import com.siva.amritatimetable.core.DayOverride
import com.siva.amritatimetable.core.DaySlot
import com.siva.amritatimetable.core.DayType
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.MAX_REMINDERS_PER_COURSE
import com.siva.amritatimetable.core.MAX_REMINDER_LENGTH
import com.siva.amritatimetable.core.ReminderItem
import com.siva.amritatimetable.core.SlotKind
import com.siva.amritatimetable.core.StatusText
import com.siva.amritatimetable.core.blockTitle
import com.siva.amritatimetable.core.blocksFor
import com.siva.amritatimetable.core.computeStatus
import com.siva.amritatimetable.core.daySlotsFor
import com.siva.amritatimetable.core.describeStatus
import com.siva.amritatimetable.core.entryCovering
import com.siva.amritatimetable.core.formatTime
import com.siva.amritatimetable.core.overridesOn
import com.siva.amritatimetable.core.resolveDayType
import com.siva.amritatimetable.core.validateReminder
import com.siva.amritatimetable.core.validateReminderEnd
import com.siva.amritatimetable.data.TimetableRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
private val reminderEndFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

@Composable
fun TodayScreen(repo: TimetableRepository, modifier: Modifier = Modifier) {
    val timetableFlow = remember { repo.observeTimetable() }
    val calendarFlow = remember { repo.observeCalendar() }
    val namesFlow = remember { repo.observeCourseNames() }
    val remindersFlow = remember { repo.observeReminderItems() }
    val overridesFlow = remember { repo.observeDayOverrides() }

    val timetable by timetableFlow.collectAsState(initial = null)
    val calendar by calendarFlow.collectAsState(initial = emptyMap<LocalDate, CalendarDay>())
    val names by namesFlow.collectAsState(initial = emptyMap<String, String>())
    val reminders by remindersFlow.collectAsState(initial = emptyMap<String, List<ReminderItem>>())
    val overrides by overridesFlow.collectAsState(initial = emptyList<DayOverride>())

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
    var editTarget by remember { mutableStateOf<ReminderItem?>(null) }
    // The class that was long-pressed, for "cancel / change for today".
    var changeSlot by remember { mutableStateOf<DaySlot?>(null) }
    var showImport by remember { mutableStateOf(false) }

    val loaded = timetable
    val todayDate = now.toLocalDate()
    // A reminder whose repeat time is over is no longer shown (it is deleted in the background).
    val liveReminders = reminders.mapValues { (_, list) -> list.filter { it.isActiveOn(todayDate) } }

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
            EmptyState(onImport = { showImport = true })
        } else {
            val todayChanges = overridesOn(todayDate, overrides)
            val status = computeStatus(now, loaded, calendar, overrides)
            StatusCard(describeStatus(status, now, names))

            val dayType = status.dayType
            if (dayType is DayType.Working && dayType.dayOrder != now.dayOfWeek) {
                val dayName = dayType.dayOrder.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                Text("Today follows the $dayName timetable.")
            }

            if (dayType is DayType.Working) {
                // Every slot of the day: the class, "-" when free, plus lunch and the break.
                val slots = daySlotsFor(loaded, dayType.dayOrder, names, todayChanges)
                if (slots.isNotEmpty()) {
                    val time = now.toLocalTime()
                    Text("Today's timetable", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap a class to add a reminder. Tap a reminder to edit, extend or remove it. Long-press a class to cancel or change it for today only.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    slots.forEach { slot ->
                        val code = slot.courseCode
                        val changeable = slot.kind == SlotKind.CLASS || slot.kind == SlotKind.CANCELLED
                        SlotRow(
                            slot = slot,
                            isCurrent = slot.kind != SlotKind.CANCELLED && time >= slot.start && time < slot.end,
                            reminders = if (slot.firstOfBlock && code != null) liveReminders[code].orEmpty() else emptyList(),
                            onReminderClick = { removeTarget = it },
                            onClick = if (code != null && slot.kind == SlotKind.CLASS) ({ addForCourse = code }) else null,
                            onLongClick = if (changeable) ({ changeSlot = slot }) else null
                        )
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
        ReminderDialog(
            title = "Reminder for ${names[addCode] ?: addCode}",
            initialText = "",
            initialLastDay = null,
            existingTexts = liveReminders[addCode].orEmpty().map { it.text },
            today = todayDate,
            onDismiss = { addForCourse = null },
            onSave = { text, lastDay ->
                scope.launch { repo.addReminder(addCode, text, lastDay) }
                addForCourse = null
            }
        )
    }

    val editing = editTarget
    if (editing != null) {
        ReminderDialog(
            title = "Edit reminder",
            initialText = editing.text,
            initialLastDay = editing.lastDay,
            // The other reminders of the same class (this one may keep its own text).
            existingTexts = liveReminders[editing.courseCode].orEmpty()
                .filter { it.id != editing.id }
                .map { it.text },
            today = todayDate,
            onDismiss = { editTarget = null },
            onSave = { text, lastDay ->
                scope.launch { repo.updateReminder(editing.id, text, lastDay) }
                editTarget = null
            }
        )
    }

    val removing = removeTarget
    if (removing != null) {
        ReminderActionsDialog(
            item = removing,
            today = todayDate,
            onDismiss = { removeTarget = null },
            onEdit = {
                editTarget = removing
                removeTarget = null
            },
            onRemove = {
                scope.launch { repo.removeReminder(removing.id) }
                removeTarget = null
            },
            onExtend = { newLastDay ->
                scope.launch { repo.extendReminder(removing.id, newLastDay) }
                removeTarget = null
            }
        )
    }

    // Long-press on a class: cancel it, or let another course take its place, for today only.
    val changing = changeSlot
    val changeDay = resolveDayType(todayDate, calendar) as? DayType.Working
    if (changing != null && loaded != null && changeDay != null) {
        val slotNumber = changing.slotNumber
        val entry: Entry? = slotNumber?.let { entryCovering(loaded, changeDay.dayOrder, it) }
        if (entry == null) {
            changeSlot = null
        } else {
            val courses = (names.keys + loaded.entries.map { it.courseCode })
                .filter { it != entry.courseCode }
                .distinct()
                .sorted()
                .map { code -> code to (names[code] ?: code) }
            ClassChangeSheet(
                title = changing.title,
                isCancelled = changing.kind == SlotKind.CANCELLED,
                isChanged = changing.kind == SlotKind.CANCELLED || changing.tag != null,
                courses = courses,
                onCancelClass = {
                    scope.launch { repo.cancelClassOn(todayDate, entry.startSlot) }
                    changeSlot = null
                },
                onReplace = { code ->
                    scope.launch { repo.replaceClassOn(todayDate, entry.startSlot, code) }
                    changeSlot = null
                },
                onRestore = {
                    scope.launch { repo.restoreClassOn(todayDate, entry.startSlot) }
                    changeSlot = null
                },
                onDismiss = { changeSlot = null }
            )
        }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SlotRow(
    slot: DaySlot,
    isCurrent: Boolean,
    reminders: List<ReminderItem>,
    onReminderClick: (ReminderItem) -> Unit,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?
) {
    val scheme = MaterialTheme.colorScheme
    val isRest = slot.kind == SlotKind.LUNCH || slot.kind == SlotKind.BREAK
    val isCancelled = slot.kind == SlotKind.CANCELLED
    val isFree = (slot.kind == SlotKind.EMPTY && !isCurrent) || isCancelled
    val color = when {
        isCurrent -> scheme.primaryContainer
        isRest -> scheme.tertiaryContainer
        slot.kind == SlotKind.EMPTY || isCancelled -> Color.Transparent
        else -> scheme.surfaceVariant
    }
    // A free or cancelled slot is just an outline, so the classes stand out.
    val border = if (isFree) BorderStroke(1.dp, scheme.outlineVariant) else null
    val textColor = if (isFree) scheme.onSurfaceVariant.copy(alpha = 0.7f) else Color.Unspecified
    val vertical = if (isRest) 9.dp else 14.dp

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = vertical)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    textDecoration = if (isCancelled) TextDecoration.LineThrough else null,
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${formatTime(slot.start)} – ${formatTime(slot.end)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isFree) textColor else scheme.onSurfaceVariant
                )
            }
            // The classroom, right under the course name.
            slot.room?.let { room ->
                Text(
                    text = "Room $room",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 28.dp, top = 2.dp)
                )
            }
            // A class changed for today only says so, right under the course name.
            slot.tag?.let { tag ->
                Text(
                    text = "$tag for today",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isCancelled) scheme.error else scheme.primary,
                    modifier = Modifier.padding(start = 28.dp, top = 2.dp)
                )
            }
            // Reminders sit inside the same box, right under the course name. Tap one to edit, extend or remove it.
            reminders.forEach { item ->
                val last = item.lastDay
                val until = if (last == null) "always" else "until ${last.format(reminderEndFormat)}"
                Text(
                    text = "Reminder - “${item.text}” ($until)",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 28.dp, top = 2.dp)
                        .clickable { onReminderClick(item) }
                )
            }
        }
    }
    if (onClick != null || onLongClick != null) {
        // A tap adds a reminder; a long press opens "cancel / change for today".
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = { onClick?.invoke() }, onLongClick = onLongClick),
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

/**
 * Slides up when a class is long-pressed. Everything here is for today only: the weekly timetable
 * is not changed, so next week the class is back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassChangeSheet(
    title: String,
    isCancelled: Boolean,
    isChanged: Boolean,
    courses: List<Pair<String, String>>,
    onCancelClass: () -> Unit,
    onReplace: (String) -> Unit,
    onRestore: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Only for today", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleLarge)

            if (!isCancelled) {
                Button(onClick = onCancelClass, modifier = Modifier.fillMaxWidth()) {
                    Text("Cancel this class today")
                }
            }
            if (isChanged) {
                OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) {
                    Text("Back to the normal timetable")
                }
            }

            Text(
                "Or let another course take its place today",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
            if (courses.isEmpty()) {
                Text(
                    "No other courses yet. Add them in Settings › Edit timetable › Courses.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            courses.forEach { (code, name) ->
                OutlinedButton(onClick = { onReplace(code) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (name == code) code else "$name  ($code)")
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onImport: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("No timetable yet", style = MaterialTheme.typography.titleMedium)
            Text(
                "If a classmate has already set up your section's timetable, ask them for its code " +
                        "(Timetable › Edit › Share) and scan or enter it here. Or build yours in the Timetable tab."
            )
            Button(onClick = onImport) { Text("Import a timetable") }
        }
    }
}

/** Shown when an existing reminder is tapped: edit it, remove it, or make it last until a later date (or always). */
@Composable
private fun ReminderActionsDialog(
    item: ReminderItem,
    today: LocalDate,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onExtend: (LocalDate?) -> Unit
) {
    val last = item.lastDay
    var showPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("“${item.text}”") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (last == null) "Shows always." else "Shows until ${last.format(reminderEndFormat)}.",
                    style = MaterialTheme.typography.bodyMedium
                )
                // An "always" reminder cannot be extended any further.
                if (last != null) {
                    Text("Extend until", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = { onExtend(null) },
                            label = { Text("Always") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = { showPicker = true },
                            label = { Text("Pick a date") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onRemove) { Text("Remove") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showPicker && last != null) {
        val dayAfter = last.plusDays(1)
        val firstAllowed = if (dayAfter.isAfter(today)) dayAfter else today
        ReminderDatePickerDialog(
            initial = firstAllowed,
            minDate = firstAllowed,
            hint = "Pick a date after ${last.format(reminderEndFormat)}",
            onDismiss = { showPicker = false },
            onPick = { picked ->
                showPicker = false
                onExtend(picked)
            }
        )
    }
}

/** A calendar to pick the last day of a reminder. OK is only enabled for a date from `minDate` on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderDatePickerDialog(
    initial: LocalDate,
    minDate: LocalDate,
    hint: String,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    )
    // The picker works in UTC, so the date is read back in UTC too.
    val picked = state.selectedDateMillis?.let {
        Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
    }
    val allowed = picked != null && !picked.isBefore(minDate)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { if (picked != null) onPick(picked) }, enabled = allowed) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    ) {
        Column {
            DatePicker(state = state)
            if (!allowed) {
                Text(
                    hint,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/**
 * Add a reminder, or edit one (initialText / initialLastDay filled in). existingTexts = the other
 * reminders of the same class, which the new text may not repeat.
 */
@Composable
private fun ReminderDialog(
    title: String,
    initialText: String,
    initialLastDay: LocalDate?,
    existingTexts: List<String>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (String, LocalDate?) -> Unit
) {
    var text by remember { mutableStateOf(initialText) }
    // null means "always"
    var lastDay by remember { mutableStateOf(initialLastDay) }
    var showPicker by remember { mutableStateOf(false) }
    val full = existingTexts.size >= MAX_REMINDERS_PER_COURSE
    val problem = validateReminder(text, existingTexts) ?: validateReminderEnd(lastDay, today)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (full) {
                    Text("This class already has $MAX_REMINDERS_PER_COURSE reminders. Tap a reminder to remove one first.")
                } else {
                    Text(
                        "It shows every time this class happens, until the date you pick or always.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (it.length <= MAX_REMINDER_LENGTH) text = it },
                        label = { Text("e.g. bring cw note") },
                        singleLine = true,
                        supportingText = { Text("${text.length}/$MAX_REMINDER_LENGTH") }
                    )
                    Text("Repeat until", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = lastDay == null,
                            onClick = { lastDay = null },
                            label = { Text("Always") }
                        )
                        FilterChip(
                            selected = lastDay != null,
                            onClick = { showPicker = true },
                            label = {
                                Text(lastDay?.let { it.format(reminderEndFormat) } ?: "Pick a date")
                            }
                        )
                    }
                    if (problem != null && (text.isNotBlank() || lastDay != null)) {
                        Text(problem, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text, lastDay) }, enabled = !full && problem == null) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showPicker) {
        ReminderDatePickerDialog(
            initial = lastDay ?: today,
            minDate = today,
            hint = "Pick today or a later date",
            onDismiss = { showPicker = false },
            onPick = { picked ->
                lastDay = picked
                showPicker = false
            }
        )
    }
}
