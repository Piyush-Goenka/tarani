package com.cohelper.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// contracts/schemas/understand.schema.json and common.schema.json#/$defs/SavedPlace.

/** A place the family saved during setup, such as "Hanuman Mandir". */
@Serializable
data class SavedPlace(
    val label: String,
    val address: String,
    val lat: Double,
    val lng: Double,
)

/** POST /understand. */
@Serializable
data class UnderstandRequest(
    /** What the parent said or typed. */
    val transcript: String,
    /** Decided on the phone by LanguagePolicy. */
    val reply_language: Lang,
    val context: UnderstandContext,
)

@Serializable
data class UnderstandContext(
    /** Package names from the allowlist that are installed. */
    val installed_apps: List<String>,
    val saved_places: List<SavedPlace>,
    /** ISO 8601 with seconds and an offset, such as 2026-11-28T10:00:00+05:30. */
    val now: String,
    /** The clarifying question this transcript answers, or null. */
    val pending_question: String?,
    /** "normal" or "scam_check". */
    val mode: String,
)

@Serializable
data class UnderstandResponse(
    val intent: Intent,
    /** Shape depends on [intent]; read it with `slots.decodeSlots<RideSlots>()` and friends (Slots.kt). */
    val slots: JsonObject,
    /** Always equals the request's reply_language. */
    val reply_language: Lang,
    /** What to speak now, in reply_language. */
    val say: String,
    /** true when [say] is a read-back that needs a yes or no. */
    val needs_confirmation: Boolean,
    /** At most one question; when set, [say] is ignored. */
    val clarifying_question: String?,
)
