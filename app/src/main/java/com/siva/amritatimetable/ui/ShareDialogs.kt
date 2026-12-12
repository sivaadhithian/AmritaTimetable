package com.siva.amritatimetable.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.core.ShareCodeResult
import com.siva.amritatimetable.core.SharedTimetable
import com.siva.amritatimetable.core.decodeShareCode
import com.siva.amritatimetable.core.describeShared
import com.siva.amritatimetable.core.shareMessage

private fun clipboard(context: Context) = context.getSystemService(ClipboardManager::class.java)

private fun copyToClipboard(context: Context, text: String) {
    clipboard(context).setPrimaryClip(ClipData.newPlainText("Timetable code", text))
    // Android 13 and newer show their own "Copied" message.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
    }
}

private fun readClipboard(context: Context): String =
    clipboard(context).primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
        .orEmpty()

/** Shows the code for the saved timetable, with Copy and Share buttons. */
@Composable
fun ShareTimetableDialog(code: String, onDismiss: () -> Unit) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share your timetable") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Anyone in your section can paste this code in Timetable › Import to get the same " +
                        "classes and course names, plus the events you added and any dates you changed in the " +
                        "calendar. Your reminders are not included.",
                    style = MaterialTheme.typography.bodySmall
                )
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    SelectionContainer {
                        Text(
                            text = code,
                            modifier = Modifier
                                .heightIn(max = 160.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { copyToClipboard(context, code) }) { Text("Copy code") }
                    OutlinedButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, shareMessage(code))
                        context.startActivity(Intent.createChooser(send, "Share timetable"))
                    }) { Text("Share…") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

/**
 * Paste a code, see what it contains, then import it.
 * currentClasses = how many classes are saved now, so the person is warned before replacing them.
 */
@Composable
fun ImportTimetableDialog(
    currentClasses: Int,
    onDismiss: () -> Unit,
    onImport: (SharedTimetable, Boolean) -> Unit
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var withCalendar by remember { mutableStateOf(true) }
    val result = remember(text) { if (text.isBlank()) null else decodeShareCode(text) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import a timetable") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Paste the code a classmate shared with you. Pasting their whole message works too.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("AMRT…") },
                    minLines = 3,
                    maxLines = 6
                )
                OutlinedButton(onClick = { text = readClipboard(context) }) { Text("Paste from clipboard") }

                when (result) {
                    null -> Unit
                    is ShareCodeResult.Invalid ->
                        Text(result.reason, color = MaterialTheme.colorScheme.error)
                    is ShareCodeResult.Valid -> {
                        Text(
                            "Ready: ${describeShared(result.timetable)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (result.timetable.hasCalendar) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = withCalendar, onCheckedChange = { withCalendar = it })
                                Text(
                                    "Also add their events and calendar changes",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        val calendarNote = if (result.timetable.hasCalendar && withCalendar) {
                            "Their events are added to yours, and their changed dates replace the same dates here."
                        } else {
                            "Your calendar and events stay as they are."
                        }
                        if (currentClasses > 0) {
                            Text(
                                "This replaces your current timetable ($currentClasses classes). " +
                                    "Your reminders stay. $calendarNote",
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else if (result.timetable.hasCalendar) {
                            Text(calendarNote, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            val valid = result as? ShareCodeResult.Valid
            TextButton(
                onClick = { valid?.let { onImport(it.timetable, withCalendar && it.timetable.hasCalendar) } },
                enabled = valid != null
            ) {
                Text(if (currentClasses > 0) "Replace timetable" else "Import")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
