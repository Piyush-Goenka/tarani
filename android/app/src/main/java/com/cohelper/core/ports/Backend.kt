package com.cohelper.core.ports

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

/** Every call to the Supabase Edge Functions. Failures come back as `Result.failure(BackendError)`. */
interface BackendClient {
    suspend fun stt(req: SttRequest): Result<SttResponse>
    suspend fun tts(req: TtsRequest): Result<TtsResponse>
    suspend fun understand(req: UnderstandRequest): Result<UnderstandResponse>
    suspend fun agentStep(req: AgentStepRequest): Result<AgentStepResponse>
    suspend fun log(event: LogEvent): Result<LogActionResponse>
    suspend fun pair(req: PairRequest): Result<PairResponse>
    /** Header x-app-key. */
    suspend fun familyJoin(req: FamilyJoinRequest): Result<FamilyJoinResponse>
    /** Header x-member-token. */
    suspend fun familyToken(req: FamilyTokenRequest): Result<Unit>
}

/**
 * A failed backend call. [code] is a contract ErrorBody code (bad_request, unauthorized, not_found,
 * provider_error, rate_limited, internal) or one of the client-side codes below.
 */
class BackendError(val code: String, message: String) : Exception(message) {
    override fun toString(): String = "BackendError($code: $message)"

    companion object {
        /** I/O failure or timeout. */
        const val NETWORK = "network"
        /** The response did not decode as the contract type. */
        const val BAD_RESPONSE = "bad_response"
        /** No backend URL configured (the no-op client). */
        const val NOT_CONFIGURED = "not_configured"
        const val UNAUTHORIZED = "unauthorized"
        const val NOT_FOUND = "not_found"
    }
}
