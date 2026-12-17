package com.siva.amritatimetable.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.siva.amritatimetable.MainActivity
import com.siva.amritatimetable.R
import com.siva.amritatimetable.core.CalendarDay
import com.siva.amritatimetable.core.CalendarEvent
import com.siva.amritatimetable.core.CellShade
import com.siva.amritatimetable.core.EventType
import com.siva.amritatimetable.core.ItemKind
import com.siva.amritatimetable.core.DayOverride
import com.siva.amritatimetable.core.ReminderItem
import com.siva.amritatimetable.core.remindersOn
import com.siva.amritatimetable.core.WidgetCell
import com.siva.amritatimetable.core.SlotKind
import com.siva.amritatimetable.core.Timetable
import com.siva.amritatimetable.core.WidgetDay
import com.siva.amritatimetable.core.WidgetDayDetails
import com.siva.amritatimetable.core.WidgetEventRow
import com.siva.amritatimetable.core.WidgetMonth
import com.siva.amritatimetable.core.WidgetNav
import com.siva.amritatimetable.core.WidgetRow
import com.siva.amritatimetable.core.WidgetTab
import com.siva.amritatimetable.core.WidgetView
import com.siva.amritatimetable.core.buildWidgetDay
import com.siva.amritatimetable.core.buildWidgetDayDetails
import com.siva.amritatimetable.core.buildWidgetEvents
import com.siva.amritatimetable.core.buildWidgetMonth
import com.siva.amritatimetable.core.resetWidgetMonth
import com.siva.amritatimetable.core.resolveWidgetDate
import com.siva.amritatimetable.core.resolveWidgetMonth
import com.siva.amritatimetable.core.resolveWidgetSelected
import com.siva.amritatimetable.core.resolveWidgetTab
import com.siva.amritatimetable.core.selectWidgetDate
import com.siva.amritatimetable.core.selectWidgetTab
import com.siva.amritatimetable.core.shiftWidgetMonth
import com.siva.amritatimetable.core.shiftWidgetNav
import com.siva.amritatimetable.data.AppDatabase
import com.siva.amritatimetable.data.TimetableRepository
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

// ---- colours (a fixed light card, like the design) -----------------------------

// Glass look: the card behind everything is a translucent drawable (widget_glass_panel) and
// every tile on it is white or tinted with some transparency, so the wallpaper shows through.
// (Android widgets cannot blur what is behind them; this is the frosted-glass look without blur.)
private val PanelColor = Color(0x66FFFFFF)      // inside of the picked calendar day
private val BarColor = Color(0x59FFFFFF)        // the tab bar
private val PillColor = Color(0xCCFFFFFF)       // the selected tab
private val RowColor = Color(0x73FFFFFF)        // a class
private val CurrentColor = Color(0xC7C3C8F8)    // the slot that is on now, and today
private val ReminderColor = Color(0x99FFFFFF)   // reminders and the day card
private val EmptyColor = Color(0x2EFFFFFF)      // a free slot
private val BreakColor = Color(0x8CD3EBCB)      // lunch and break

/** Pastel colours become see-through so the glass shows. */
private fun Color.glass(): Color = copy(alpha = 0.78f)
private val TextColor = ColorProvider(Color(0xFF1D1B20))
private val SubtleColor = ColorProvider(Color(0xFF49454F))

// Same palette as the Calendar screen in the app.
private val HolidayColor = Color(0xFFFFCDD2)
private val WeekendColor = Color(0xFFFFEBEE)
private val OverrideColor = Color(0xFFE0E0E0)
private val SelectedRingColor = Color(0xFF5B5FC7)
private val DayOffTextColor = ColorProvider(Color(0xFFB3261E))

/** A calendar day further than this from today can't be opened in the Timetable tab. */
private const val OPEN_DAY_LIMIT = 60

// Rough heights (dp) used to decide whether a list fits without scrolling. Generous on purpose.
private const val FRAME_DP = 24 + 40 + 6 + 6   // padding + tab bar + gaps
private const val DATE_HEADER_DP = 40
private const val NOTE_DP = 16
private const val ROW_GAP_DP = 7      // the little space between one class row and the next
private const val ROW_PAD_DP = 8      // space above and below the text inside a class box
private const val CLASS_ROW_DP = 33 + 2 * ROW_PAD_DP + ROW_GAP_DP   // text height + the box padding + the gap
private const val SIDE_DP = 22        // width of the slot number on the left
private const val TIME_DP = 48        // width of the time column in the right-hand corner
private const val REMINDER_DP = 12   // one very small line under the class name
private const val ROOM_DP = 12        // the classroom line under the class name
private const val EVENTS_TITLE_DP = 34
private const val EVENT_ROW_DP = 58

// Saved per widget in Glance state. Changing it redraws a widget that is already running.
private val NavDateKey = stringPreferencesKey("nav_on")
private val NavOffsetKey = intPreferencesKey("nav_offset")
private val RefreshKey = longPreferencesKey("refreshed_at")
private val TabKey = stringPreferencesKey("view_tab")
private val MonthOffsetKey = intPreferencesKey("view_month_offset")
private val ViewDateKey = stringPreferencesKey("view_on")
private val SelectedKey = stringPreferencesKey("view_selected")

private fun Preferences.widgetNav(): WidgetNav? {
    val savedOn = this[NavDateKey] ?: return null
    return runCatching { WidgetNav(this[NavOffsetKey] ?: 0, LocalDate.parse(savedOn)) }.getOrNull()
}

private fun Preferences.widgetView(): WidgetView? {
    val savedOn = this[ViewDateKey] ?: return null
    return runCatching {
        val tab = WidgetTab.entries.firstOrNull { it.name == this[TabKey] } ?: WidgetTab.TIMETABLE
        val selected = this[SelectedKey]?.let { LocalDate.parse(it) }
        WidgetView(tab, this[MonthOffsetKey] ?: 0, LocalDate.parse(savedOn), selected)
    }.getOrNull()
}

private fun MutablePreferences.saveView(view: WidgetView) {
    this[TabKey] = view.tab.name
    this[MonthOffsetKey] = view.monthOffset
    this[ViewDateKey] = view.setOn.toString()
    val selected = view.selected
    if (selected != null) this[SelectedKey] = selected.toString() else this.remove(SelectedKey)
}

/**
 * The widget's real height in dp, read from Android (one cheap call). Used only to decide whether a
 * list fits without scrolling. Falls back to a small widget if Android does not say.
 */
private fun widgetHeightDp(context: Context, id: GlanceId): Float = runCatching {
    val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
    val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
    val portrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
    val key = if (portrait) {
        AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
    } else {
        AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
    }
    options.getInt(key, 0).takeIf { it > 0 }?.toFloat() ?: 250f
}.getOrDefault(250f)

/** Everything the widget reads from the database for its first frame. */
private class Loaded(
    val timetable: Timetable,
    val calendar: Map<LocalDate, CalendarDay>,
    val names: Map<String, String>,
    val reminders: Map<String, List<ReminderItem>>,
    val events: List<CalendarEvent>,
    val overrides: List<DayOverride>
)

/**
 * The last data the widget showed, kept in memory. When Android restarts the widget's session (every tap
 * after it has been idle), the first frame is drawn from this straight away, and the live database values
 * replace it a moment later only if something changed.
 */
private object WidgetCache {
    @Volatile var last: Loaded? = null
}

/**
 * The home-screen widget. Three tabs: Timetable (one day, with arrows), Events (what is coming
 * up) and Calendar (a month grid, with arrows). Tap a tab to switch; every list scrolls up and down.
 */
class TimetableWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = TimetableRepository(AppDatabase.get(context))
        val timetableFlow = repo.observeTimetable()
        val calendarFlow = repo.observeCalendar()
        val namesFlow = repo.observeCourseNames()
        val remindersFlow = repo.observeReminderItems()
        val eventsFlow = repo.observeEvents()
        val overridesFlow = repo.observeDayOverrides()

        // Load once up front (all five at the same time) so the first frame is never blank.
        val first = WidgetCache.last ?: coroutineScope {
            val t = async { timetableFlow.first() }
            val c = async { calendarFlow.first() }
            val n = async { namesFlow.first() }
            val r = async { remindersFlow.first() }
            val e = async { eventsFlow.first() }
            val o = async { overridesFlow.first() }
            Loaded(t.await(), c.await(), n.await(), r.await(), e.await(), o.await())
        }.also { WidgetCache.last = it }
        val firstTimetable = first.timetable
        val firstCalendar = first.calendar
        val firstNames = first.names
        val firstReminders = first.reminders
        val firstEvents = first.events
        val firstOverrides = first.overrides

        // The intent that opens the app when the arrow in the top corner is tapped.
        val openApp = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        // provideGlance is not run again while the widget is active, so everything that
        // can change has to be read inside provideContent.
        provideContent {
            val timetable by timetableFlow.collectAsState(firstTimetable)
            val calendar by calendarFlow.collectAsState(firstCalendar)
            val names by namesFlow.collectAsState(firstNames)
            val reminders by remindersFlow.collectAsState(firstReminders)
            val events by eventsFlow.collectAsState(firstEvents)
            val overrides by overridesFlow.collectAsState(firstOverrides)
            SideEffect { WidgetCache.last = Loaded(timetable, calendar, names, reminders, events, overrides) }
            val state = currentState<Preferences>()
            val height = widgetHeightDp(context, id)

            val now = LocalDateTime.now()
            val today = now.toLocalDate()
            // Reading RefreshKey makes a scheduled refresh redraw the current-class highlight.
            key(state[RefreshKey]) {
                val view = state.widgetView()
                val tab = resolveWidgetTab(view, today)
                // The Settings options. Read here, so a change shows as soon as the widget is redrawn.
                val showVenue = WidgetSettings.showVenue(context)
                val allEvents = WidgetSettings.showAllEvents(context)
                WidgetFrame(tab, openApp) {
                    when (tab) {
                        WidgetTab.TIMETABLE -> {
                            val date = resolveWidgetDate(state.widgetNav(), today)
                            TimetableContent(
                                buildWidgetDay(date, now, timetable, calendar, names, remindersOn(date, reminders), overrides, showVenue),
                                height
                            )
                        }
                        WidgetTab.EVENTS ->
                            EventsContent(
                                buildWidgetEvents(calendar, events, today, yourEventsOnly = !allEvents, now = now),
                                height,
                                allEvents
                            )
                        WidgetTab.CALENDAR -> {
                            val selected = resolveWidgetSelected(view, today)
                            CalendarContent(
                                month = buildWidgetMonth(
                                    resolveWidgetMonth(view, today), today, calendar, events, selected
                                ),
                                today = today,
                                selected = selected,
                                details = buildWidgetDayDetails(selected, calendar, events)
                            )
                        }
                    }
                }
            }
        }
    }

    /** Redraws every placed widget, whether or not it is currently active. */
    suspend fun refreshAll(context: Context) {
        GlanceAppWidgetManager(context).getGlanceIds(TimetableWidget::class.java).forEach { id ->
            updateAppWidgetState(context, id) { it[RefreshKey] = System.currentTimeMillis() }
            update(context, id)
        }
    }
}

// ---- actions ---------------------------------------------------------------------

/** Runs when a day arrow (or the date) in the Timetable tab is tapped. */
class ShiftDayAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { state ->
            if (parameters[ResetKey] == true) {
                state.remove(NavDateKey)
                state.remove(NavOffsetKey)
            } else {
                val nav = shiftWidgetNav(state.widgetNav(), LocalDate.now(), parameters[DeltaKey] ?: 0)
                state[NavDateKey] = nav.setOn.toString()
                state[NavOffsetKey] = nav.offsetDays
            }
        }
        TimetableWidget().update(context, glanceId)
    }

    companion object {
        val DeltaKey = ActionParameters.Key<Int>("delta")
        val ResetKey = ActionParameters.Key<Boolean>("reset")
    }
}

/** Runs when a tab is tapped. */
class SelectTabAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val tab = WidgetTab.entries.firstOrNull { it.name == parameters[TabNameKey] } ?: WidgetTab.TIMETABLE
        updateAppWidgetState(context, glanceId) { state ->
            state.saveView(selectWidgetTab(state.widgetView(), LocalDate.now(), tab))
        }
        TimetableWidget().update(context, glanceId)
    }

    companion object {
        val TabNameKey = ActionParameters.Key<String>("tab")
    }
}

/** Runs when a month arrow (or the month name) in the Calendar tab is tapped. */
class ShiftMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { state ->
            val today = LocalDate.now()
            val view = state.widgetView()
            state.saveView(
                if (parameters[ResetKey] == true) {
                    resetWidgetMonth(view, today)
                } else {
                    shiftWidgetMonth(view, today, parameters[DeltaKey] ?: 0)
                }
            )
        }
        TimetableWidget().update(context, glanceId)
    }

    companion object {
        val DeltaKey = ActionParameters.Key<Int>("month_delta")
        val ResetKey = ActionParameters.Key<Boolean>("month_reset")
    }
}

/** Runs when a day in the Calendar tab is tapped: its events show under the grid. */
class SelectDayAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val date = runCatching { LocalDate.parse(parameters[DateKey]) }.getOrNull() ?: return
        updateAppWidgetState(context, glanceId) { state ->
            state.saveView(selectWidgetDate(state.widgetView(), LocalDate.now(), date))
        }
        TimetableWidget().update(context, glanceId)
    }

    companion object {
        val DateKey = ActionParameters.Key<String>("date")
    }
}

/** Runs when "Timetable ›" in the Calendar tab's day card is tapped: opens that day in the Timetable tab. */
class OpenDayAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val offset = parameters[OffsetKey] ?: 0
        updateAppWidgetState(context, glanceId) { state ->
            val today = LocalDate.now()
            state[NavDateKey] = today.toString()
            state[NavOffsetKey] = offset
            state.saveView(selectWidgetTab(state.widgetView(), today, WidgetTab.TIMETABLE))
        }
        TimetableWidget().update(context, glanceId)
    }

    companion object {
        val OffsetKey = ActionParameters.Key<Int>("day_offset")
    }
}

// ---- layout: the frame with the tab bar ---------------------------------------------

@Composable
private fun WidgetFrame(selected: WidgetTab, openApp: Intent, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_glass_panel), ContentScale.FillBounds)
            .padding(12.dp)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier
                    .defaultWeight()
                    .background(BarColor)
                    .cornerRadius(18.dp)
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetTab.entries.forEach { tab -> TabButton(tab, tab == selected) }
            }
            Text(
                text = "↗",
                modifier = GlanceModifier
                    .padding(start = 8.dp, end = 2.dp)
                    .clickable(actionStartActivity(openApp)),
                style = TextStyle(color = TextColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            )
        }
        Spacer(modifier = GlanceModifier.height(6.dp))
        content()
    }
}

@Composable
private fun RowScope.TabButton(tab: WidgetTab, isSelected: Boolean) {
    val base = GlanceModifier
        .defaultWeight()
        .clickable(
            actionRunCallback<SelectTabAction>(
                actionParametersOf(SelectTabAction.TabNameKey to tab.name)
            )
        )
    Box(
        modifier = base
            .background(if (isSelected) PillColor else Color.Transparent)
            .cornerRadius(15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = tab.label,
            maxLines = 1,
            modifier = GlanceModifier.padding(horizontal = 4.dp, vertical = 9.dp),
            style = TextStyle(
                color = TextColor,
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                textAlign = TextAlign.Center
            )
        )
    }
}

// ---- tab 1: Timetable ----------------------------------------------------------

@Composable
private fun TimetableContent(day: WidgetDay, heightDp: Float) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavArrow(
            symbol = "‹",
            action = actionRunCallback<ShiftDayAction>(actionParametersOf(ShiftDayAction.DeltaKey to -1))
        )
        Text(
            text = day.dateLabel,
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(
                    actionRunCallback<ShiftDayAction>(
                        actionParametersOf(ShiftDayAction.ResetKey to true)
                    )
                ),
            style = TextStyle(
                color = TextColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        )
        NavArrow(
            symbol = "›",
            action = actionRunCallback<ShiftDayAction>(actionParametersOf(ShiftDayAction.DeltaKey to 1))
        )
    }

    if (day.note != null) {
        Text(
            text = day.note,
            modifier = GlanceModifier.fillMaxWidth(),
            style = TextStyle(color = SubtleColor, fontSize = 12.sp, textAlign = TextAlign.Center)
        )
    }
    Spacer(modifier = GlanceModifier.height(6.dp))

    if (day.message != null) {
        Text(
            text = day.message,
            modifier = GlanceModifier.fillMaxWidth().padding(vertical = 16.dp),
            style = TextStyle(color = SubtleColor, fontSize = 14.sp, textAlign = TextAlign.Center)
        )
    } else {
        // A plain column redraws instantly; the scrolling list is only used when the classes
        // would not fit in the widget.
        val needed = day.rows.sumOf {
            CLASS_ROW_DP + (if (it.reminders.isEmpty()) 0 else REMINDER_DP) + (if (it.room.isEmpty()) 0 else ROOM_DP)
        }
        val room = heightDp - FRAME_DP - DATE_HEADER_DP - (if (day.note != null) NOTE_DP else 0)
        if (needed <= room) {
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                day.rows.forEach { row -> ClassItem(row) }
            }
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxWidth()) {
                items(day.rows) { row -> ClassItem(row) }
            }
        }
    }
}

@Composable
private fun NavArrow(symbol: String, action: androidx.glance.action.Action) {
    Text(
        text = symbol,
        modifier = GlanceModifier
            .padding(horizontal = 22.dp, vertical = 6.dp)
            .clickable(action),
        style = TextStyle(color = TextColor, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    )
}

@Composable
private fun ClassItem(row: WidgetRow) {
    // Every slot is a box: a class, "-" when the slot is free, and Lunch / Break in green.
    val background = when {
        row.isCurrent -> CurrentColor
        row.kind == SlotKind.LUNCH || row.kind == SlotKind.BREAK -> BreakColor
        row.kind == SlotKind.EMPTY || row.kind == SlotKind.CANCELLED -> EmptyColor
        else -> RowColor
    }
    val titleColor = if (row.kind == SlotKind.EMPTY || row.kind == SlotKind.CANCELLED) SubtleColor else TextColor
    Column(modifier = GlanceModifier.fillMaxWidth().padding(bottom = ROW_GAP_DP.dp)) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(background)
                .cornerRadius(14.dp)
                .padding(horizontal = 10.dp, vertical = ROW_PAD_DP.dp)
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: the slot number. Middle: the course name, the classroom and any reminder,
                // centred in the space between the two sides. Right: the time, start above end.
                Text(
                    text = row.slotNumber,
                    modifier = GlanceModifier.width(SIDE_DP.dp),
                    maxLines = 1,
                    style = TextStyle(color = SubtleColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
                Column(
                    modifier = GlanceModifier.defaultWeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (row.isCurrent) "▶ ${row.title}" else row.title,
                        modifier = GlanceModifier.fillMaxWidth(),
                        maxLines = 1,
                        style = TextStyle(
                            color = titleColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    )
                    // The classroom, right under the course name.
                    if (row.room.isNotEmpty()) {
                        Text(
                            text = row.room,
                            modifier = GlanceModifier.fillMaxWidth(),
                            maxLines = 1,
                            style = TextStyle(color = SubtleColor, fontSize = 11.sp, textAlign = TextAlign.Center)
                        )
                    }
                    // The reminders are one very small line under that, not a box of their own.
                    if (row.reminders.isNotEmpty()) {
                        Text(
                            text = row.reminders.joinToString(" · "),
                            modifier = GlanceModifier.fillMaxWidth(),
                            maxLines = 1,
                            style = TextStyle(color = SubtleColor, fontSize = 9.sp, textAlign = TextAlign.Center)
                        )
                    }
                }
                // The time in the right-hand corner: when the class starts, and under it when it ends.
                // One text view with two lines, not a column of two, so the row has fewer views to draw.
                Text(
                    text = row.timeText.replace(" – ", "\n"),
                    modifier = GlanceModifier.width(TIME_DP.dp),
                    maxLines = 2,
                    style = TextStyle(color = SubtleColor, fontSize = 10.sp, textAlign = TextAlign.End)
                )
            }
        }
    }
}

// ---- tab 2: Events ------------------------------------------------------------------

/** Holidays and timetable changes have fixed colours; an event takes the colour of its type. */
private fun rowColor(kind: ItemKind, colorArgb: Int?): Color = when (kind) {
    ItemKind.HOLIDAY -> HolidayColor.glass()
    ItemKind.TIMETABLE_CHANGE -> OverrideColor.glass()
    ItemKind.EVENT -> (colorArgb?.let { Color(it) } ?: OverrideColor).glass()
}

@Composable
private fun EventsContent(rows: List<WidgetEventRow>, heightDp: Float, allEvents: Boolean = false) {
    Text(
        text = if (allEvents) "All events" else "My events",
        modifier = GlanceModifier.fillMaxWidth().padding(bottom = 6.dp),
        style = TextStyle(
            color = TextColor,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    )
    if (rows.isEmpty()) {
        Text(
            text = "Nothing coming up",
            modifier = GlanceModifier.fillMaxWidth().padding(vertical = 16.dp),
            style = TextStyle(color = SubtleColor, fontSize = 14.sp, textAlign = TextAlign.Center)
        )
    } else if (rows.size * EVENT_ROW_DP <= heightDp - FRAME_DP - EVENTS_TITLE_DP) {
        Column(modifier = GlanceModifier.fillMaxWidth()) {
            rows.forEach { row -> EventItem(row) }
        }
    } else {
        LazyColumn(modifier = GlanceModifier.fillMaxWidth()) {
            items(rows) { row -> EventItem(row) }
        }
    }
}

@Composable
private fun EventItem(row: WidgetEventRow) {
    Column(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(rowColor(row.kind, row.colorArgb))
                .cornerRadius(12.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = row.dateText,
                    style = TextStyle(color = SubtleColor, fontSize = 12.sp)
                )
                Text(
                    text = row.label,
                    maxLines = 1,
                    style = TextStyle(color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                )
            }
            Text(
                text = row.daysLeft,
                modifier = GlanceModifier.padding(start = 8.dp),
                style = TextStyle(
                    color = TextColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End
                )
            )
        }
    }
}

// ---- tab 3: Calendar ----------------------------------------------------------------

private val weekdayInitials = listOf("M", "T", "W", "T", "F", "S", "S")

private fun shadeColor(cell: WidgetCell): Color? = when (cell.shade) {
    CellShade.NONE -> null
    CellShade.HOLIDAY -> HolidayColor.glass()
    CellShade.EVENT -> cell.eventColorArgb?.let { Color(it).glass() }
    CellShade.WEEKEND -> WeekendColor.glass()
    CellShade.SATURDAY_OFF -> HolidayColor.glass()
    CellShade.OVERRIDE -> OverrideColor.glass()
}

@Composable
private fun ColumnScope.CalendarContent(
    month: WidgetMonth,
    today: LocalDate,
    selected: LocalDate,
    details: WidgetDayDetails
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavArrow(
            symbol = "‹",
            action = actionRunCallback<ShiftMonthAction>(actionParametersOf(ShiftMonthAction.DeltaKey to -1))
        )
        Text(
            text = month.title,
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(
                    actionRunCallback<ShiftMonthAction>(
                        actionParametersOf(ShiftMonthAction.ResetKey to true)
                    )
                ),
            style = TextStyle(
                color = TextColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        )
        NavArrow(
            symbol = "›",
            action = actionRunCallback<ShiftMonthAction>(actionParametersOf(ShiftMonthAction.DeltaKey to 1))
        )
    }
    Spacer(modifier = GlanceModifier.height(4.dp))

    Row(modifier = GlanceModifier.fillMaxWidth()) {
        weekdayInitials.forEach { initial ->
            Text(
                text = initial,
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = SubtleColor, fontSize = 11.sp, textAlign = TextAlign.Center)
            )
        }
    }
    Spacer(modifier = GlanceModifier.height(2.dp))

    // The grid takes the room that is left and scrolls if it must; the day card stays in view.
    LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
        items(month.weeks) { week -> WeekRow(week) }
        item { Legend(month.legend) }
    }
    Spacer(modifier = GlanceModifier.height(6.dp))
    DayDetailsCard(details, selected, today)
}

@Composable
private fun DayDetailsCard(details: WidgetDayDetails, date: LocalDate, today: LocalDate) {
    val offset = ChronoUnit.DAYS.between(today, date).toInt()
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(ReminderColor)
            .cornerRadius(12.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = details.title,
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
            if (offset in -OPEN_DAY_LIMIT..OPEN_DAY_LIMIT) {
                Text(
                    text = "Timetable ›",
                    modifier = GlanceModifier
                        .padding(start = 8.dp, top = 2.dp, bottom = 2.dp)
                        .clickable(
                            actionRunCallback<OpenDayAction>(
                                actionParametersOf(OpenDayAction.OffsetKey to offset)
                            )
                        ),
                    style = TextStyle(color = TextColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                )
            }
        }
        // The "nothing on" message uses the same box as a real line, just with no colour.
        val shown: List<Pair<String, Color>> =
            if (details.lines.isEmpty()) {
                listOf(details.emptyText to Color.Transparent)
            } else {
                details.lines.map { it.label to rowColor(it.kind, it.colorArgb) }
            }
        shown.forEach { (label, colour) ->
            Text(
                text = label,
                maxLines = 1,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(top = 3.dp)
                    .background(colour)
                    .cornerRadius(8.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                style = TextStyle(color = TextColor, fontSize = 12.sp)
            )
        }
        if (details.hiddenCount > 0) {
            Text(
                text = "+${details.hiddenCount} more · see the Events tab",
                modifier = GlanceModifier.padding(top = 3.dp),
                style = TextStyle(color = SubtleColor, fontSize = 11.sp)
            )
        }
    }
}

@Composable
private fun WeekRow(week: List<WidgetCell?>) {
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        week.forEach { cell -> DayBox(cell, GlanceModifier.defaultWeight()) }
    }
}

@Composable
private fun DayBox(cell: WidgetCell?, modifier: GlanceModifier) {
    // Kept as small as possible (3 views per day): the more views, the slower every redraw.
    // An empty cell (before the 1st / after the last day) is built exactly like a real one, with
    // nothing coloured and a tap that does nothing. Android reuses the widget's views between
    // redraws and only changes what is set, so every property is set on every cell, every time
    // (Transparent when "off"). Otherwise an old ring or colour would stay behind.
    val fill = cell?.let { shadeColor(it) ?: if (it.isToday) CurrentColor else null }
    val selected = cell?.isSelected == true
    val today = cell?.isToday == true

    // The picked day gets a ring: an indigo box with the day's own colour inset inside it.
    Box(
        modifier = modifier
            .height(34.dp)
            .background(if (selected) SelectedRingColor else Color.Transparent)
            .cornerRadius(8.dp)
            .padding(2.dp)
            .clickable(
                actionRunCallback<SelectDayAction>(
                    actionParametersOf(SelectDayAction.DateKey to (cell?.date?.toString() ?: ""))
                )
            )
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(fill ?: if (selected) PanelColor else Color.Transparent)
                .cornerRadius(if (selected) 6.dp else 8.dp),
            contentAlignment = Alignment.Center
        ) {
            // A date that follows another weekday's timetable shows that day, like MON.
            val label = cell?.label.orEmpty()
            val dayOff = cell?.shade == CellShade.HOLIDAY || cell?.shade == CellShade.WEEKEND ||
                    cell?.shade == CellShade.SATURDAY_OFF
            Text(
                text = if (label.isNotEmpty()) label else cell?.date?.dayOfMonth?.toString() ?: "",
                style = TextStyle(
                    color = if (dayOff) DayOffTextColor else TextColor,
                    fontSize = if (label.isNotEmpty()) 10.sp else 13.sp,
                    fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
                    textDecoration = if (today) TextDecoration.Underline else TextDecoration.None,
                    textAlign = TextAlign.Center
                )
            )
        }
    }
}

@Composable
private fun Legend(types: List<EventType>) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Only the types on this month's dates, and at most four so the key stays on one line.
        types.take(4).forEach { LegendItem(it.name, Color(it.colorArgb)) }
        LegendItem("Holiday", HolidayColor)
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(
        modifier = GlanceModifier.padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = GlanceModifier.size(10.dp).background(color).cornerRadius(3.dp)) {}
        Text(
            text = " $label",
            style = TextStyle(color = SubtleColor, fontSize = 11.sp)
        )
    }
}