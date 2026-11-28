package com.cohelper.net

import com.cohelper.core.model.Lang
import com.cohelper.core.model.SavedPlace
import com.cohelper.core.model.UnderstandContext
import com.cohelper.core.model.UnderstandRequest
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError

/**
 * What the "Ping understand" debug action sends: contracts/fixtures/understand.request.ride-hi.json
 * (a Hindi request for an auto to Hanuman Mandir), copied here because the APK does not bundle the
 * fixtures. A test keeps the two equal.
 */
internal val PING_UNDERSTAND_REQUEST = UnderstandRequest(
    transcript = "हनुमान मंदिर के लिए ऑटो बुला दो",
    reply_language = Lang.HI,
    context = UnderstandContext(
        installed_apps = listOf(
            "com.ubercab",
            "com.grofers.customerapp",
            "com.zeptoconsumerapp",
            "com.google.android.apps.maps",
            "com.android.chrome",
        ),
        saved_places = listOf(SavedPlace(label = "Hanuman Mandir", address = "Hanuman Mandir, CP", lat = 28.6315, lng = 77.2167)),
        now = "2026-11-28T10:00:00+05:30",
        pending_question = null,
        mode = "normal",
    ),
)

/**
 * Sends [PING_UNDERSTAND_REQUEST] and describes the answer for the debug screen: the intent first
 * ("intent: ride" means the deployed backend works end to end), or the error code and message.
 */
internal suspend fun pingUnderstand(backend: BackendClient): String {
    val started = System.nanoTime()
    val result = backend.understand(PING_UNDERSTAND_REQUEST)
    val tookMs = (System.nanoTime() - started) / 1_000_000
    return result.fold(
        onSuccess = { "intent: ${it.intent.code}\nsay: ${it.say}\ntook $tookMs ms" },
        onFailure = { e ->
            val code = (e as? BackendError)?.code ?: e.javaClass.simpleName
            "failed: $code: ${e.message}\ntook $tookMs ms"
        },
    )
}
