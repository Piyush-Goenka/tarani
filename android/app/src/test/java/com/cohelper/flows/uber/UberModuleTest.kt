package com.cohelper.flows.uber

import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.RideSlots
import com.cohelper.core.model.SavedPlace
import com.cohelper.core.model.decodeSlots
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.fakes.FakeIdSource
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The debug action "Uber rehearsal to first saved place" ([rehearseRide]); AppGraph itself needs a device. */
class UberModuleTest {

    private val mandir = SavedPlace("Hanuman Mandir", "Hanuman Mandir, CP", 28.6315, 77.2167)
    private val asha = SavedPlace("Asha ka ghar", "House 1, Example Colony", 28.5921, 77.0460)

    private class RecordingFlow(private val outcome: TaskOutcome) : TaskExecutor {
        val runs = mutableListOf<TaskContext>()
        override suspend fun run(task: TaskContext): TaskOutcome {
            runs += task
            return outcome
        }
    }

    @Test
    fun rehearsesARideToTheFirstSavedPlace() = runTest {
        val flow = RecordingFlow(TaskOutcome.RehearsalComplete("Practice run complete."))
        val settings = AppSettings(homeLanguage = Lang.TA, savedPlaces = listOf(mandir, asha), spendingCapInr = 900)
        val text = rehearseRide(flow, settings, FakeIdSource())
        val task = flow.runs.single()
        assertEquals(Intent.RIDE, task.intent)
        assertEquals(RideSlots("Hanuman Mandir", "Hanuman Mandir", "any"), task.slots.decodeSlots<RideSlots>())
        assertEquals(Lang.TA, task.lang)
        assertEquals(900, task.spendingCapInr)
        assertEquals("id-1", task.taskId)
        assertTrue(text.contains("Hanuman Mandir") && text.contains("Practice run complete."), text)
    }

    @Test
    fun neverBooksEvenWithRehearsalModeOff() = runTest {
        val flow = RecordingFlow(TaskOutcome.RehearsalComplete(""))
        rehearseRide(flow, AppSettings(savedPlaces = listOf(mandir), rehearsalMode = false), FakeIdSource())
        assertTrue(flow.runs.single().rehearsal)
    }

    @Test
    fun needsASavedPlace() = runTest {
        val flow = RecordingFlow(TaskOutcome.Stopped)
        val text = rehearseRide(flow, AppSettings(), FakeIdSource())
        assertTrue(flow.runs.isEmpty())
        assertTrue(text.contains("No saved places"), text)
    }

    @Test
    fun reportsWhyItFailed() = runTest {
        val flow = RecordingFlow(TaskOutcome.Failed("cash_unavailable", "Cash payment is not available here, so I have stopped."))
        val text = rehearseRide(flow, AppSettings(savedPlaces = listOf(mandir)), FakeIdSource())
        assertTrue(text.contains("cash_unavailable") && text.contains("Cash payment is not available"), text)
    }
}
