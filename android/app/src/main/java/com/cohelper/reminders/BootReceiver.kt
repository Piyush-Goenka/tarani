package com.cohelper.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.cohelper.appGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Registers the reminder alarms again after BOOT_COMPLETED and MY_PACKAGE_REPLACED, because Android forgets
 * every alarm on a reboot. Escalation steps already queued survive by themselves (WorkManager keeps them).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Only the two system broadcasts the manifest filters for; ignore anything else.
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val graph = context.appGraph
        val pending = goAsync()
        graph.appScope.launch {
            try {
                graph.reminders.rescheduleAllWhenLoaded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "could not register the reminder alarms after ${intent.action}", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "CoHelperReminders"
    }
}
