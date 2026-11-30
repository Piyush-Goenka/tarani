package com.cohelper.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// contracts/schemas/agent-step.schema.json.

@Serializable
data class StepHistoryItem(
    val action: AgentAction,
    /** "ok", "failed", "blocked" or "denied". */
    val outcome: String,
    /** For ask_user, the parent's answer; otherwise any note from the executor, or null. */
    val note: String?,
)

/** POST /agent-step. */
@Serializable
data class AgentStepRequest(
    val task_id: String,
    /** One English sentence from GoalWriter (CH-17). */
    val goal: String,
    val intent: Intent,
    val slots: JsonObject,
    val reply_language: Lang,
    val step_index: Int,
    val snapshot: ScreenSnapshot,
    val history: List<StepHistoryItem>,
    /** Categories the parent has already confirmed twice in this task; no duplicates. */
    val confirmations_granted: List<Category>,
)

@Serializable
data class AgentStepResponse(
    val action: AgentAction,
    /** In reply_language, for the banner; at most 80 characters, may be "". */
    val narration: String,
    /** In English; at most 200 characters. */
    val thought: String,
)
