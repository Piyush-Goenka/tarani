package com.cohelper.family

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PushPayloadTest {

    @Test
    fun payloadBecomesInboxItem() {
        // The data CH-35's formatAlert sends with every high-risk push.
        val data = mapOf(
            "kind" to "reminder_missed",
            "seq" to "4",
            "family_id" to "d07dec68-3e86-4f99-9336-584b275077e4",
            "dashboard_url" to "https://dash.example.com/?key=abc",
        )
        val item = PushPayload.toInboxItem(data, "Co-helper: Asha", "Missed medicine: Sugar ki dawai", now = 42L)
        assertEquals(
            InboxItem("Co-helper: Asha", "Missed medicine: Sugar ki dawai", "reminder_missed", 42L, "https://dash.example.com/?key=abc"),
            item,
        )
        assertFalse(item!!.isDigest)
    }

    @Test
    fun digestWithoutADashboardKeepsANullUrl() {
        val item = PushPayload.toInboxItem(mapOf("kind" to "digest", "dashboard_url" to ""), "Today with Co-helper for Asha", "3 events", 1L)
        assertEquals("digest", item?.kind)
        assertNull(item?.url)
        assertTrue(item!!.isDigest)
    }

    @Test
    fun dataOnlyMessagesUseDataTitleAndBodyAndEmptyOnesAreDropped() {
        val item = PushPayload.toInboxItem(mapOf("title" to "T", "body" to "B"), null, null, 1L)
        assertEquals(InboxItem("T", "B", "alert", 1L, null), item)
        assertNull(PushPayload.toInboxItem(emptyMap(), null, null, 1L))
        assertNull(PushPayload.toInboxItem(mapOf("kind" to "reminder_missed"), " ", "", 1L))
    }

    @Test
    fun digestsGoToTheDigestChannelAndEverythingElseToAlerts() {
        assertEquals(PushChannels.DIGEST, PushChannels.forKind("digest"))
        assertEquals(PushChannels.ALERTS, PushChannels.forKind("reminder_missed"))
        assertEquals("alerts", PushChannels.ALERTS)
        assertEquals("digest", PushChannels.DIGEST)
    }
}
