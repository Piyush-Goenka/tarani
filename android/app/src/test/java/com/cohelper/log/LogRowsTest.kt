package com.cohelper.log

import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.Risk
import java.time.OffsetDateTime
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class LogRowsTest {

    private val now = OffsetDateTime.parse("2026-11-28T10:00:00+05:30").toInstant().toEpochMilli()

    private fun event(
        id: String,
        clientTs: String,
        summaryParent: String? = null,
        risk: Risk = Risk.NONE,
    ) = LogEvent(id, "task-1", EventKind.TASK_DONE, risk, "Ride requested", summaryParent, Lang.HI, JsonObject(emptyMap()), clientTs)

    @Test
    fun showsOnlyTodayNewestFirstInIndiaTime() {
        val rows = todayRows(
            listOf(
                event("a", "2026-11-27T23:50:00+05:30"), // yesterday in India
                event("b", "2026-11-27T18:40:00Z"), // 00:10 today in India
                event("c", "2026-11-28T09:30:15+05:30"),
                event("d", "2026-11-28T08:05:00+05:30"), // logged after c, but earlier in the day
            ),
            now,
        )
        assertEquals(listOf("c", "d", "b"), rows.map { it.eventId })
        assertEquals(listOf("09:30", "08:05", "00:10"), rows.map { it.time })
    }

    @Test
    fun parentSummaryWinsAndEnglishIsTheFallback() {
        val rows = todayRows(
            listOf(
                event("hindi", "2026-11-28T09:00:00+05:30", summaryParent = "मंदिर के लिए ऑटो बुक हो गया है।"),
                event("missing", "2026-11-28T09:01:00+05:30", summaryParent = null),
                event("blank", "2026-11-28T09:02:00+05:30", summaryParent = "  "),
            ),
            now,
        )
        assertEquals(listOf("Ride requested", "Ride requested", "मंदिर के लिए ऑटो बुक हो गया है।"), rows.map { it.text })
    }

    @Test
    fun onlyHighRiskRowsAreMarked() {
        val rows = todayRows(
            listOf(
                event("high", "2026-11-28T09:00:00+05:30", risk = Risk.HIGH),
                event("low", "2026-11-28T09:01:00+05:30", risk = Risk.LOW),
                event("none", "2026-11-28T09:02:00+05:30", risk = Risk.NONE),
            ),
            now,
        )
        assertEquals(listOf("none" to false, "low" to false, "high" to true), rows.map { it.eventId to it.highRisk })
    }

    @Test
    fun anUnreadableTimeStillShowsTheEvent() {
        val rows = todayRows(listOf(event("bad", "half past nine"), event("ok", "2026-11-28T09:30:00+05:30")), now)
        assertEquals(listOf("ok" to "09:30", "bad" to ""), rows.map { it.eventId to it.time })
    }
}
