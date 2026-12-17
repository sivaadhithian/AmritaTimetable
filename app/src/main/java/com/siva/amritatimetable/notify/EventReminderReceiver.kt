package com.siva.amritatimetable.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Wakes up at about 5 PM each day and sends "Tomorrow: ..." when the student has an event the next day. */
class EventReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                EventReminderNotifier.onAlarm(context)
            } finally {
                pending.finish()
            }
        }
    }
}
