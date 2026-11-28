package com.cohelper.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Re-registers the reminder alarms after BOOT_COMPLETED and MY_PACKAGE_REPLACED. A stub until CH-22. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Only the two system broadcasts the manifest filters for; ignore anything else.
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        // CH-22: reschedule every enabled reminder here.
    }
}
