package com.cohelper.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Receives the reminder alarms (not exported). A stub until CH-22. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}
