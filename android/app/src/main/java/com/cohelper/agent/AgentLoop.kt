package com.cohelper.agent

import com.cohelper.core.json.ContractJson
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.AgentStepRequest
import com.cohelper.core.model.AgentStepResponse
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.Risk
import com.cohelper.core.model.SavedPlace
import com.cohelper.core.model.StepHistoryItem
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.ScreenReader
import com.cohelper.core.ports.SpeechInput
import com.cohelper.core.ports.SpeechOutput
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.StepResult
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * The Level 0 agent (plan > Decisions 3): the executor for a task with no scripted flow, and the
 * router's fallback for ride, grocery, route and form. Up to [maxSteps] times it:
 *
 * 1. Reads the screen. No screen means the accessibility service is off: `Failed("no_screen", SERVICE_OFF)`.
 * 2. Asks /agent-step for one action, with the goal from [GoalWriter], the history so far and the
 *    categories the parent has confirmed. A fast failure is retried once, a stall is not ([nextAction]).
 * 3. Shows the narration on the banner, and speaks it for open_app, open_url, confirm_consequential and done.
 * 4. Carries the action out:
 *    - done ends the task: `Done(result, thought)`, or `Failed("agent_gave_up", result)`.
 *    - ask_user asks the parent through [ask]; the answer goes to the history as the step's note.
 *    - confirm_consequential asks [consent] for the double confirmation here, never through the guard,
 *      whose executor would refuse it as "not_an_ui_action". Yes adds the category to the task; no ends it.
 *    - Every other action goes through [guarded] (the rules, and consent for a final button), and the
 *      task continues from the guard's task, so step counts and grants carry over.
 * 5. Logs `task_step` (risk none) with payload `{action_type, outcome}`.
 *
 * [maxConsecutiveFailures] failed steps in a row end the task as stuck; so do running out of steps
 * and [taskTimeoutMs]. Every exit, a cancellation by the stop button included, hides the banner and
 * clears the highlight. The model's `amount_inr` is only read back to the parent: the guard checks
 * the price on the screen against the spending cap.
 */
class AgentLoop(
    private val reader: ScreenReader,
    private val backend: BackendClient,
    private val guarded: GuardedExecutor,
    private val consent: Consent,
    /** Asks the parent a question in [Lang] and returns the answer, or null when nothing was heard. */
    private val ask: suspend (question: String, lang: Lang) -> String?,
    private val overlay: OverlayUi,
    private val speech: SpeechOutput,
    private val log: EventLog,
    private val events: EventFactory,
    private val phrases: Phrases,
    private val savedPlaces: () -> List<SavedPlace>,
    private val maxSteps: Int = 30,
    private val maxConsecutiveFailures: Int = 3,
    private val taskTimeoutMs: Long = 240_000,
    /** Measures how long a failed /agent-step took; tests pass their virtual time. */
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : TaskExecutor {

    init {
        require(maxSteps > 0) { "maxSteps must be positive, not $maxSteps" }
        require(maxConsecutiveFailures > 0) { "maxConsecutiveFailures must be positive, not $maxConsecutiveFailures" }
        require(taskTimeoutMs > 0) { "taskTimeoutMs must be positive, not $taskTimeoutMs" }
    }

    override suspend fun run(task: TaskContext): TaskOutcome = try {
        withTimeoutOrNull(taskTimeoutMs) { steps(task) } ?: failed("timeout", PhraseKey.TRY_AGAIN, task.lang)
    } catch (e: CancellationException) {
        throw e
    } catch (e: BackendError) {
        // Thrown by a question or a consent that could not hear the parent (/stt failed, or no microphone).
        if (e.code == BackendError.NETWORK) {
            failed("network", PhraseKey.NETWORK_PROBLEM, task.lang)
        } else {
            failed(e.code, PhraseKey.TRY_AGAIN, task.lang)
        }
    } catch (e: Exception) {
        // Any other failure ends the task with an apology instead of crashing the parent's app.
        failed("error", PhraseKey.TRY_AGAIN, task.lang)
    } finally {
        overlay.showBanner(null)
        overlay.highlight(null)
    }

    private suspend fun steps(start: TaskContext): TaskOutcome {
        val lang = start.lang
        val goal = GoalWriter.goal(start, savedPlaces())
        val history = mutableListOf<StepHistoryItem>()
        var task = start
        var failures = 0
        for (index in 0 until maxSteps) {
            val snapshot = reader.snapshot() ?: return failed("no_screen", PhraseKey.SERVICE_OFF, lang)
            val request = AgentStepRequest(
                task_id = task.taskId, goal = goal, intent = task.intent, slots = task.slots, reply_language = lang,
                step_index = index, snapshot = snapshot, history = history.toList(),
                confirmations_granted = task.confirmationsGranted.toList(),
            )
            val reply = nextAction(request) ?: return failed("network", PhraseKey.NETWORK_PROBLEM, lang)
            val proposed = reply.action
            // Keyboard Enter may submit a form without tapping its guarded Submit button.
            val action = if (task.intent == Intent.FORM && proposed is AgentAction.Type) proposed.copy(submit = false) else proposed
            narrate(action, reply.narration, lang)

            val step = when (action) {
                is AgentAction.Done -> Step(if (action.success) OK else FAILED, end = finish(action, reply.thought, lang))
                is AgentAction.AskUser -> {
                    val answer = ask(action.question, lang)?.trim()?.takeIf { it.isNotEmpty() }
                    if (answer != null) Step(OK, note = answer) else Step(FAILED, note = NO_ANSWER)
                }
                is AgentAction.ConfirmConsequential ->
                    if (consent.obtain(task, action.category, action.summary, action.amount_inr)) {
                        task = task.copy(confirmationsGranted = task.confirmationsGranted + action.category)
                        Step(OK)
                    } else {
                        Step(DENIED, end = failed("denied", PhraseKey.CANCELLED_OK, lang))
                    }
                else -> {
                    val result = guarded.perform(action, snapshot, task)
                    task = result.task
                    guardedStep(result, lang)
                }
            }
            logStep(task, index, action, step.outcome, reply)
            step.end?.let { return it }

            history += StepHistoryItem(action, step.outcome, step.note)
            failures = if (step.outcome == FAILED) failures + 1 else 0
            if (failures >= maxConsecutiveFailures) return failed("stuck", PhraseKey.TRY_AGAIN, lang)
        }
        return failed("step_limit", PhraseKey.TRY_AGAIN, lang)
    }

    /**
     * The model's next action, or null when /agent-step cannot be reached. A failure that comes back
     * within [FAST_FAILURE_MS] (a refused connection, a quick error) is retried once. A slower one (a
     * stall that ran out the client's time budget) is not: two stalls in a row would keep the parent
     * waiting well past the 20 s in which they must hear the network phrase (Review Focus 3).
     */
    private suspend fun nextAction(request: AgentStepRequest): AgentStepResponse? {
        val started = timeSource.markNow()
        backend.agentStep(request).valueOrNull()?.let { return it }
        if (started.elapsedNow() >= FAST_FAILURE_MS.milliseconds) return null
        return backend.agentStep(request).valueOrNull()
    }

    /** The banner shows every narration; the voice speaks it only when the parent should hear it. */
    private suspend fun narrate(action: AgentAction, narration: String, lang: Lang) {
        if (narration.isBlank()) return
        overlay.showBanner(narration)
        val spoken = action is AgentAction.OpenApp || action is AgentAction.OpenUrl ||
            action is AgentAction.ConfirmConsequential || action is AgentAction.Done
        if (spoken) speech.speak(narration, lang)
    }

    /** done: the model's result for the parent, or a phrase when it is blank (never "done" after a failure). */
    private fun finish(done: AgentAction.Done, thought: String, lang: Lang): TaskOutcome =
        if (done.success) {
            TaskOutcome.Done(done.result.ifBlank { phrases.get(PhraseKey.DONE_GENERIC, lang) }, thought)
        } else {
            TaskOutcome.Failed("agent_gave_up", done.result.ifBlank { phrases.get(PhraseKey.TRY_AGAIN, lang) })
        }

    private fun guardedStep(result: StepResult, lang: Lang): Step = when (result.outcome) {
        StepOutcome.OK -> Step(OK, note = result.note)
        StepOutcome.FAILED -> Step(FAILED, note = result.note)
        StepOutcome.BLOCKED -> Step(BLOCKED, note = result.note, end = blockedOutcome(result.blockReason, lang, phrases))
        StepOutcome.DENIED -> Step(DENIED, note = result.note, end = failed("denied", PhraseKey.CANCELLED_OK, lang))
        StepOutcome.REHEARSAL_STOP -> Step("rehearsal_stop", end = TaskOutcome.RehearsalComplete(phrases.get(PhraseKey.REHEARSAL_DONE, lang)))
        StepOutcome.STOPPED -> Step("stopped", end = TaskOutcome.Stopped)
    }

    /** One `task_step` event: the narration as the parent's summary, the model's thought in the English one. */
    private fun logStep(task: TaskContext, index: Int, action: AgentAction, outcome: String, reply: AgentStepResponse) {
        val type = typeName(action)
        val summary = buildString {
            append("Agent step ").append(index + 1).append(": ").append(type).append(' ').append(outcome)
            val thought = reply.thought.trim()
            if (thought.isNotEmpty()) append(". ").append(thought)
        }
        val payload = buildJsonObject {
            put("action_type", type)
            put("outcome", outcome)
        }
        val parent = reply.narration.trim().ifEmpty { null }
        log.append(events.event(task.taskId, EventKind.TASK_STEP, Risk.NONE, summary, parent, task.lang, payload))
    }

    private fun failed(reason: String, key: PhraseKey, lang: Lang) = TaskOutcome.Failed(reason, phrases.get(key, lang))

    /** What one step did, for the history and the log, and how the task ends when the step ended it. */
    private class Step(val outcome: String, val note: String? = null, val end: TaskOutcome? = null)

    companion object {
        /** A failed /agent-step that took less than this is retried once; a slower one is not. */
        const val FAST_FAILURE_MS = 3_000L

        /** The history note of a question nobody answered. */
        const val NO_ANSWER = "no answer"

        // StepHistoryItem outcomes (contracts: ok, failed, blocked, denied).
        private const val OK = "ok"
        private const val FAILED = "failed"
        private const val BLOCKED = "blocked"
        private const val DENIED = "denied"

        /**
         * How a step the rules blocked ends a task, for the agent loop and the scripted flows alike: the
         * reason in lower case ("payment_screen"), and the phrase that tells the parent why.
         * PAYMENT_SCREEN, BLOCKED_APP and BLOCKED_URL say NOT_ALLOWED_PAYMENT; CASH_NOT_SELECTED says
         * CASH_UNAVAILABLE; OVER_CAP says OVER_CAP; anything else says TRY_AGAIN.
         */
        fun blockedOutcome(reason: BlockReason?, lang: Lang, phrases: Phrases): TaskOutcome.Failed {
            val key = when (reason) {
                BlockReason.PAYMENT_SCREEN, BlockReason.BLOCKED_APP, BlockReason.BLOCKED_URL -> PhraseKey.NOT_ALLOWED_PAYMENT
                BlockReason.CASH_NOT_SELECTED -> PhraseKey.CASH_UNAVAILABLE
                BlockReason.OVER_CAP -> PhraseKey.OVER_CAP
                else -> PhraseKey.TRY_AGAIN
            }
            return TaskOutcome.Failed(reason?.name?.lowercase() ?: BLOCKED, phrases.get(key, lang))
        }

        /**
         * How long [spokenAsk] listens. The model asks only for a choice the parent must make ("auto or
         * car?"), so the answer is short, and a listen of up to 10 s ends soon after the parent stops
         * speaking (CH-13's short-answer profile, as for a yes/no). A longer listen waits for more speech
         * than one word holds, and could keep the parent waiting until the cap.
         */
        const val ANSWER_LISTEN_MS = 10_000L

        /**
         * The `ask` for the real app: shows the question on the banner and speaks it, then listens once with
         * the mic shown as LISTENING, and returns what the parent said, or null for silence. A failed /stt
         * throws [BackendError], which the loop turns into the network phrase.
         */
        fun spokenAsk(speechIn: SpeechInput, speechOut: SpeechOutput, overlay: OverlayUi): suspend (String, Lang) -> String? =
            { question, lang ->
                overlay.showBanner(question)
                speechOut.speak(question, lang)
                overlay.showMic(MicState.LISTENING, lang)
                try {
                    speechIn.listen(ANSWER_LISTEN_MS)?.text
                } finally {
                    overlay.showMic(MicState.THINKING, lang)
                }
            }

        /** The action's wire name ("tap", "open_url"), straight from its @SerialName. */
        private fun typeName(action: AgentAction): String =
            ContractJson.encodeToJsonElement(AgentAction.serializer(), action).jsonObject.getValue("type").jsonPrimitive.content

        /** The value, or null for a failure. A cancellation reported as a failure is rethrown, never retried. */
        private fun <T> Result<T>.valueOrNull(): T? = getOrElse { e -> if (e is CancellationException) throw e else null }
    }
}
