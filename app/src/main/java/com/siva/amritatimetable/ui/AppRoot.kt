package com.siva.amritatimetable.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.data.AppDatabase
import com.siva.amritatimetable.data.TimetableRepository

private enum class Tab(val label: String, val icon: String) {
    TODAY("Today", "🏠"),
    TIMETABLE("Timetable", "🗓"),
    CALENDAR("Calendar", "📅")
}

@Composable
fun AmritaTimetableApp() {
    val context = LocalContext.current
    val repo = remember { TimetableRepository(AppDatabase.get(context)) }
    var tab by remember { mutableStateOf(Tab.TODAY) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Text(item.icon) },
                        label = { Text(item.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (tab) {
            Tab.TODAY -> TodayScreen(repo, Modifier.padding(innerPadding))
            Tab.TIMETABLE -> TimetableEditorScreen(repo, Modifier.padding(innerPadding))
            Tab.CALENDAR -> Placeholder("Calendar comes next", Modifier.padding(innerPadding))
        }
    }
}

@Composable
private fun Placeholder(message: String, modifier: Modifier = Modifier) {
    Text(
        text = message,
        modifier = modifier
            .statusBarsPadding()
            .padding(16.dp)
    )
}
