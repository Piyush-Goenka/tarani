package com.cohelper.core.ports

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

interface Clock {
    fun nowMillis(): Long
    /** ISO 8601 with seconds and the +05:30 offset, such as 2026-11-28T10:00:00+05:30. */
    fun nowIso(): String
}

/** A fresh id per call. The real one returns random UUIDs (LogEvent.event_id must be a UUID). */
fun interface IdSource {
    fun next(): String
}

/**
 * Timestamps as the contracts require: date-time with seconds and an offset. Uses
 * [DateTimeFormatter.ISO_OFFSET_DATE_TIME], because OffsetDateTime.toString() drops ":00" seconds
 * and the server's schema check rejects that.
 */
object IsoTime {
    val IST: ZoneOffset = ZoneOffset.ofHoursMinutes(5, 30)

    fun format(epochMillis: Long, offset: ZoneOffset = IST): String =
        OffsetDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), offset)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
}

/** The phone's clock, in India time. */
object IstClock : Clock {
    override fun nowMillis(): Long = System.currentTimeMillis()
    override fun nowIso(): String = IsoTime.format(nowMillis())
}

object UuidIdSource : IdSource {
    override fun next(): String = UUID.randomUUID().toString()
}
