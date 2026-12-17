package com.siva.amritatimetable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.CalendarEvent
import com.siva.amritatimetable.core.eventTimeLeftText
import com.siva.amritatimetable.core.formatTime
import com.siva.amritatimetable.core.DayType
import com.siva.amritatimetable.core.EventSource
import com.siva.amritatimetable.core.EventType
import com.siva.amritatimetable.core.EVENT_TYPE_PALETTE
import com.siva.amritatimetable.core.MAX_EVENT_TEXT_LENGTH
import com.siva.amritatimetable.core.MAX_EVENT_TYPE_NAME_LENGTH
import com.siva.amritatimetable.core.newEventTypeId
import com.siva.amritatimetable.core.validateEventTypeName
import com.siva.amritatimetable.core.buildCalendarDay
import com.siva.amritatimetable.core.cellEventType
import com.siva.amritatimetable.core.describeDayType
import com.siva.amritatimetable.core.eventsOn
import com.siva.amritatimetable.core.monthGrid
import com.siva.amritatimetable.core.resolveDayType
import com.siva.amritatimetable.core.validateEvent
import com.siva.amritatimetable.data.TimetableRepository
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// ---- colours: red = holiday, grey = follows another timetable; event types carry their own colour ----

// Days off and swapped days are soft pastels on a light page and muted, deeper tones on a dark one, so
// they never glare. Text on a pastel event colour is always dark (DarkText).
private val HolidayColor: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF6A3943) else Color(0xFFFFCDD2)
private val WeekendColor: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF3A2A31) else Color(0xFFFFEBEE)
private val OverrideColor: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF454459) else Color(0xFFE0E0E0)
private val DarkText = Color(0xFF1D1B20)
// dates with no classes: weekends and holidays
private val DayOffText: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFFB4B9) else Color(0xFFB3261E)
// the "MON" on a date that follows Monday's timetable
private val SwapText: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFFE0DEF2) else Color(0xFF49454F)
private val SaturdayHeader: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF3A384F) else Color(0xFFE6E1EC)

/** The colour of an event type, as chosen by the student. */
private fun typeColor(type: EventType): Color = Color(type.colorArgb)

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
    // Ticks every 30 seconds so the "time left" of a timed event stays right while the screen is open.
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            value = LocalDateTime.now()
        }
    }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf<LocalDate?>(today) }
    var addEventFor by remember { mutableStateOf<LocalDate?>(null) }
    var editingEvent by remember { mutableStateOf<CalendarEvent?>(null) }
    var editDayFor by remember { mutableStateOf<LocalDate?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Calendar", style = MaterialTheme.typography.headlineSmall)

        // The month, its weekday header and its days share one soft rounded panel. Every column uses the
        // same weight and the same 3dp inset, so the header letters sit exactly above the day numbers.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonthArrow("‹") { month = month.minusMonths(1) }
                // Tap the month name to jump back to today.
                Text(
                    text = month.format(monthFormat),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            month = YearMonth.from(today)
                            selected = today
                        }
                        .padding(vertical = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
                MonthArrow("›") { month = month.plusMonths(1) }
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
        }

        Legend(types)

        val picked = selected
        if (picked != null) {
            SelectedDayCard(
                date = picked,
                calendar = calendar,
                events = events,
                now = now,
                onAddEvent = { addEventFor = picked },
                onEditDay = { editDayFor = picked },
                onEditEvent = { editingEvent = it },
                onRemoveEvent = { id -> scope.launch { repo.removeEvent(id) } }
            )
        }
    }

    val editEvent = editingEvent
    if (editEvent != null) {
        AddEventDialog(
            date = editEvent.date,
            types = types,
            existing = editEvent,
            onDismiss = { editingEvent = null },
            onSave = { type, text, time ->
                scope.launch { repo.updateEvent(editEvent.id, type, text, time) }
                editingEvent = null
            },
            onCreateType = { type -> scope.launch { repo.saveEventType(type) } }
        )
    }

    val addDate = addEventFor
    if (addDate != null) {
        AddEventDialog(
            date = addDate,
            types = types,
            onDismiss = { addEventFor = null },
            onSave = { type, text, time ->
                scope.launch { repo.addEvent(addDate, type, text, time) }
                addEventFor = null
            },
            onCreateType = { type -> scope.launch { repo.saveEventType(type) } }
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
        date == today -> MaterialTheme.colorScheme.primary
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
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = SwapText,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
        } else {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 15.sp,
                fontWeight = if (date == today) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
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
            // The same weight and 3dp inset as a day cell, so the letters line up with the numbers below.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(pill),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = when (index) {
                            6 -> DayOffText
                            5 -> SwapText
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/** A round previous / next month button. */
@Composable
private fun MonthArrow(symbol: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(types: List<EventType>) {
    // Wraps onto a second line instead of running off the screen.
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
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
    now: LocalDateTime,
    onAddEvent: () -> Unit,
    onEditDay: () -> Unit,
    onEditEvent: (CalendarEvent) -> Unit,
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
                EventRow(
                    event = event,
                    timeLeft = eventTimeLeftText(event, now),
                    onEdit = { onEditEvent(event) },
                    onRemove = { onRemoveEvent(event.id) }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAddEvent) { Text("Add event") }
                OutlinedButton(onClick = onEditDay) { Text("Edit day") }
            }
        }
    }
}

@Composable
private fun EventRow(event: CalendarEvent, timeLeft: String?, onEdit: () -> Unit, onRemove: () -> Unit) {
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
        Column(modifier = Modifier.weight(1f)) {
            Text(event.text)
            // The time of day, and on the day itself how long is left.
            event.time?.let { time ->
                Text(
                    text = if (timeLeft != null) "${formatTime(time)} · $timeLeft" else formatTime(time),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (timeLeft != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        TextButton(onClick = onEdit) { Text("Edit") }
        TextButton(onClick = onRemove) { Text("Remove") }
    }
}

@Composable
internal fun AddEventDialog(
    date: LocalDate,
    types: List<EventType>,
    existing: CalendarEvent? = null,
    onDismiss: () -> Unit,
    onSave: (EventType, String, LocalTime?) -> Unit,
    onCreateType: (EventType) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var time by remember { mutableStateOf(existing?.time) }
    var typeId by remember { mutableStateOf(existing?.type?.id ?: types.firstOrNull()?.id ?: EventType.TEST.id) }
    var text by remember { mutableStateOf(existing?.text.orEmpty()) }
    var creating by remember { mutableStateOf(false) }
    val selected = types.firstOrNull { it.id == typeId } ?: types.firstOrNull() ?: EventType.TEST
    val problem = validateEvent(text)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing != null) "Edit for ${date.format(shortDateFormat)}" else "Add for ${date.format(shortDateFormat)}") },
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
                // An optional time of day. On the day itself the app shows how long is left.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        android.app.TimePickerDialog(
                            context,
                            { _, hour, minute -> time = LocalTime.of(hour, minute) },
                            time?.hour ?: 9,
                            time?.minute ?: 0,
                            false
                        ).show()
                    }) { Text(time?.let { "Time: ${formatTime(it)}" } ?: "Add time (optional)") }
                    if (time != null) TextButton(onClick = { time = null }) { Text("Clear time") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(selected, text, time) }, enabled = problem == null) { Text("Save") }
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