package com.siva.amritatimetable.widget

import android.content.Context

/** The home-screen widget options the person can change in the app's Settings. */
object WidgetSettings {
    private const val PREFS = "settings"
    private const val KEY_VENUE = "widget_show_venue"
    private const val KEY_ALL_EVENTS = "widget_events_all"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Timetable section: show the classroom of each class. */
    fun showVenue(context: Context): Boolean = prefs(context).getBoolean(KEY_VENUE, true)

    fun setShowVenue(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_VENUE, show).apply()
    }

    /** Events section: true = every event (holidays, timetable changes, calendar), false = only my events. */
    fun showAllEvents(context: Context): Boolean = prefs(context).getBoolean(KEY_ALL_EVENTS, false)

    fun setShowAllEvents(context: Context, all: Boolean) {
        prefs(context).edit().putBoolean(KEY_ALL_EVENTS, all).apply()
    }
}
