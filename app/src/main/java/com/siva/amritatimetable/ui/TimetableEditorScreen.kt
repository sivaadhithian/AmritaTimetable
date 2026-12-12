package com.siva.amritatimetable.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.core.ClassBlock
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.EntryType
import com.siva.amritatimetable.core.SlotRow
import com.siva.amritatimetable.core.SlotTime
import com.siva.amritatimetable.core.applyPlacement
import com.siva.amritatimetable.core.blockTitle
import com.siva.amritatimetable.core.codesWithoutNames
import com.siva.amritatimetable.core.daySlotRows
import com.siva.amritatimetable.core.formatTime
import com.siva.amritatimetable.core.removeEntry
import com.siva.amritatimetable.core.validatePlacement
import com.siva.amritatimetable.data.TimetableRepository
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val editableDays = listOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY
)

/** The slot the person tapped, and the class already there (if any). */
private data class EditTarget(
    val dayOrder: DayOfWeek,
    val startSlot: Int,
    val existing: Entry?
)

@Composable
fun TimetableEditorScreen(repo: TimetableRepository, modifier: Modifier = Modifier) {
    var showCourses by remember { mutableStateOf(false) }
    if (showCourses) {
        CoursesScreen(repo = repo, onBack = { showCourses = false }, modifier = modifier)
        return
    }

    val timetableFlow = remember { repo.observeTimetable() }
    val namesFlow = remember { repo.observeCourseNames() }
    val timetable by timetableFlow.collectAsState(initial = null)
    val names by namesFlow.collectAsState(initial = emptyMap<String, String>())

    val today = remember { LocalDate.now().dayOfWeek }
    var day by remember { mutableStateOf(if (today in editableDays) today else DayOfWeek.MONDAY) }
    var target by remember { mutableStateOf<EditTarget?>(null) }
    var shareCode by remember { mutableStateOf<String?>(null) }
    var showImport by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val loaded = timetable

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Timetable", style = MaterialTheme.typography.headlineSmall)
            OutlinedButton(onClick = { showCourses = true }) { Text("Courses") }
        }

        // Filling a timetable takes a while, so one student can share it and the rest import it.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { scope.launch { shareCode = repo.createShareCode() } },
                enabled = !loaded?.entries.isNullOrEmpty()
            ) { Text("Share") }
            OutlinedButton(onClick = { showImport = true }) { Text("Import") }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            editableDays.forEach { d ->
                FilterChip(
                    selected = d == day,
                    onClick = { day = d },
                    label = { Text(d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)) }
                )
            }
        }

        if (loaded == null) {
            Text("Loading…")
        } else {
            val missing = codesWithoutNames(loaded.entries, names)
            if (missing.isNotEmpty()) {
                Text(
                    "${missing.size} course(s) in your timetable have no name yet. Open Courses to add them.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            val rows = daySlotRows(loaded.entries, loaded.slots, day)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rows.forEach { row ->
                    SlotRowCard(
                        row = row,
                        names = names,
                        onClick = { target = EditTarget(day, row.startSlot, row.entry) }
                    )
                }
            }
        }
    }

    shareCode?.let { code -> ShareTimetableDialog(code = code, onDismiss = { shareCode = null }) }

    if (showImport) {
        ImportTimetableDialog(
            currentClasses = loaded?.entries?.size ?: 0,
            onDismiss = { showImport = false },
            onImport = { shared, withCalendar ->
                scope.launch {
                    repo.importSharedTimetable(shared, withCalendar)
                    Toast.makeText(context, "Timetable imported", Toast.LENGTH_SHORT).show()
                }
                showImport = false
            }
        )
    }

    val current = target
    if (current != null && loaded != null) {
        val existing = current.existing
        EntryDialog(
            target = current,
            entries = loaded.entries,
            slots = loaded.slots,
            names = names,
            canDelete = existing != null,
            onDismiss = { target = null },
            onOpenCourses = {
                target = null
                showCourses = true
            },
            onSave = { entry ->
                scope.launch { repo.saveTimetable(applyPlacement(loaded.entries, entry, existing)) }
                target = null
            },
            onDelete = {
                if (existing != null) {
                    scope.launch { repo.saveTimetable(removeEntry(loaded.entries, existing)) }
                }
                target = null
            }
        )
    }
}

@Composable
private fun SlotRowCard(row: SlotRow, names: Map<String, String>, onClick: () -> Unit) {
    val time = "${formatTime(row.start)} – ${formatTime(row.end)}"

    if (row.isBreak) {
        Text(
            text = "Break · $time",
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium
        )
        return
    }

    val slotLabel = if (row.endSlot > row.startSlot) {
        "Slots ${row.startSlot}–${row.endSlot}"
    } else {
        "Slot ${row.startSlot}"
    }
    val entry = row.entry
    val title = if (entry == null) {
        "Tap to add a class"
    } else {
        blockTitle(ClassBlock(entry.courseCode, entry.type, row.start, row.end), names)
    }
    val color = if (entry == null) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("$slotLabel · $time", style = MaterialTheme.typography.bodySmall)
            Text(title, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private fun typeLabel(type: EntryType): String = when (type) {
    EntryType.CLASS -> "Class"
    EntryType.LAB -> "Lab"
    EntryType.MENTORING -> "Mentoring"
    EntryType.ELECTIVE -> "Elective"
}

@Composable
private fun EntryDialog(
    target: EditTarget,
    entries: List<Entry>,
    slots: List<SlotTime>,
    names: Map<String, String>,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onOpenCourses: () -> Unit,
    onSave: (Entry) -> Unit,
    onDelete: () -> Unit
) {
    var code by remember { mutableStateOf(target.existing?.courseCode) }
    var type by remember { mutableStateOf(target.existing?.type ?: EntryType.CLASS) }
    var span by remember { mutableStateOf(target.existing?.spanSlots ?: 1) }

    // Every course that has a name, plus the course already in this slot (even if it has no name).
    val existingCode = target.existing?.courseCode
    val choices = (names.keys + listOfNotNull(existingCode)).distinct().sorted()

    val chosen = code
    val candidate = Entry(target.dayOrder, target.startSlot, span, chosen ?: "", type)
    val problem = if (chosen == null) "Choose a course" else validatePlacement(entries, slots, candidate, target.existing)
    val dayName = target.dayOrder.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$dayName · Slot ${target.startSlot}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Course")
                if (choices.isEmpty()) {
                    Text("You have no courses yet.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onOpenCourses) { Text("Add a course") }
                } else {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        choices.forEach { choice ->
                            val label = names[choice] ?: "No name yet"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { code = choice }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = chosen == choice, onClick = { code = choice })
                                Column {
                                    Text(label, style = MaterialTheme.typography.bodyLarge)
                                    Text(choice, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                Text("Type")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EntryType.entries.forEach { t ->
                        FilterChip(
                            selected = t == type,
                            onClick = { type = t },
                            label = { Text(typeLabel(t)) }
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Slots covered: $span")
                    OutlinedButton(onClick = { if (span > 1) span -= 1 }) { Text("−") }
                    OutlinedButton(onClick = { if (span < 4) span += 1 }) { Text("+") }
                }
                if (problem != null && chosen != null) {
                    Text(problem, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(candidate) }, enabled = problem == null) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (canDelete) {
                    TextButton(onClick = onDelete) { Text("Delete") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
