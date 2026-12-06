package com.siva.amritatimetable.ui

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.core.ClassBlock
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.EntryType
import com.siva.amritatimetable.core.SlotRow
import com.siva.amritatimetable.core.SlotTime
import com.siva.amritatimetable.core.applyPlacement
import com.siva.amritatimetable.core.blockTitle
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
    val timetableFlow = remember { repo.observeTimetable() }
    val namesFlow = remember { repo.observeCourseNames() }
    val timetable by timetableFlow.collectAsState(initial = null)
    val names by namesFlow.collectAsState(initial = emptyMap<String, String>())

    val today = remember { LocalDate.now().dayOfWeek }
    var day by remember { mutableStateOf(if (today in editableDays) today else DayOfWeek.MONDAY) }
    var target by remember { mutableStateOf<EditTarget?>(null) }
    val scope = rememberCoroutineScope()

    val loaded = timetable

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Timetable", style = MaterialTheme.typography.headlineSmall)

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

    val current = target
    if (current != null && loaded != null) {
        val existing = current.existing
        EntryDialog(
            target = current,
            entries = loaded.entries,
            slots = loaded.slots,
            initialName = if (existing != null) names[existing.courseCode] ?: "" else "",
            canDelete = existing != null,
            onDismiss = { target = null },
            onSave = { entry, name ->
                scope.launch {
                    repo.saveTimetable(applyPlacement(loaded.entries, entry, existing))
                    repo.saveCourseName(entry.courseCode, name)
                }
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
    initialName: String,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (Entry, String) -> Unit,
    onDelete: () -> Unit
) {
    var code by remember { mutableStateOf(target.existing?.courseCode ?: "") }
    var name by remember { mutableStateOf(initialName) }
    var type by remember { mutableStateOf(target.existing?.type ?: EntryType.CLASS) }
    var span by remember { mutableStateOf(target.existing?.spanSlots ?: 1) }

    val candidate = Entry(target.dayOrder, target.startSlot, span, code.trim(), type)
    val error = validatePlacement(entries, slots, candidate, target.existing)
    val dayName = target.dayOrder.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$dayName · Slot ${target.startSlot}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Course code, e.g. 23CSE211") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Course name (optional)") },
                    singleLine = true
                )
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
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(candidate, name) }, enabled = error == null) {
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
