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
import androidx.compose.material3.MaterialTheme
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
import com.siva.amritatimetable.core.Entry
import com.siva.amritatimetable.core.MAX_COURSE_CODE_LENGTH
import com.siva.amritatimetable.core.MAX_COURSE_NAME_LENGTH
import com.siva.amritatimetable.core.Timetable
import com.siva.amritatimetable.core.codesWithoutNames
import com.siva.amritatimetable.core.courseInUse
import com.siva.amritatimetable.core.validateCourse
import com.siva.amritatimetable.data.TimetableRepository
import kotlinx.coroutines.launch

/** What the course dialog is working on: a new course, or an existing code. */
private data class CourseTarget(val code: String, val isNew: Boolean)

@Composable
fun CoursesScreen(repo: TimetableRepository, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val timetableFlow = remember { repo.observeTimetable() }
    val namesFlow = remember { repo.observeCourseNames() }
    val timetable by timetableFlow.collectAsState(initial = null)
    val names by namesFlow.collectAsState(initial = emptyMap<String, String>())

    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<CourseTarget?>(null) }

    val entries: List<Entry> = timetable?.entries ?: emptyList()
    val missing = codesWithoutNames(entries, names)
    val allCodes = (names.keys + missing).sorted()

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Courses", style = MaterialTheme.typography.headlineSmall)
        }

        Text(
            "Give every course a code and a name (up to $MAX_COURSE_NAME_LENGTH letters). The name is what you see in the app and in the notification.",
            style = MaterialTheme.typography.bodySmall
        )

        if (missing.isNotEmpty()) {
            Text(
                "${missing.size} course code(s) in your timetable have no name yet. Tap one to add it.",
                color = MaterialTheme.colorScheme.error
            )
        }

        allCodes.forEach { code ->
            val name = names[code]
            Card(
                onClick = { target = CourseTarget(code, isNew = false) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (name.isNullOrBlank()) "No name yet" else name,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(code, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Button(onClick = { target = CourseTarget("", isNew = true) }) {
            Text("Add a course")
        }
    }

    val current = target
    if (current != null) {
        CourseDialog(
            target = current,
            initialName = names[current.code] ?: "",
            existingCodes = allCodes,
            canDelete = !current.isNew && names.containsKey(current.code) &&
                !courseInUse(current.code, entries),
            usedInTimetable = !current.isNew && courseInUse(current.code, entries),
            onDismiss = { target = null },
            onSave = { code, name ->
                scope.launch { repo.saveCourse(code, name, current.isNew) }
                target = null
            },
            onDelete = {
                scope.launch { repo.deleteCourse(current.code) }
                target = null
            }
        )
    }
}

@Composable
private fun CourseDialog(
    target: CourseTarget,
    initialName: String,
    existingCodes: List<String>,
    canDelete: Boolean,
    usedInTimetable: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onDelete: () -> Unit
) {
    var code by remember { mutableStateOf(target.code) }
    var name by remember { mutableStateOf(initialName) }

    val problem = validateCourse(
        code = code,
        name = name,
        existingCodes = existingCodes,
        editingCode = if (target.isNew) null else target.code
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (target.isNew) "Add a course" else "Edit course") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { if (it.length <= MAX_COURSE_CODE_LENGTH) code = it },
                    label = { Text("Course code, e.g. 23CSE211") },
                    singleLine = true,
                    enabled = target.isNew
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= MAX_COURSE_NAME_LENGTH) name = it },
                    label = { Text("Course name, e.g. OS") },
                    singleLine = true,
                    supportingText = { Text("${name.length}/$MAX_COURSE_NAME_LENGTH") }
                )
                if (problem != null && (code.isNotBlank() || name.isNotBlank())) {
                    Text(problem, color = MaterialTheme.colorScheme.error)
                }
                if (usedInTimetable) {
                    Text(
                        "This course is used in the timetable, so it can't be deleted.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(code, name) }, enabled = problem == null) {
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
