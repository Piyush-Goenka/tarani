package com.cohelper.log

import com.cohelper.core.model.EventKind
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.Risk
import com.cohelper.core.ports.IsoTime
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/** One line of the parent's log screen. */
data class LogRow(
    val eventId: String,
    /** "HH:mm" in India time, or "" when client_ts cannot be read. */
    val time: String,
    /** summary_parent (the parent's language), or summary_en when that is missing or blank. */
    val text: String,
    val kind: EventKind,
    /** Shown in red and with a text label, never by colour alone. */
    val highRisk: Boolean,
)

private val HOUR_MINUTE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/**
 * The rows of the "what happened today" screen: the [events] logged today in [zone] (India time),
 * newest first. [events] come oldest first, as [LocalHistory] holds them, so of two events with the same
 * time the later one comes first. An event whose client_ts cannot be read still shows, last and without
 * a time: the parent never loses sight of an event.
 */
fun todayRows(events: List<LogEvent>, nowMillis: Long, zone: ZoneOffset = IsoTime.IST): List<LogRow> {
    val today = Instant.ofEpochMilli(nowMillis).atOffset(zone).toLocalDate()
    return events.asReversed()
        .map { it to readTime(it.client_ts)?.withOffsetSameInstant(zone) }
        .filter { (_, at) -> at == null || at.toLocalDate() == today }
        .sortedByDescending { (_, at) -> at?.toInstant() }
        .map { (event, at) ->
            LogRow(
                eventId = event.event_id,
                time = at?.format(HOUR_MINUTE).orEmpty(),
                text = event.summary_parent?.takeIf { it.isNotBlank() } ?: event.summary_en,
                kind = event.kind,
                highRisk = event.risk == Risk.HIGH,
            )
        }
}

private fun readTime(iso: String): OffsetDateTime? =
    try {
        OffsetDateTime.parse(iso, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
    } catch (e: DateTimeParseException) {
        null
    }
