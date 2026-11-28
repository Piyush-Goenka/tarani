package com.cohelper.reminders

import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.Reminder

/** The two steps that follow an unanswered reminder. */
enum class EscalationStep {
    /** Say the reminder again (+10 minutes, or +30 s with demo timings). */
    REPEAT,

    /** Log reminder_missed with risk high, which alerts the family (+20 minutes, or +60 s). */
    MISSED,
}

/** What each escalation step does, decided from whether the occurrence was taken in the meantime. */
object EscalationLogic {

    fun shouldRepeat(taken: Boolean): Boolean = !taken

    /**
     * Null when the medicine was taken. Otherwise reminder_missed with risk high (plan > Decisions 9),
     * summary_en "Missed medicine: <label>", summary_parent from REMINDER_PROMPT and the payload
     * {reminder_id, label, fired_at}. [firedAtMillis] is the occurrence's firing time, which the payload needs.
     */
    fun missedEvent(
        taken: Boolean,
        reminder: Reminder,
        lang: Lang,
        events: EventFactory,
        phrases: Phrases,
        firedAtMillis: Long,
    ): LogEvent? =
        if (taken) null else ReminderEvents.missed(events, phrases, lang, reminder.id, reminder.label, firedAtMillis)
}
