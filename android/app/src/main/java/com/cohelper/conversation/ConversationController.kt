package com.cohelper.conversation

import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.Risk
import com.cohelper.core.model.UnderstandContext
import com.cohelper.core.model.UnderstandRequest
import com.cohelper.core.model.UnderstandResponse
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.Clock
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.IdSource
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.SettingsStore
import com.cohelper.core.ports.SpeechInput
import com.cohelper.core.ports.SpeechOutput
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.core.ports.TaskRouter
import com.cohelper.core.ports.YesNo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The brain of each conversation (plan > Architecture > One request, end to end). A mic press or one typed
 * sentence starts a conversation, which runs in [scope] until it is back at [ConvState.Idle]:
 *
 * 1. Listen. Silence ends quietly; a failed speech-to-text call speaks NETWORK_PROBLEM in the home language.
 * 2. Decide the reply language and lock it until the conversation ends (Review Focus 1). Speech in a
 *    language outside the eleven is announced once with LANGUAGE_FALLBACK.
 * 3. Ask /understand. A failure, or no reply within [UNDERSTAND_TIMEOUT_MS], speaks NETWORK_PROBLEM and
 *    logs task_failed (Review Focus 3).
 * 4. A clarifying question is spoken and its answer heard, at most [MAX_CLARIFICATIONS] times, then TRY_AGAIN.
 * 5. stop, smalltalk and unknown are answered with `say`; refuse_payment is answered and logged as high risk.
 * 6. An app task (ride, grocery, route, form) with the accessibility service off speaks SERVICE_OFF and
 *    logs setup_changed as high risk (Review Focus 4).
 * 7. A read-back is confirmed through [confirm]. App tasks are always read back, even when the reply says
 *    no confirmation is needed. YES runs the task; NO and TIMEOUT speak TRY_AGAIN and log
 *    confirmation_denied; MISHEARD listens again in the locked language; STOP speaks STOPPED.
 * 8. Any other task that needs no confirmation (scam check, reminder) speaks `say`, then runs.
 * 9. The executor's outcome is spoken (a blank sentence never is) and logged.
 *
 * [onStop] ends a conversation at any moment. Every exit unlocks the language, shows the overlay mic as IDLE
 * in the home language and returns to Idle. All state lives on [scope]'s dispatcher (the main thread in the
 * app), so call the public functions from that thread.
 */
class ConversationController(
    private val scope: CoroutineScope,
    private val speechIn: SpeechInput,
    private val speechOut: SpeechOutput,
    private val confirm: ConfirmationUi,
    private val backend: BackendClient,
    private val settings: SettingsStore,
    private val log: EventLog,
    private val events: EventFactory,
    private val phrases: Phrases,
    private val router: TaskRouter,
    private val overlay: OverlayUi,
    private val serviceReady: () -> Boolean,
    private val installedApps: () -> List<String>,
    private val decideLanguage: (Heard, Lang?, Lang) -> Lang,
    private val clock: Clock,
    private val ids: IdSource,
) {
    private val mutableState = MutableStateFlow<ConvState>(ConvState.Idle)
    val state: StateFlow<ConvState> = mutableState.asStateFlow()

    private val mutableLastSaid = MutableStateFlow("")

    /** The last sentence Co-helper spoke or asked, so the screen shows every prompt too. Cleared when a conversation starts. */
    val lastSaid: StateFlow<String> = mutableLastSaid.asStateFlow()

    private var current: Conversation? = null
    private var job: Job? = null

    /** Starts a conversation by listening. Ignored while one is running: the stop button ends that one. */
    fun onMicPressed() = begin(ConvState.Listening) { converse(typed = null) }

    /** Typed text (or Wispr Flow dictation) takes the spoken path from the language decision on. Blank text is ignored. */
    fun onTextSubmitted(text: String) {
        val typed = text.trim()
        if (typed.isEmpty()) return
        begin(ConvState.Understanding) { converse(typed = Heard(typed, null, 0f)) }
    }

    /**
     * Stops at once ("ruko" or the stop button): cancels the conversation, silences speech, clears the overlay
     * and says STOPPED. A task that was running is logged as task_stopped. Does nothing when idle or when
     * already stopping.
     */
    fun onStop() {
        val conv = current ?: return
        if (conv.stopped) return
        if (conv.executing) {
            conv.record(EventKind.TASK_STOPPED, Risk.NONE, "Stopped by the parent: ${conv.task()}", phrase(PhraseKey.STOPPED, conv.speakIn), conv.payload())
            conv.executing = false
        }
        conv.stopped = true
        val running = job
        running?.cancel()
        speechOut.stop()
        overlay.hideAll()
        job = scope.launch {
            try {
                running?.join()
                say(PhraseKey.STOPPED, conv.speakIn)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Speaking failed; the screen still returns to Idle below.
            } finally {
                finish(conv)
            }
        }
    }

    private fun begin(first: ConvState, body: suspend Conversation.() -> Unit) {
        if (current != null) return
        val conv = Conversation(taskId = ids.next(), home = settings.settings.value.homeLanguage)
        current = conv
        mutableLastSaid.value = ""
        mutableState.value = first
        job = scope.launch {
            try {
                conv.body()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                conv.endWithError(e)
            } finally {
                conv.executing = false
                if (!conv.stopped) finish(conv)
            }
        }
    }

    /** Every exit: the conversation (and with it the language lock) is dropped and the mic is ready again. */
    private fun finish(conv: Conversation) {
        if (current !== conv) return
        current = null
        overlay.showMic(MicState.IDLE, conv.home)
        mutableState.value = ConvState.Idle
    }

    private suspend fun Conversation.converse(typed: Heard?) {
        var heard = typed ?: listen(ConvState.Listening) ?: return
        var pendingQuestion: String? = null
        var clarifications = 0
        while (true) {
            val lang = lock(heard)
            if (heard.language == null && heard.rawLanguage != null && !fallbackAnnounced) {
                fallbackAnnounced = true
                say(PhraseKey.LANGUAGE_FALLBACK, lang)
            }
            val reply = understand(heard.text, pendingQuestion, lang)
            intent = reply.intent
            if (reply.intent in APP_TASK_INTENTS && !serviceReady()) return serviceOff(lang)

            val question = reply.clarifying_question?.takeIf { it.isNotBlank() }
            if (question != null) {
                if (clarifications == MAX_CLARIFICATIONS) return say(PhraseKey.TRY_AGAIN, lang)
                clarifications++
                pendingQuestion = question
                val asking = ConvState.Clarifying(question)
                mutableState.value = asking
                say(question, lang)
                heard = listen(asking) ?: return
                continue
            }

            when (reply.intent) {
                Intent.STOP, Intent.SMALLTALK, Intent.UNKNOWN -> return say(reply.say, lang)
                Intent.REFUSE_PAYMENT -> return refusePayment(reply, lang)
                else -> Unit
            }

            if (!reply.needs_confirmation && reply.intent !in APP_TASK_INTENTS) {
                val executor = router.executorFor(reply.intent)
                say(reply.say, lang)
                if (executor != null) runTask(reply, executor, lang)
                return
            }

            if (reply.say.isBlank()) return say(PhraseKey.TRY_AGAIN, lang) // nothing to read back
            when (val answer = readBack(reply.say, lang)) {
                YesNo.YES -> return runTask(reply, router.executorFor(reply.intent), lang)
                YesNo.NO, YesNo.TIMEOUT -> return denied(answer, lang)
                YesNo.STOP -> return say(PhraseKey.STOPPED, lang)
                YesNo.MISHEARD -> {
                    pendingQuestion = null
                    clarifications = 0
                    say(PhraseKey.LISTENING, lang)
                    heard = listen(ConvState.Listening) ?: return
                }
            }
        }
    }

    /** The first request locks the reply language; later answers never change it, whatever the decider says. */
    private fun Conversation.lock(heard: Heard): Lang {
        val decided = decideLanguage(heard, locked, home)
        return locked ?: decided.also { locked = it }
    }

    /** Listens once while showing [shown]. Null when nothing was said; a failed /stt throws BackendError. */
    private suspend fun Conversation.listen(shown: ConvState): Heard? {
        mutableState.value = shown
        overlay.showMic(MicState.LISTENING, speakIn)
        return speechIn.listen()?.takeIf { it.text.isNotBlank() }
    }

    /** /understand; any failure is thrown as BackendError, so the network phrase is spoken. */
    private suspend fun Conversation.understand(transcript: String, pendingQuestion: String?, lang: Lang): UnderstandResponse {
        mutableState.value = ConvState.Understanding
        overlay.showMic(MicState.THINKING, lang)
        val request = UnderstandRequest(
            transcript = transcript,
            reply_language = lang,
            context = UnderstandContext(
                installed_apps = installedApps(),
                saved_places = settings.settings.value.savedPlaces,
                now = clock.nowIso(),
                pending_question = pendingQuestion,
                mode = MODE_NORMAL,
            ),
        )
        val result = withTimeoutOrNull(UNDERSTAND_TIMEOUT_MS) { backend.understand(request) }
            ?: throw BackendError(BackendError.NETWORK, "no reply from understand within $UNDERSTAND_TIMEOUT_MS ms")
        return result.getOrElse { e -> throw e as? BackendError ?: BackendError(BackendError.NETWORK, e.toString()) }
    }

    private suspend fun Conversation.serviceOff(lang: Lang) {
        val fix = phrase(PhraseKey.SERVICE_OFF, lang)
        val payload = buildJsonObject {
            put("item", "accessibility")
            put("ok", false)
        }
        record(EventKind.SETUP_CHANGED, Risk.HIGH, "Accessibility service is off, so the ${task()} task could not start", fix, payload)
        say(fix, lang)
    }

    private suspend fun Conversation.refusePayment(reply: UnderstandResponse, lang: Lang) {
        val answer = reply.say.ifBlank { phrase(PhraseKey.NOT_ALLOWED_PAYMENT, lang) }
        record(EventKind.ACTION_BLOCKED, Risk.HIGH, "Refused a request about money or payment", answer, buildJsonObject { put("reason", "payment_request") })
        say(answer, lang)
    }

    private suspend fun Conversation.readBack(prompt: String, lang: Lang): YesNo {
        mutableState.value = ConvState.ReadBack(prompt)
        mutableLastSaid.value = prompt // the confirmation UI speaks it; the home screen shows it
        return confirm.askYesNo(prompt, lang)
    }

    private suspend fun Conversation.denied(answer: YesNo, lang: Lang) {
        val word = answer.name.lowercase()
        record(EventKind.CONFIRMATION_DENIED, Risk.NONE, "Read-back for ${task()} not confirmed ($word)", null, payload { put("answer", word) })
        say(PhraseKey.TRY_AGAIN, lang)
    }

    private suspend fun Conversation.runTask(reply: UnderstandResponse, executor: TaskExecutor?, lang: Lang) {
        if (executor == null) return say(PhraseKey.TRY_AGAIN, lang)
        val app = settings.settings.value
        val task = TaskContext(
            taskId = taskId,
            intent = reply.intent,
            slots = reply.slots,
            lang = lang,
            rehearsal = app.rehearsalMode,
            spendingCapInr = app.spendingCapInr,
        )
        record(EventKind.TASK_STARTED, Risk.NONE, "Task started: ${task()}", null, payload { put("slots", reply.slots) })
        mutableState.value = ConvState.Executing(reply.intent)
        overlay.showMic(MicState.THINKING, lang)
        executing = true
        val outcome = executor.run(task)
        executing = false
        when (outcome) {
            is TaskOutcome.Done -> {
                val summary = outcome.summaryEn.ifBlank { "Task done: ${task()}" }
                record(EventKind.TASK_DONE, doneRisk(reply.intent), summary, outcome.sayParent.ifBlank { null }, payload { put("result", summary) })
                say(outcome.sayParent, lang)
            }
            is TaskOutcome.RehearsalComplete -> {
                val summary = "Practice run of ${task()} complete; nothing was booked or ordered"
                record(EventKind.TASK_DONE, doneRisk(reply.intent), summary, outcome.sayParent.ifBlank { null }, payload { put("rehearsal", true) })
                say(outcome.sayParent, lang)
            }
            is TaskOutcome.Failed -> {
                val sayParent = outcome.sayParent.ifBlank { phrase(PhraseKey.TRY_AGAIN, lang) }
                record(EventKind.TASK_FAILED, Risk.NONE, "Task failed: ${task()} (${outcome.reason})", sayParent, payload { put("reason", outcome.reason) })
                say(sayParent, lang)
            }
            TaskOutcome.Stopped -> {
                val stopped = phrase(PhraseKey.STOPPED, lang)
                record(EventKind.TASK_STOPPED, Risk.NONE, "Task stopped: ${task()}", stopped, payload())
                say(stopped, lang)
            }
        }
    }

    /** Ends the conversation after a failure nothing else handled. Never throws, except to pass on cancellation. */
    private suspend fun Conversation.endWithError(e: Exception) {
        try {
            currentCoroutineContext().ensureActive()
            val network = e is BackendError
            val sentence = phrase(if (network) PhraseKey.NETWORK_PROBLEM else PhraseKey.TRY_AGAIN, speakIn)
            if (locked != null) { // a request was under way, so the family sees it ended as failed
                val reason = (e as? BackendError)?.code ?: "error"
                val summary = if (network) "Network problem ($reason), so the ${task()} request ended" else "The ${task()} request ended after an error (${e::class.simpleName})"
                record(EventKind.TASK_FAILED, Risk.NONE, summary, sentence, payload { put("reason", reason) })
            }
            say(sentence, speakIn)
        } catch (c: CancellationException) {
            throw c
        } catch (ignored: Exception) {
            // Speaking failed as well; the screen still returns to Idle.
        }
    }

    /** Speaks [text] unless it is blank, and shows it as [lastSaid]. A cancelled conversation says nothing more. */
    private suspend fun say(text: String, lang: Lang) {
        if (text.isBlank()) return
        currentCoroutineContext().ensureActive()
        mutableLastSaid.value = text
        speechOut.speak(text, lang)
    }

    private suspend fun say(key: PhraseKey, lang: Lang) = say(phrase(key, lang), lang)

    private fun phrase(key: PhraseKey, lang: Lang): String = phrases.get(key, lang)

    /** Appends one event for this conversation. Once the parent has stopped it, nothing more is logged. */
    private fun Conversation.record(kind: EventKind, risk: Risk, summaryEn: String, summaryParent: String?, payload: JsonObject) {
        if (stopped) return
        log.append(events.event(taskId, kind, risk, summaryEn, summaryParent, speakIn, payload))
    }

    /** A log payload carrying the intent (when known) and [extra] fields. */
    private fun Conversation.payload(extra: JsonObjectBuilder.() -> Unit = {}): JsonObject = buildJsonObject {
        intent?.let { put("intent", it.code) }
        extra()
    }

    /** One conversation's own state. Dropping it at the end is what unlocks the language. */
    private class Conversation(val taskId: String, val home: Lang) {
        /** The reply language, locked by the first request; null until then. */
        var locked: Lang? = null
        var fallbackAnnounced = false
        /** The latest intent from /understand, for the log. */
        var intent: Intent? = null
        /** True while an executor runs, so a stop is logged as task_stopped. */
        var executing = false
        /** Set by onStop: from then on this conversation logs and says nothing of its own. */
        var stopped = false

        /** The language to speak in now: the locked one, else home. */
        val speakIn: Lang get() = locked ?: home

        fun task(): String = intent?.code ?: "request"
    }

    companion object {
        /** A third clarifying question in a row ends the conversation with TRY_AGAIN. */
        const val MAX_CLARIFICATIONS = 2

        /**
         * Keeps Review Focus 3 ("the network phrase within 20 s") even if the backend client's own 15 s
         * timeout never fires.
         */
        const val UNDERSTAND_TIMEOUT_MS = 18_000L

        private const val MODE_NORMAL = "normal"

        /** Rides and orders are the low-risk task_done events (plan > Decisions 9); everything else is none. */
        private fun doneRisk(intent: Intent): Risk =
            if (intent == Intent.RIDE || intent == Intent.GROCERY) Risk.LOW else Risk.NONE
    }
}
