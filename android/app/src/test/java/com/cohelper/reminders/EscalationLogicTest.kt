package com.cohelper.reminders

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Lang
import com.cohelper.core.model.Risk
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Reminder
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeIdSource
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EscalationLogicTest {

    private val clock = FakeClock() // 2026-11-28 10:00 India time
    private val events = EventFactory(clock, FakeIdSource())
    private val reminder = Reminder("rem-1", "BP ki dawai", listOf("09:40"))
    private val firedAt = clock.millis - 20 * 60_000 // 09:40, twenty minutes ago

    @Test
    fun missedLogsHighRisk() {
        val e = assertNotNull(EscalationLogic.missedEvent(false, reminder, Lang.HI, events, DefaultPhrases, firedAt))
        assertEquals(EventKind.REMINDER_MISSED, e.kind)
        assertEquals(Risk.HIGH, e.risk)
        assertEquals("Missed medicine: BP ki dawai", e.summary_en)
        assertEquals(DefaultPhrases.get(PhraseKey.REMINDER_MISSED, Lang.HI, "BP ki dawai"), e.summary_parent)
        assertEquals(Lang.HI, e.parent_language)
        assertNull(e.task_id)
        assertEquals(
            buildJsonObject {
                put("reminder_id", "rem-1")
                put("label", "BP ki dawai")
                put("fired_at", "2026-11-28T09:40:00+05:30")
            },
            e.payload,
        )
    }

    @Test
    fun takenLogsNothing() =
        assertNull(EscalationLogic.missedEvent(true, reminder, Lang.HI, events, DefaultPhrases, firedAt))

    @Test
    fun repeatOnlyWhenNotTaken() {
        assertTrue(EscalationLogic.shouldRepeat(taken = false))
        assertFalse(EscalationLogic.shouldRepeat(taken = true))
    }

    @Test
    fun firedAndTakenDescribeTheSameOccurrence() {
        // The dashboard counts an occurrence once, by reminder_id plus fired_at, so all three events share both.
        val firedAtWithMillis = clock.millis - 2 * 3_600_000 + 212 // 08:00:00.212
        val fired = ReminderEvents.fired(events, DefaultPhrases, Lang.HI, "rem-1", "BP ki dawai", firedAtWithMillis)
        val taken = ReminderEvents.taken(events, DefaultPhrases, Lang.HI, "rem-1", "BP ki dawai", firedAtWithMillis)
        val missed = ReminderEvents.missed(events, DefaultPhrases, Lang.HI, "rem-1", "BP ki dawai", firedAtWithMillis)

        assertEquals(
            listOf(EventKind.REMINDER_FIRED, EventKind.REMINDER_TAKEN, EventKind.REMINDER_MISSED),
            listOf(fired.kind, taken.kind, missed.kind),
        )
        assertEquals(listOf(Risk.NONE, Risk.NONE, Risk.HIGH), listOf(fired.risk, taken.risk, missed.risk))
        assertEquals(fired.payload, taken.payload)
        assertEquals(fired.payload, missed.payload)
        assertEquals("2026-11-28T08:00:00.212+05:30", fired.payload["fired_at"].toString().trim('"'))
        assertEquals("Reminder: BP ki dawai", fired.summary_en)
        assertEquals(DefaultPhrases.get(PhraseKey.REMINDER_PROMPT, Lang.HI, "BP ki dawai"), fired.summary_parent)
        assertEquals("Medicine taken: BP ki dawai", taken.summary_en)
        assertEquals("BP ki dawai: ले लिया", taken.summary_parent)
        assertEquals(listOf(null, null, null), listOf(fired.task_id, taken.task_id, missed.task_id))
    }

    @Test
    fun workerInputRoundTrips() {
        val occurrence = Occurrence("rem-1@1764300600212", "rem-1", "BP ki dawai", 1_764_300_600_212)
        val data = EscalationQueue.dataOf(EscalationStep.MISSED, occurrence)
        assertEquals(EscalationStep.MISSED, EscalationQueue.stepOf(data))
        assertEquals(occurrence, EscalationQueue.occurrenceOf(data))
        assertEquals("repeat-rem-1@1764300600212", EscalationQueue.repeatWorkName(occurrence.id))
        assertEquals("missed-rem-1@1764300600212", EscalationQueue.missedWorkName(occurrence.id))
    }
}
