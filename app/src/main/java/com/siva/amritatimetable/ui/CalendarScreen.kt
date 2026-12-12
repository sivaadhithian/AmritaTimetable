package com.siva.amritatimetable.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.siva.amritatimetable.core.AcademicCalendar
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.CalendarEvent
import com.siva.amritatimetable.core.DayType
import com.siva.amritatimetable.core.EventSource
import com.siva.amritatimetable.core.EventType
import com.siva.amritatimetable.core.ItemKind
import com.siva.amritatimetable.core.EVENT_TYPE_PALETTE
import com.siva.amritatimetable.core.MAX_EVENT_TEXT_LENGTH
import com.siva.amritatimetable.core.MAX_EVENT_TYPE_NAME_LENGTH
import com.siva.amritatimetable.core.UpcomingItem
import com.siva.amritatimetable.core.newEventTypeId
import com.siva.amritatimetable.core.validateEventTypeName
import com.siva.amritatimetable.core.buildCalendarDay
import com.siva.amritatimetable.core.cellEventType
import com.siva.amritatimetable.core.describeDayType
import com.siva.amritatimetable.core.describeUpcomingItem
import com.siva.amritatimetable.core.eventsOn
import com.siva.amritatimetable.core.monthGrid
import com.siva.amritatimetable.core.resolveDayType
import com.siva.amritatimetable.core.upcomingItems
import com.siva.amritatimetable.core.validateEvent
import com.siva.amritatimetable.data.TimetableRepository
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// ---- colours: red = holiday, grey = follows another timetable; event types carry their own colour ----

private val HolidayColor = Color(0xFFFFCDD2)
private val WeekendColor = Color(0xFFFFEBEE)
private val OverrideColor = Color(0xFFE0E0E0)
private val NoteColor = Color(0xFFE0E0E0)
private val DarkText = Color(0xFF1D1B20)
private val DayOffText = Color(0xFFB3261E)     // dates with no classes: weekends and holidays
private val SwapText = Color(0xFF49454F)       // the "MON" on a date that follows Monday's timetable
private val SaturdayHeader = Color(0xFFE6E1EC)

/** The colour of an event type, as chosen by the student. */
private fun typeColor(type: EventType): Color = Color(type.colorArgb)

private fun itemColor(item: UpcomingItem): Color = when (item.kind) {
    ItemKind.HOLIDAY -> HolidayColor
    ItemKind.TIMETABLE_CHANGE -> OverrideColor
    ItemKind.EVENT -> item.type?.let { typeColor(it) } ?: NoteColor
}

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val fullDateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH)
private val shortDateFormat = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val weekdayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val timetableChoices = listOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY
)

@Composable
fun CalendarScreen(repo: TimetableRepository, modifier: Modifier = Modifier) {
    val calendarFlow = remember { repo.observeCalendar() }
    val eventsFlow = remember { repo.observeEvents() }
    val typesFlow = remember { repo.observeEventTypes() }
    val types by typesFlow.collectAsState(initial = EventType.defaults)
    val calendar by calendarFlow.collectAsState(initial = emptyMap<LocalDate, CalendarDay>())
    val events by eventsFlow.collectAsState(initial = emptyList<CalendarEvent>())

    val today = remember { LocalDate.now() }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf<LocalDate?>(today) }
    var addEventFor by remember { mutableStateOf<LocalDate?>(null) }
    var editDayFor by remember { mutableStateOf<LocalDate?>(null) }
    var showTypes by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Calendar", style = MaterialTheme.typography.headlineSmall)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = { month = month.minusMonths(1) }) { Text("‹") }
            Text(month.format(monthFormat), style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = { month = month.plusMonths(1) }) { Text("›") }
        }

        WeekdayHeader()

        monthGrid(month).chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    DayCell(
                        date = date,
                        calendar = calendar,
                        events = events,
                        today = today,
                        selected = selected,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f),
                        onClick = { selected = date }
                    )
                }
            }
        }

        Legend(types)

        OutlinedButton(onClick = { showTypes = true }) { Text("Event types") }

        // The calendar loads by itself on first launch; this loads it again on demand.
        OutlinedButton(onClick = {
            scope.launch {
                repo.loadAcademicCalendar()
                Toast.makeText(context, "${AcademicCalendar.NAME} loaded", Toast.LENGTH_SHORT).show()
            }
        }) { Text("Load Amrita calendar 2026–27") }

        val picked = selected
        if (picked != null) {
            SelectedDayCard(
                date = picked,
                calendar = calendar,
                events = events,
                onAddEvent = { addEventFor = picked },
                onEditDay = { editDayFor = picked },
                onRemoveEvent = { id -> scope.launch { repo.removeEvent(id) } }
            )
        }

        val upcoming = upcomingItems(calendar, events, today, 90, yourEventsOnly = true)
        Text("Your events · next 90 days", style = MaterialTheme.typography.titleMedium)
        if (upcoming.isEmpty()) {
            Text(
                "No events yet. Tap a date, then Add event.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        upcoming.forEach { item ->
            Card(
                onClick = {
                    selected = item.start
                    month = YearMonth.from(item.start)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .background(itemColor(item), RoundedCornerShape(3.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(describeUpcomingItem(item))
                }
            }
        }
    }

    val addDate = addEventFor
    if (addDate != null) {
        AddEventDialog(
            date = addDate,
            types = types,
            onDismiss = { addEventFor = null },
            onSave = { type, text ->
                scope.launch { repo.addEvent(addDate, type, text) }
                addEventFor = null
            },
            onCreateType = { type -> scope.launch { repo.saveEventType(type) } }
        )
    }

    if (showTypes) {
        ManageTypesDialog(
            types = types,
            onSave = { type -> scope.launch { repo.saveEventType(type) } },
            onDelete = { type -> scope.launch { repo.removeEventType(type.id) } },
            onDismiss = { showTypes = false }
        )
    }

    val editDate = editDayFor
    if (editDate != null) {
        EditDayDialog(
            date = editDate,
            existing = calendar[editDate],
            type = resolveDayType(editDate, calendar),
            onSave = { day ->
                scope.launch { repo.saveCalendarDay(editDate, day) }
                editDayFor = null
            },
            onClear = {
                scope.launch { repo.saveCalendarDay(editDate, null) }
                editDayFor = null
            },
            onDismiss = { editDayFor = null }
        )
    }
}

@Composable
private fun DayCell(
    date: LocalDate?,
    calendar: Map<LocalDate, CalendarDay>,
    events: List<CalendarEvent>,
    today: LocalDate,
    selected: LocalDate?,
    modifier: Modifier,
    onClick: () -> Unit
) {
    if (date == null) {
        Box(modifier)
        return
    }

    val type = resolveDayType(date, calendar)
    val eventColour = cellEventType(date, events)?.let { typeColor(it) }
    val shape = RoundedCornerShape(12.dp)
    val isSaturday = date.dayOfWeek == DayOfWeek.SATURDAY

    // A working day that follows another weekday's timetable (usually a Saturday).
    val followsOther = type is DayType.Working && type.dayOrder != date.dayOfWeek
    val isDayOff = type is DayType.Holiday || type is DayType.Weekend

    // Amrita lists every Saturday without classes as a holiday, so it gets the stronger colour;
    // Sundays get the lighter one.
    val background = when {
        type is DayType.Holiday -> HolidayColor
        eventColour != null -> eventColour
        type is DayType.Weekend && isSaturday -> HolidayColor
        type is DayType.Weekend -> WeekendColor
        followsOther -> OverrideColor
        else -> Color.Transparent
    }

    val borderColor = when {
        date == today -> MaterialTheme.colorScheme.outline
        date == selected -> MaterialTheme.colorScheme.secondary
        else -> null
    }

    Box(
        modifier = modifier
            .padding(3.dp)
            .clip(shape)
            .background(background)
            .then(
                if (borderColor != null) Modifier.border(2.dp, borderColor, shape) else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (followsOther && type is DayType.Working) {
            // The date shows the weekday it follows, like MON, instead of its number.
            Text(
                text = type.dayOrder.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = SwapText
            )
        } else {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyLarge,
                color = when {
                    isDayOff -> DayOffText
                    background == Color.Transparent -> Color.Unspecified
                    else -> DarkText
                }
            )
        }
    }
}

/** Mon to Sun across the top. Saturday and Sunday sit in soft pills, Sunday in red. */
@Composable
private fun WeekdayHeader() {
    Row(modifier = Modifier.fillMaxWidth()) {
        weekdayLabels.forEachIndexed { index, label ->
            val pill = when (index) {
                5 -> SaturdayHeader
                6 -> WeekendColor
                else -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(pill)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = when (index) {
                        6 -> DayOffText
                        5 -> SwapText
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun Legend(types: List<EventType>) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The built-in Note never colours a date, so it has no place in the key.
        types.filter { it.id != EventType.NOTE.id }.forEach { LegendItem(it.name, typeColor(it)) }
        LegendItem("Holiday", HolidayColor)
        LegendItem("MON = follows Monday's timetable", OverrideColor)
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(12.dp)
                .background(color, RoundedCornerShape(3.dp))
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SelectedDayCard(
    date: LocalDate,
    calendar: Map<LocalDate, CalendarDay>,
    events: List<CalendarEvent>,
    onAddEvent: () -> Unit,
    onEditDay: () -> Unit,
    onRemoveEvent: (Long) -> Unit
) {
    val type = resolveDayType(date, calendar)
    val dayEvents = eventsOn(date, events)

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(date.format(fullDateFormat), style = MaterialTheme.typography.titleMedium)
            Text(describeDayType(type, date), style = MaterialTheme.typography.bodyMedium)

            if (dayEvents.isEmpty()) {
                Text("No important dates on this day.", style = MaterialTheme.typography.bodySmall)
            }
            dayEvents.forEach { event ->
                EventRow(event = event, onRemove = { onRemoveEvent(event.id) })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAddEvent) { Text("Add event") }
                OutlinedButton(onClick = onEditDay) { Text("Edit day") }
            }
        }
    }
}

@Composable
private fun EventRow(event: CalendarEvent, onRemove: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .background(typeColor(event.type), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(event.type.name, style = MaterialTheme.typography.labelMedium, color = DarkText)
        }
        Spacer(Modifier.width(8.dp))
        Text(event.text, modifier = Modifier.weight(1f))
        if (event.source == EventSource.USER) {
            TextButton(onClick = onRemove) { Text("Remove") }
        }
    }
}

@Composable
private fun AddEventDialog(
    date: LocalDate,
    types: List<EventType>,
    onDismiss: () -> Unit,
    onSave: (EventType, String) -> Unit,
    onCreateType: (EventType) -> Unit
) {
    var typeId by remember { mutableStateOf(types.firstOrNull()?.id ?: EventType.TEST.id) }
    var text by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    val selected = types.firstOrNull { it.id == typeId } ?: types.firstOrNull() ?: EventType.TEST
    val problem = validateEvent(text)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add for ${date.format(shortDateFormat)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    types.forEach { option ->
                        FilterChip(
                            selected = option.id == selected.id,
                            onClick = { typeId = option.id },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(10.dp)
                                            .background(typeColor(option), CircleShape)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(option.name)
                                }
                            }
                        )
                    }
                    AssistChip(onClick = { creating = true }, label = { Text("+ New type") })
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= MAX_EVENT_TEXT_LENGTH) text = it },
                    label = { Text("e.g. DBMS unit 1") },
                    singleLine = true,
                    supportingText = { Text("${text.length}/$MAX_EVENT_TEXT_LENGTH") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(selected, text) }, enabled = problem == null) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (creating) {
        EventTypeDialog(
            initial = null,
            types = types,
            onSave = { name, color ->
                val created = EventType(newEventTypeId(), name, color)
                onCreateType(created)
                typeId = created.id
                creating = false
            },
            onDismiss = { creating = false }
        )
    }
}

/** Name + colour for a new or existing event type. */
@Composable
private fun EventTypeDialog(
    initial: EventType?,
    types: List<EventType>,
    onSave: (String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var color by remember { mutableStateOf(initial?.colorArgb ?: EVENT_TYPE_PALETTE.first()) }
    val problem = validateEventTypeName(name, types, initial?.id)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New event type" else "Edit event type") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= MAX_EVENT_TYPE_NAME_LENGTH) name = it },
                    label = { Text("Name, e.g. Quiz") },
                    singleLine = true,
                    supportingText = { Text("${name.length}/$MAX_EVENT_TYPE_NAME_LENGTH") }
                )
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EVENT_TYPE_PALETTE.chunked(6).forEach { rowColours ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowColours.forEach { argb ->
                                val picked = argb == color
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            if (picked) 3.dp else 1.dp,
                                            if (picked) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant,
                                            CircleShape
                                        )
                                        .clickable { color = argb }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim(), color) }, enabled = problem == null) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** All event types: edit the name or colour of any, delete the ones the student made, or add a new one. */
@Composable
private fun ManageTypesDialog(
    types: List<EventType>,
    onSave: (EventType) -> Unit,
    onDelete: (EventType) -> Unit,
    onDismiss: () -> Unit
) {
    var editing by remember { mutableStateOf<EventType?>(null) }
    var creating by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Event types") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                types.forEach { type ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(16.dp)
                                .background(typeColor(type), CircleShape)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(type.name, modifier = Modifier.weight(1f))
                        TextButton(onClick = { editing = type }) { Text("Edit") }
                        if (!EventType.isBuiltIn(type.id)) {
                            TextButton(onClick = { onDelete(type) }) { Text("Delete") }
                        }
                    }
                }
                Text(
                    "Deleting a type you made turns its events into notes.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = { creating = true }) { Text("New type") }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )

    val current = editing
    if (current != null) {
        EventTypeDialog(
            initial = current,
            types = types,
            onSave = { name, color ->
                onSave(current.copy(name = name, colorArgb = color))
                editing = null
            },
            onDismiss = { editing = null }
        )
    }
    if (creating) {
        EventTypeDialog(
            initial = null,
            types = types,
            onSave = { name, color ->
                onSave(EventType(newEventTypeId(), name, color))
                creating = false
            },
            onDismiss = { creating = false }
        )
    }
}

@Composable
private fun EditDayDialog(
    date: LocalDate,
    existing: CalendarDay?,
    type: DayType,
    onSave: (CalendarDay?) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var holiday by remember { mutableStateOf(existing?.holidayName ?: "") }
    var order by remember { mutableStateOf(existing?.dayOrder) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(date.format(fullDateFormat)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(describeDayType(type, date), style = MaterialTheme.typography.titleMedium)

                OutlinedTextField(
                    value = holiday,
                    onValueChange = { holiday = it },
                    label = { Text("Holiday name (leave empty if none)") },
                    singleLine = true
                )

                Text("Follow the timetable of")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = order == null,
                        onClick = { order = null },
                        label = { Text("Normal") }
                    )
                    timetableChoices.forEach { choice ->
                        FilterChip(
                            selected = order == choice,
                            onClick = { order = choice },
                            label = { Text(choice.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)) }
                        )
                    }
                }
                if (holiday.isNotBlank()) {
                    Text(
                        "A holiday has no classes, so the timetable choice is ignored.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(buildCalendarDay(date, holiday, order, existing?.importantNote ?: ""))
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (existing != null) {
                    TextButton(onClick = onClear) { Text("Clear") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}