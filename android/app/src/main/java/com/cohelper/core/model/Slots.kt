package com.cohelper.core.model

import com.cohelper.core.json.ContractJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

// Typed views of UnderstandResponse.slots (plan > Contracts v1 > Slot shapes by intent).
// stop, smalltalk, refuse_payment and unknown carry `{}`. Extra keys are ignored when decoding.

/** [ride_type] is "auto", "car" or "any". [destination_query] may be "" while a question is pending. */
@Serializable
data class RideSlots(val place_label: String?, val destination_query: String, val ride_type: String)

/** [name] is in English, as grocery apps list it; [unit] is null for a count. */
@Serializable
data class GroceryItem(val name: String, val qty: Double, val unit: String?)

/** [app] is "blinkit", "zepto" or "any". */
@Serializable
data class GrocerySlots(val items: List<GroceryItem>, val app: String)

/** [from_query] null means the current location; [mode] is "transit", "driving" or "walking". */
@Serializable
data class RouteSlots(val from_query: String?, val to_query: String, val mode: String)

@Serializable
data class FormSlots(val url: String?)

/** [verdict] is "likely_scam", "suspicious" or "looks_safe". */
@Serializable
data class ScamSlots(val verdict: String, val reasons: List<String>)

@Serializable
data class ReminderAckSlots(val taken: Boolean)

/** `response.slots.decodeSlots<RideSlots>()`. Throws a SerializationException when the shape does not match. */
inline fun <reified T> JsonObject.decodeSlots(): T = ContractJson.decodeFromJsonElement(this)

/** The reverse of [decodeSlots], for building a TaskContext in code and tests: `encodeSlots(RideSlots(...))`. */
inline fun <reified T> encodeSlots(slots: T): JsonObject = ContractJson.encodeToJsonElement(slots).jsonObject
