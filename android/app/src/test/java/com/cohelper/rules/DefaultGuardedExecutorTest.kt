package com.cohelper.rules

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Category.RIDE_REQUEST
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Lang
import com.cohelper.core.model.Risk
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.ActionOutcome
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.PhraseKey.CONFIRM_GENERIC
import com.cohelper.core.ports.RuleDecision
import com.cohelper.core.ports.RulesEngine
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.TaskContext
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeConsent
import com.cohelper.fakes.FakeIdSource
import com.cohelper.fakes.FakeOverlayUi
import com.cohelper.fakes.RecordingEventLog
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.cohelper.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DefaultGuardedExecutorTest {

    private val log = RecordingEventLog()
    private val overlay = FakeOverlayUi()
    private val consent = FakeConsent()
    private val executor = RecordingExecutor()

    private val rideSelect = Fixtures.snapshot("synthetic/uber-ride-select")
    private val confirmTap = AgentAction.Tap(rideSelect.byText("Confirm Uber Go").id)

    /** Records what it executes, and the overlay highlight at that moment. */
    private inner class RecordingExecutor(var outcome: ActionOutcome = ActionOutcome.Ok) : ActionExecutor {
        val executed = mutableListOf<AgentAction>()
        val highlightWhileExecuting = mutableListOf<List<Int>?>()
        var failWith: Exception? = null

        override suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot): ActionOutcome {
            executed += action
            highlightWhileExecuting += overlay.highlight
            failWith?.let { throw it }
            return outcome
        }
    }

    private fun guarded(rules: RulesEngine = DefaultRulesEngine()) = DefaultGuardedExecutor(
        rules, consent, executor, log, EventFactory(FakeClock(), FakeIdSource()), overlay, DefaultPhrases,
    )

    @Test
    fun needsConfirmationThenExecutes() = runTest {
        consent.answers += true
        val result = guarded().perform(confirmTap, rideSelect, task(rehearsal = false))
        assertEquals(StepOutcome.OK, result.outcome)
        assertEquals(listOf<AgentAction>(confirmTap), executor.executed)
        assertTrue(RIDE_REQUEST in result.task.confirmationsGranted)
        assertEquals(1, result.task.stepCount)
        val asked = consent.calls.single()
        assertEquals(RIDE_REQUEST, asked.category)
        assertEquals(240, asked.amountInr)
        assertEquals(DefaultPhrases.get(CONFIRM_GENERIC, Lang.HI, "Confirm Uber Go, ₹240"), asked.summary)
    }

    @Test
    fun deniedConsentReturnsDenied() = runTest {
        consent.answers += false
        val result = guarded().perform(confirmTap, rideSelect, task(rehearsal = false))
        assertEquals(StepOutcome.DENIED, result.outcome)
        assertTrue(executor.executed.isEmpty())
        assertTrue(result.task.confirmationsGranted.isEmpty())
        assertEquals(0, result.task.stepCount)
    }

    @Test
    fun blockLogsRiskAndDoesNotExecute() = runTest {
        val otp = Fixtures.snapshot("synthetic/otp-entry")
        val payment = guarded().perform(AgentAction.Type(otp.byText("Enter OTP").id, "1234", submit = false), otp, task())
        assertEquals(StepOutcome.BLOCKED, payment.outcome)
        assertEquals(BlockReason.PAYMENT_SCREEN, payment.blockReason)

        val rehearsal = guarded().perform(confirmTap, rideSelect, task(granted = setOf(RIDE_REQUEST)))
        assertEquals(StepOutcome.REHEARSAL_STOP, rehearsal.outcome)
        assertEquals(BlockReason.REHEARSAL_STOP, rehearsal.blockReason)

        val upi = Fixtures.snapshot("synthetic/uber-ride-select-upi")
        val cash = guarded().perform(AgentAction.Tap(upi.byText("Confirm Uber Go").id), upi, task())
        assertEquals(StepOutcome.BLOCKED, cash.outcome)
        assertEquals(BlockReason.CASH_NOT_SELECTED, cash.blockReason)

        assertTrue(executor.executed.isEmpty())
        assertTrue(consent.calls.isEmpty())
        val blocked = log.ofKind(EventKind.ACTION_BLOCKED)
        assertEquals(listOf(Risk.HIGH, Risk.NONE, Risk.LOW), blocked.map { it.risk })
        assertEquals(
            buildJsonObject {
                put("reason", "PAYMENT_SCREEN")
                put("action_type", "type")
                put("package", "com.grofers.customerapp")
            },
            blocked[0].payload,
        )
        assertEquals("REHEARSAL_STOP", blocked[1].payload["reason"]?.jsonPrimitive?.content)
        assertEquals("CASH_NOT_SELECTED", blocked[2].payload["reason"]?.jsonPrimitive?.content)
        assertTrue(blocked.all { it.task_id == "task-1" })
    }

    @Test
    fun highlightShownAndCleared() = runTest {
        val auto = rideSelect.byText("Auto")
        val result = guarded().perform(AgentAction.Tap(auto.id), rideSelect, task())
        assertEquals(StepOutcome.OK, result.outcome)
        assertEquals(listOf<List<Int>?>(auto.bounds), executor.highlightWhileExecuting)
        assertEquals(listOf(auto.bounds, null), overlay.highlights)
        assertNull(overlay.highlight)

        // Cleared even when the executor throws.
        executor.failWith = IllegalStateException("node recycled")
        assertFailsWith<IllegalStateException> { guarded().perform(AgentAction.Tap(auto.id), rideSelect, task()) }
        assertNull(overlay.highlight)
    }

    @Test
    fun executorFailureComesBackWithItsReason() = runTest {
        executor.outcome = ActionOutcome.Failed("stale_node")
        val result = guarded().perform(AgentAction.Tap(rideSelect.byText("Auto").id), rideSelect, task(stepCount = 4))
        assertEquals(StepOutcome.FAILED, result.outcome)
        assertEquals("stale_node", result.note)
        assertEquals(5, result.task.stepCount)
    }

    @Test
    fun blockedAppIsLoggedHighWithTheAppItTriedToOpen() = runTest {
        val result = guarded().perform(AgentAction.OpenApp("com.whatsapp"), rideSelect, task())
        assertEquals(StepOutcome.BLOCKED, result.outcome)
        assertEquals(BlockReason.BLOCKED_APP, result.blockReason)
        val event = log.ofKind(EventKind.ACTION_BLOCKED).single()
        assertEquals(Risk.HIGH, event.risk)
        assertEquals("open_app", event.payload["action_type"]?.jsonPrimitive?.content)
        assertEquals("com.whatsapp", event.payload["package"]?.jsonPrimitive?.content)
    }

    @Test
    fun stopRequestedReturnsStopped() = runTest {
        val result = guarded().perform(confirmTap, rideSelect, task(stopRequested = true))
        assertEquals(StepOutcome.STOPPED, result.outcome)
        assertEquals(BlockReason.STOPPED, result.blockReason)
        assertTrue(executor.executed.isEmpty())
    }

    @Test
    fun aRulesEngineThatAsksAgainForAGrantedCategoryDoesNotLoop() = runTest {
        val askingForever = object : RulesEngine {
            override fun evaluate(action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): RuleDecision =
                RuleDecision.NeedsConfirmation(RIDE_REQUEST, "Confirm Uber Go, ₹240", 240)
        }
        consent.answers += listOf(true, true)
        val result = guarded(askingForever).perform(confirmTap, rideSelect, task(rehearsal = false))
        assertEquals(StepOutcome.DENIED, result.outcome)
        assertEquals(1, consent.calls.size)
        assertTrue(executor.executed.isEmpty())
    }
}
