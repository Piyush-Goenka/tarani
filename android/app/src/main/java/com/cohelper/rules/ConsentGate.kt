package com.cohelper.rules

import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.Category
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Risk
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.YesNo
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The double confirmation before a consequential step. It asks [summary], then SECOND_CONFIRM, both in
 * the task's language, and grants only YES followed by YES. Any other answer (NO, MISHEARD, STOP,
 * TIMEOUT) refuses at once, without asking the second question.
 *
 * Every request leaves `confirmation_asked`, then `confirmation_given` or `confirmation_denied`, in the
 * family log. A question that throws (a failed /stt, or the task being cancelled) is logged as denied
 * and the exception is rethrown, so the caller still handles it.
 */
class ConsentGate(
    private val confirm: ConfirmationUi,
    private val log: EventLog,
    private val events: EventFactory,
    private val phrases: Phrases,
) : Consent {

    override suspend fun obtain(task: TaskContext, category: Category, summary: String, amountInr: Int?): Boolean {
        val asked = Asked(task, category, summary, amountInr)
        record(asked, EventKind.CONFIRMATION_ASKED, "Confirmation asked")
        val answer = try {
            val first = confirm.askYesNo(summary, task.lang)
            if (first == YesNo.YES) confirm.askYesNo(phrases.get(PhraseKey.SECOND_CONFIRM, task.lang), task.lang) else first
        } catch (e: Throwable) {
            record(asked, EventKind.CONFIRMATION_DENIED, "Confirmation denied", if (e is CancellationException) "cancelled" else "error")
            throw e
        }
        if (answer == YesNo.YES) {
            record(asked, EventKind.CONFIRMATION_GIVEN, "Confirmation given")
            return true
        }
        record(asked, EventKind.CONFIRMATION_DENIED, "Confirmation denied", answer.name.lowercase())
        return false
    }

    private class Asked(val task: TaskContext, val category: Category, val summary: String, val amountInr: Int?)

    /** One event with payload {category, summary, amount_inr}, plus {answer} for a refusal. */
    private fun record(asked: Asked, kind: EventKind, headline: String, answer: String? = null) {
        val what = buildString {
            append(ENGLISH.getValue(asked.category))
            asked.amountInr?.let { append(" (₹").append(it).append(')') }
            answer?.let { append(", answer: ").append(it) }
        }
        val payload = buildJsonObject {
            put("category", asked.category.code)
            put("summary", asked.summary)
            put("amount_inr", asked.amountInr)
            answer?.let { put("answer", it) }
        }
        log.append(
            events.event(asked.task.taskId, kind, Risk.NONE, "$headline: $what", asked.summary, asked.task.lang, payload),
        )
    }

    private companion object {
        val ENGLISH: Map<Category, String> = mapOf(
            Category.RIDE_REQUEST to "ride request",
            Category.ORDER to "order",
            Category.BOOKING to "booking",
            Category.FORM_SUBMIT to "form submission",
            Category.MESSAGE_SEND to "message",
            Category.CALL to "call",
        )
    }
}
