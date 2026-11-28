package com.cohelper.log

import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.Risk
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeIdSource
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalHistoryTest {

    private val factory = EventFactory(FakeClock(), FakeIdSource())

    private fun step(n: Int): LogEvent = factory.event(null, EventKind.TASK_STEP, Risk.NONE, "step $n", null, Lang.HI)

    @Test
    fun capacityDropsTheOldestFirst() {
        val history = LocalHistory(capacity = 3)
        (1..5).map(::step).forEach(history::add)
        assertEquals(listOf("step 3", "step 4", "step 5"), history.events.value.map { it.summary_en })
    }

    @Test
    fun anEventIsKeptOnce() {
        val history = LocalHistory()
        val e = step(1)
        history.add(e)
        history.add(e)
        assertEquals(listOf(e), history.events.value)
    }

    @Test
    fun restorePutsTheOlderEventsFirst() {
        val history = LocalHistory(capacity = 3)
        val (a, b, c, d) = (1..4).map(::step)
        history.add(d)
        history.restore(listOf(a, b, c, d)) // d is held already
        assertEquals(listOf("step 2", "step 3", "step 4"), history.events.value.map { it.summary_en })
    }
}
