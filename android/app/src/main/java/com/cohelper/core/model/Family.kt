package com.cohelper.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// contracts/schemas/pair, family-join, family-token and family-feed, plus common FamilyInfo.

/** POST /pair (header x-app-key): the parent's phone creates the family during setup. */
@Serializable
data class PairRequest(
    val parent_name: String,
    val home_language: Lang,
    val device_name: String,
)

@Serializable
data class PairResponse(
    val family_id: String,
    val device_id: String,
    /** Sent as x-device-token on every later call from this phone. */
    val device_token: String,
    /** Six characters with no I, L, O, 0 or 1. */
    val pair_code: String,
    /** Exactly cohelper://join?code=<pair_code>. */
    val join_link: String,
    val dashboard_url: String,
)

/** The family as family-feed and family-join return it. */
@Serializable
data class FamilyInfo(
    val id: String,
    val parent_name: String,
    val home_language: Lang,
)

/** POST /family-join (header x-app-key): a family member's phone joins with the pair code. */
@Serializable
data class FamilyJoinRequest(
    /** As typed; the server uppercases it and drops spaces and dashes. */
    val pair_code: String,
    val display_name: String,
    /** The phone's Firebase token, or null when Firebase is not set up. */
    val fcm_token: String?,
)

@Serializable
data class FamilyJoinResponse(
    val member_id: String,
    /** Sent as x-member-token to /family-token. */
    val member_token: String,
    val family: FamilyInfo,
    val dashboard_url: String,
)

/** POST /family-token (header x-member-token), after Firebase rotates the token. */
@Serializable
data class FamilyTokenRequest(
    val fcm_token: String,
)

/** Always `{ "ok": true }`. */
@Serializable
data class FamilyTokenResponse(
    val ok: Boolean,
)

/** A stored log row: every [LogEvent] field plus the chain fields. family_id is not included. */
@Serializable
data class ActionRow(
    val event_id: String,
    val task_id: String?,
    val kind: EventKind,
    val risk: Risk,
    val summary_en: String,
    val summary_parent: String?,
    val parent_language: Lang,
    val payload: JsonObject,
    val client_ts: String,
    val seq: Int,
    /** Set by log-action; part of the hash. */
    val server_ts: String,
    /** The previous row's hash; 64 zeros for seq 1. */
    val prev_hash: String,
    val hash: String,
)

/** GET /family-feed?key=<view_key>&after_seq=<int>. */
@Serializable
data class FamilyFeedResponse(
    val family: FamilyInfo,
    /** Rows with seq > after_seq, ascending, at most 200. */
    val events: List<ActionRow>,
    /** The last request from the parent's phone, or null. */
    val last_seen: String?,
)
