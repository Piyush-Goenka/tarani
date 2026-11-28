package com.cohelper.reminders

import com.cohelper.core.ports.Reminder
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** When an unanswered reminder is said again, and when the family is told it was missed (epoch millis). */
data class EscalationPlan(val repeatAtMillis: Long, val missedAtMillis: Long)

/** Reminder time arithmetic (plan > Global Constraints > Reminders). Pure, so it is unit-tested. */
object ReminderMath {

    /** Reminder times are India time, whatever zone the phone is set to. */
    val ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

    const val REPEAT_AFTER_MS = 10 * 60_000L
    const val MISSED_AFTER_MS = 20 * 60_000L
    const val DEMO_REPEAT_AFTER_MS = 30_000L
    const val DEMO_MISSED_AFTER_MS = 60_000L

    private val HH_MM = Regex("""(\d{1,2}):(\d{2})""")

    /** "HH:mm" (24-hour) to a time of day, or null when it is not one. Surrounding spaces are ignored. */
    fun parseTime(text: String): LocalTime? {
        val m = HH_MM.matchEntire(text.trim()) ?: return null
        val hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].toInt()
        return if (hour in 0..23 && minute in 0..59) LocalTime.of(hour, minute) else null
    }

    /**
     * The first of [times] strictly after [now], in India time: later today, otherwise tomorrow. A time equal
     * to [now], or a few seconds before it, has passed, so an alarm that just rang is never set again for
     * the same minute. Entries that are not "HH:mm" are skipped; null when no valid time is left.
     */
    fun nextTrigger(times: List<String>, now: ZonedDateTime): ZonedDateTime? {
        val local = now.withZoneSameInstant(ZONE)
        val today = local.toLocalDate()
        return times.mapNotNull(::parseTime)
            .map { time ->
                val candidate = today.atTime(time).atZone(ZONE)
                if (candidate.isAfter(local)) candidate else today.plusDays(1).atTime(time).atZone(ZONE)
            }
            .minByOrNull { it.toInstant() }
    }

    /** Each enabled reminder that has a valid time, with its next trigger after [now]. */
    fun nextAlarms(reminders: List<Reminder>, now: ZonedDateTime): List<Pair<Reminder, ZonedDateTime>> =
        reminders.filter { it.enabled }.mapNotNull { r -> nextTrigger(r.times, now)?.let { r to it } }

    /** The repeat at +10 minutes and the missed alert at +20 minutes, or +30 s and +60 s with demo timings. */
    fun escalationPlan(firedAtMillis: Long, demo: Boolean): EscalationPlan =
        if (demo) {
            EscalationPlan(firedAtMillis + DEMO_REPEAT_AFTER_MS, firedAtMillis + DEMO_MISSED_AFTER_MS)
        } else {
            EscalationPlan(firedAtMillis + REPEAT_AFTER_MS, firedAtMillis + MISSED_AFTER_MS)
        }

    /** One firing of a reminder: "<reminder id>@<fired at, epoch millis>". */
    fun occurrenceId(reminderId: String, firedAtMillis: Long): String = "$reminderId@$firedAtMillis"

    /** The reverse of [occurrenceId], or null when [occurrenceId] does not end in "@<millis>". */
    fun parseOccurrenceId(occurrenceId: String): Pair<String, Long>? {
        val at = occurrenceId.lastIndexOf('@')
        if (at <= 0) return null
        val millis = occurrenceId.substring(at + 1).toLongOrNull() ?: return null
        return occurrenceId.substring(0, at) to millis
    }

    /** [millis] as a date and time in India. */
    fun atZone(millis: Long): ZonedDateTime = Instant.ofEpochMilli(millis).atZone(ZONE)
}
