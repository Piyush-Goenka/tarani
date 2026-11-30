package com.cohelper.log

import com.cohelper.core.json.ContractJson
import com.cohelper.core.model.LogEvent
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Where [QueuedEventLog] keeps the events that have not reached /log-action yet, oldest first. */
interface EventQueueStore {
    /** The saved events, oldest first, or an empty list when nothing is saved. */
    suspend fun load(): List<LogEvent>

    /** Replaces everything saved with [events]. */
    suspend fun save(events: List<LogEvent>)
}

/**
 * [EventQueueStore] as a JSON-lines file: one LogEvent per line in its wire format ([ContractJson]),
 * UTF-8. JSON escapes line breaks inside strings, so an event never spans two lines.
 *
 * [save] writes the whole queue to a temp file next to [file], syncs it to disk, then renames it over
 * [file]: a crash mid-write leaves the old queue or the new one, never half of one. A line that does
 * not decode is skipped and reported through [warn], so one damaged line never loses the rest of the
 * queue. File work runs on [io].
 */
class FileEventQueueStore(
    private val file: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val warn: (String) -> Unit = {},
) : EventQueueStore {

    private val temp = File(file.absoluteFile.parentFile, file.name + ".tmp")
    private val mutex = Mutex()

    override suspend fun load(): List<LogEvent> = mutex.withLock {
        withContext(io) {
            if (!file.isFile) return@withContext emptyList()
            file.readLines(Charsets.UTF_8).mapIndexedNotNull { index, line ->
                if (line.isBlank()) return@mapIndexedNotNull null
                try {
                    ContractJson.decodeFromString(LogEvent.serializer(), line)
                } catch (e: IllegalArgumentException) { // SerializationException is one
                    warn("${file.name} line ${index + 1} skipped: ${e.message}")
                    null
                }
            }
        }
    }

    override suspend fun save(events: List<LogEvent>) {
        mutex.withLock {
            withContext(io) {
                temp.parentFile?.mkdirs()
                FileOutputStream(temp).use { out ->
                    val writer = out.bufferedWriter(Charsets.UTF_8)
                    for (event in events) {
                        writer.write(ContractJson.encodeToString(LogEvent.serializer(), event))
                        writer.write("\n")
                    }
                    writer.flush()
                    out.fd.sync()
                }
                // rename(2): atomically replaces the old file.
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
            }
        }
    }
}
