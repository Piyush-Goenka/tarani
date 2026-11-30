package com.cohelper.family

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** One family push as the family home lists it. [url] is the dashboard link the push carried, if any. */
@Serializable
data class InboxItem(
    val title: String,
    val body: String,
    /** The event kind from the push data, such as "reminder_missed"; "digest" for the daily digest. */
    val kind: String,
    val receivedAtMillis: Long,
    val url: String?,
) {
    /** The daily digest. */
    val isDigest: Boolean get() = kind == PushPayload.KIND_DIGEST

    /** Pushes go out only for high-risk events (plan > Decisions 9), so everything but the digest and a test is one. */
    val isHighRisk: Boolean get() = !isDigest && kind != PushPayload.KIND_TEST

    /** The text label shown with the item, so its meaning never rests on colour alone. */
    val label: String
        get() = when {
            isDigest -> "Daily summary"
            kind == PushPayload.KIND_TEST -> "Test alert"
            else -> "High risk"
        }
}

/**
 * The pushes this phone received, newest first, at most [capacity]. FamilyModule saves it in DataStore
 * and restores it at app start.
 */
class AlertInbox(private val capacity: Int = 50) {
    private val state = MutableStateFlow<List<InboxItem>>(emptyList())
    val items: StateFlow<List<InboxItem>> = state.asStateFlow()

    fun add(item: InboxItem) = state.update { (listOf(item) + it).take(capacity) }

    /**
     * Puts the saved items after the ones already here: FCM can start the process and deliver a push
     * before the saved inbox has loaded. Repeats are dropped.
     */
    fun restore(saved: List<InboxItem>) = state.update { (it + saved).distinct().take(capacity) }
}

/** The inbox's saved form: a JSON list. Missing or unreadable text gives an empty inbox. */
object InboxCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(InboxItem.serializer())

    fun encode(items: List<InboxItem>): String = json.encodeToString(serializer, items)

    fun decode(text: String?): List<InboxItem> {
        if (text.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString(serializer, text)
        } catch (e: IllegalArgumentException) {
            emptyList()
        }
    }
}
