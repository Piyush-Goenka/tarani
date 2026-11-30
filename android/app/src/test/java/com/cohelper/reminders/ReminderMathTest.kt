package com.cohelper.reminders

import com.cohelper.core.ports.Reminder
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReminderMathTest {

    private val at10 = ZonedDateTime.of(2026, 11, 28, 10, 0, 0, 0, ReminderMath.ZONE)

    // The card's six cases.

    @Test
    fun nextTriggerLaterToday() =
        assertEquals(at10.withHour(20), ReminderMath.nextTrigger(listOf("08:00", "20:00"), at10))

    @Test
    fun nextTriggerTomorrow() =
        assertEquals(at10.plusDays(1).withHour(8), ReminderMath.nextTrigger(listOf("08:00", "20:00"), at10.withHour(21)))

    @Test
    fun exactTimeIsNotNow() =
        assertEquals(at10.withHour(20), ReminderMath.nextTrigger(listOf("10:00", "20:00"), at10))

    @Test
    fun emptyTimesNull() = assertNull(ReminderMath.nextTrigger(emptyList(), at10))

    @Test
    fun escalationNormal() =
        assertEquals(EscalationPlan(600_000, 1_200_000), ReminderMath.escalationPlan(0, demo = false))

    @Test
    fun escalationDemo() =
        assertEquals(EscalationPlan(30_000, 60_000), ReminderMath.escalationPlan(0, demo = true))

    // Edges the phone meets.

    @Test
    fun alarmThatRangLateIsNotSetAgainForTheSameMinute() =
        assertEquals(at10.plusDays(1), ReminderMath.nextTrigger(listOf("10:00"), at10.plusSeconds(3)))

    @Test
    fun nowInAnotherZoneIsReadAsIndiaTime() {
        // 04:30 UTC is 10:00 in India, so 20:00 India time comes next, and the answer is in India time.
        val utc = at10.withZoneSameInstant(ZoneOffset.UTC)
        assertEquals(at10.withHour(20), ReminderMath.nextTrigger(listOf("08:00", "20:00"), utc))
    }

    @Test
    fun invalidTimesAreSkipped() {
        assertEquals(at10.withHour(20), ReminderMath.nextTrigger(listOf("25:00", "8 am", "", "20:00"), at10))
        assertEquals(at10.withHour(20).withMinute(5), ReminderMath.nextTrigger(listOf(" 20:05 "), at10))
        assertNull(ReminderMath.nextTrigger(listOf("24:00", "10:60", "1000"), at10))
    }

    @Test
    fun escalationCountsFromTheFiringTime() =
        assertEquals(EscalationPlan(5_000 + 600_000, 5_000 + 1_200_000), ReminderMath.escalationPlan(5_000, demo = false))

    @Test
    fun occurrenceIdRoundTrips() {
        assertEquals("rem-1@1764304200212", ReminderMath.occurrenceId("rem-1", 1_764_304_200_212))
        assertEquals("rem-1" to 1_764_304_200_212L, ReminderMath.parseOccurrenceId("rem-1@1764304200212"))
        assertEquals("a@b" to 5L, ReminderMath.parseOccurrenceId("a@b@5"))
        assertNull(ReminderMath.parseOccurrenceId("rem-1"))
        assertNull(ReminderMath.parseOccurrenceId("rem-1@soon"))
    }

    @Test
    fun nextAlarmsSkipDisabledAndTimelessReminders() {
        val reminders = listOf(
            Reminder("bp", "BP ki dawai", listOf("08:00", "20:00")),
            Reminder("sugar", "Sugar ki dawai", listOf("09:00"), enabled = false),
            Reminder("vitamin", "Vitamin", emptyList()),
        )
        assertEquals(listOf("bp" to at10.withHour(20)), ReminderMath.nextAlarms(reminders, at10).map { (r, at) -> r.id to at })
    }
}
