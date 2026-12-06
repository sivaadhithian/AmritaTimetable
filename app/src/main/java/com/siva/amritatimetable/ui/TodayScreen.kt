package com.siva.amritatimetable.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.ClassBlock
import com.siva.amritatimetable.core.DayType
import com.siva.amritatimetable.core.StatusText
import com.siva.amritatimetable.core.blockTitle
import com.siva.amritatimetable.core.blocksFor
import com.siva.amritatimetable.core.computeStatus
import com.siva.amritatimetable.core.describeStatus
import com.siva.amritatimetable.core.formatTime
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
    val remindersFlow = remember { repo.observeReminders() }

    val timetable by timetableFlow.collectAsState(initial = null)
    val calendar by calendarFlow.collectAsState(initial = emptyMap<LocalDate, CalendarDay>())
    val names by namesFlow.collectAsState(initial = emptyMap<String, String>())
    val reminders by remindersFlow.collectAsState(initial = emptyMap<String, List<String>>())

    // Refresh the clock every 15 seconds while this screen is open.
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(15_000)
        }
    }

    val scope = rememberCoroutineScope()
    var reminderCourse by remember { mutableStateOf<String?>(null) }

    val loaded = timetable

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = now.toLocalDate().format(dateFormat),
            style = MaterialTheme.typography.headlineSmall
        )

        if (loaded == null) {
            Text("Loading…")
        } else if (loaded.entries.isEmpty()) {
            EmptyState(onLoadSample = { scope.launch { repo.loadSampleTimetable() } })
        } else {
            val status = computeStatus(now, loaded, calendar)
            StatusCard(describeStatus(status, now, names))

            val dayType = status.dayType
            if (dayType is DayType.Working && dayType.dayOrder != now.dayOfWeek) {
                val dayName = dayType.dayOrder.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                Text("Today follows the $dayName timetable.")
            }

            val nextBlock = status.next?.block
            if (nextBlock != null) {
                val nextTitle = blockTitle(nextBlock, names)
                val nextReminders = reminders[nextBlock.courseCode].orEmpty()
                if (nextReminders.isNotEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Reminders for $nextTitle", style = MaterialTheme.typography.titleMedium)
                            nextReminders.forEach { Text("• $it") }
                        }
                    }
                }
                OutlinedButton(onClick = { reminderCourse = nextBlock.courseCode }) {
                    Text("Add reminder for $nextTitle")
                }
            }

            if (dayType is DayType.Working) {
                val blocks = blocksFor(loaded, dayType.dayOrder)
                if (blocks.isNotEmpty()) {
                    Text("Today's timetable", style = MaterialTheme.typography.titleMedium)
                    blocks.forEach { block ->
                        ClassRow(
                            block = block,
                            title = blockTitle(block, names),
                            isCurrent = block == status.current
                        )
                    }
                }
            }
        }
    }

    val dialogCourse = reminderCourse
    if (dialogCourse != null) {
        AddReminderDialog(
            courseName = names[dialogCourse] ?: dialogCourse,
            onDismiss = { reminderCourse = null },
            onSave = { text ->
                scope.launch { repo.addReminder(dialogCourse, text) }
                reminderCourse = null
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
private fun ClassRow(block: ClassBlock, title: String, isCurrent: Boolean) {
    val color = if (isCurrent) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text("${formatTime(block.start)} – ${formatTime(block.end)}")
        }
    }
}

@Composable
private fun EmptyState(onLoadSample: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("No timetable yet", style = MaterialTheme.typography.titleMedium)
            Text("Open the Timetable tab to build yours, or load the Semester IV Section D sample to try the app.")
            Button(onClick = onLoadSample) { Text("Load sample timetable") }
        }
    }
}

@Composable
private fun AddReminderDialog(courseName: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reminder for $courseName") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("e.g. Bring record book") }
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }, enabled = text.isNotBlank()) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
