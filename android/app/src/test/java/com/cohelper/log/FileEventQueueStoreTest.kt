package com.cohelper.log

import com.cohelper.core.json.ContractJson
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.Risk
import com.cohelper.fakes.fixture
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals

class FileEventQueueStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val taskDone = fixture<LogEvent>("log-event.request.task-done")
    private val missed = fixture<LogEvent>("log-event.request.reminder-missed")

    /** Nulls, a line break and quotes inside a summary, and a nested payload. */
    private val awkward = LogEvent(
        event_id = "9f1c2d3e-4b5a-4c6d-8e7f-0a1b2c3d4e5f",
        task_id = null,
        kind = EventKind.SETUP_CHANGED,
        risk = Risk.HIGH,
        summary_en = "Accessibility service off\nsecond line with \"quotes\"",
        summary_parent = null,
        parent_language = Lang.TA,
        payload = buildJsonObject {
            put("item", "accessibility")
            put("ok", false)
            putJsonObject("extra") { put("n", 2) }
        },
        client_ts = "2026-11-28T10:05:00+05:30",
    )

    private fun queueFile() = File(tmp.root, "event-queue.jsonl")

    @Test
    fun saveThenLoadKeepsOrderAndFields() = runTest {
        val events = listOf(missed, awkward, taskDone)
        FileEventQueueStore(queueFile()).save(events)
        assertEquals(events, FileEventQueueStore(queueFile()).load()) // a fresh store, as after a restart
        assertEquals(3, queueFile().readLines().size) // JSON lines: one event per line
    }

    @Test
    fun missingFileLoadsAsEmpty() = runTest {
        assertEquals(emptyList(), FileEventQueueStore(queueFile()).load())
    }

    @Test
    fun saveReplacesTheWholeQueueAndLeavesNoTempFile() = runTest {
        val store = FileEventQueueStore(queueFile())
        store.save(listOf(taskDone, missed))
        store.save(listOf(missed))
        assertEquals(listOf(missed), store.load())
        assertEquals(listOf("event-queue.jsonl"), tmp.root.list()!!.toList())
        store.save(emptyList())
        assertEquals(emptyList(), store.load())
    }

    @Test
    fun aDamagedLineIsSkippedAndTheRestLoad() = runTest {
        fun line(e: LogEvent) = ContractJson.encodeToString(LogEvent.serializer(), e)
        queueFile().writeText(line(taskDone) + "\n{\"event_id\": \"cut off\n" + line(missed) + "\n")
        val warnings = mutableListOf<String>()
        assertEquals(listOf(taskDone, missed), FileEventQueueStore(queueFile(), warn = { warnings += it }).load())
        assertEquals(1, warnings.size)
    }
}
