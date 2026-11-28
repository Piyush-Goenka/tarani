package com.cohelper.family

import com.cohelper.core.model.ActionRow
import com.cohelper.core.model.FamilyFeedResponse
import com.cohelper.core.model.Risk
import com.cohelper.core.ports.BackendError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.TreeMap

/**
 * What the full log screen shows. [events] are newest first. [brokenAtSeq] is ChainCheck's first bad
 * row over every event held, null while the chain is intact. [error] is the BackendError code of the
 * last refresh ("network", "not_found", ...), null after a good one; the events stay either way.
 */
data class FamilyLogState(
    val parentName: String?,
    val events: List<ActionRow>,
    val lastSeen: String?,
    val brokenAtSeq: Int?,
    val error: String?,
    val loading: Boolean,
) {
    companion object {
        val EMPTY = FamilyLogState(parentName = null, events = emptyList(), lastSeen = null, brokenAtSeq = null, error = null, loading = false)
    }
}

/**
 * The family's full log, read from /family-feed through [fetch] (FamilyFeedClient.fetch with the view
 * key) and checked with [ChainCheck] on the phone (plan > Decisions 8).
 */
class FamilyLog(private val fetch: suspend (afterSeq: Int) -> Result<FamilyFeedResponse>) {

    private val mutableState = MutableStateFlow(FamilyLogState.EMPTY)
    val state: StateFlow<FamilyLogState> = mutableState.asStateFlow()

    /** Every event held, by seq: a later copy of a seq replaces the earlier one. */
    private val bySeq = TreeMap<Int, ActionRow>()
    private val refreshing = Mutex()

    /**
     * Fetches the events after the highest seq held, and keeps paging while a page comes back full
     * (200 events). A failure keeps every event and sets [FamilyLogState.error]. Overlapping calls (the
     * 5 s timer and a pull to refresh) run one after the other.
     */
    suspend fun refresh() {
        refreshing.withLock {
            mutableState.update { it.copy(loading = true) }
            try {
                for (page in 1..MAX_PAGES) {
                    val afterSeq = if (bySeq.isEmpty()) 0 else bySeq.lastKey()
                    val feed = fetchOrFailure(afterSeq).getOrElse { e ->
                        mutableState.update { it.copy(error = (e as? BackendError)?.code ?: "internal") }
                        return
                    }
                    for (row in feed.events) bySeq[row.seq] = row
                    val ascending = bySeq.values.toList()
                    mutableState.update {
                        it.copy(
                            parentName = feed.family.parent_name,
                            events = ascending.reversed(),
                            lastSeen = feed.last_seen,
                            brokenAtSeq = if (feed.events.isEmpty()) it.brokenAtSeq else ChainCheck.firstBrokenSeq(feed.family.id, ascending),
                            error = null,
                        )
                    }
                    val advanced = bySeq.isNotEmpty() && bySeq.lastKey() > afterSeq
                    if (feed.events.size < PAGE_SIZE || !advanced) break
                }
            } finally {
                mutableState.update { it.copy(loading = false) }
            }
        }
    }

    private suspend fun fetchOrFailure(afterSeq: Int): Result<FamilyFeedResponse> = try {
        fetch(afterSeq)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    companion object {
        /** contracts LIMITS.feedMaxEvents: a full page means more may follow. */
        const val PAGE_SIZE = 200

        /** At most this many pages per refresh (10,000 events), so a misbehaving server cannot loop us. */
        const val MAX_PAGES = 50
    }
}

/** The full log's words, shared by FamilyLogScreen and the debug action "Check the demo log chain". */
object FamilyLogText {
    const val CHAIN_OK = "Log checked: nothing was changed"

    fun chainLine(brokenAtSeq: Int?): String =
        if (brokenAtSeq == null) CHAIN_OK else "This log was changed after it was written (event $brokenAtSeq)"

    /** The risk in words; nothing for risk none. */
    fun riskLabel(risk: Risk): String? = when (risk) {
        Risk.HIGH -> "High risk"
        Risk.LOW -> "Low risk"
        Risk.NONE -> null
    }

    /** Why the last refresh failed, for a [FamilyLogState.error] code. The loaded events stay on screen. */
    fun errorLine(code: String): String = when (code) {
        BackendError.NETWORK -> "No connection. Showing the events loaded before."
        BackendError.NOT_FOUND -> "This family link no longer works. Join again with a new code from your parent's phone."
        "bad_request" -> "The family link on this phone is not valid. Join again with the code from your parent's phone."
        BackendError.NOT_CONFIGURED -> "The backend is not set up yet."
        "rate_limited" -> "The server is busy. Trying again shortly."
        else -> "The log could not be loaded ($code). Showing the events loaded before."
    }
}
