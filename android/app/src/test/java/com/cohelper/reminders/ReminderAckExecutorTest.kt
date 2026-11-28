package com.cohelper.reminders

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.ReminderAckSlots
import com.cohelper.core.model.Risk
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeIdSource
import com.cohelper.fakes.RecordingEventLog
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ReminderAckExecutorTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var temp: TempReminderStore
    private val store get() = temp.store

    private val clock = FakeClock() // 10:00 India time
    private val log = RecordingEventLog()
    private val events = EventFactory(clock, FakeIdSource())

    /** What onTaken received: the module cancels both pieces of work, the notification and the speech there. */
    private val stopped = mutableListOf<Occurrence>()

    @Before
    fun open() {
        temp = TempReminderStore(tmp.root)
    }

    @After
    fun close() = temp.close()

    private fun executor() = ReminderAckExecutor(store, log, events, DefaultPhrases, onTaken = { stopped += it })

    private fun ack(taken: Boolean = true, lang: Lang = Lang.HI) = TaskContext(
        taskId = "task-1",
        intent = Intent.REMINDER_ACK,
        slots = encodeSlots(ReminderAckSlots(taken)),
        lang = lang,
        rehearsal = true,
        spendingCapInr = 1500,
    )

    @Test
    fun latestFiredOccurrenceIsMarkedTaken() = runBlocking {
        val morning = ReminderMath.occurrenceId("rem-1", clock.millis - 2 * 3_600_000)
        val latest = ReminderMath.occurrenceId("rem-2", clock.millis)
        store.markFired(morning, "Sugar ki dawai")
        store.markFired(latest, "BP ki dawai")

        val outcome = executor().run(ack())

        assertTrue(store.isTaken(latest))
        assertFalse(store.isTaken(morning))
        assertEquals(listOf("reminder_taken"), log.kinds())
        val e = log.events.single()
        assertEquals(Risk.NONE, e.risk)
        assertEquals("Medicine taken: BP ki dawai", e.summary_en)
        assertEquals("rem-2", e.payload["reminder_id"]?.jsonPrimitive?.content)
        assertEquals("2026-11-28T10:00:00+05:30", e.payload["fired_at"]?.jsonPrimitive?.content)
        assertEquals(listOf(latest), stopped.map { it.id })
        // Blank: the conversation already spoke the model's reply before running this executor.
        assertEquals("", assertIs<TaskOutcome.Done>(outcome).sayParent)
    }

    @Test
    fun nothingFiredFailsWithTryAgain() = runBlocking {
        val outcome = executor().run(ack(lang = Lang.HI))

        assertEquals(TaskOutcome.Failed("no_reminder", DefaultPhrases.get(PhraseKey.TRY_AGAIN, Lang.HI)), outcome)
        assertTrue(log.events.isEmpty())
        assertTrue(stopped.isEmpty())
    }

    @Test
    fun sayingItTwiceLogsOnce() = runBlocking {
        val occ = ReminderMath.occurrenceId("rem-1", clock.millis)
        store.markFired(occ, "BP ki dawai")

        executor().run(ack())
        val second = executor().run(ack())

        assertEquals(listOf("reminder_taken"), log.kinds())
        assertEquals(1, stopped.size)
        assertEquals("", assertIs<TaskOutcome.Done>(second).sayParent)
    }

    @Test
    fun notTakenYetLeavesTheReminderRunning() = runBlocking {
        val occ = ReminderMath.occurrenceId("rem-1", clock.millis)
        store.markFired(occ, "BP ki dawai")

        val outcome = executor().run(ack(taken = false))

        assertFalse(store.isTaken(occ))
        assertTrue(log.events.isEmpty())
        assertTrue(stopped.isEmpty())
        assertEquals("", assertIs<TaskOutcome.Done>(outcome).sayParent)
    }

    @Test
    fun unreadableSlotsChangeNothing() = runBlocking {
        val occ = ReminderMath.occurrenceId("rem-1", clock.millis)
        store.markFired(occ, "BP ki dawai")

        val outcome = executor().run(ack().copy(slots = JsonObject(emptyMap())))

        assertEquals(TaskOutcome.Failed("bad_slots", DefaultPhrases.get(PhraseKey.TRY_AGAIN, Lang.HI)), outcome)
        assertFalse(store.isTaken(occ))
        assertTrue(log.events.isEmpty())
    }

    @Test
    fun buttonAndNotificationAcknowledgeOnce() = runBlocking {
        // "Le liya" on the card and the notification's action both go through acknowledge().
        val occurrence = Occurrence(ReminderMath.occurrenceId("rem-1", clock.millis), "rem-1", "BP ki dawai", clock.millis)
        store.markFired(occurrence.id, occurrence.label)

        assertTrue(executor().acknowledge(occurrence, Lang.EN))
        assertFalse(executor().acknowledge(occurrence, Lang.EN))

        assertEquals(listOf("reminder_taken"), log.kinds())
        assertEquals("BP ki dawai: Taken", log.events.single().summary_parent)
        assertEquals(Lang.EN, log.events.single().parent_language)
        assertEquals(listOf(occurrence.copy(taken = true)), stopped)
    }
}
