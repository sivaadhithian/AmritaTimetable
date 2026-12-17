package com.siva.amritatimetable.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Wakes up for our own alarm, and for phone events that wipe alarms or change the time
 * (reboot, app update, clock or time zone change). Each time it simply refreshes everything.
 */
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                ScheduleNotifier.refresh(context)
                // A reboot, update or clock change wipes alarms, so the evening reminder is set again.
                // (Not on our own class ticks: they must not push a delayed 5 PM reminder to tomorrow.)
                if (intent.action != ScheduleNotifier.ACTION_TICK) EventReminderNotifier.schedule(context)
            } finally {
                pending.finish()
            }
        }
    }
}
