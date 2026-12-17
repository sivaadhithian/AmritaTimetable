package com.siva.amritatimetable.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.data.TimetableRepository
import com.siva.amritatimetable.notify.EventReminderNotifier
import com.siva.amritatimetable.notify.NotificationSettings
import com.siva.amritatimetable.notify.ScheduleNotifier
import com.siva.amritatimetable.widget.TimetableWidget
import com.siva.amritatimetable.widget.WidgetSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repo: TimetableRepository,
    onEditTimetable: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var statusOn by remember { mutableStateOf(NotificationSettings.isEnabled(context)) }
    var countdownOn by remember { mutableStateOf(NotificationSettings.isCountdownEnabled(context)) }
    var eventReminderOn by remember { mutableStateOf(NotificationSettings.isEventReminderEnabled(context)) }
    var venueOn by remember { mutableStateOf(NotificationSettings.isVenueEnabled(context)) }
    var widgetVenueOn by remember { mutableStateOf(WidgetSettings.showVenue(context)) }
    var widgetAllEvents by remember { mutableStateOf(WidgetSettings.showAllEvents(context)) }

    // The share code (null = no dialog) and whether the import dialog is open.
    var shareCode by remember { mutableStateOf<String?>(null) }
    var showImport by remember { mutableStateOf(false) }
    val timetableFlow = remember { repo.observeTimetable() }
    val timetable by timetableFlow.collectAsState(initial = null)

    // Re-check the phone's permissions every couple of seconds, so this screen updates
    // as soon as you come back from the phone's own settings.
    var checkedAt by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000)
            checkedAt = System.currentTimeMillis()
        }
    }
    val allowed = remember(checkedAt) { ScheduleNotifier.canPostNotifications(context) }
    val exact = remember(checkedAt) { ScheduleNotifier.canScheduleExactAlarms(context) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        scope.launch { ScheduleNotifier.refresh(context) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Timetable", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Change your classes, or your course codes and names. Share your timetable with " +
                        "classmates as a code, or import theirs.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = onEditTimetable, modifier = Modifier.fillMaxWidth()) { Text("Edit timetable") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            scope.launch {
                                val code = repo.createShareCode()
                                if (code == null) {
                                    Toast.makeText(context, "Nothing to share yet", Toast.LENGTH_SHORT).show()
                                } else {
                                    shareCode = code
                                }
                            }
                        }
                    ) { Text("Share code") }
                    FilledTonalButton(onClick = { showImport = true }, modifier = Modifier.weight(1f)) { Text("Import code") }
                }
                TextButton(
                    onClick = {
                        scope.launch {
                            repo.restoreCalendarEvents()
                            Toast.makeText(context, "Calendar events restored", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Restore removed calendar events") }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Notification", style = MaterialTheme.typography.titleMedium)

                SettingRow(
                    title = "Show class notification",
                    subtitle = "Your current class and the next one. It appears at 8:00 AM on class days, and goes away when the last class ends.",
                    checked = statusOn,
                    enabled = true,
                    onChange = { on ->
                        statusOn = on
                        NotificationSettings.setEnabled(context, on)
                        if (on && !allowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        scope.launch { ScheduleNotifier.refresh(context) }
                    }
                )

                SettingRow(
                    title = "Show remaining time",
                    subtitle = "A live countdown to the end of the class, or to the next class during breaks.",
                    checked = countdownOn,
                    enabled = statusOn,
                    onChange = { on ->
                        countdownOn = on
                        NotificationSettings.setCountdownEnabled(context, on)
                        scope.launch { ScheduleNotifier.refresh(context) }
                    }
                )

                SettingRow(
                    title = "Show venue of the class",
                    subtitle = "The classroom next to the course name, for the current class and the next one.",
                    checked = venueOn,
                    enabled = statusOn,
                    onChange = { on ->
                        venueOn = on
                        NotificationSettings.setVenueEnabled(context, on)
                        scope.launch { ScheduleNotifier.refresh(context) }
                    }
                )

                SettingRow(
                    title = "Remind me about my events",
                    subtitle = "A notification at about 5 PM the day before. Only events you added yourself are included.",
                    checked = eventReminderOn,
                    enabled = true,
                    onChange = { on ->
                        eventReminderOn = on
                        NotificationSettings.setEventReminderEnabled(context, on)
                        EventReminderNotifier.schedule(context)
                        if (on && !allowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )

                if ((statusOn || eventReminderOn) && !allowed) {
                    Text(
                        "Notifications are turned off for this app, so nothing can be shown.",
                        color = MaterialTheme.colorScheme.error
                    )
                    Button(onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        context.startActivity(intent)
                    }) {
                        Text("Open notification settings")
                    }
                }

                if ((statusOn || eventReminderOn) && !exact) {
                    Text("Updates and reminders may arrive a minute or two late. Allow exact alarms to get them on time.")
                    OutlinedButton(onClick = {
                        val intent = Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                    }) {
                        Text("Allow exact timing")
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Widget", style = MaterialTheme.typography.titleMedium)

                Text("Timetable section", style = MaterialTheme.typography.titleSmall)
                SettingRow(
                    title = "Show venue of the class",
                    subtitle = "The classroom under each course name.",
                    checked = widgetVenueOn,
                    enabled = true,
                    onChange = { on ->
                        widgetVenueOn = on
                        WidgetSettings.setShowVenue(context, on)
                        scope.launch { TimetableWidget().refreshAll(context) }
                    }
                )

                Text("Events section", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Which events the widget lists", style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !widgetAllEvents,
                            onClick = {
                                widgetAllEvents = false
                                WidgetSettings.setShowAllEvents(context, false)
                                scope.launch { TimetableWidget().refreshAll(context) }
                            },
                            label = { Text("My events") }
                        )
                        FilterChip(
                            selected = widgetAllEvents,
                            onClick = {
                                widgetAllEvents = true
                                WidgetSettings.setShowAllEvents(context, true)
                                scope.launch { TimetableWidget().refreshAll(context) }
                            },
                            label = { Text("All events") }
                        )
                    }
                    Text(
                        if (widgetAllEvents) {
                            "Everything coming up: holidays, days that follow another timetable, and events from the academic calendar, plus yours."
                        } else {
                            "Only the events you added yourself."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    shareCode?.let { code -> ShareTimetableDialog(code = code, onDismiss = { shareCode = null }) }

    if (showImport) {
        ImportTimetableDialog(
            currentClasses = timetable?.entries?.size ?: 0,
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
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
