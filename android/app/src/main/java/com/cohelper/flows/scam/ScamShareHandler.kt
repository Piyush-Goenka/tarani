package com.cohelper.flows.scam

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.UnderstandContext
import com.cohelper.core.model.UnderstandRequest
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.Clock
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.IdSource
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.SettingsStore
import com.cohelper.core.ports.SpeechOutput
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskOutcome
import kotlin.coroutines.cancellation.CancellationException

/**
 * Checks a message shared to Co-helper (ShareReceiverActivity, through ScamModule.checkShared):
 * 1. Decides the reply language, with no speech-to-text.
 * 2. Calls /understand in scam_check mode, with the message, cut to [MAX_TRANSCRIPT_CHARS], as the transcript.
 * 3. Speaks `say` (the verdict and advice), then runs [flow] with a TaskContext built from the reply.
 * 4. When there is no verdict (a network or server failure, or a reply without one), speaks why and then
 *    SCAM_FALLBACK_ADVICE: do not share an OTP, do not click links, call 1930 if money was taken.
 *
 * The request carries no installed apps and no saved places: a scam check has no use for them.
 */
class ScamShareHandler(
    private val backend: BackendClient,
    private val speech: SpeechOutput,
    private val decideLanguage: (Heard, Lang?, Lang) -> Lang,
    private val settings: SettingsStore,
    private val flow: ScamCheckFlow,
    private val clock: Clock,
    private val ids: IdSource,
    private val phrases: Phrases = DefaultPhrases,
) {

    suspend fun handle(sharedText: String) {
        val app = settings.settings.value
        val text = sharedText.trim()
        val lang = replyLanguage(text, app.homeLanguage)
        if (text.isEmpty()) return speakWithAdvice(PhraseKey.TRY_AGAIN, lang)

        val request = UnderstandRequest(
            transcript = text.takeCodePoints(MAX_TRANSCRIPT_CHARS),
            reply_language = lang,
            context = UnderstandContext(
                installed_apps = emptyList(),
                saved_places = emptyList(),
                now = clock.nowIso(),
                pending_question = null,
                mode = MODE,
            ),
        )
        // Every failure counts as a network problem, as on the conversation path (CH-15).
        val reply = backend.understand(request).getOrElse { e ->
            if (e is CancellationException) throw e
            return speakWithAdvice(PhraseKey.NETWORK_PROBLEM, lang)
        }
        // In scam_check mode the server always classifies, except for a blank or stop-word message and a
        // reply it could not validate, which come back without a verdict.
        if (reply.intent != Intent.SCAM_CHECK) return speakWithAdvice(PhraseKey.TRY_AGAIN, lang)

        speak(reply.say, lang)
        val task = TaskContext(
            taskId = ids.next(),
            intent = Intent.SCAM_CHECK,
            slots = reply.slots,
            lang = lang,
            rehearsal = app.rehearsalMode,
            spendingCapInr = app.spendingCapInr,
        )
        val outcome = flow.checkShared(task, text)
        if (outcome is TaskOutcome.Failed) speak(outcome.sayParent, lang)
    }

    /**
     * The parent's home language, locked for the whole check. The message was written by someone else,
     * mostly in English as bank and scam texts are, so its own language says nothing about the parent's:
     * an English SMS still gets its verdict in Hindi for a Hindi-speaking parent (CH-55). The language
     * policy still makes the call, and returns a locked language as it is; passing null as the lock
     * would follow the message's script instead.
     */
    private fun replyLanguage(text: String, home: Lang): Lang =
        decideLanguage(Heard(text, language = null, confidence = 0f), home, home)

    private suspend fun speakWithAdvice(first: PhraseKey, lang: Lang) {
        speak(phrases.get(first, lang), lang)
        speak(phrases.get(PhraseKey.SCAM_FALLBACK_ADVICE, lang), lang)
    }

    private suspend fun speak(text: String, lang: Lang) {
        if (text.isNotBlank()) speech.speak(text, lang)
    }

    companion object {
        /** The longest transcript sent, in characters (code points). */
        const val MAX_TRANSCRIPT_CHARS = 2_000

        /** UnderstandContext.mode for a message to check. */
        const val MODE = "scam_check"
    }
}

/**
 * The text of a share: EXTRA_TEXT, with EXTRA_SUBJECT on the line before it when the subject adds
 * something (an email subject, a web page title). Blank parts are dropped; "" when both are missing.
 */
internal fun sharedTextOf(text: CharSequence?, subject: CharSequence?): String {
    val body = text?.toString()?.trim().orEmpty()
    val title = subject?.toString()?.trim().orEmpty()
    return when {
        title.isEmpty() || body.contains(title) -> body
        body.isEmpty() -> title
        else -> "$title\n$body"
    }
}
