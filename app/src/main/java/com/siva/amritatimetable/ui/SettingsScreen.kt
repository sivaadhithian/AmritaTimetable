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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.notify.NotificationSettings
import com.siva.amritatimetable.notify.ScheduleNotifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onEditTimetable: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var statusOn by remember { mutableStateOf(NotificationSettings.isEnabled(context)) }
    var countdownOn by remember { mutableStateOf(NotificationSettings.isCountdownEnabled(context)) }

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
                    "Change your classes, or your course codes and names.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = onEditTimetable) { Text("Edit timetable") }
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
                    subtitle = "A live countdown to the end of the class, or to the next class during breaks. Turn it off to see times only, like \"Ends at 11:35 AM\".",
                    checked = countdownOn,
                    enabled = statusOn,
                    onChange = { on ->
                        countdownOn = on
                        NotificationSettings.setCountdownEnabled(context, on)
                        scope.launch { ScheduleNotifier.refresh(context) }
                    }
                )

                if (statusOn && !allowed) {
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

                if (statusOn && !exact) {
                    Text("Updates may arrive a minute or two late. Allow exact alarms to get them on time.")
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
