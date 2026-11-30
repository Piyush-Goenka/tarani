package com.cohelper.core.noop

import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.AgentStepRequest
import com.cohelper.core.model.AgentStepResponse
import com.cohelper.core.model.Category
import com.cohelper.core.model.FamilyJoinRequest
import com.cohelper.core.model.FamilyJoinResponse
import com.cohelper.core.model.FamilyTokenRequest
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogActionResponse
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.PairRequest
import com.cohelper.core.model.PairResponse
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.model.SttRequest
import com.cohelper.core.model.SttResponse
import com.cohelper.core.model.TtsRequest
import com.cohelper.core.model.TtsResponse
import com.cohelper.core.model.UnderstandRequest
import com.cohelper.core.model.UnderstandResponse
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.ActionOutcome
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.RuleDecision
import com.cohelper.core.ports.RulesEngine
import com.cohelper.core.ports.ScreenReader
import com.cohelper.core.ports.SpeechInput
import com.cohelper.core.ports.SpeechOutput
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.StepResult
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskRouter
import com.cohelper.core.ports.YesNo
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

// Stand-ins the CH-02 module stubs return until each lane wires its real implementation.
// Every one of them refuses rather than acts: nothing is tapped, booked, sent or logged.

/** No screen: the accessibility service is not wired yet. */
object NoopScreenReader : ScreenReader {
    override suspend fun snapshot(includeScreenshot: Boolean): ScreenSnapshot? = null
}

object NoopActionExecutor : ActionExecutor {
    override suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot): ActionOutcome =
        ActionOutcome.Failed("not_wired")
}

/** Draws nothing and never emits an event. */
object NoopOverlayUi : OverlayUi {
    private val none = MutableSharedFlow<OverlayEvent>()
    override val events: SharedFlow<OverlayEvent> = none.asSharedFlow()
    override fun showMic(state: MicState, lang: Lang) = Unit
    override fun showBanner(text: String?) = Unit
    override fun highlight(bounds: List<Int>?) = Unit
    override fun showChoices(prompt: String, choices: List<YesNo>, lang: Lang) = Unit
    override fun hideChoices() = Unit
    override fun hideAll() = Unit
}

/** Hears nothing. */
object NoopSpeechInput : SpeechInput {
    override suspend fun listen(maxMs: Long): Heard? = null
}

/** Says nothing. */
object NoopSpeechOutput : SpeechOutput {
    override suspend fun speak(text: String, lang: Lang) = Unit
    override fun stop() = Unit
}

/** Every question times out, so nothing is ever confirmed. */
object NoopConfirmationUi : ConfirmationUi {
    override suspend fun askYesNo(prompt: String, lang: Lang): YesNo = YesNo.TIMEOUT
}

/** Consent is never given. */
object NoopConsent : Consent {
    override suspend fun obtain(task: TaskContext, category: Category, summary: String, amountInr: Int?): Boolean = false
}

/** Drops every event. */
object NoopEventLog : EventLog {
    override fun append(event: LogEvent) = Unit
}

/** Blocks every action. */
object NoopRulesEngine : RulesEngine {
    override fun evaluate(action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): RuleDecision =
        RuleDecision.Block(BlockReason.STOPPED)
}

/** Performs nothing: every action comes back BLOCKED with the note "not_wired". */
object NoopGuardedExecutor : GuardedExecutor {
    override suspend fun perform(action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): StepResult =
        StepResult(StepOutcome.BLOCKED, task, blockReason = BlockReason.STOPPED, note = "not_wired")
}

/** No executor for any intent. */
object NoopTaskRouter : TaskRouter {
    override fun executorFor(intent: Intent): TaskExecutor? = null
}

/**
 * The backend before CH-25 wires the HTTP client, or when BACKEND_BASE_URL is blank: every call
 * fails with BackendError("not_configured").
 */
object NoopBackendClient : BackendClient {
    private fun <T> notConfigured(): Result<T> =
        Result.failure(BackendError(BackendError.NOT_CONFIGURED, "backend not configured"))

    override suspend fun stt(req: SttRequest): Result<SttResponse> = notConfigured()
    override suspend fun tts(req: TtsRequest): Result<TtsResponse> = notConfigured()
    override suspend fun understand(req: UnderstandRequest): Result<UnderstandResponse> = notConfigured()
    override suspend fun agentStep(req: AgentStepRequest): Result<AgentStepResponse> = notConfigured()
    override suspend fun log(event: LogEvent): Result<LogActionResponse> = notConfigured()
    override suspend fun pair(req: PairRequest): Result<PairResponse> = notConfigured()
    override suspend fun familyJoin(req: FamilyJoinRequest): Result<FamilyJoinResponse> = notConfigured()
    override suspend fun familyToken(req: FamilyTokenRequest): Result<Unit> = notConfigured()
}
