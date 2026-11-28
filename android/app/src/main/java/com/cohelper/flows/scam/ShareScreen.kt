package com.cohelper.flows.scam

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.SpeechOutput
import com.cohelper.core.ports.YesNo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

/**
 * What ShareReceiverActivity shows, and the one check it shows, a share at a time. It follows the Elder UI
 * rules: every sentence spoken is also shown, and the yes/no question is shown with big labelled buttons
 * while it is spoken.
 *
 * - [start] runs a check on [scope] (the app scope), so the check ends, and the family hears of a scam,
 *   even when the parent leaves the screen. A new share replaces a check still running.
 * - [speechOutput] speaks through [speech] and adds each sentence to [State.said].
 * - As a [ConfirmationUi] it asks on the screen: the question is shown with Yes and No buttons and spoken,
 *   and the first answer wins, a tap or, when [listen] is set, a spoken one. No answer within
 *   [questionTimeoutMs] is TIMEOUT.
 * - [dismiss] is the parent leaving the screen: a waiting question gets NO, and no other is asked.
 *
 * Use it from the main thread.
 */
class ShareScreen(
    private val scope: CoroutineScope,
    private val speech: SpeechOutput,
    /** One spoken yes/no answer in the language given, or null when none was heard. */
    private val listen: (suspend (Lang) -> YesNo?)? = null,
    private val questionTimeoutMs: Long = QUESTION_TIMEOUT_MS,
    /** How long the last sentences stay up, to be read, before the screen closes. */
    private val lingerMs: Long = LINGER_MS,
    private val warn: (String) -> Unit = {},
) : ConfirmationUi {

    /** A yes/no question on the screen; its buttons are labelled in [lang]. */
    data class Question(val prompt: String, val lang: Lang)

    /**
     * [checkId] names the running check, and is 0 when none runs (the screen closes then). [said] holds
     * the sentences spoken so far, oldest first; while it is empty, the screen shows that it is checking.
     */
    data class State(val checkId: Int = 0, val said: List<String> = emptyList(), val question: Question? = null) {
        val running: Boolean get() = checkId != 0
    }

    private val mutableState = MutableStateFlow(State())
    val state: StateFlow<State> = mutableState.asStateFlow()

    /** The latest tap; one at most waits, and a new question clears it. */
    private val taps = Channel<YesNo>(Channel.CONFLATED)
    private var job: Job? = null
    private var lastCheckId = 0
    private var dismissed = false

    /** Speaks through [speech], and shows each sentence on the screen as it is spoken. */
    val speechOutput: SpeechOutput = object : SpeechOutput {
        override suspend fun speak(text: String, lang: Lang) {
            if (text.isNotBlank()) mutableState.update { it.copy(said = it.said + text) }
            speech.speak(text, lang)
        }

        override fun stop() = speech.stop()
    }

    /**
     * Runs [check] as the screen's check and returns its id, which is never 0. A check still running is
     * cancelled. After [check] the screen stays up for [lingerMs]; a check that fails is logged through
     * [warn] and ends at once, and never crashes the app.
     */
    fun start(check: suspend () -> Unit): Int {
        val previous = job
        val id = ++lastCheckId
        dismissed = false
        taps.tryReceive()
        mutableState.value = State(checkId = id)
        previous?.cancel()
        job = scope.launch {
            try {
                check()
                delay(lingerMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                warn("the scam check of a shared message failed: $e")
            } finally {
                if (lastCheckId == id) mutableState.value = State()
            }
        }
        return id
    }

    /** A tap on Yes or No. Ignored while no question is shown. */
    fun tap(choice: YesNo) {
        if (mutableState.value.question != null) taps.trySend(choice)
    }

    /** The parent left the screen of check [checkId]: its waiting question gets NO, and no other is asked. */
    fun dismiss(checkId: Int) {
        if (checkId == 0 || checkId != lastCheckId) return
        dismissed = true
        taps.trySend(YesNo.NO)
    }

    override suspend fun askYesNo(prompt: String, lang: Lang): YesNo {
        if (dismissed) return YesNo.NO
        val question = Question(prompt, lang)
        taps.tryReceive()
        mutableState.update { it.copy(question = question) }
        try {
            speech.speak(prompt, lang)
            return withTimeoutOrNull(questionTimeoutMs) { firstAnswer(lang) } ?: YesNo.TIMEOUT
        } finally {
            mutableState.update { if (it.question == question) it.copy(question = null) else it }
        }
    }

    /** A tap, or a spoken answer when [listen] is set, whichever comes first. */
    private suspend fun firstAnswer(lang: Lang): YesNo = coroutineScope {
        val tapped = async { taps.receive() }
        val heard = listen?.let { hear -> async { listenUntilAnswered(hear, lang) } }
        try {
            select<YesNo> {
                tapped.onAwait { it }
                if (heard != null) heard.onAwait { it }
            }
        } finally {
            coroutineContext.cancelChildren()
        }
    }

    private suspend fun listenUntilAnswered(hear: suspend (Lang) -> YesNo?, lang: Lang): YesNo {
        while (true) {
            val answer = try {
                hear(lang)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                warn("listening for a yes or no failed, so only the buttons answer: $e")
                awaitCancellation()
            }
            if (answer != null) return answer
            // A listener that returns at once (no microphone yet) must not spin.
            delay(LISTEN_PAUSE_MS)
        }
    }

    companion object {
        const val QUESTION_TIMEOUT_MS = 30_000L
        const val LINGER_MS = 4_000L
        const val LISTEN_PAUSE_MS = 300L
    }
}
