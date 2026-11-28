package com.cohelper.core.log

import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.Risk
import com.cohelper.core.ports.Clock
import com.cohelper.core.ports.IdSource
import kotlinx.serialization.json.JsonObject

/**
 * The one place LogEvents are built: a fresh event_id and the current client_ts on every event.
 * Payload conventions are in plan > Contracts v1 > Log payload conventions; build payloads with
 * kotlinx.serialization's `buildJsonObject { put("reason", "OVER_CAP") }`.
 */
class EventFactory(private val clock: Clock, private val ids: IdSource) {

    /**
     * [summaryEn] is cut to [MAX_SUMMARY_EN] characters (code points), because the server rejects a
     * longer one with a permanent 400 and the queued event would never be delivered.
     */
    fun event(
        taskId: String?,
        kind: EventKind,
        risk: Risk,
        summaryEn: String,
        summaryParent: String?,
        lang: Lang,
        payload: JsonObject = JsonObject(emptyMap()),
    ): LogEvent = LogEvent(
        event_id = ids.next(),
        task_id = taskId,
        kind = kind,
        risk = risk,
        summary_en = summaryEn.cutToCodePoints(MAX_SUMMARY_EN),
        summary_parent = summaryParent,
        parent_language = lang,
        payload = payload,
        client_ts = clock.nowIso(),
    )

    companion object {
        const val MAX_SUMMARY_EN = 200

        internal fun String.cutToCodePoints(max: Int): String =
            if (codePointCount(0, length) <= max) this else substring(0, offsetByCodePoints(0, max))
    }
}
