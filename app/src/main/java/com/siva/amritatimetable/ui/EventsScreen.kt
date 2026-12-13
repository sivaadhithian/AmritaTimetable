package com.siva.amritatimetable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.CalendarEvent
import com.siva.amritatimetable.core.ItemKind
import com.siva.amritatimetable.core.UpcomingItem
import com.siva.amritatimetable.core.upcomingItemDate
import com.siva.amritatimetable.core.upcomingItemLabel
import com.siva.amritatimetable.core.upcomingItems
import com.siva.amritatimetable.data.TimetableRepository
import java.time.LocalDate

/** How far ahead the Events tab looks. */
private const val EVENTS_DAYS_AHEAD = 60

private val HolidayDot = Color(0xFFEF9A9A)
private val TimetableChangeDot = Color(0xFF90CAF9)

/**
 * The Events tab: everything coming up from today on (holidays, days that follow another
 * timetable, tests, submissions and notes). "My events" keeps only what the student added.
 */
@Composable
fun EventsScreen(repo: TimetableRepository, modifier: Modifier = Modifier) {
    val calendarFlow = remember { repo.observeCalendar() }
    val eventsFlow = remember { repo.observeEvents() }
    val calendar by calendarFlow.collectAsState(initial = emptyMap<LocalDate, CalendarDay>())
    val events by eventsFlow.collectAsState(initial = emptyList<CalendarEvent>())

    var mineOnly by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val items = upcomingItems(calendar, events, today, EVENTS_DAYS_AHEAD, yourEventsOnly = mineOnly)

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Events", style = MaterialTheme.typography.headlineSmall)

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = !mineOnly, onClick = { mineOnly = false }, label = { Text("All") })
            FilterChip(selected = mineOnly, onClick = { mineOnly = true }, label = { Text("My events") })
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (items.isEmpty()) {
                Text(
                    text = if (mineOnly) {
                        "You haven't added any events in the next $EVENTS_DAYS_AHEAD days. Add them from the Calendar tab."
                    } else {
                        "Nothing coming up in the next $EVENTS_DAYS_AHEAD days."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            items.forEach { item -> EventCard(item, today) }
        }
    }
}

@Composable
private fun EventCard(item: UpcomingItem, today: LocalDate) {
    val dot = when (item.kind) {
        ItemKind.HOLIDAY -> HolidayDot
        ItemKind.TIMETABLE_CHANGE -> TimetableChangeDot
        ItemKind.EVENT -> item.type?.let { Color(it.colorArgb) } ?: Color.LightGray
    }
    val prefix = when (item.start) {
        today -> "Today · "
        today.plusDays(1) -> "Tomorrow · "
        else -> ""
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = prefix + upcomingItemDate(item),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (item.start == today) FontWeight.Bold else FontWeight.Normal
                )
                Text(upcomingItemLabel(item), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
