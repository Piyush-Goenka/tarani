package com.cohelper.reminders

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.Lang
import com.cohelper.core.model.ReminderAckSlots
import com.cohelper.core.model.decodeSlots
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome
import kotlinx.serialization.SerializationException

/**
 * The REMINDER_ACK executor, for "dawai le li" (slots {taken: boolean}). It marks the latest fired
 * occurrence taken, logs reminder_taken and stops that reminder: [onTaken] cancels both escalation steps,
 * the notification and the voice.
 *
 * The conversation speaks the model's reply before running this executor, so Done carries a blank
 * sayParent; a failure carries TRY_AGAIN. "Le liya" on the card and the notification's action call
 * [acknowledge] directly.
 */
class ReminderAckExecutor(
    private val store: ReminderStateStore,
    private val log: EventLog,
    private val events: EventFactory,
    private val phrases: Phrases = DefaultPhrases,
    private val onTaken: suspend (Occurrence) -> Unit = {},
) : TaskExecutor {

    override suspend fun run(task: TaskContext): TaskOutcome {
        val slots = try {
            task.slots.decodeSlots<ReminderAckSlots>()
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
        // When unsure, change nothing: a false alarm to the family is safer than a dose marked taken by mistake.
        if (slots == null) return TaskOutcome.Failed(REASON_BAD_SLOTS, phrases.get(PhraseKey.TRY_AGAIN, task.lang))
        if (!slots.taken) return TaskOutcome.Done("", "Medicine not taken yet; the reminder continues")

        val latest = store.latestFired()?.let { store.occurrence(it) }
            ?: return TaskOutcome.Failed(REASON_NO_REMINDER, phrases.get(PhraseKey.TRY_AGAIN, task.lang))
        val newlyTaken = acknowledge(latest, task.lang)
        return TaskOutcome.Done(
            "",
            if (newlyTaken) "Medicine taken: ${latest.label}" else "Medicine was already marked taken: ${latest.label}",
        )
    }

    /**
     * Marks [occurrence] taken, logs reminder_taken (summary in [lang]) and calls [onTaken]. False, with
     * nothing logged, when it was already taken.
     */
    suspend fun acknowledge(occurrence: Occurrence, lang: Lang): Boolean {
        if (!store.markTaken(occurrence.id, occurrence.label)) return false
        val taken = store.occurrence(occurrence.id) ?: occurrence.copy(taken = true)
        log.append(ReminderEvents.taken(events, phrases, lang, taken.reminderId, taken.label, taken.firedAtMillis))
        onTaken(taken)
        return true
    }

    companion object {
        const val REASON_NO_REMINDER = "no_reminder"
        const val REASON_BAD_SLOTS = "bad_slots"
    }
}
