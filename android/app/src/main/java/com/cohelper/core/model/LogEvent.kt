package com.cohelper.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// contracts/schemas/log-event.schema.json. Build LogEvents with core/log/EventFactory, never by hand.

/** POST /log-action: one event for the family's hash-chained log. */
@Serializable
data class LogEvent(
    /** A UUID made on the phone; retries reuse it, so the server stores each event once. */
    val event_id: String,
    val task_id: String?,
    val kind: EventKind,
    val risk: Risk,
    /** At most 200 characters. */
    val summary_en: String,
    /** The same event in the parent's language, or null. */
    val summary_parent: String?,
    val parent_language: Lang,
    /** Free-form; see plan > Contracts v1 > Log payload conventions. */
    val payload: JsonObject,
    /** ISO 8601 with seconds and an offset. */
    val client_ts: String,
)

/** [duplicate] is true when the event_id was already stored; [seq] and [hash] are then the stored row's. */
@Serializable
data class LogActionResponse(
    val seq: Int,
    val hash: String,
    /** Whether a push notification went to at least one family phone. */
    val alerted: Boolean,
    val duplicate: Boolean,
)
