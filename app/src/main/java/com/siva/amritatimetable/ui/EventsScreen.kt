package com.siva.amritatimetable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import com.siva.amritatimetable.core.EventType
import com.siva.amritatimetable.core.ItemKind
import com.siva.amritatimetable.core.eventTimeLeftText
import com.siva.amritatimetable.core.UpcomingItem
import com.siva.amritatimetable.core.upcomingItemDate
import com.siva.amritatimetable.core.upcomingItemLabel
import com.siva.amritatimetable.core.upcomingItems
import com.siva.amritatimetable.data.TimetableRepository
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.launch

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
    val typesFlow = remember { repo.observeEventTypes() }
    val types by typesFlow.collectAsState(initial = EventType.defaults)
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<CalendarEvent?>(null) }
    // Ticks every 30 seconds so the "time left" of today's timed events stays right while the tab is open.
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            value = LocalDateTime.now()
        }
    }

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
            items.forEach { item ->
                EventCard(
                    item = item,
                    today = today,
                    timeLeft = item.event?.let { eventTimeLeftText(it, now) },
                    onEdit = { editing = item.event },
                    onRemove = { item.event?.let { scope.launch { repo.removeEvent(it.id) } } }
                )
            }
        }
    }

    val editEvent = editing
    if (editEvent != null) {
        AddEventDialog(
            date = editEvent.date,
            types = types,
            existing = editEvent,
            onDismiss = { editing = null },
            onSave = { type, text, time ->
                scope.launch { repo.updateEvent(editEvent.id, type, text, time) }
                editing = null
            },
            onCreateType = { type -> scope.launch { repo.saveEventType(type) } }
        )
    }
}

@Composable
private fun EventCard(
    item: UpcomingItem,
    today: LocalDate,
    timeLeft: String?,
    onEdit: () -> Unit,
    onRemove: () -> Unit
) {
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = if (item.event != null) 4.dp else 12.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = prefix + upcomingItemDate(item),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (item.start == today) FontWeight.Bold else FontWeight.Normal
                )
                Text(upcomingItemLabel(item), style = MaterialTheme.typography.bodyLarge)
                // On the day itself a timed event says how long is left.
                if (timeLeft != null) {
                    Text(
                        text = timeLeft,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        // Any event can be changed or removed (also the built-in ones like mid-terms). Holidays and
        // timetable changes are not events, so they have no buttons.
        if (item.event != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                CompactAction("Edit", MaterialTheme.colorScheme.primary, onEdit)
                CompactAction("Remove", MaterialTheme.colorScheme.error, onRemove)
            }
        }
        }
    }
}

/** A small text button with a comfortable tap area but without the extra height of a full button. */
@Composable
private fun CompactAction(label: String, color: Color, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}
