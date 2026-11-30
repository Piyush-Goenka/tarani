package com.cohelper.reminders

import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.Clock
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.Reminder
import com.cohelper.core.ports.SettingsStore
import com.cohelper.core.ports.SpeechOutput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZonedDateTime

/** One alarm as it rang: which reminder, and the time it was set for. */
data class ReminderAlarm(
    val reminderId: String,
    /** The label when the alarm was set. The label in settings now wins, in case it was renamed. */
    val label: String,
    val scheduledAtMillis: Long,
    /** The debug test reminder: not in settings, and it rings once. */
    val oneShot: Boolean = false,
    /** Escalate at +30 s and +60 s whatever the demo timings setting says (the debug test reminder). */
    val forceDemo: Boolean = false,
)

/** The Android side of a reminder, behind an interface so the order of the steps is unit-tested. */
interface ReminderEffects {
    /** The high-priority notification, full-screen when the phone allows it. Posting again alerts again. */
    fun showReminder(occurrence: Occurrence, prompt: String, takenLabel: String)

    /** ReminderSpeakService says [text] and stops. */
    fun startSpeaking(occurrence: Occurrence, text: String, lang: Lang)

    /** The repeat and the missed steps, as unique work "repeat-<occurrence>" and "missed-<occurrence>". */
    fun enqueueEscalation(occurrence: Occurrence, plan: EscalationPlan, nowMillis: Long)

    fun cancelEscalation(occurrenceId: String)

    /** Removes the reminder's notification. */
    fun dismissReminder(reminderId: String)

    /** Sets [reminder]'s next alarm, the first of its times strictly after [after]. */
    fun scheduleNext(reminder: Reminder, after: ZonedDateTime)
}

/**
 * What happens when a reminder alarm rings, when each escalation step comes due, and once the medicine is
 * taken (plan > Global Constraints > Reminders; card CH-22).
 *
 * Each step runs on its own: a failure is reported to [onError] and the next step still runs, so a
 * notification problem never stops the voice, the escalation or the next alarm.
 */
class ReminderCoordinator(
    private val store: ReminderStateStore,
    private val log: EventLog,
    private val events: EventFactory,
    private val phrases: Phrases,
    private val settings: SettingsStore,
    private val clock: Clock,
    private val speech: SpeechOutput,
    private val effects: ReminderEffects,
    private val onError: (String, Throwable) -> Unit = { _, _ -> },
) {

    /**
     * The alarm rang. Null when the reminder was removed or switched off since the alarm was set; otherwise:
     * 1. the occurrence is marked fired and reminder_fired is logged (risk none);
     * 2. the notification is shown; 3. the reminder is spoken in the home language;
     * 4. the repeat and the missed steps are enqueued; 5. the reminder's next alarm is set.
     * Expects the settings to be loaded.
     */
    suspend fun onAlarm(alarm: ReminderAlarm): Occurrence? {
        val current = settings.settings.value
        val reminder = current.reminders.firstOrNull { it.id == alarm.reminderId }
        if (!alarm.oneShot && reminder?.enabled != true) return null

        val lang = current.homeLanguage
        val label = reminder?.label ?: alarm.label
        val firedAt = clock.nowMillis()
        val occurrence = Occurrence(ReminderMath.occurrenceId(alarm.reminderId, firedAt), alarm.reminderId, label, firedAt)
        val prompt = phrases.get(PhraseKey.REMINDER_PROMPT, lang, label)

        guard("mark fired") { store.markFired(occurrence.id, label) }
        guard("log fired") { log.append(ReminderEvents.fired(events, phrases, lang, alarm.reminderId, label, firedAt)) }
        guard("notification") { effects.showReminder(occurrence, prompt, phrases.get(PhraseKey.REMINDER_TAKEN_LABEL, lang)) }
        guard("speech") { effects.startSpeaking(occurrence, prompt, lang) }
        guard("escalation") {
            val demo = alarm.forceDemo || current.demoTimings
            effects.enqueueEscalation(occurrence, ReminderMath.escalationPlan(firedAt, demo), firedAt)
        }
        if (!alarm.oneShot && reminder != null) {
            // From the later of now and the alarm's own minute, so an alarm a little early is not set again.
            guard("next alarm") { effects.scheduleNext(reminder, ReminderMath.atZone(maxOf(firedAt, alarm.scheduledAtMillis))) }
        }
        return occurrence
    }

    /**
     * An escalation step came due. REPEAT shows the card again and says REMINDER_REPEAT, unless the
     * medicine was taken. MISSED logs reminder_missed with risk high, unless it was taken. The repeat is
     * spoken here rather than through ReminderSpeakService: the worker running this step keeps the app alive.
     */
    suspend fun onEscalation(step: EscalationStep, occurrence: Occurrence) {
        val lang = settings.settings.value.homeLanguage
        val taken = store.isTaken(occurrence.id)
        when (step) {
            EscalationStep.REPEAT -> if (EscalationLogic.shouldRepeat(taken)) {
                val again = phrases.get(PhraseKey.REMINDER_REPEAT, lang, occurrence.label)
                guard("notification again") { effects.showReminder(occurrence, again, phrases.get(PhraseKey.REMINDER_TAKEN_LABEL, lang)) }
                guard("speech again") { withTimeoutOrNull(SPEAK_TIMEOUT_MS) { speech.speak(again, lang) } }
            }
            EscalationStep.MISSED -> {
                val reminder = Reminder(occurrence.reminderId, occurrence.label, emptyList())
                EscalationLogic.missedEvent(taken, reminder, lang, events, phrases, occurrence.firedAtMillis)?.let(log::append)
            }
        }
    }

    /** The medicine was taken: cancel both escalation steps, remove the notification and stop the voice. */
    fun afterTaken(occurrence: Occurrence) {
        guard("cancel escalation") { effects.cancelEscalation(occurrence.id) }
        guard("dismiss notification") { effects.dismissReminder(occurrence.reminderId) }
        guard("stop speech") { speech.stop() }
    }

    private inline fun guard(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onError(what, e)
        }
    }

    companion object {
        /** Speaking waits for the cloud voice, or the phone's voice when offline; never longer than this. */
        const val SPEAK_TIMEOUT_MS = 45_000L
    }
}
