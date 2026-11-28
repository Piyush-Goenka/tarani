package com.cohelper.family

import com.cohelper.core.model.FamilyFeedResponse
import com.cohelper.core.ports.BackendError
import com.cohelper.fakes.fixture
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class FamilyLogTest {

    private val demo: FamilyFeedResponse = fixture("family-feed.response.demo")

    private fun page(vararg seqs: Int) = demo.copy(events = demo.events.filter { it.seq in seqs })

    @Test
    fun logMergesPagesBySeq() = runTest {
        val asked = mutableListOf<Int>()
        val pages = ArrayDeque(listOf(page(1, 2, 3), page(2, 3, 4, 5)))
        val log = FamilyLog { afterSeq -> asked += afterSeq; Result.success(pages.removeFirst()) }

        log.refresh()
        log.refresh()

        assertEquals(listOf(0, 3), asked)
        val state = log.state.value
        assertEquals(listOf(5, 4, 3, 2, 1), state.events.map { it.seq })
        assertEquals(demo.family.parent_name, state.parentName)
        assertEquals(demo.last_seen, state.lastSeen)
        assertNull(state.brokenAtSeq)
        assertNull(state.error)
        assertFalse(state.loading)
    }

    @Test
    fun logKeepsEventsWhenOffline() = runTest {
        val replies = ArrayDeque(
            listOf(
                Result.success(demo),
                Result.failure(BackendError(BackendError.NETWORK, "no route to host")),
                Result.success(page()),
            ),
        )
        val log = FamilyLog { replies.removeFirst() }

        log.refresh()
        val loaded = log.state.value.events
        log.refresh()

        assertEquals(13, loaded.size)
        assertEquals(loaded, log.state.value.events)
        assertEquals(BackendError.NETWORK, log.state.value.error)
        assertFalse(log.state.value.loading)

        log.refresh()
        assertNull(log.state.value.error)
        assertEquals(loaded, log.state.value.events)
    }

    @Test
    fun logPagesWhileAPageIsFull() = runTest {
        val template = demo.events.first()
        val full = demo.copy(events = (1..200).map { template.copy(seq = it, event_id = "e$it") })
        val rest = demo.copy(events = listOf(template.copy(seq = 201, event_id = "e201")))
        val asked = mutableListOf<Int>()
        val log = FamilyLog { afterSeq -> asked += afterSeq; Result.success(if (afterSeq == 0) full else rest) }

        log.refresh()

        assertEquals(listOf(0, 200), asked)
        assertEquals((201 downTo 1).toList(), log.state.value.events.map { it.seq })
    }

    @Test
    fun aFullPageWithNothingNewStopsPaging() = runTest {
        val template = demo.events.first()
        val full = demo.copy(events = (1..200).map { template.copy(seq = it, event_id = "e$it") })
        val asked = mutableListOf<Int>()
        val log = FamilyLog { afterSeq -> asked += afterSeq; Result.success(full) }

        log.refresh()

        assertEquals(listOf(0, 200), asked)
        assertEquals(200, log.state.value.events.size)
    }

    @Test
    fun logReportsWhereTheChainBreaks() = runTest {
        val edited = demo.copy(events = demo.events.map { if (it.seq == 9) it.copy(summary_en = "Order placed: Capsicum, Rs 45") else it })
        val log = FamilyLog { Result.success(edited) }
        log.refresh()
        assertEquals(9, log.state.value.brokenAtSeq)
    }

    @Test
    fun aThrowingFetchIsReportedLikeAFailedOne() = runTest {
        val log = FamilyLog { error("socket closed") }
        log.refresh()
        assertEquals("internal", log.state.value.error)
        assertFalse(log.state.value.loading)
    }
}
