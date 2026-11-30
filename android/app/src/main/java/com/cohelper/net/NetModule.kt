package com.cohelper.net

import com.cohelper.AppGraph
import com.cohelper.BuildConfig
import com.cohelper.core.noop.NoopBackendClient
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.DebugAction
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

/**
 * The backend client (CH-25): [HttpBackendClient] when BuildConfig.BACKEND_BASE_URL is set, and the
 * no-op client (every call fails with "not_configured") otherwise, with the debug note
 * "backend not configured".
 */
class NetModule(private val graph: AppGraph) {

    /** Why [backend] is the no-op client ("backend not configured"), or null when it is the HTTP client. */
    val backendNote: String? = backendNoteFor(BuildConfig.BACKEND_BASE_URL)

    /**
     * The one OkHttpClient for the Edge Functions. Anything else that calls the same backend, such as
     * CH-26's family-feed reader, should use it too, so the calls share connections.
     */
    val http: OkHttpClient by lazy { HttpBackendClient.defaultClient() }

    /**
     * The time limits stay at HttpBackendClient.Timeouts' defaults on purpose (CH-27: stt 13 s, agent-step
     * 18 s, the rest 10 to 15 s): with the shared NetworkHealth signal they keep the network phrase within
     * 20 s (plan > Review Focus 3). Change them only together with that check.
     */
    val backend: BackendClient by lazy {
        if (backendNote != null) {
            NoopBackendClient
        } else {
            HttpBackendClient(
                baseUrl = BuildConfig.BACKEND_BASE_URL.trim(),
                appKey = BuildConfig.APP_KEY,
                token = { graph.settings.settings.value.deviceToken },
                memberToken = { graph.settings.settings.value.memberToken },
                client = http,
            )
        }
    }

    val debugActions: List<DebugAction> = listOf(
        // "intent: ride" means the deployed backend answered; the phone must be paired first.
        DebugAction("Ping understand") {
            backendNote?.let { "$it. Set BACKEND_BASE_URL in android/secrets.properties and rebuild." }
                ?: pingUnderstand(backend)
        },
    )
}

/**
 * "backend not configured" when [baseUrl] (BuildConfig.BACKEND_BASE_URL) is blank or not an http(s)
 * URL, in which case NetModule keeps the no-op client; null when HttpBackendClient can use it.
 */
internal fun backendNoteFor(baseUrl: String): String? = when {
    baseUrl.isBlank() -> "backend not configured"
    baseUrl.trim().toHttpUrlOrNull() == null -> "backend not configured: BACKEND_BASE_URL is not an http(s) URL"
    else -> null
}
