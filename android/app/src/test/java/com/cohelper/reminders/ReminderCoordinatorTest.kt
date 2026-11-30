package com.cohelper.reminders

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.Lang
import com.cohelper.core.model.Risk
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Reminder
import com.cohelper.core.ports.Role
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeIdSource
import com.cohelper.fakes.FakeSettingsStore
import com.cohelper.fakes.FakeSpeechOutput
import com.cohelper.fakes.RecordingEventLog
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The card's "when an alarm fires" sequence and both escalation steps, with the Android side recorded. */
class ReminderCoordinatorTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var temp: TempReminderStore

    private val scheduledAt = OffsetDateTime.parse("2026-11-28T08:00:00+05:30").toInstant().toEpochMilli()
    private val firedAt = scheduledAt + 212 // alarms arrive a few milliseconds after their minute
    private val clock = FakeClock(firedAt)
    private val log = RecordingEventLog()
    private val speech = FakeSpeechOutput()
    private val effects = RecordingEffects()
    private val errors = mutableListOf<String>()

    private val bp = Reminder("rem-1", "BP ki dawai", listOf("08:00", "20:00"))
    private val settings = FakeSettingsStore(
        AppSettings(role = Role.PARENT, homeLanguage = Lang.HI, reminders = listOf(bp), demoTimings = true),
    )

    private val prompt = DefaultPhrases.get(PhraseKey.REMINDER_PROMPT, Lang.HI, "BP ki dawai")
    private val repeat = DefaultPhrases.get(PhraseKey.REMINDER_REPEAT, Lang.HI, "BP ki dawai")
    private val takenLabel = DefaultPhrases.get(PhraseKey.REMINDER_TAKEN_LABEL, Lang.HI)
    private val occId = "rem-1@$firedAt"

    @Before
    fun open() {
        temp = TempReminderStore(tmp.root)
    }

    @After
    fun close() = temp.close()

    private fun coordinator() = ReminderCoordinator(
        store = temp.store,
        log = log,
        events = EventFactory(clock, FakeIdSource()),
        phrases = DefaultPhrases,
        settings = settings,
        clock = clock,
        speech = speech,
        effects = effects,
        onError = { what, _ -> errors += what },
    )

    private fun alarm(id: String = "rem-1", label: String = "BP ki dawai", oneShot: Boolean = false, forceDemo: Boolean = false) =
        ReminderAlarm(id, label, scheduledAt, oneShot = oneShot, forceDemo = forceDemo)

    @Test
    fun alarmRunsEveryStepInOrder() = runBlocking {
        val occurrence = assertNotNull(coordinator().onAlarm(alarm()))

        assertEquals(Occurrence(occId, "rem-1", "BP ki dawai", firedAt), occurrence)
        // 1. fired and logged
        assertEquals(occId, temp.store.latestFired())
        assertFalse(temp.store.isTaken(occId))
        assertEquals(listOf("reminder_fired"), log.kinds())
        assertEquals(Risk.NONE, log.events.single().risk)
        assertEquals("2026-11-28T08:00:00.212+05:30", log.events.single().payload["fired_at"]?.jsonPrimitive?.content)
        // 2 to 5. the card, the voice, both escalation steps (demo timings), then the next alarm
        assertEquals(
            listOf(
                "show $occId [$takenLabel] $prompt",
                "speak $occId hi $prompt",
                "escalate $occId repeat+30000 missed+60000",
                "next rem-1 after $firedAt",
            ),
            effects.calls,
        )
        assertTrue(errors.isEmpty())
    }

    @Test
    fun realTimingsWhenDemoIsOff() = runBlocking {
        settings.set(settings.settings.value.copy(demoTimings = false))
        coordinator().onAlarm(alarm())
        assertTrue("escalate $occId repeat+600000 missed+1200000" in effects.calls)
    }

    @Test
    fun alarmArrivingEarlyIsSetAgainFromItsOwnMinute() = runBlocking {
        clock.millis = scheduledAt - 5
        coordinator().onAlarm(alarm())
        assertEquals("next rem-1 after $scheduledAt", effects.calls.last())
    }

    @Test
    fun renamedReminderUsesTheNewLabel() = runBlocking {
        val occurrence = assertNotNull(coordinator().onAlarm(alarm(label = "old label")))
        assertEquals("BP ki dawai", occurrence.label)
        assertEquals("Reminder: BP ki dawai", log.events.single().summary_en)
    }

    @Test
    fun removedOrSwitchedOffReminderDoesNotRing() = runBlocking {
        settings.set(settings.settings.value.copy(reminders = listOf(bp.copy(enabled = false))))
        assertNull(coordinator().onAlarm(alarm()))
        settings.set(settings.settings.value.copy(reminders = emptyList()))
        assertNull(coordinator().onAlarm(alarm()))

        assertTrue(log.events.isEmpty())
        assertTrue(effects.calls.isEmpty())
        assertNull(temp.store.latestFired())
    }

    @Test
    fun testReminderRingsOnceWithDemoTimings() = runBlocking {
        settings.set(settings.settings.value.copy(demoTimings = false, reminders = emptyList()))

        val occurrence = assertNotNull(coordinator().onAlarm(alarm(id = "test", label = "Test dawai", oneShot = true, forceDemo = true)))

        assertEquals("Test dawai", occurrence.label)
        assertEquals("escalate ${occurrence.id} repeat+30000 missed+60000", effects.calls.last())
        assertTrue(effects.calls.none { it.startsWith("next") })
    }

    @Test
    fun repeatSpeaksAndShowsAgainWhenNotTaken() = runBlocking {
        val c = coordinator()
        val occurrence = assertNotNull(c.onAlarm(alarm()))
        effects.calls.clear()

        c.onEscalation(EscalationStep.REPEAT, occurrence)

        assertEquals(listOf(FakeSpeechOutput.Spoken(repeat, Lang.HI)), speech.spoken)
        assertEquals(listOf("show $occId [$takenLabel] $repeat"), effects.calls)
        assertEquals(listOf("reminder_fired"), log.kinds()) // a repeat is not a log event
    }

    @Test
    fun repeatIsSilentOnceTaken() = runBlocking {
        val c = coordinator()
        val occurrence = assertNotNull(c.onAlarm(alarm()))
        temp.store.markTaken(occurrence.id)
        effects.calls.clear()

        c.onEscalation(EscalationStep.REPEAT, occurrence)

        assertTrue(speech.spoken.isEmpty())
        assertTrue(effects.calls.isEmpty())
    }

    @Test
    fun missedLogsHighRiskWhenNotTaken() = runBlocking {
        val c = coordinator()
        val occurrence = assertNotNull(c.onAlarm(alarm()))
        clock.advance(60_000)

        c.onEscalation(EscalationStep.MISSED, occurrence)

        assertEquals(listOf("reminder_fired", "reminder_missed"), log.kinds())
        val missed = log.events.last()
        assertEquals(Risk.HIGH, missed.risk)
        assertEquals("Missed medicine: BP ki dawai", missed.summary_en)
        assertEquals(log.events.first().payload, missed.payload)
    }

    @Test
    fun missedIsQuietOnceTaken() = runBlocking {
        val c = coordinator()
        val occurrence = assertNotNull(c.onAlarm(alarm()))
        temp.store.markTaken(occurrence.id)

        c.onEscalation(EscalationStep.MISSED, occurrence)

        assertEquals(listOf("reminder_fired"), log.kinds())
    }

    @Test
    fun afterTakenStopsTheWorkTheCardAndTheVoice() {
        coordinator().afterTaken(Occurrence(occId, "rem-1", "BP ki dawai", firedAt))

        assertEquals(listOf("cancel $occId", "dismiss rem-1"), effects.calls)
        assertEquals(1, speech.stopCalls)
    }

    @Test
    fun oneFailingStepDoesNotStopTheOthers() = runBlocking {
        effects.failOn = "show"

        coordinator().onAlarm(alarm())

        assertEquals(listOf("notification"), errors)
        assertEquals(listOf("speak", "escalate", "next"), effects.calls.map { it.substringBefore(' ') })
        assertEquals(listOf("reminder_fired"), log.kinds())
    }

    private class RecordingEffects : ReminderEffects {
        val calls = mutableListOf<String>()
        var failOn: String? = null

        private fun record(call: String) {
            if (failOn != null && call.startsWith(failOn!!)) throw IllegalStateException("$failOn failed")
            calls += call
        }

        override fun showReminder(occurrence: Occurrence, prompt: String, takenLabel: String) =
            record("show ${occurrence.id} [$takenLabel] $prompt")

        override fun startSpeaking(occurrence: Occurrence, text: String, lang: Lang) =
            record("speak ${occurrence.id} ${lang.code} $text")

        override fun enqueueEscalation(occurrence: Occurrence, plan: EscalationPlan, nowMillis: Long) =
            record("escalate ${occurrence.id} repeat+${plan.repeatAtMillis - nowMillis} missed+${plan.missedAtMillis - nowMillis}")

        override fun cancelEscalation(occurrenceId: String) = record("cancel $occurrenceId")

        override fun dismissReminder(reminderId: String) = record("dismiss $reminderId")

        override fun scheduleNext(reminder: Reminder, after: ZonedDateTime) =
            record("next ${reminder.id} after ${after.toInstant().toEpochMilli()}")
    }
}
