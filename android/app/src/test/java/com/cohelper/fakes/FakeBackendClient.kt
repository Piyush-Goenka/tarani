package com.cohelper.fakes

import com.cohelper.core.model.AgentStepRequest
import com.cohelper.core.model.AgentStepResponse
import com.cohelper.core.model.FamilyJoinRequest
import com.cohelper.core.model.FamilyJoinResponse
import com.cohelper.core.model.FamilyTokenRequest
import com.cohelper.core.model.LogActionResponse
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.PairRequest
import com.cohelper.core.model.PairResponse
import com.cohelper.core.model.SttRequest
import com.cohelper.core.model.SttResponse
import com.cohelper.core.model.TtsRequest
import com.cohelper.core.model.TtsResponse
import com.cohelper.core.model.UnderstandRequest
import com.cohelper.core.model.UnderstandResponse
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError
import kotlinx.coroutines.delay

/**
 * A scripted [BackendClient]. Each method takes its reply from its own queue, oldest first:
 *
 * ```
 * backend.understandReplies += Result.success(fixture<UnderstandResponse>("understand.response.ride-hi"))
 * backend.logReplies += listOf(Result.failure(BackendError("network", "down")), Result.success(...))
 * ```
 *
 * With an empty queue, `log` succeeds (seq 1, 2, ...) and `familyToken` succeeds, so fire-and-forget
 * callers need no setup; every other method fails with BackendError("no_reply") naming the method.
 * [down] makes every call fail with BackendError("network") without touching the queues.
 * Every request is recorded in [requests], in call order.
 */
class FakeBackendClient : BackendClient {

    val sttReplies = ArrayDeque<Result<SttResponse>>()
    val ttsReplies = ArrayDeque<Result<TtsResponse>>()
    val understandReplies = ArrayDeque<Result<UnderstandResponse>>()
    val agentStepReplies = ArrayDeque<Result<AgentStepResponse>>()
    val logReplies = ArrayDeque<Result<LogActionResponse>>()
    val pairReplies = ArrayDeque<Result<PairResponse>>()
    val familyJoinReplies = ArrayDeque<Result<FamilyJoinResponse>>()
    val familyTokenReplies = ArrayDeque<Result<Unit>>()

    /** Every request object (SttRequest, LogEvent, FamilyTokenRequest, ...), in call order. */
    val requests = mutableListOf<Any>()

    /** When true, every call fails with BackendError("network") and the queues are left alone. */
    var down = false

    /** Virtual-time delay before each reply, to test timeouts and cancellation. */
    var latencyMs = 0L

    /** Events whose `log` call succeeded, in order (duplicates included when the reply said so). */
    val loggedEvents = mutableListOf<LogEvent>()

    /** Number of `log` calls, failed ones included. */
    val logCalls: Int get() = requests.count { it is LogEvent }

    val sttRequests: List<SttRequest> get() = requests.filterIsInstance<SttRequest>()
    val ttsRequests: List<TtsRequest> get() = requests.filterIsInstance<TtsRequest>()
    val understandRequests: List<UnderstandRequest> get() = requests.filterIsInstance<UnderstandRequest>()
    val agentStepRequests: List<AgentStepRequest> get() = requests.filterIsInstance<AgentStepRequest>()
    val pairRequests: List<PairRequest> get() = requests.filterIsInstance<PairRequest>()
    val familyJoinRequests: List<FamilyJoinRequest> get() = requests.filterIsInstance<FamilyJoinRequest>()
    val familyTokenRequests: List<FamilyTokenRequest> get() = requests.filterIsInstance<FamilyTokenRequest>()

    private var nextSeq = 1

    override suspend fun stt(req: SttRequest) = reply(req, sttReplies, "stt")
    override suspend fun tts(req: TtsRequest) = reply(req, ttsReplies, "tts")
    override suspend fun understand(req: UnderstandRequest) = reply(req, understandReplies, "understand")
    override suspend fun agentStep(req: AgentStepRequest) = reply(req, agentStepReplies, "agentStep")
    override suspend fun pair(req: PairRequest) = reply(req, pairReplies, "pair")
    override suspend fun familyJoin(req: FamilyJoinRequest) = reply(req, familyJoinReplies, "familyJoin")

    override suspend fun familyToken(req: FamilyTokenRequest): Result<Unit> =
        reply(req, familyTokenReplies, "familyToken") { Result.success(Unit) }

    override suspend fun log(event: LogEvent): Result<LogActionResponse> =
        reply(event, logReplies, "log") { Result.success(logOk()) }
            .onSuccess { loggedEvents += event }

    /** A successful log reply with the next sequence number. */
    fun logOk(duplicate: Boolean = false, alerted: Boolean = false): LogActionResponse {
        val seq = nextSeq++
        return LogActionResponse(seq = seq, hash = seq.toString(16).padStart(64, '0'), alerted = alerted, duplicate = duplicate)
    }

    private suspend fun <T> reply(
        request: Any,
        queue: ArrayDeque<Result<T>>,
        method: String,
        whenEmpty: () -> Result<T> = { Result.failure(BackendError("no_reply", "FakeBackendClient has no queued $method reply")) },
    ): Result<T> {
        requests += request
        if (latencyMs > 0) delay(latencyMs)
        if (down) return Result.failure(BackendError(BackendError.NETWORK, "FakeBackendClient is down"))
        return queue.removeFirstOrNull() ?: whenEmpty()
    }
}
