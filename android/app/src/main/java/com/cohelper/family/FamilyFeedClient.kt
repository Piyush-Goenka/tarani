package com.cohelper.family

import com.cohelper.core.json.ContractJson
import com.cohelper.core.model.ErrorBody
import com.cohelper.core.model.FamilyFeedResponse
import com.cohelper.core.ports.BackendError
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * GET {baseUrl}/family-feed?key=<view key>&after_seq=<n> for the family app's full log. The feed is not
 * on the BackendClient port: it takes no auth header, only the view key from the dashboard link.
 *
 * Failures use HttpBackendClient's codes (CH-25): a contract ErrorBody gives its own code (404
 * "not_found" for an unknown key), any other non-2xx "internal", an I/O failure or timeout "network",
 * an unreadable 2xx body "bad_response", and a blank base URL "not_configured".
 */
class FamilyFeedClient(baseUrl: String, private val http: OkHttpClient = defaultHttpClient()) {

    private val endpoint: HttpUrl? = baseUrl.trim().trimEnd('/').takeIf { it.isNotEmpty() }?.let { "$it/family-feed".toHttpUrlOrNull() }

    /** The family's events with seq > [afterSeq], ascending, at most 200 per call. */
    suspend fun fetch(viewKey: String, afterSeq: Int): Result<FamilyFeedResponse> {
        val url = endpoint?.newBuilder()
            ?.addQueryParameter("key", viewKey)
            ?.addQueryParameter("after_seq", afterSeq.coerceAtLeast(0).toString())
            ?.build()
            ?: return Result.failure(BackendError(BackendError.NOT_CONFIGURED, "backend not configured"))
        val reply = try {
            http.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).await()
        } catch (e: IOException) {
            return Result.failure(BackendError(BackendError.NETWORK, e.message ?: e.javaClass.simpleName))
        }
        if (reply.code !in 200..299) return Result.failure(errorFor(reply.code, reply.body))
        return try {
            Result.success(ContractJson.decodeFromString(FamilyFeedResponse.serializer(), reply.body))
        } catch (e: IllegalArgumentException) {
            Result.failure(BackendError(BackendError.BAD_RESPONSE, "family-feed: ${e.message}"))
        }
    }

    private class Reply(val code: Int, val body: String)

    /** Runs the call on OkHttp's threads; cancelling the coroutine cancels the call. */
    private suspend fun Call.await(): Reply = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)

            override fun onResponse(call: Call, response: Response) {
                val reply = try {
                    response.use { Reply(it.code, it.body.string()) }
                } catch (e: IOException) {
                    cont.resumeWithException(e)
                    return
                }
                cont.resume(reply)
            }
        })
    }

    companion object {
        /** Gives up after 15 s, so a dead network shows as "network" while the last loaded log stays on screen. */
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()

        internal fun errorFor(status: Int, body: String): BackendError {
            val parsed = try {
                ContractJson.decodeFromString(ErrorBody.serializer(), body)
            } catch (e: IllegalArgumentException) {
                null
            }
            return parsed?.let { BackendError(it.error.code, it.error.message) } ?: BackendError("internal", "HTTP $status")
        }
    }
}
