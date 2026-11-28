package com.cohelper.conversation

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.SpeechInput
import com.cohelper.core.ports.SpeechOutput
import com.cohelper.core.ports.YesNo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * One yes/no question, asked by voice and by buttons at the same time (plan > Architecture, step 3).
 *
 * - The prompt is shown on the overlay with Yes, No and Misheard buttons, and spoken in [Lang].
 * - The first answer wins: a button tap at any moment, or a spoken answer that [parse] understands
 *   (CH-14's YesNoParser, so "ruko" gives STOP).
 * - An unclear answer or silence (after [listenMs]) asks once more; after that the answer is TIMEOUT,
 *   which callers treat as no. It never answers YES on its own.
 * - The buttons are hidden again on every path, including a failure or the parent pressing stop.
 * - A failed speech-to-text call is thrown as BackendError, so the caller can speak the network phrase.
 *
 * The overlay's own stop button is not a choice here: it stops the whole conversation (ConversationController.onStop).
 */
class VoiceConfirmationUi(
    private val overlay: OverlayUi,
    private val speechIn: SpeechInput,
    private val speechOut: SpeechOutput,
    private val parse: (String, Lang) -> YesNo?,
    private val listenMs: Long = 7_000,
) : ConfirmationUi {

    override suspend fun askYesNo(prompt: String, lang: Lang): YesNo = coroutineScope {
        val answer = CompletableDeferred<YesNo>()
        // Watch for taps before the buttons appear, so even the quickest tap counts.
        launch(start = CoroutineStart.UNDISPATCHED) {
            val tapped = overlay.events.filterIsInstance<OverlayEvent.ChoiceTapped>().first().choice
            if (answer.complete(tapped)) speechOut.stop() // a tap cuts the spoken prompt short
        }
        try {
            overlay.showChoices(prompt, CHOICES, lang)
            launch { answer.complete(askAloud(prompt, lang)) }
            answer.await().also { coroutineContext.cancelChildren() }
        } finally {
            overlay.hideChoices()
        }
    }

    /** Speaks the prompt and listens, at most [ATTEMPTS] times. */
    private suspend fun askAloud(prompt: String, lang: Lang): YesNo {
        repeat(ATTEMPTS) {
            speechOut.speak(prompt, lang)
            val heard = speechIn.listen(listenMs)
            val answer = heard?.text?.takeIf { it.isNotBlank() }?.let { parse(it, lang) }
            if (answer != null) return answer
        }
        return YesNo.TIMEOUT
    }

    companion object {
        /** The buttons shown with every question. */
        val CHOICES: List<YesNo> = listOf(YesNo.YES, YesNo.NO, YesNo.MISHEARD)

        /** How many times the prompt is spoken before the answer counts as TIMEOUT. */
        const val ATTEMPTS = 2
    }
}
