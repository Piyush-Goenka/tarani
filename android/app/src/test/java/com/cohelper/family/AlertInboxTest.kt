package com.cohelper.family

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AlertInboxTest {

    private fun item(i: Int) = InboxItem("Alert $i", "Body $i", "reminder_missed", 1_000L + i, null)

    @Test
    fun inboxKeepsNewestFifty() {
        val inbox = AlertInbox()
        repeat(60) { inbox.add(item(it)) }
        assertEquals((59 downTo 10).map(::item), inbox.items.value)
    }

    @Test
    fun restoredItemsGoAfterTheOnesThatArrivedMeanwhile() {
        // FCM can start the process and deliver an alert before the saved inbox has loaded.
        val inbox = AlertInbox(capacity = 3)
        inbox.add(item(9))
        inbox.restore(listOf(item(8), item(7), item(6), item(5)))
        assertEquals(listOf(item(9), item(8), item(7)), inbox.items.value)
        inbox.restore(listOf(item(9)))
        assertEquals(listOf(item(9), item(8), item(7)), inbox.items.value)
    }

    @Test
    fun inboxRoundTripsThroughItsSavedForm() {
        val items = listOf(item(2), InboxItem("Today with Co-helper", "3 events", "digest", 5L, "https://dash.example.com/?key=abc"))
        assertEquals(items, InboxCodec.decode(InboxCodec.encode(items)))
        assertTrue(InboxCodec.decode(null).isEmpty())
        assertTrue(InboxCodec.decode("not json").isEmpty())
    }
}
