package com.cohelper.net

import com.cohelper.core.json.ContractJson
import com.cohelper.core.model.AgentStepRequest
import com.cohelper.core.model.AgentStepResponse
import com.cohelper.core.model.ErrorBody
import com.cohelper.core.model.FamilyJoinRequest
import com.cohelper.core.model.FamilyJoinResponse
import com.cohelper.core.model.FamilyTokenRequest
import com.cohelper.core.model.FamilyTokenResponse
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
import com.cohelper.core.net.BackendHealth
import com.cohelper.core.net.NetworkHealth
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The one [BackendClient]. Every call is a JSON POST to a Supabase Edge Function at
 * `{baseUrl}/<function>`, where baseUrl is "<SUPABASE_URL>/functions/v1" (plan > Contracts v1 > Endpoints).
 *
 * **Headers.** Each call carries exactly one credential:
 * - stt, tts, understand, agent-step and log-action send `x-device-token: <token()>`. Without a token
 *   they fail at once, with no request, as BackendError("unauthorized", "not paired").
 * - pair and family-join send `x-app-key: <appKey>`, so they work before the phone holds any token.
 * - family-token sends `x-member-token: <memberToken()>`. Without one it fails at once with
 *   BackendError("unauthorized", "not joined").
 *
 * **Time.** Each call has a whole-call limit ([Timeouts]) covering the DNS lookup, connecting,
 * sending, the server's work and reading the answer. When it passes, the call is cancelled and fails
 * with "network", even if a lookup or a socket is stuck, so the parent hears the network phrase in
 * time (plan > Review Focus 3). Cancelling the calling coroutine cancels the call at once.
 *
 * **Errors.** Every failure comes back as `Result.failure(BackendError)`; only cancellation is thrown.
 * - A non-2xx answer whose body is a contract ErrorBody: its code and message.
 * - Any other non-2xx answer (a gateway page, an unknown code, a redirect): "internal", "HTTP <status>".
 * - An I/O failure or a passed time limit: "network".
 * - A 2xx answer that does not decode as the contract type: "bad_response".
 *
 * **Network signal (CH-27).** A call that ends in "network" is reported to [health] as a network
 * failure, and any 2xx answer as a success, both stamped by [clock] when the call ends. The default,
 * the app-wide NetworkHealth, is the one CloudSpeechOutput reads, so right after a stall the network
 * phrase is spoken by the phone's own voice without waiting for /tts. Other errors and cancelled
 * calls report nothing.
 *
 * Nothing is retried here; callers decide (QueuedEventLog and the agent loop have their own).
 * Redirects are not followed, so a token never travels to another address.
 */
class HttpBackendClient(
    baseUrl: String,
    private val appKey: String,
    private val token: () -> String?,
    private val memberToken: () -> String? = { null },
    client: OkHttpClient = defaultClient(),
    private val timeouts: Timeouts = Timeouts(),
    private val health: BackendHealth = NetworkHealth,
    private val clock: () -> Long = System::currentTimeMillis,
) : BackendClient {

    /**
     * Whole-call limits in milliseconds, one per endpoint (CH-25). Tests pass short ones.
     *
     * stt (13 s) and agent-step (18 s) are shorter than CH-25's 20 s (CH-27): a stalled call ends at its
     * limit and the phone's own voice then speaks the network phrase at once, so the parent hears it
     * within 20 s (plan > Review Focus 3).
     */
    data class Timeouts(
        val sttMs: Long = 13_000,
        val ttsMs: Long = 15_000,
        val understandMs: Long = 15_000,
        val agentStepMs: Long = 18_000,
        val logMs: Long = 10_000,
        val pairMs: Long = 15_000,
        val familyJoinMs: Long = 15_000,
        val familyTokenMs: Long = 10_000,
    ) {
        init {
            val all = listOf(sttMs, ttsMs, understandMs, agentStepMs, logMs, pairMs, familyJoinMs, familyTokenMs)
            require(all.all { it > 0 }) { "every time limit must be positive: $this" }
        }
    }

    private val base: HttpUrl = requireNotNull(baseUrl.trim().toHttpUrlOrNull()) {
        "the backend base URL must be an http or https URL, got \"$baseUrl\""
    }

    /**
     * [client] with this class's rules on top: the per-call limit replaces its call, read and write
     * timeouts, so none of them can end a call early (its connect timeout still applies), and
     * redirects are not followed.
     */
    private val http: OkHttpClient = client.newBuilder()
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(0, TimeUnit.MILLISECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override suspend fun stt(req: SttRequest): Result<SttResponse> =
        post(Endpoint.STT, timeouts.sttMs, req, SttRequest.serializer(), SttResponse.serializer())

    override suspend fun tts(req: TtsRequest): Result<TtsResponse> =
        post(Endpoint.TTS, timeouts.ttsMs, req, TtsRequest.serializer(), TtsResponse.serializer())

    override suspend fun understand(req: UnderstandRequest): Result<UnderstandResponse> =
        post(Endpoint.UNDERSTAND, timeouts.understandMs, req, UnderstandRequest.serializer(), UnderstandResponse.serializer())

    override suspend fun agentStep(req: AgentStepRequest): Result<AgentStepResponse> =
        post(Endpoint.AGENT_STEP, timeouts.agentStepMs, req, AgentStepRequest.serializer(), AgentStepResponse.serializer())

    override suspend fun log(event: LogEvent): Result<LogActionResponse> =
        post(Endpoint.LOG_ACTION, timeouts.logMs, event, LogEvent.serializer(), LogActionResponse.serializer())

    override suspend fun pair(req: PairRequest): Result<PairResponse> =
        post(Endpoint.PAIR, timeouts.pairMs, req, PairRequest.serializer(), PairResponse.serializer())

    override suspend fun familyJoin(req: FamilyJoinRequest): Result<FamilyJoinResponse> =
        post(Endpoint.FAMILY_JOIN, timeouts.familyJoinMs, req, FamilyJoinRequest.serializer(), FamilyJoinResponse.serializer())

    /** The answer is always `{ "ok": true }`. It must still decode, or the call fails with "bad_response". */
    override suspend fun familyToken(req: FamilyTokenRequest): Result<Unit> =
        post(Endpoint.FAMILY_TOKEN, timeouts.familyTokenMs, req, FamilyTokenRequest.serializer(), FamilyTokenResponse.serializer())
            .map { }

    /** The functions this client calls, each with the one credential it takes. */
    private enum class Endpoint(val path: String, val credential: Credential) {
        STT("stt", Credential.DEVICE_TOKEN),
        TTS("tts", Credential.DEVICE_TOKEN),
        UNDERSTAND("understand", Credential.DEVICE_TOKEN),
        AGENT_STEP("agent-step", Credential.DEVICE_TOKEN),
        LOG_ACTION("log-action", Credential.DEVICE_TOKEN),
        PAIR("pair", Credential.APP_KEY),
        FAMILY_JOIN("family-join", Credential.APP_KEY),
        FAMILY_TOKEN("family-token", Credential.MEMBER_TOKEN),
    }

    private enum class Credential(val header: String) {
        DEVICE_TOKEN("x-device-token"),
        APP_KEY("x-app-key"),
        MEMBER_TOKEN("x-member-token"),
    }

    /**
     * POSTs [body] to [endpoint] and decodes the answer. It runs on Dispatchers.IO: the JSON can be
     * megabytes of audio, and there the time limit runs on the real clock, even under a test dispatcher.
     * How the call ended goes to [health]: a 2xx answer as a success, a "network" failure as a failure.
     */
    private suspend fun <Req, Res> post(
        endpoint: Endpoint,
        timeoutMs: Long,
        body: Req,
        bodySerializer: SerializationStrategy<Req>,
        answerSerializer: DeserializationStrategy<Res>,
    ): Result<Res> = withContext(Dispatchers.IO) {
        try {
            val request = request(endpoint, body, bodySerializer)
            val reply = exchange(endpoint, request, timeoutMs)
            if (reply.code in 200..299) health.recordSuccess(clock())
            Result.success(decode(endpoint, reply, answerSerializer))
        } catch (e: BackendError) {
            if (e.code == BackendError.NETWORK) health.recordNetworkFailure(clock())
            Result.failure(e)
        }
    }

    private fun <Req> request(endpoint: Endpoint, body: Req, serializer: SerializationStrategy<Req>): Request {
        val credential = endpoint.credential
        val value = credentialValue(credential)
        val json = try {
            ContractJson.encodeToString(serializer, body)
        } catch (e: IllegalArgumentException) { // SerializationException, such as a NaN coordinate
            throw BackendError(BAD_REQUEST, "/${endpoint.path}: the request is not valid JSON: ${firstLine(e.message)}")
        }
        val builder = Request.Builder().url(base.newBuilder().addPathSegment(endpoint.path).build())
        try {
            builder.header(credential.header, value)
        } catch (e: IllegalArgumentException) {
            // OkHttp refuses line breaks and non-ASCII characters in a header value. The value is a
            // secret, so it stays out of the message.
            throw BackendError(
                BackendError.UNAUTHORIZED,
                "/${endpoint.path}: the ${credential.header} value is not a valid header value",
            )
        }
        return builder.post(json.toByteArray(Charsets.UTF_8).toRequestBody(JSON)).build()
    }

    /** The value for [credential], or BackendError("unauthorized") when the phone has no such token yet. */
    private fun credentialValue(credential: Credential): String = when (credential) {
        Credential.DEVICE_TOKEN -> token()?.takeIf { it.isNotBlank() }
            ?: throw BackendError(BackendError.UNAUTHORIZED, "not paired")
        Credential.APP_KEY -> appKey
        Credential.MEMBER_TOKEN -> memberToken()?.takeIf { it.isNotBlank() }
            ?: throw BackendError(BackendError.UNAUTHORIZED, "not joined")
    }

    /** Sends [request] and reads the whole answer within [timeoutMs], or fails with "network". */
    private suspend fun exchange(endpoint: Endpoint, request: Request, timeoutMs: Long): HttpReply {
        val reply = try {
            withTimeoutOrNull(timeoutMs) { http.newCall(request).awaitReply() }
        } catch (e: IOException) {
            throw BackendError(BackendError.NETWORK, "/${endpoint.path}: ${describe(e)}")
        }
        return reply ?: throw BackendError(BackendError.NETWORK, "/${endpoint.path}: no answer within $timeoutMs ms")
    }

    private fun <T> decode(endpoint: Endpoint, reply: HttpReply, serializer: DeserializationStrategy<T>): T {
        if (reply.code !in 200..299) throw backendErrorFor(reply.code, reply.body)
        return try {
            ContractJson.decodeFromString(serializer, reply.body)
        } catch (e: IllegalArgumentException) { // SerializationException: not JSON, a missing field, an unknown enum value
            throw BackendError(BackendError.BAD_RESPONSE, "/${endpoint.path}: ${firstLine(e.message)}")
        }
    }

    companion object {
        /** A plain OkHttpClient. HttpBackendClient adds its own time limits and redirect rule on top. */
        fun defaultClient(): OkHttpClient = OkHttpClient()

        private val JSON: MediaType = "application/json".toMediaType()
        private const val BAD_REQUEST = "bad_request"
    }
}

/** The ErrorBody codes of contracts/schemas/error.schema.json (a test compares the two). */
internal val CONTRACT_ERROR_CODES: Set<String> =
    setOf("bad_request", "unauthorized", "not_found", "provider_error", "rate_limited", "internal")

/** A whole HTTP answer, read before the call ends: the status code and the body text. */
internal class HttpReply(val code: Int, val body: String)

/**
 * The BackendError for a non-2xx answer: the ErrorBody's code and message when the body is a
 * contract ErrorBody, otherwise ("internal", "HTTP <status>"). Any reader of the Edge Functions
 * (such as CH-26's family-feed client) can map its errors with it.
 */
internal fun backendErrorFor(status: Int, body: String): BackendError {
    val error = try {
        ContractJson.decodeFromString(ErrorBody.serializer(), body).error
    } catch (e: IllegalArgumentException) {
        null
    }
    return if (error != null && error.code in CONTRACT_ERROR_CODES) {
        BackendError(error.code, error.message)
    } else {
        BackendError("internal", "HTTP $status")
    }
}

/**
 * Runs this call on OkHttp's threads and reads the whole answer there, so nothing is left open.
 * Cancelling the coroutine cancels the call; an I/O failure is thrown as its IOException.
 */
internal suspend fun Call.awaitReply(): HttpReply = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            val reply = try {
                response.use { HttpReply(it.code, it.body.string()) }
            } catch (e: IOException) {
                continuation.resumeWithException(e)
                return
            }
            continuation.resume(reply)
        }
    })
}

private fun describe(e: IOException): String = listOfNotNull(e.javaClass.simpleName, e.message).joinToString(": ")

/** The first line of a kotlinx.serialization message: what went wrong and where, without the JSON input. */
private fun firstLine(message: String?): String = message?.lineSequence()?.firstOrNull()?.take(200) ?: "unreadable"
