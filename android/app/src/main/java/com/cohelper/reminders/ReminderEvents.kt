package com.cohelper.reminders

import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.Risk
import com.cohelper.core.ports.IsoTime
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The reminder_fired, reminder_taken and reminder_missed log events.
 *
 * - Every one carries {reminder_id, label, fired_at} (plan > Contracts v1 > Log payload conventions) with the
 *   same fired_at, because the dashboard counts each occurrence once by reminder_id plus fired_at.
 * - task_id is null: a reminder is not a task the parent started.
 * - Only reminder_missed is high risk (plan > Decisions 9), so only it alerts the family phones.
 */
object ReminderEvents {

    fun payload(reminderId: String, label: String, firedAtMillis: Long): JsonObject = buildJsonObject {
        put("reminder_id", reminderId)
        put("label", label)
        put("fired_at", IsoTime.format(firedAtMillis))
    }

    fun fired(events: EventFactory, phrases: Phrases, lang: Lang, reminderId: String, label: String, firedAtMillis: Long): LogEvent =
        events.event(
            taskId = null,
            kind = EventKind.REMINDER_FIRED,
            risk = Risk.NONE,
            summaryEn = "Reminder: $label",
            summaryParent = phrases.get(PhraseKey.REMINDER_PROMPT, lang, label),
            lang = lang,
            payload = payload(reminderId, label, firedAtMillis),
        )

    /** summary_parent is "<label>: <REMINDER_TAKEN_LABEL>", such as "BP ki dawai: ले लिया". */
    fun taken(events: EventFactory, phrases: Phrases, lang: Lang, reminderId: String, label: String, firedAtMillis: Long): LogEvent =
        events.event(
            taskId = null,
            kind = EventKind.REMINDER_TAKEN,
            risk = Risk.NONE,
            summaryEn = "Medicine taken: $label",
            summaryParent = "$label: ${phrases.get(PhraseKey.REMINDER_TAKEN_LABEL, lang)}",
            lang = lang,
            payload = payload(reminderId, label, firedAtMillis),
        )

    fun missed(events: EventFactory, phrases: Phrases, lang: Lang, reminderId: String, label: String, firedAtMillis: Long): LogEvent =
        events.event(
            taskId = null,
            kind = EventKind.REMINDER_MISSED,
            risk = Risk.HIGH,
            summaryEn = "Missed medicine: $label",
            summaryParent = phrases.get(PhraseKey.REMINDER_MISSED, lang, label),
            lang = lang,
            payload = payload(reminderId, label, firedAtMillis),
        )
}
