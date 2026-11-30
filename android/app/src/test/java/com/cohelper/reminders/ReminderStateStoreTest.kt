package com.cohelper.reminders

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReminderStateStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val eight = 1_795_833_000_000L // 2026-11-28 08:00 India time

    @Test
    fun firedThenTaken() = runBlocking {
        TempReminderStore(tmp.root).use { temp ->
            val store = temp.store
            val occ = ReminderMath.occurrenceId("rem-1", eight)
            assertNull(store.latestFired())
            assertFalse(store.isTaken(occ))

            store.markFired(occ, "BP ki dawai")
            assertEquals(occ, store.latestFired())
            assertEquals(Occurrence(occ, "rem-1", "BP ki dawai", eight, taken = false), store.occurrence(occ))
            assertFalse(store.isTaken(occ))

            assertTrue(store.markTaken(occ))
            assertTrue(store.isTaken(occ))
            assertFalse(store.markTaken(occ)) // a second tap changes nothing
            assertEquals("BP ki dawai", store.occurrence(occ)?.label)
        }
    }

    @Test
    fun latestIsTheNewestFiring() = runBlocking {
        TempReminderStore(tmp.root).use { temp ->
            val store = temp.store
            val night = ReminderMath.occurrenceId("rem-1", eight + 12 * 3_600_000)
            store.markFired(night, "BP ki dawai")
            store.markFired(ReminderMath.occurrenceId("rem-2", eight), "Sugar ki dawai")
            assertEquals(night, store.latestFired())
        }
    }

    @Test
    fun firingTwiceKeepsOneRecord() = runBlocking {
        TempReminderStore(tmp.root).use { temp ->
            val store = temp.store
            val occ = ReminderMath.occurrenceId("rem-1", eight)
            store.markFired(occ, "BP ki dawai")
            store.markTaken(occ)
            store.markFired(occ, "BP ki dawai")
            assertTrue(store.isTaken(occ))
            assertEquals(1, store.recent().size)
        }
    }

    @Test
    fun survivesRestart() = runBlocking {
        val occ = ReminderMath.occurrenceId("rem-1", eight)
        TempReminderStore(tmp.root).use { first ->
            first.store.markFired(occ, "BP ki dawai")
            first.store.markTaken(occ)
        }
        TempReminderStore(tmp.root).use { second ->
            assertEquals(occ, second.store.latestFired())
            assertTrue(second.store.isTaken(occ))
        }
    }

    @Test
    fun keepsOnlyRecentOccurrences() = runBlocking {
        TempReminderStore(tmp.root).use { temp ->
            val store = temp.store
            val ids = (0 until ReminderStateStore.MAX_KEPT + 10).map { ReminderMath.occurrenceId("rem-1", eight + it * 60_000L) }
            ids.forEach { store.markFired(it, "BP ki dawai") }
            assertEquals(ReminderStateStore.MAX_KEPT, store.recent().size)
            assertNull(store.occurrence(ids.first()))
            assertEquals(ids.last(), store.latestFired())
        }
    }

    @Test
    fun takingAnOccurrenceItNeverSawStillCounts() = runBlocking {
        // The notification action can outlive the record, for example after the store was cleared.
        TempReminderStore(tmp.root).use { temp ->
            val occ = ReminderMath.occurrenceId("rem-1", eight)
            assertTrue(temp.store.markTaken(occ, "BP ki dawai"))
            assertEquals(Occurrence(occ, "rem-1", "BP ki dawai", eight, taken = true), temp.store.occurrence(occ))
        }
    }

    @Test
    fun takenFlowFollowsTheStore() = runBlocking {
        TempReminderStore(tmp.root).use { temp ->
            val store = temp.store
            val occ = ReminderMath.occurrenceId("rem-1", eight)
            store.markFired(occ, "BP ki dawai")
            assertFalse(store.takenFlow(occ).first())
            store.markTaken(occ)
            assertTrue(withTimeout(5_000) { store.takenFlow(occ).first { it } })
        }
    }
}
