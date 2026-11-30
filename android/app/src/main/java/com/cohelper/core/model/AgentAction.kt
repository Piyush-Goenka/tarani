package com.cohelper.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One step of the agent loop (contracts/schemas/agent-action.schema.json). On the wire each variant is
 * an object whose "type" names it: `{"type": "tap", "node": 7}`. [com.cohelper.core.json.ContractJson]
 * uses "type" as the class discriminator.
 */
@Serializable
sealed interface AgentAction {

    @Serializable
    @SerialName("tap")
    data class Tap(val node: Int) : AgentAction

    /** Screen pixels. */
    @Serializable
    @SerialName("tap_xy")
    data class TapXy(val x: Int, val y: Int) : AgentAction

    /** With [submit], press the keyboard's action key after typing. */
    @Serializable
    @SerialName("type")
    data class Type(val node: Int, val text: String, val submit: Boolean) : AgentAction

    /** [direction] is "up", "down", "left" or "right"; a null [node] scrolls the whole screen. */
    @Serializable
    @SerialName("scroll")
    data class Scroll(val direction: String, val node: Int?) : AgentAction

    @Serializable
    @SerialName("back")
    data object Back : AgentAction

    @Serializable
    @SerialName("home")
    data object Home : AgentAction

    /** Must be in the allowlist; the rules engine enforces it. */
    @Serializable
    @SerialName("open_app")
    data class OpenApp(@SerialName("package") val pkg: String) : AgentAction

    /** Must start with an allowlisted prefix. */
    @Serializable
    @SerialName("open_url")
    data class OpenUrl(val url: String) : AgentAction

    /** 100 to 5000 ms. */
    @Serializable
    @SerialName("wait")
    data class Wait(val ms: Int) : AgentAction

    /** [question] is in the reply language. */
    @Serializable
    @SerialName("ask_user")
    data class AskUser(val question: String) : AgentAction

    /** [summary] is in the reply language; [amount_inr] is whole rupees, or null when no amount applies. */
    @Serializable
    @SerialName("confirm_consequential")
    data class ConfirmConsequential(val category: Category, val summary: String, val amount_inr: Int?) : AgentAction

    /** [result] is what to tell the parent, in the reply language; it may be "". */
    @Serializable
    @SerialName("done")
    data class Done(val success: Boolean, val result: String) : AgentAction
}
