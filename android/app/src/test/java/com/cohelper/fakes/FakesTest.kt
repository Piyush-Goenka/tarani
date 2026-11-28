package com.cohelper.fakes

import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Category
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.model.UnderstandRequest
import com.cohelper.core.model.UnderstandResponse
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.ActionOutcome
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.YesNo
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The shared fakes behave as their docs say, so lane tests can trust them. */
class FakesTest {

    private val snapshot = ScreenSnapshot("com.ubercab", "2026-11-28T10:00:00+05:30", 1080, 2400, emptyList(), null)
    private val task = TaskContext(
        taskId = "t1", intent = Intent.RIDE, slots = JsonObject(emptyMap()), lang = Lang.HI,
        rehearsal = true, spendingCapInr = 1500,
    )

    @Test
    fun backendRepliesInOrderAndRecordsRequests() = runTest {
        val backend = FakeBackendClient()
        val reply = fixture<UnderstandResponse>("understand.response.ride-hi")
        val request = fixture<UnderstandRequest>("understand.request.ride-hi")
        backend.understandReplies += Result.success(reply)
        assertEquals(reply, backend.understand(request).getOrThrow())
        assertEquals("no_reply", (backend.understand(request).exceptionOrNull() as BackendError).code)
        assertEquals(listOf(request, request), backend.understandRequests)
    }

    @Test
    fun logSucceedsByDefaultAndCountsEveryCall() = runTest {
        val backend = FakeBackendClient()
        val event = fixture<LogEvent>("log-event.request.task-done")
        backend.logReplies += Result.failure(BackendError(BackendError.NETWORK, "down"))
        assertTrue(backend.log(event).isFailure)
        assertEquals(1, backend.log(event).getOrThrow().seq)
        assertEquals(2, backend.logCalls)
        assertEquals(listOf(event), backend.loggedEvents)
    }

    @Test
    fun downBackendFailsWithNetworkAndKeepsItsQueue() = runTest {
        val backend = FakeBackendClient().apply { down = true }
        backend.logReplies += Result.success(backend.logOk())
        assertEquals(BackendError.NETWORK, (backend.log(fixture("log-event.request.task-done")).exceptionOrNull() as BackendError).code)
        assertEquals(1, backend.logReplies.size)
    }

    @Test
    fun guardedExecutorExecutesAndCountsTheStep() = runTest {
        val executed = mutableListOf<AgentAction>()
        val executor = object : ActionExecutor {
            override suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot): ActionOutcome {
                executed += action
                return ActionOutcome.Failed("no_transition")
            }
        }
        val result = FakeGuardedExecutor(executor).perform(AgentAction.Tap(3), snapshot, task)
        assertEquals(StepOutcome.OK, result.outcome)
        assertEquals(1, result.task.stepCount)
        assertEquals(listOf<AgentAction>(AgentAction.Tap(3)), executed)

        val strict = FakeGuardedExecutor(executor, propagateExecutorFailures = true).perform(AgentAction.Tap(3), snapshot, task)
        assertEquals(StepOutcome.FAILED, strict.outcome)
        assertEquals("no_transition", strict.note)
    }

    @Test
    fun scriptedOutcomeSkipsTheExecutor() = runTest {
        val executor = object : ActionExecutor {
            override suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot): ActionOutcome = error("must not run")
        }
        val guarded = FakeGuardedExecutor(executor, script = { a, _, _ -> if (a is AgentAction.Tap) StepOutcome.REHEARSAL_STOP else null })
        val result = guarded.perform(AgentAction.Tap(5), snapshot, task)
        assertEquals(StepOutcome.REHEARSAL_STOP, result.outcome)
        assertEquals(BlockReason.REHEARSAL_STOP, result.blockReason)
        assertNull(guarded.calls.single().executed)
    }

    @Test
    fun consentAndConfirmationRefuseOnceTheirAnswersRunOut() = runTest {
        val consent = FakeConsent(ArrayDeque(listOf(true)))
        assertTrue(consent.obtain(task, Category.RIDE_REQUEST, "Uber Go, ₹240", 240))
        assertFalse(consent.obtain(task, Category.RIDE_REQUEST, "again", 240))
        assertEquals("again", consent.lastSummary())

        val confirm = FakeConfirmationUi(ArrayDeque(listOf(YesNo.YES)))
        assertEquals(YesNo.YES, confirm.askYesNo("पक्का?", Lang.HI))
        assertEquals(YesNo.TIMEOUT, confirm.askYesNo("Sure?", Lang.EN))
        assertEquals(Lang.HI, confirm.prompts.first().lang)
        assertEquals(listOf("पक्का?", "Sure?"), confirm.promptTexts)
    }

    @Test
    fun overlayTapReachesTheCollector() = runTest {
        val overlay = FakeOverlayUi()
        val received = async { overlay.events.first() }
        overlay.emitWhenCollected(OverlayEvent.ChoiceTapped(YesNo.YES))
        assertEquals(OverlayEvent.ChoiceTapped(YesNo.YES), received.await())
    }

    @Test
    fun overlayKeepsCurrentStateAndHistory() {
        val overlay = FakeOverlayUi()
        overlay.showBanner("Uber खुल रहा है"); overlay.highlight(listOf(1, 2, 3, 4)); overlay.highlight(null)
        assertEquals(listOf(listOf(1, 2, 3, 4), null), overlay.highlights)
        overlay.hideAll()
        assertNull(overlay.banner); assertNull(overlay.highlight); assertEquals(1, overlay.hideAllCalls)
    }

    @Test
    fun speechInputPlaysItsScriptThenSilence() = runTest {
        val input = FakeSpeechInput()
        input.queue(Heard("haan", Lang.HI, 0.9f))
        input.queueError()
        assertEquals("haan", input.listen()?.text)
        assertFailsWith<BackendError> { input.listen() }
        assertNull(input.listen())
        assertEquals(3, input.listenCalls.size)
    }
}
