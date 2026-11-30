package com.cohelper.reminders

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * A [ReminderStateStore] on a file in a temporary folder, the way the phone keeps it. DataStore allows one
 * open store per file at a time, so [close] this one before opening the same file again.
 */
class TempReminderStore(dir: File, name: String = "reminders.preferences_pb") : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val file = File(dir, name)

    val store = ReminderStateStore(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }))

    override fun close() = runBlocking { scope.coroutineContext[Job]!!.cancelAndJoin() }
}
