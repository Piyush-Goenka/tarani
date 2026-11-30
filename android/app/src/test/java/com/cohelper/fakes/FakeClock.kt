package com.cohelper.fakes

import com.cohelper.core.ports.Clock
import com.cohelper.core.ports.IsoTime
import java.time.OffsetDateTime

/** A clock that only moves when told to. Starts at 2026-11-28T10:00:00+05:30. */
class FakeClock(var millis: Long = DEFAULT_START) : Clock {
    override fun nowMillis(): Long = millis
    override fun nowIso(): String = IsoTime.format(millis)

    fun advance(ms: Long) {
        millis += ms
    }

    companion object {
        val DEFAULT_START: Long = OffsetDateTime.parse("2026-11-28T10:00:00+05:30").toInstant().toEpochMilli()
    }
}
