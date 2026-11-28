package com.cohelper.family

/**
 * Turns a family push into an [InboxItem]. CH-35 sends every push with a `notification` title and body
 * and string data: `{ kind, seq, family_id, dashboard_url }` for a high-risk event (plan > Decisions 9),
 * and `{ kind: "digest", dashboard_url }` for the daily digest.
 */
object PushPayload {
    const val KIND_DIGEST = "digest"

    /** A message that carries no kind. */
    const val KIND_ALERT = "alert"

    /** The debug screen's "Post a test notification". */
    const val KIND_TEST = "test"

    /**
     * [title] and [body] come from the message's notification part; a data-only message may carry them in
     * its data instead. Null when there is nothing to show.
     */
    fun toInboxItem(data: Map<String, String>, title: String?, body: String?, now: Long): InboxItem? {
        val shownTitle = title.nonBlank() ?: data["title"].nonBlank()
        val shownBody = body.nonBlank() ?: data["body"].nonBlank()
        if (shownTitle == null && shownBody == null) return null
        return InboxItem(
            title = shownTitle ?: "Co-helper",
            body = shownBody.orEmpty(),
            kind = data["kind"].nonBlank() ?: KIND_ALERT,
            receivedAtMillis = now,
            url = data["dashboard_url"].nonBlank(),
        )
    }

    private fun String?.nonBlank(): String? = this?.takeIf { it.isNotBlank() }
}
