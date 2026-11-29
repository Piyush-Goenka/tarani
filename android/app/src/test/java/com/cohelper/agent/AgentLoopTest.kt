package com.cohelper.agent

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.json.ContractJson
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.AgentStepResponse
import com.cohelper.core.model.Category
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.FormSlots
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.RideSlots
import com.cohelper.core.model.Risk
import com.cohelper.core.model.SavedPlace
import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.model.StepHistoryItem
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.ScreenReader
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.StepResult
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.core.ports.YesNo
import com.cohelper.fakes.FakeBackendClient
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeConfirmationUi
import com.cohelper.fakes.FakeConsent
import com.cohelper.fakes.FakeGuardedExecutor
import com.cohelper.fakes.FakeIdSource
import com.cohelper.fakes.FakeOverlayUi
import com.cohelper.fakes.FakeSpeechInput
import com.cohelper.fakes.FakeSpeechOutput
import com.cohelper.fakes.RecordingEventLog
import com.cohelper.rules.ConsentGate
import com.cohelper.rules.DefaultGuardedExecutor
import com.cohelper.rules.DefaultRulesEngine
import com.cohelper.testing.FixturePhone
import com.cohelper.testing.Fixtures
import com.cohelper.testing.Transition
import com.cohelper.testing.openUrlStarting
import com.cohelper.testing.tapText
import com.cohelper.testing.typeInto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The agent loop over CH-10's FixturePhone (Co-helper's own screen, then the synthetic Uber screens), a
 * scripted FakeBackendClient (one AgentStepResponse per step) and a guarded executor that delegates to
 * the phone: CH-02's FakeGuardedExecutor, or CH-16's real one where the rules matter.
 */
@OptIn(ExperimentalCoroutinesApi::class) // currentTime and advanceTimeBy, to drive and check virtual time
class AgentLoopTest {

    private val home = coHelperHome()
    private val pickup = Fixtures.snapshot("synthetic/uber-after-deeplink")
    private val payment = Fixtures.snapshot("synthetic/uber-payment-picker")
    private val select = Fixtures.snapshot("synthetic/uber-ride-select")
    private val requesting = Fixtures.snapshot("synthetic/uber-requesting")

    /** Home -(deep link)-> pickup -(Confirm pickup)-> payment -(Cash)-> ride list -(Confirm Uber Go)-> requesting. */
    private val phone = FixturePhone(
        mapOf(HOME to home, PICKUP to pickup, PAYMENT to payment, SELECT to select, REQUESTING to requesting),
        start = HOME,
        transitions = listOf(
            Transition(HOME, openUrlStarting("uber://"), PICKUP),
            Transition(PICKUP, tapText("^Confirm pickup$"), PAYMENT),
            Transition(PAYMENT, tapText("^Cash$"), SELECT),
            Transition(SELECT, tapText("^Confirm Uber Go$"), REQUESTING),
        ),
    )

    private val backend = FakeBackendClient()
    private val consent = FakeConsent()
    private val overlay = FakeOverlayUi()
    private val speech = FakeSpeechOutput()
    private val log = RecordingEventLog()
    private val events = EventFactory(FakeClock(), FakeIdSource())
    private val phrases = DefaultPhrases
    private var guarded: GuardedExecutor = FakeGuardedExecutor(phone)

    /** What the default `ask` was asked, and the answers it gives in order (null once they run out). */
    private val questions = mutableListOf<Pair<String, Lang>>()
    private val answers = ArrayDeque<String?>()

    /** CH-16's consent gate, asking through [confirmUi]; used with [useRealGuard]. */
    private val confirmUi = FakeConfirmationUi()
    private val gate = ConsentGate(confirmUi, log, events, phrases)

    // ------------------------------------------------------------------ the card's tests

    @Test
    fun reachesDoneOnScriptedUberTask() = runTest {
        uberScript()
        consent.answers += true
        val out = loop().run(rideTask())
        assertEquals(TaskOutcome.Done(BOOKED, BOOKED_THOUGHT), out)
        assertEquals(listOf("open_url", "tap", "tap", "tap"), phone.performed.map { it.typeName() })
        assertEquals(REQUESTING, phone.current)
        assertEquals(
            listOf("open_url", "tap", "tap", "tap"),
            (guarded as FakeGuardedExecutor).performed.map { it.typeName() },
            "confirm_consequential and done never reach the guard",
        )
        assertEquals(
            FakeConsent.Call(rideTask().copy(stepCount = 3), Category.RIDE_REQUEST, "Uber Go, ₹240", 240),
            consent.calls.single(),
            "consent gets the current task: three steps done",
        )
        assertCleanedUp()
    }

    @Test
    fun deniedConfirmationEndsWithoutTap() = runTest {
        uberScript()
        consent.answers += false
        val out = loop().run(rideTask())
        assertEquals(TaskOutcome.Failed("denied", phrase(PhraseKey.CANCELLED_OK)), out)
        assertEquals(listOf("open_url", "tap", "tap"), phone.performed.map { it.typeName() }, "no tap after the confirm")
        assertEquals(SELECT, phone.current)
        assertEquals(4, backend.agentStepRequests.size, "no request after the refusal")
        assertEquals("denied", log.events.last().payloadText("outcome"))
        assertCleanedUp()
    }

    @Test
    fun threeFailuresEndStuck() = runTest {
        guarded = FakeGuardedExecutor(phone, propagateExecutorFailures = true)
        phone.current = SELECT
        script(tap("Auto", select), tap("Auto", select), tap("Auto", select), done(true, BOOKED)) // no transition: FAILED
        val out = loop().run(rideTask())
        assertEquals(TaskOutcome.Failed("stuck", phrase(PhraseKey.TRY_AGAIN)), out)
        assertEquals(3, backend.agentStepRequests.size)
        val history = backend.agentStepRequests.last().history
        assertEquals(listOf("failed", "failed"), history.map { it.outcome })
        assertEquals(listOf("no_transition", "no_transition"), history.map { it.note }, "the executor's reason reaches the model")
        assertCleanedUp()
    }

    @Test
    fun askUserAnswerGoesToHistory() = runTest {
        script(askUser(QUESTION), done(true, BOOKED))
        answers += "ऑटो"
        loop().run(rideTask())
        assertEquals(StepHistoryItem(AgentAction.AskUser(QUESTION), "ok", "ऑटो"), backend.agentStepRequests[1].history.last())
        assertEquals(listOf(QUESTION to Lang.HI), questions)
        assertTrue(phone.performed.isEmpty(), "a question never reaches the phone")
        assertCleanedUp()
    }

    @Test
    fun networkFailureRetriesOnceThenFails() = runTest {
        backend.down = true // fails at once, like a refused connection
        val out = loop().run(rideTask())
        assertEquals(TaskOutcome.Failed("network", phrase(PhraseKey.NETWORK_PROBLEM)), out)
        assertEquals(2, backend.agentStepRequests.size)
        assertEquals(backend.agentStepRequests[0], backend.agentStepRequests[1], "the same request, retried")
        assertCleanedUp()
    }

    @Test
    fun rehearsalStopReturnsRehearsalComplete() = runTest {
        guarded = FakeGuardedExecutor(phone, script = { action, snapshot, _ ->
            if (tapText("^Confirm Uber Go$")(action, snapshot)) StepOutcome.REHEARSAL_STOP else null
        })
        uberScript()
        consent.answers += true
        val out = loop().run(rideTask())
        assertEquals(TaskOutcome.RehearsalComplete(phrase(PhraseKey.REHEARSAL_DONE)), out)
        assertEquals(SELECT, phone.current, "the request button was never pressed")
        assertEquals(5, backend.agentStepRequests.size)
        assertCleanedUp()
    }

    @Test
    fun stepLimitEnds() = runTest {
        repeat(10) { script(waitStep()) }
        val out = loop(maxSteps = 3).run(rideTask())
        assertEquals(TaskOutcome.Failed("step_limit", phrase(PhraseKey.TRY_AGAIN)), out)
        assertEquals(listOf(0, 1, 2), backend.agentStepRequests.map { it.step_index })
        assertCleanedUp()
    }

    @Test
    fun requestsCarryGrantedConfirmations() = runTest {
        phone.current = SELECT
        script(confirm(Category.RIDE_REQUEST, "Uber Go, ₹240", 240), tap("Confirm Uber Go", select), done(true, BOOKED))
        consent.answers += true
        loop().run(rideTask())
        assertEquals(
            listOf(emptyList(), listOf(Category.RIDE_REQUEST), listOf(Category.RIDE_REQUEST)),
            backend.agentStepRequests.map { it.confirmations_granted },
        )
        assertEquals(setOf(Category.RIDE_REQUEST), (guarded as FakeGuardedExecutor).calls.single().task.confirmationsGranted)
        assertCleanedUp()
    }

    // ------------------------------------------------------------------ the network (Review Focus 3)

    @Test
    fun stalledNetworkDoesNotRetry() = runTest {
        // HttpBackendClient gives /agent-step 18 s. Two stalls back to back would keep the parent waiting
        // 36 s, so a slow failure ends the task at once: the network phrase comes within 20 s.
        backend.down = true
        backend.latencyMs = 18_000
        val out = loop().run(rideTask())
        assertEquals(TaskOutcome.Failed("network", phrase(PhraseKey.NETWORK_PROBLEM)), out)
        assertEquals(1, backend.agentStepRequests.size)
        assertEquals(18_000, currentTime)
        assertCleanedUp()
    }

    @Test
    fun onlyAFailureFasterThanTheLimitIsRetried() = runTest {
        backend.down = true
        backend.latencyMs = AgentLoop.FAST_FAILURE_MS - 1
        loop().run(rideTask())
        assertEquals(2, backend.agentStepRequests.size, "just under the limit: retried")

        backend.requests.clear()
        backend.latencyMs = AgentLoop.FAST_FAILURE_MS
        loop().run(rideTask())
        assertEquals(1, backend.agentStepRequests.size, "at the limit: not retried")
    }

    @Test
    fun aRetryThatSucceedsCarriesOn() = runTest {
        backend.agentStepReplies += Result.failure(BackendError(BackendError.NETWORK, "connection refused"))
        script(done(true, BOOKED, BOOKED_THOUGHT))
        assertEquals(TaskOutcome.Done(BOOKED, BOOKED_THOUGHT), loop().run(rideTask()))
        assertEquals(2, backend.agentStepRequests.size)
    }

    // ------------------------------------------------------------------ requests, banner, voice and log

    @Test
    fun requestsCarryTheTaskTheScreenAndTheHistory() = runTest {
        uberScript()
        consent.answers += true
        loop().run(rideTask())
        val requests = backend.agentStepRequests
        val first = requests.first()
        assertEquals("task-1", first.task_id)
        assertEquals(
            "Book a ride with ride type auto to Hanuman Mandir (28.6315, 77.2167) in Uber, Ola or Rapido, paying by cash. " +
                "Use cash only. Never pay online.",
            first.goal,
        )
        assertEquals(Intent.RIDE, first.intent)
        assertEquals(rideTask().slots, first.slots)
        assertEquals(Lang.HI, first.reply_language)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), requests.map { it.step_index })
        assertEquals(listOf(home, pickup, payment, select, select, requesting), requests.map { it.snapshot })
        assertEquals(emptyList(), first.history)
        assertEquals(
            listOf(
                StepHistoryItem(AgentAction.OpenUrl(UBER_LINK), "ok", null),
                StepHistoryItem(tap("Confirm pickup", pickup).action, "ok", null),
                StepHistoryItem(tap("Cash", payment).action, "ok", null),
                StepHistoryItem(AgentAction.ConfirmConsequential(Category.RIDE_REQUEST, "Uber Go, ₹240", 240), "ok", null),
                StepHistoryItem(tap("Confirm Uber Go", select).action, "ok", null),
            ),
            requests.last().history,
        )
    }

    @Test
    fun narrationIsShownEveryStepAndSpokenOnlyForKeySteps() = runTest {
        uberScript()
        consent.answers += true
        loop().run(rideTask())
        assertEquals(
            listOf("Uber खोल रहे हैं", "\"Confirm pickup\" दबा रहे हैं", "\"Cash\" दबा रहे हैं", "पूछ रहे हैं", "\"Confirm Uber Go\" दबा रहे हैं", BOOKED, null),
            overlay.banners,
        )
        assertEquals(
            listOf(FakeSpeechOutput.Spoken("Uber खोल रहे हैं", Lang.HI), FakeSpeechOutput.Spoken("पूछ रहे हैं", Lang.HI), FakeSpeechOutput.Spoken(BOOKED, Lang.HI)),
            speech.spoken,
            "spoken only for open_app, open_url, confirm_consequential and done",
        )
    }

    @Test
    fun openAppNarrationIsSpokenAndBlankNarrationIsNot() = runTest {
        script(
            AgentStepResponse(AgentAction.OpenApp("com.ubercab"), "Uber खोल रहे हैं", "Open Uber."),
            AgentStepResponse(AgentAction.OpenUrl(UBER_LINK), "", "Open the deep link."),
            done(true, BOOKED),
        )
        loop().run(rideTask())
        assertEquals(listOf("Uber खोल रहे हैं", BOOKED), speech.spokenTexts)
        assertEquals(listOf("Uber खोल रहे हैं", BOOKED, null), overlay.banners, "a blank narration leaves the banner alone")
    }

    @Test
    fun everyStepIsLoggedAsATaskStep() = runTest {
        uberScript()
        consent.answers += true
        loop().run(rideTask())
        val steps = log.ofKind(EventKind.TASK_STEP)
        assertEquals(log.events, steps, "the loop itself logs only task_step")
        assertEquals(
            listOf("open_url" to "ok", "tap" to "ok", "tap" to "ok", "confirm_consequential" to "ok", "tap" to "ok", "done" to "ok"),
            steps.map { it.payloadText("action_type") to it.payloadText("outcome") },
        )
        assertTrue(steps.all { it.risk == Risk.NONE && it.task_id == "task-1" && it.parent_language == Lang.HI })
        assertEquals(setOf("action_type", "outcome"), steps.first().payload.keys)
        assertEquals("Uber खोल रहे हैं", steps.first().summary_parent)
        assertTrue("Open Uber with the drop-off filled in." in steps.first().summary_en, steps.first().summary_en)
    }

    // ------------------------------------------------------------------ how each step can end

    @Test
    fun okResetsTheFailureCount() = runTest {
        guarded = FakeGuardedExecutor(phone, propagateExecutorFailures = true)
        phone.current = SELECT
        script(tap("Auto", select), tap("Auto", select), waitStep(), tap("Auto", select), tap("Auto", select), done(true, BOOKED, BOOKED_THOUGHT))
        assertEquals(TaskOutcome.Done(BOOKED, BOOKED_THOUGHT), loop().run(rideTask()))
    }

    @Test
    fun unansweredQuestionIsAFailedStep() = runTest {
        script(askUser(QUESTION), askUser(QUESTION), askUser(QUESTION), done(true, BOOKED))
        val out = loop().run(rideTask()) // no answers queued: silence every time
        assertEquals(StepHistoryItem(AgentAction.AskUser(QUESTION), "failed", "no answer"), backend.agentStepRequests[1].history.single())
        assertEquals(TaskOutcome.Failed("stuck", phrase(PhraseKey.TRY_AGAIN)), out, "three unanswered questions in a row")
    }

    @Test
    fun aQuestionThatCannotBeHeardEndsTheTask() = runTest {
        script(askUser(QUESTION))
        val offline = loop(ask = { _, _ -> throw BackendError(BackendError.NETWORK, "stt down") }).run(rideTask())
        assertEquals(TaskOutcome.Failed("network", phrase(PhraseKey.NETWORK_PROBLEM)), offline)

        script(askUser(QUESTION))
        val noMic = loop(ask = { _, _ -> throw BackendError("mic_unavailable", "another app holds the mic") }).run(rideTask())
        assertEquals(TaskOutcome.Failed("mic_unavailable", phrase(PhraseKey.TRY_AGAIN)), noMic)

        script(askUser(QUESTION))
        val bug = loop(ask = { _, _ -> error("unexpected") }).run(rideTask())
        assertEquals(TaskOutcome.Failed("error", phrase(PhraseKey.TRY_AGAIN)), bug)
        assertCleanedUp()
    }

    @Test
    fun doneWithoutSuccessIsAgentGaveUp() = runTest {
        script(done(false, "यह नहीं हो पाया", "No cash option in this app."))
        assertEquals(TaskOutcome.Failed("agent_gave_up", "यह नहीं हो पाया"), loop().run(rideTask()))
        assertEquals("failed", log.events.last().payloadText("outcome"))
        assertCleanedUp()
    }

    @Test
    fun aBlankResultIsReplacedByAPhrase() = runTest {
        script(done(true, "", "Finished."))
        assertEquals(TaskOutcome.Done(phrase(PhraseKey.DONE_GENERIC), "Finished."), loop().run(rideTask()))
        script(done(false, "", "Gave up."))
        assertEquals(TaskOutcome.Failed("agent_gave_up", phrase(PhraseKey.TRY_AGAIN)), loop().run(rideTask()), "never say done after a failure")
    }

    @Test
    fun noScreenIsServiceOff() = runTest {
        phone.current = "service_off" // names no screen, so the phone has no snapshot
        assertEquals(TaskOutcome.Failed("no_screen", phrase(PhraseKey.SERVICE_OFF)), loop().run(rideTask()))
        assertTrue(backend.agentStepRequests.isEmpty())
        assertCleanedUp()
    }

    @Test
    fun blockedStepsEndWithTheMatchingPhrase() = runTest {
        val expected = mapOf(
            BlockReason.PAYMENT_SCREEN to PhraseKey.NOT_ALLOWED_PAYMENT,
            BlockReason.BLOCKED_APP to PhraseKey.NOT_ALLOWED_PAYMENT,
            BlockReason.BLOCKED_URL to PhraseKey.NOT_ALLOWED_PAYMENT,
            BlockReason.CASH_NOT_SELECTED to PhraseKey.CASH_UNAVAILABLE,
            BlockReason.OVER_CAP to PhraseKey.OVER_CAP,
            BlockReason.SENSITIVE_FIELD to PhraseKey.TRY_AGAIN,
            BlockReason.STEP_LIMIT to PhraseKey.TRY_AGAIN,
        )
        for ((reason, key) in expected) {
            guarded = FakeGuardedExecutor(phone).apply {
                resultScript = { _, _, task -> StepResult(StepOutcome.BLOCKED, task, blockReason = reason) }
            }
            script(tap("Tap to speak", home))
            assertEquals(TaskOutcome.Failed(reason.name.lowercase(), phrase(key)), loop().run(rideTask()), "$reason")
            assertEquals("blocked", log.events.last().payloadText("outcome"))
        }
        assertCleanedUp()
    }

    @Test
    fun stoppedStepReturnsStopped() = runTest {
        guarded = FakeGuardedExecutor(phone, script = { _, _, _ -> StepOutcome.STOPPED })
        script(openUrl(UBER_LINK), done(true, BOOKED))
        assertEquals(TaskOutcome.Stopped, loop().run(rideTask()))
        assertEquals(1, backend.agentStepRequests.size)
        assertCleanedUp()
    }

    @Test
    fun stepDeniedByTheGuardEndsAsDenied() = runTest {
        guarded = FakeGuardedExecutor(phone, script = { _, _, _ -> StepOutcome.DENIED })
        phone.current = SELECT
        script(tap("Confirm Uber Go", select), done(true, BOOKED))
        assertEquals(TaskOutcome.Failed("denied", phrase(PhraseKey.CANCELLED_OK)), loop().run(rideTask()))
        assertCleanedUp()
    }

    @Test
    fun theGuardsTaskCarriesIntoTheNextStep() = runTest {
        // The guard counts executed steps and may add a category after asking itself.
        val fake = FakeGuardedExecutor(phone).apply {
            resultScript = { _, _, task ->
                StepResult(StepOutcome.OK, task.copy(stepCount = task.stepCount + 1, confirmationsGranted = task.confirmationsGranted + Category.ORDER))
            }
        }
        guarded = fake
        script(waitStep(), waitStep(), done(true, BOOKED))
        loop().run(rideTask())
        assertEquals(listOf(0, 1), fake.calls.map { it.task.stepCount })
        assertEquals(listOf(emptyList(), listOf(Category.ORDER), listOf(Category.ORDER)), backend.agentStepRequests.map { it.confirmations_granted })
    }

    @Test
    fun taskTimeoutEnds() = runTest {
        backend.latencyMs = 1_000
        repeat(10) { script(waitStep()) }
        val out = loop(taskTimeoutMs = 2_500).run(rideTask())
        assertEquals(TaskOutcome.Failed("timeout", phrase(PhraseKey.TRY_AGAIN)), out)
        assertEquals(2_500, currentTime)
        assertCleanedUp()
    }

    @Test
    fun cancellingTheTaskStillCleansUp() = runTest {
        // The stop button cancels the running task (CH-15): nothing may stay drawn over the app.
        script(openUrl(UBER_LINK))
        guarded = FakeGuardedExecutor(phone).apply {
            resultScript = { _, _, _ ->
                backend.latencyMs = 60_000 // the next /agent-step hangs
                null
            }
        }
        val job = launch { loop().run(rideTask()) }
        advanceTimeBy(1_000)
        overlay.highlight(listOf(0, 1000, 1080, 1200)) // as if the guard were highlighting a node
        assertEquals("Uber खोल रहे हैं", overlay.banner)
        job.cancel()
        job.join()
        assertTrue(job.isCancelled)
        assertCleanedUp()
    }

    // ------------------------------------------------------------------ with CH-16's real guard and rules

    @Test
    fun realRulesStopOneTapBeforeTheRequestInRehearsal() = runTest {
        useRealGuard()
        uberScript()
        confirmUi.answers += listOf(YesNo.YES, YesNo.YES)
        val out = loop(consent = gate).run(rideTask(rehearsal = true))
        assertEquals(TaskOutcome.RehearsalComplete(phrase(PhraseKey.REHEARSAL_DONE)), out)
        assertEquals(SELECT, phone.current, "the request button was never pressed")
        assertEquals(listOf("Uber Go, ₹240", phrase(PhraseKey.SECOND_CONFIRM)), confirmUi.promptTexts)
        assertEquals(
            listOf("task_step", "task_step", "task_step", "confirmation_asked", "confirmation_given", "task_step", "action_blocked", "task_step"),
            log.kinds(),
        )
        assertEquals("rehearsal_stop", log.events.last().payloadText("outcome"))
        assertCleanedUp()
    }

    @Test
    fun realRulesBookTheConfirmedRideWhenNotRehearsing() = runTest {
        useRealGuard()
        uberScript()
        confirmUi.answers += listOf(YesNo.YES, YesNo.YES)
        assertEquals(TaskOutcome.Done(BOOKED, BOOKED_THOUGHT), loop(consent = gate).run(rideTask(rehearsal = false)))
        assertEquals(REQUESTING, phone.current)
        assertEquals(2, confirmUi.prompts.size, "the guard does not ask again for a granted category")
        assertCleanedUp()
    }

    @Test
    fun realRulesAskWhenTheModelSkipsTheConfirmation() = runTest {
        useRealGuard()
        script(openUrl(UBER_LINK), tap("Confirm pickup", pickup), tap("Cash", payment), tap("Confirm Uber Go", select), done(true, BOOKED, BOOKED_THOUGHT))
        confirmUi.answers += listOf(YesNo.YES, YesNo.YES)
        assertEquals(TaskOutcome.Done(BOOKED, BOOKED_THOUGHT), loop(consent = gate).run(rideTask(rehearsal = false)))
        assertEquals(phrase(PhraseKey.CONFIRM_GENERIC, "Confirm Uber Go, ₹240"), confirmUi.promptTexts.first())
        assertEquals(listOf(Category.RIDE_REQUEST), backend.agentStepRequests.last().confirmations_granted, "the guard's grant carries over")
    }

    @Test
    fun realRulesRefusalOfTheGuardsQuestionEndsAsDenied() = runTest {
        useRealGuard()
        script(openUrl(UBER_LINK), tap("Confirm pickup", pickup), tap("Cash", payment), tap("Confirm Uber Go", select), done(true, BOOKED))
        confirmUi.answers += YesNo.NO
        assertEquals(TaskOutcome.Failed("denied", phrase(PhraseKey.CANCELLED_OK)), loop(consent = gate).run(rideTask(rehearsal = false)))
        assertEquals(SELECT, phone.current)
        assertCleanedUp()
    }

    @Test
    fun realRulesBlockTypingAnOtp() = runTest {
        val otp = Fixtures.snapshot("synthetic/otp-entry")
        val otpPhone = FixturePhone(mapOf("otp" to otp), "otp", emptyList())
        useRealGuard(otpPhone)
        script(AgentStepResponse(AgentAction.Type(otp.nodes.first { it.editable }.id, "1234", submit = true), "", "Type the code."))
        val out = loop(reader = otpPhone, consent = gate).run(rideTask())
        assertEquals(TaskOutcome.Failed("payment_screen", phrase(PhraseKey.NOT_ALLOWED_PAYMENT)), out)
        assertTrue(otpPhone.performed.isEmpty(), "nothing typed")
        assertEquals(Risk.HIGH, log.ofKind(EventKind.ACTION_BLOCKED).single().risk)
        assertCleanedUp()
    }

    @Test
    fun formRehearsalTypesWithoutKeyboardSubmissionAndStopsBeforeSubmit() = runTest {
        val button = home.nodes.single().copy(text = "Submit")
        val field = button.copy(id = 1, text = "", desc = "Name", cls = "android.widget.EditText",
            clickable = false, editable = true, bounds = listOf(40, 200, 1000, 360))
        val form = home.copy(pkg = "com.android.chrome", nodes = listOf(button, field))
        val formPhone = FixturePhone(
            mapOf("form" to form),
            start = "form",
            transitions = listOf(Transition("form", typeInto("^Name$"), "form")),
        )
        useRealGuard(formPhone)
        val fieldEntry = AgentAction.Type(field.id, "Asha", submit = true)
        val summary = "नाम आशा है। फ़ॉर्म भेजना है?"
        answers += "Asha"
        confirmUi.answers += listOf(YesNo.YES, YesNo.YES)
        script(
            askUser("आपका नाम क्या है?"),
            AgentStepResponse(fieldEntry, "", "Fill in the name."),
            confirm(Category.FORM_SUBMIT, summary, null),
            tap("Submit", form),
        )

        val outcome = loop(reader = formPhone, consent = gate).run(
            rideTask().copy(intent = Intent.FORM, slots = encodeSlots(FormSlots(null))),
        )

        assertEquals(TaskOutcome.RehearsalComplete(phrase(PhraseKey.REHEARSAL_DONE)), outcome)
        assertEquals(listOf<AgentAction>(fieldEntry.copy(submit = false)), formPhone.performed)
        assertEquals(listOf(summary, phrase(PhraseKey.SECOND_CONFIRM)), confirmUi.promptTexts)
        assertEquals("rehearsal_stop", log.events.last().payloadText("outcome"))
        assertCleanedUp()
    }

    // ------------------------------------------------------------------ the spoken ask for the real app

    @Test
    fun spokenAskShowsAndSpeaksTheQuestionThenListens() = runTest {
        val speechIn = FakeSpeechInput().apply { queue(Heard("ऑटो", Lang.HI, 0.9f)) }
        val ask = AgentLoop.spokenAsk(speechIn, speech, overlay)
        assertEquals("ऑटो", ask(QUESTION, Lang.HI))
        assertEquals(listOf<String?>(QUESTION), overlay.banners)
        assertEquals(listOf(FakeSpeechOutput.Spoken(QUESTION, Lang.HI)), speech.spoken)
        assertEquals(listOf(MicState.LISTENING to Lang.HI, MicState.THINKING to Lang.HI), overlay.micStates)
        assertNull(ask(QUESTION, Lang.HI), "silence")
        // At most 10 s: CH-13 ends such a listen soon after a short answer instead of waiting for the cap.
        assertEquals(listOf(10_000L, 10_000L), speechIn.listenCalls)
    }

    // ------------------------------------------------------------------ helpers

    private fun TestScope.loop(
        reader: ScreenReader = phone,
        maxSteps: Int = 30,
        taskTimeoutMs: Long = 240_000,
        consent: Consent = this@AgentLoopTest.consent,
        ask: suspend (String, Lang) -> String? = { question, lang ->
            questions += question to lang
            answers.removeFirstOrNull()
        },
    ) = AgentLoop(
        reader = reader, backend = backend, guarded = guarded, consent = consent, ask = ask, overlay = overlay,
        speech = speech, log = log, events = events, phrases = phrases, savedPlaces = { listOf(MANDIR) },
        maxSteps = maxSteps, maxConsecutiveFailures = 3, taskTimeoutMs = taskTimeoutMs, timeSource = testScheduler.timeSource,
    )

    /** CH-16's guard and rules over [executor], asking through [gate]. */
    private fun useRealGuard(executor: ActionExecutor = phone) {
        guarded = DefaultGuardedExecutor(DefaultRulesEngine(), gate, executor, log, events, overlay, phrases)
    }

    private fun rideTask(rehearsal: Boolean = true) = TaskContext(
        taskId = "task-1", intent = Intent.RIDE, slots = encodeSlots(RideSlots("Hanuman Mandir", "Hanuman Mandir", "auto")),
        lang = Lang.HI, rehearsal = rehearsal, spendingCapInr = 1500,
    )

    private fun script(vararg steps: AgentStepResponse) = steps.forEach { backend.agentStepReplies += Result.success(it) }

    /** The model's script for the ride: deep link, pickup, cash, ask twice, request, done. */
    private fun uberScript() = script(
        openUrl(UBER_LINK),
        tap("Confirm pickup", pickup),
        tap("Cash", payment),
        confirm(Category.RIDE_REQUEST, "Uber Go, ₹240", 240),
        tap("Confirm Uber Go", select),
        done(true, BOOKED, BOOKED_THOUGHT),
    )

    private fun openUrl(url: String) = AgentStepResponse(AgentAction.OpenUrl(url), "Uber खोल रहे हैं", "Open Uber with the drop-off filled in.")

    /** A tap on the node of [screen] whose text is exactly [text]: node ids belong to one screen. */
    private fun tap(text: String, screen: ScreenSnapshot) =
        AgentStepResponse(AgentAction.Tap(screen.nodes.first { it.text == text }.id), "\"$text\" दबा रहे हैं", "Tap \"$text\".")

    private fun confirm(category: Category, summary: String, amountInr: Int?) =
        AgentStepResponse(AgentAction.ConfirmConsequential(category, summary, amountInr), "पूछ रहे हैं", "Ask the parent before the final button.")

    private fun askUser(question: String) = AgentStepResponse(AgentAction.AskUser(question), question, "Only the parent can choose.")

    private fun waitStep() = AgentStepResponse(AgentAction.Wait(1_000), "रुकिए", "The screen is still loading.")

    private fun done(success: Boolean, result: String, thought: String = "The task is finished.") =
        AgentStepResponse(AgentAction.Done(success, result), result, thought)

    private fun phrase(key: PhraseKey, vararg args: String) = phrases.get(key, Lang.HI, *args)

    /** The card's Done-when: every path clears the banner and the highlight before returning. */
    private fun assertCleanedUp() {
        assertNull(overlay.banner, "banner left on screen")
        assertNull(overlay.highlight, "highlight left on screen")
        assertEquals(null, overlay.banners.last(), "the loop hides the banner itself")
        assertEquals(null, overlay.highlights.last(), "the loop clears the highlight itself")
    }

    /** The action's wire name ("open_url", "tap"), from its @SerialName; FixturePhone has no such helper. */
    private fun AgentAction.typeName(): String =
        ContractJson.encodeToJsonElement(AgentAction.serializer(), this).jsonObject.getValue("type").jsonPrimitive.content

    private fun LogEvent.payloadText(key: String): String? = payload[key]?.jsonPrimitive?.content

    /** Co-helper's own home screen, where the parent pressed the mic: the phone's first screen. */
    private fun coHelperHome() = ScreenSnapshot(
        pkg = "com.cohelper.app", captured_at = Fixtures.CAPTURED_AT, width = 1080, height = 2400,
        nodes = listOf(
            ScreenNode(
                id = 0, parent = null, text = "Tap to speak", desc = "", res_id = "", cls = "android.widget.Button",
                bounds = listOf(340, 1000, 740, 1400), clickable = true, editable = false, scrollable = false,
                checked = null, selected = false, enabled = true, sensitive = false,
            ),
        ),
        screenshot_b64 = null,
    )

    private companion object {
        const val HOME = "home"
        const val PICKUP = "pickup"
        const val PAYMENT = "payment"
        const val SELECT = "select"
        const val REQUESTING = "requesting"

        const val UBER_LINK = "uber://?action=setPickup&pickup=my_location&dropoff[latitude]=28.6315&dropoff[longitude]=77.2167"
        const val BOOKED = "बुक हो गया"
        const val BOOKED_THOUGHT = "The ride is requested: the app shows Finding your ride."
        const val QUESTION = "कौन सी गाड़ी चाहिए, ऑटो या कार?"
        val MANDIR = SavedPlace("Hanuman Mandir", "Hanuman Mandir, CP", 28.6315, 77.2167)
    }
}
