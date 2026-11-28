package com.cohelper.flows.scam

import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Lang
import com.cohelper.core.model.Risk
import com.cohelper.core.model.ScamSlots
import com.cohelper.core.model.decodeSlots
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.core.ports.YesNo
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * "Is this message real?" (CH-21): the executor for the SCAM_CHECK intent. It runs after `say` (the
 * verdict and advice from /understand) has been spoken, and works from [ScamSlots]:
 *
 * - likely_scam: logs scam_flagged with risk high, which alerts the family's phones, then offers the
 *   cyber helpline. Only a YES calls [dialer] with [HELPLINE_URL], which opens the dialer (ACTION_DIAL)
 *   for the parent to press call: nothing is ever dialled for them.
 * - suspicious: logs with risk low, and makes no offer.
 * - looks_safe: logs with risk none.
 *
 * It never opens the message's link, a payment app or a banking app. The event's payload is
 * `{verdict, reasons, excerpt}`, built by [ScamLog] so that no OTP, account number or link from the
 * message reaches the log. The outcome is `Done("", "Scam check: <verdict>")`: the blank sayParent is
 * not spoken again (CH-15).
 */
class ScamCheckFlow(
    private val log: EventLog,
    private val events: EventFactory,
    private val phrases: Phrases,
    private val confirm: ConfirmationUi,
    private val dialer: (String) -> Unit,
) : TaskExecutor {

    /**
     * A check inside a conversation: the parent read the message aloud (CH-15). The event carries the
     * conversation's task id, and an empty excerpt, because the phone never had the message's text.
     */
    override suspend fun run(task: TaskContext): TaskOutcome = check(task, taskId = task.taskId, excerpt = "")

    /**
     * A check of a message shared to Co-helper ([ScamShareHandler]). It runs outside any conversation
     * task, so its event stands alone in the family log (task_id null, which the dashboard shows as a
     * "Scam check" card), with a short excerpt of [message].
     */
    suspend fun checkShared(task: TaskContext, message: String): TaskOutcome =
        check(task, taskId = null, excerpt = ScamLog.excerpt(message))

    private suspend fun check(task: TaskContext, taskId: String?, excerpt: String): TaskOutcome {
        val slots = try {
            task.slots.decodeSlots<ScamSlots>()
        } catch (e: IllegalArgumentException) { // a SerializationException: not the scam_check slot shape
            return TaskOutcome.Failed(BAD_SLOTS, phrases.get(PhraseKey.SCAM_FALLBACK_ADVICE, task.lang))
        }
        val verdict = Verdict.of(slots.verdict)
        val reasons = ScamLog.reasons(slots.reasons)
        log.append(
            events.event(
                taskId = taskId,
                kind = EventKind.SCAM_FLAGGED,
                risk = verdict.risk,
                summaryEn = ScamLog.summaryEn(verdict, reasons),
                summaryParent = ScamLog.summaryParent(verdict, task.lang),
                lang = task.lang,
                payload = buildJsonObject {
                    put("verdict", verdict.code)
                    putJsonArray("reasons") { reasons.forEach { add(it) } }
                    put("excerpt", excerpt)
                },
            ),
        )
        // Logged first, so the family hears of a likely scam without waiting for the parent's answer.
        if (verdict == Verdict.LIKELY_SCAM) {
            val answer = confirm.askYesNo(phrases.get(PhraseKey.OFFER_1930, task.lang), task.lang)
            if (answer == YesNo.YES) dialer(HELPLINE_URL)
        }
        return TaskOutcome.Done(sayParent = "", summaryEn = "Scam check: ${verdict.code}")
    }

    companion object {
        /** The cyber fraud helpline, for the dialer only. contracts/allowlist.json lists it exactly. */
        const val HELPLINE_URL = "tel:1930"

        /** Failed.reason when the slots are not `{verdict, reasons}`. */
        const val BAD_SLOTS = "bad_slots"
    }
}

/** The verdicts of [ScamSlots], with their family-log risk (plan > Decisions 9). */
internal enum class Verdict(val code: String, val risk: Risk) {
    LIKELY_SCAM("likely_scam", Risk.HIGH),
    SUSPICIOUS("suspicious", Risk.LOW),
    LOOKS_SAFE("looks_safe", Risk.NONE),
    ;

    companion object {
        /**
         * The contract allows only the three codes. Anything else counts as suspicious: the family sees
         * it in the log, without an alert, and nothing is offered.
         */
        fun of(code: String): Verdict = entries.firstOrNull { it.code == code.trim().lowercase() } ?: SUSPICIOUS
    }
}

/**
 * What a scam check writes to the family log. None of it keeps the whole message: the excerpt is
 * short, and in the excerpt and the reasons alike every link becomes "[link]" and every run of four or
 * more digits (an OTP, or an account, card or phone number) becomes "#" marks.
 */
internal object ScamLog {

    /** The longest excerpt, in characters (code points), "..." included. */
    const val EXCERPT_MAX = 60

    /** The model gives one to three reasons; more are dropped, and each is cut to [REASON_MAX]. */
    const val MAX_REASONS = 3
    const val REASON_MAX = 100

    /** EventFactory.MAX_SUMMARY_EN: a longer summary_en is refused by the server. */
    private const val SUMMARY_MAX = 200

    /** Only the start of a long message is read for the excerpt. */
    private const val SCAN_MAX = 1_000
    private const val ELLIPSIS = "..."
    private const val LINK_MARK = "[link]"

    private val WHITESPACE = Regex("\\s+")

    /** A web address with a scheme or "www.", or a bare domain followed by a path ("bit.ly/x9Kq2"). */
    private val LINK = Regex("""(?i)\b(?:https?://|www\.)\S+|\b[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,}/\S*""")

    /** Four or more digits in a row, in any script. */
    private val LONG_NUMBER = Regex("""\p{Nd}{4,}""")

    fun excerpt(message: String): String =
        cut(redact(message.replace(WHITESPACE, " ").trim().takeCodePoints(SCAN_MAX)), EXCERPT_MAX)

    fun reasons(raw: List<String>): List<String> =
        raw.map { cut(redact(it.replace(WHITESPACE, " ").trim()), REASON_MAX) }
            .filter { it.isNotEmpty() }
            .take(MAX_REASONS)

    /** For the family: "Checked a message: likely a scam. Reasons: A; B". Push alerts show it. */
    fun summaryEn(verdict: Verdict, reasons: List<String>): String {
        val headline = "Checked a message: " + when (verdict) {
            Verdict.LIKELY_SCAM -> "likely a scam"
            Verdict.SUSPICIOUS -> "suspicious"
            Verdict.LOOKS_SAFE -> "looks safe"
        }
        val text = if (reasons.isEmpty()) headline else "$headline. Reasons: ${reasons.joinToString("; ")}"
        return cut(text, SUMMARY_MAX)
    }

    /** For the parent's own log screen, in their language; English where [lang] has no text yet. */
    fun summaryParent(verdict: Verdict, lang: Lang): String =
        (PARENT_TEXT[lang] ?: PARENT_TEXT.getValue(Lang.EN)).getValue(verdict)

    /**
     * The parent-language lines of the log. The phrase table has no keys for them yet, so they live here,
     * like log/LogText; CH-53 can move them into core/i18n with the other languages. Same rules as the
     * phrase table: polite register, no em dash, no gendered first-person verbs in Hindi.
     */
    private val PARENT_TEXT: Map<Lang, Map<Verdict, String>> = mapOf(
        Lang.EN to mapOf(
            Verdict.LIKELY_SCAM to "You checked a message: it looks like a scam.",
            Verdict.SUSPICIOUS to "You checked a message: please be careful with it.",
            Verdict.LOOKS_SAFE to "You checked a message: it looks safe.",
        ),
        Lang.HI to mapOf(
            Verdict.LIKELY_SCAM to "आपने एक मैसेज जाँचा: यह धोखा लगता है।",
            Verdict.SUSPICIOUS to "आपने एक मैसेज जाँचा: इससे सावधान रहिए।",
            Verdict.LOOKS_SAFE to "आपने एक मैसेज जाँचा: यह ठीक लगता है।",
        ),
    )

    private fun redact(text: String): String =
        text.replace(LINK, LINK_MARK)
            .replace(LONG_NUMBER) { m -> "#".repeat(m.value.codePointCount(0, m.value.length)) }

    /**
     * [text] when it has at most [max] code points; otherwise its start and "...", [max] code points in
     * all. The cut falls between words when one ends in the second half of what is kept.
     */
    private fun cut(text: String, max: Int): String {
        if (text.codePointCount(0, text.length) <= max) return text
        val end = text.offsetByCodePoints(0, max - ELLIPSIS.length)
        var head = text.substring(0, end)
        if (!text[end].isWhitespace()) {
            val space = head.lastIndexOf(' ')
            if (space > head.length / 2) head = head.substring(0, space)
        }
        return head.trimEnd() + ELLIPSIS
    }
}

/** At most [max] code points of this string, never half of a surrogate pair. */
internal fun String.takeCodePoints(max: Int): String =
    if (codePointCount(0, length) <= max) this else substring(0, offsetByCodePoints(0, max))
