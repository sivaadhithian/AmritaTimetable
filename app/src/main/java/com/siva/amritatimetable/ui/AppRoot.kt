package com.siva.amritatimetable.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.data.AppDatabase
import com.siva.amritatimetable.data.TimetableRepository
import com.siva.amritatimetable.notify.NotificationSettings
import com.siva.amritatimetable.notify.ScheduleNotifier
import kotlinx.coroutines.launch

private enum class Tab(val label: String) {
    TODAY("Today"),
    TIMETABLE("Timetable"),
    CALENDAR("Calendar"),
    EVENTS("Events"),
    SETTINGS("Settings")
}

@Composable
fun AmritaTimetableApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { TimetableRepository(AppDatabase.get(context)) }
    var tab by remember { mutableStateOf(Tab.TODAY) }
    var openEditor by remember { mutableStateOf(false) }

    // First launch: ask for the notification permission (Android 13 and newer).
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        scope.launch { ScheduleNotifier.refresh(context) }
    }
    LaunchedEffect(Unit) {
        val needsPermission = NotificationSettings.isEnabled(context) &&
                !ScheduleNotifier.canPostNotifications(context)
        if (needsPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { TabBar(selected = tab, onSelect = { tab = it; openEditor = false }) }
    ) { innerPadding ->
        when (tab) {
            Tab.TODAY -> TodayScreen(repo, Modifier.padding(innerPadding))
            Tab.TIMETABLE -> TimetableEditorScreen(repo, openInEdit = openEditor, modifier = Modifier.padding(innerPadding))
            Tab.CALENDAR -> CalendarScreen(repo, Modifier.padding(innerPadding))
            Tab.EVENTS -> EventsScreen(repo, Modifier.padding(innerPadding))
            Tab.SETTINGS -> SettingsScreen(
                repo = repo,
                onEditTimetable = {
                    openEditor = true
                    tab = Tab.TIMETABLE
                },
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}

/** A floating, rounded tab bar: plain words, the chosen one in a soft indigo pill. */
@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(scheme.background)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(scheme.surfaceVariant)
                .padding(4.dp)
        ) {
            Tab.entries.forEach { item ->
                val isSelected = item == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (isSelected) scheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { onSelect(item) }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}