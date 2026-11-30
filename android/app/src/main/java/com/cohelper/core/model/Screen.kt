package com.cohelper.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// contracts/schemas/screen-snapshot.schema.json. Property names match the JSON keys (snake_case),
// except `package`, a Kotlin keyword, which is `pkg` here.

/** One kept node of the accessibility tree. Strings are "" when absent. */
@Serializable
data class ScreenNode(
    /** Index within this snapshot only: ids run 0 to n-1 in depth-first order. */
    val id: Int,
    /** Id of the nearest kept ancestor, or null for a top-level node. */
    val parent: Int?,
    /** Always "" for a sensitive node, so a PIN never leaves the phone. */
    val text: String,
    val desc: String,
    val res_id: String,
    val cls: String,
    /** [left, top, right, bottom] in screen pixels; exactly four values, which may be negative. */
    val bounds: List<Int>,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    /** null when the view is not checkable. */
    val checked: Boolean?,
    val selected: Boolean,
    val enabled: Boolean,
    /** A password field or an accessibility-data-sensitive view. */
    val sensitive: Boolean,
)

/** The screen as the accessibility service serializes it (CH-10 builds it). */
@Serializable
data class ScreenSnapshot(
    /** Package name of the app on screen. */
    @SerialName("package") val pkg: String,
    /** ISO 8601 with seconds and an offset. */
    val captured_at: String,
    val width: Int,
    val height: Int,
    val nodes: List<ScreenNode>,
    /** Base64 JPEG when the caller asked for one, otherwise null. */
    val screenshot_b64: String?,
)
