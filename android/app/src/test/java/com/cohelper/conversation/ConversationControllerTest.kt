package com.cohelper.conversation

import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.RideSlots
import com.cohelper.core.model.Risk
import com.cohelper.core.model.UnderstandContext
import com.cohelper.core.model.UnderstandRequest
import com.cohelper.core.model.UnderstandResponse
import com.cohelper.core.model.decodeSlots
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.core.ports.TaskRouter
import com.cohelper.core.ports.YesNo
import com.cohelper.fakes.FakeConfirmationUi
import com.cohelper.fakes.FakeSpeechOutput
import com.cohelper.fakes.fixture
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class) // advanceUntilIdle, advanceTimeBy, currentTime: virtual time
class ConversationControllerTest {

    private val f = ConversationFakes()
    private val speechIn = f.speechIn
    private val speechOut = f.speechOut
    private val confirm = f.confirm
    private val backend = f.backend
    private val log = f.log
    private val overlay = f.overlay

    private fun TestScope.controller(
        router: TaskRouter = MapTaskRouter(emptyMap(), null),
        confirmUi: ConfirmationUi = confirm,
        decide: (Heard, Lang?, Lang) -> Lang = ::likeLanguagePolicy,
    ) = f.controller(this, router, confirmUi, decide) // the test scope, so advanceUntilIdle runs every conversation

    private val rideRequest = Heard("mandir ke liye auto bula do", Lang.HI, 0.92f)
    private val clarifyingQuestion = "आपको कहाँ जाना है?"

    private fun rideHi() = Result.success(fixture<UnderstandResponse>("understand.response.ride-hi"))
    private fun clarifyHi() = Result.success(fixture<UnderstandResponse>("understand.response.clarify-hi"))
    private fun reply(intent: Intent, say: String, lang: Lang = Lang.HI) =
        Result.success(UnderstandResponse(intent, JsonObject(emptyMap()), lang, say, false, null))

    private fun rideRouter(executor: TaskExecutor) = MapTaskRouter(mapOf(Intent.RIDE to executor), null)
    private fun spoken(text: String, lang: Lang = Lang.HI) = FakeSpeechOutput.Spoken(text, lang)
    private fun useHomeLanguage(lang: Lang) = f.settings.set(f.settings.settings.value.copy(homeLanguage = lang))

    // Card behaviour 1 to 12, in the card's order.

    @Test
    fun happyPathRide() = runTest {
        speechIn.queue(Heard("mandir ke liye auto bula do", Lang.HI, 0.92f))
        backend.understandReplies += Result.success(fixture<UnderstandResponse>("understand.response.ride-hi"))
        confirm.answers += YesNo.YES
        val exec = RecordingExecutor(TaskOutcome.RehearsalComplete("अभ्यास पूरा हुआ।"))
        val c = controller(router = MapTaskRouter(mapOf(Intent.RIDE to exec), null)); c.onMicPressed(); advanceUntilIdle()
        assertEquals(Lang.HI, exec.runs.single().lang); assertEquals(listOf("task_started", "task_done"), log.kinds())
        assertEquals(ConvState.Idle, c.state.value)

        val task = exec.runs.single()
        assertEquals(Intent.RIDE, task.intent)
        assertEquals("Hanuman Mandir", task.slots.decodeSlots<RideSlots>().destination_query)
        assertEquals(listOf(FakeConfirmationUi.Prompt("हनुमान मंदिर के लिए ऑटो बुलाऊँ?", Lang.HI)), confirm.prompts)
        val done = log.ofKind(EventKind.TASK_DONE).single()
        assertEquals(JsonPrimitive(true), done.payload["rehearsal"])
        assertEquals(Risk.LOW, done.risk)
        assertEquals(listOf(spoken("अभ्यास पूरा हुआ।")), speechOut.spoken)
        assertEquals("अभ्यास पूरा हुआ।", c.lastSaid.value)
        assertEquals(MicState.THINKING to Lang.HI, overlay.micStates[overlay.micStates.lastIndex - 1])
        assertEquals(MicState.IDLE to Lang.HI, overlay.micStates.last())
    }

    @Test
    fun micPressListensAndSilenceReturnsToIdleQuietly() = runTest {
        speechIn.queue(null)
        val c = controller()
        c.onMicPressed()
        assertEquals(ConvState.Listening, c.state.value)
        advanceUntilIdle()
        assertEquals(1, speechIn.listenCalls.size)
        assertTrue(speechOut.spoken.isEmpty())
        assertTrue(backend.requests.isEmpty())
        assertTrue(log.events.isEmpty())
        assertEquals(ConvState.Idle, c.state.value)
        assertEquals(MicState.IDLE to Lang.HI, overlay.micStates.last())
    }

    @Test
    fun speechToTextFailureSpeaksNetworkPhraseInHomeLanguage() = runTest {
        useHomeLanguage(Lang.TA)
        speechIn.queueError()
        val c = controller(); c.onMicPressed(); advanceUntilIdle()
        assertEquals(listOf(spoken("NETWORK_PROBLEM[ta]", Lang.TA)), speechOut.spoken)
        assertTrue(backend.requests.isEmpty()) // nothing else is tried before the phrase
        assertTrue(log.events.isEmpty())
        assertEquals(ConvState.Idle, c.state.value)
    }

    @Test
    fun unsupportedLanguageAnnouncesFallback() = runTest {
        speechIn.queue(
            Heard("mujhe mandir jaana hai", null, 0.8f, rawLanguage = "urd"),
            Heard("CP wala mandir", null, 0.8f, rawLanguage = "urd"),
        )
        backend.understandReplies += clarifyHi()
        backend.understandReplies += rideHi()
        var spokenBeforeReadBack = emptyList<String>()
        val readBack = object : ConfirmationUi {
            override suspend fun askYesNo(prompt: String, lang: Lang): YesNo {
                spokenBeforeReadBack = speechOut.spokenTexts
                return YesNo.NO
            }
        }
        controller(confirmUi = readBack).onMicPressed(); advanceUntilIdle()
        assertEquals(listOf("LANGUAGE_FALLBACK[hi]", clarifyingQuestion), spokenBeforeReadBack)
        assertEquals(1, speechOut.spokenTexts.count { it == "LANGUAGE_FALLBACK[hi]" })
        assertEquals(Lang.HI, backend.understandRequests[0].reply_language)
    }

    @Test
    fun typedTextUsesSamePath() = runTest {
        backend.understandReplies += reply(Intent.SMALLTALK, "ठीक है।")
        controller().onTextSubmitted("mujhe dawai yaad dilao"); advanceUntilIdle()
        val expected = UnderstandRequest(
            transcript = "mujhe dawai yaad dilao",
            reply_language = Lang.HI,
            context = UnderstandContext(
                installed_apps = listOf("com.ubercab", "com.google.android.apps.maps"),
                saved_places = listOf(ConversationFakes.TEMPLE),
                now = "2026-11-28T10:00:00+05:30",
                pending_question = null,
                mode = "normal",
            ),
        )
        assertEquals(expected, backend.understandRequests.single())
        assertTrue(speechIn.listenCalls.isEmpty())
        assertEquals(Heard("mujhe dawai yaad dilao", null, 0f), f.decisions.single().heard)
        assertNull(f.decisions.single().locked)
    }

    @Test
    fun backendFailureSpeaksNetworkPhrase() = runTest {
        useHomeLanguage(Lang.EN) // the phrase follows the parent's request, not the home language
        speechIn.queue(rideRequest)
        backend.down = true
        backend.latencyMs = 2_000 // the call fails two seconds in
        val c = controller(); c.onMicPressed(); advanceUntilIdle()
        assertEquals(listOf(spoken("NETWORK_PROBLEM[hi]")), speechOut.spoken)
        assertEquals(2_000, currentTime) // spoken as soon as the first call failed
        assertEquals(1, backend.requests.size) // that one /understand: no retry and no other backend call
        val failed = log.events.single()
        assertEquals(EventKind.TASK_FAILED, failed.kind)
        assertEquals(Risk.NONE, failed.risk)
        assertEquals(ConvState.Idle, c.state.value)
        assertEquals(MicState.IDLE to Lang.EN, overlay.micStates.last())
    }

    @Test
    fun hangingBackendSpeaksNetworkPhraseWithin20Seconds() = runTest {
        speechIn.queue(rideRequest)
        backend.latencyMs = 60_000
        controller().onMicPressed()
        advanceTimeBy(20_000)
        assertEquals(listOf(spoken("NETWORK_PROBLEM[hi]")), speechOut.spoken)
        assertEquals(listOf("task_failed"), log.kinds())
    }

    @Test
    fun confirmationKeepsLockedLanguage() = runTest {
        // Heard HI -> clarifying question -> second Heard("near CP", EN, 0.95f) -> read-back confirmation.
        speechIn.queue(rideRequest, Heard("near CP", Lang.EN, 0.95f))
        backend.understandReplies += clarifyHi()
        backend.understandReplies += rideHi()
        confirm.answers += YesNo.NO
        // This decider trusts a confident detection, as a misdetected short answer would be (Review Focus 1).
        controller(decide = { heard, _, home -> heard.language ?: home }).onMicPressed(); advanceUntilIdle()
        assertEquals(spoken(clarifyingQuestion), speechOut.spoken.first())
        val second = backend.understandRequests[1]
        assertEquals("hi", second.reply_language.code)
        assertEquals(clarifyingQuestion, second.context.pending_question)
        assertEquals(Lang.HI, f.decisions[1].locked)
        assertEquals(Lang.HI, confirm.prompts.last().lang)
    }

    @Test
    fun twoClarificationsThenGiveUp() = runTest {
        speechIn.queue(rideRequest, Heard("mandir", Lang.HI, 0.9f), Heard("wahi mandir", Lang.HI, 0.9f), Heard("CP", Lang.HI, 0.9f))
        repeat(3) { backend.understandReplies += clarifyHi() }
        val c = controller(); c.onMicPressed(); advanceUntilIdle()
        assertEquals(3, speechIn.listenCalls.size) // the request and two answers
        assertEquals(3, backend.understandRequests.size)
        assertEquals(listOf(clarifyingQuestion, clarifyingQuestion, "TRY_AGAIN[hi]"), speechOut.spokenTexts)
        assertEquals(ConvState.Idle, c.state.value)
    }

    @Test
    fun stopSmalltalkAndUnknownSpeakSayOnly() = runTest {
        speechIn.queue(Heard("ruko", Lang.HI, 0.9f), Heard("aap kaise ho", Lang.HI, 0.9f), Heard("hmm", Lang.HI, 0.9f))
        backend.understandReplies += reply(Intent.STOP, "ठीक है, रोक दिया है।")
        backend.understandReplies += reply(Intent.SMALLTALK, "मैं ठीक हूँ, धन्यवाद।")
        backend.understandReplies += reply(Intent.UNKNOWN, "माफ़ कीजिए, यह समझ नहीं आया।")
        val c = controller()
        repeat(3) { c.onMicPressed(); advanceUntilIdle() }
        assertEquals(listOf("ठीक है, रोक दिया है।", "मैं ठीक हूँ, धन्यवाद।", "माफ़ कीजिए, यह समझ नहीं आया।"), speechOut.spokenTexts)
        assertTrue(confirm.prompts.isEmpty())
        assertTrue(log.events.isEmpty())
        assertEquals(ConvState.Idle, c.state.value)
    }

    @Test
    fun refusePaymentSpeaksAndLogsHighRisk() = runTest {
        speechIn.queue(Heard("beta ko paise bhej do", Lang.HI, 0.9f))
        val say = "Co-helper पैसे का कोई काम नहीं करता। इसके लिए परिवार में किसी को फ़ोन कीजिए।"
        backend.understandReplies += reply(Intent.REFUSE_PAYMENT, say)
        val c = controller(); c.onMicPressed(); advanceUntilIdle()
        assertEquals(listOf(spoken(say)), speechOut.spoken)
        val blocked = log.events.single()
        assertEquals(EventKind.ACTION_BLOCKED, blocked.kind)
        assertEquals(Risk.HIGH, blocked.risk)
        assertEquals(buildJsonObject { put("reason", "payment_request") }, blocked.payload)
        assertEquals(ConvState.Idle, c.state.value)
    }

    @Test
    fun serviceOffSpeaksFixAndLogs() = runTest {
        f.serviceReady = false
        speechIn.queue(rideRequest)
        backend.understandReplies += rideHi()
        val exec = RecordingExecutor(TaskOutcome.Done("", ""))
        val c = controller(router = rideRouter(exec)); c.onMicPressed(); advanceUntilIdle()
        assertEquals(listOf(spoken("SERVICE_OFF[hi]")), speechOut.spoken)
        val setup = log.events.single()
        assertEquals(EventKind.SETUP_CHANGED, setup.kind)
        assertEquals(Risk.HIGH, setup.risk)
        assertEquals(buildJsonObject { put("item", "accessibility"); put("ok", false) }, setup.payload)
        assertTrue(exec.runs.isEmpty())
        assertTrue(confirm.prompts.isEmpty())
        assertEquals(ConvState.Idle, c.state.value)
    }

    @Test
    fun appTaskIsReadBackEvenWhenTheReplySkipsConfirmation() = runTest {
        speechIn.queue(rideRequest)
        backend.understandReplies += Result.success(fixture<UnderstandResponse>("understand.response.ride-hi").copy(needs_confirmation = false))
        confirm.answers += YesNo.NO
        val exec = RecordingExecutor(TaskOutcome.Done("", ""))
        controller(router = rideRouter(exec)).onMicPressed(); advanceUntilIdle()
        assertEquals(1, confirm.prompts.size)
        assertTrue(exec.runs.isEmpty())
    }

    @Test
    fun noMeansNoTask() = runTest {
        speechIn.queue(rideRequest, rideRequest)
        backend.understandReplies += rideHi()
        backend.understandReplies += rideHi()
        confirm.answers += YesNo.NO // the second read-back gets no answer at all: TIMEOUT
        val exec = RecordingExecutor(TaskOutcome.Done("", ""))
        val c = controller(router = rideRouter(exec))
        c.onMicPressed(); advanceUntilIdle()
        c.onMicPressed(); advanceUntilIdle()
        assertEquals(listOf(spoken("TRY_AGAIN[hi]"), spoken("TRY_AGAIN[hi]")), speechOut.spoken)
        assertTrue(exec.runs.isEmpty())
        assertEquals(listOf("confirmation_denied", "confirmation_denied"), log.kinds())
    }

    @Test
    fun misheardListensAgainInSameLanguage() = runTest {
        speechIn.queue(rideRequest, Heard("ok", Lang.EN, 0.97f))
        backend.understandReplies += rideHi()
        backend.understandReplies += rideHi()
        confirm.answers += listOf(YesNo.MISHEARD, YesNo.NO)
        controller().onMicPressed(); advanceUntilIdle()
        assertEquals(2, speechIn.listenCalls.size)
        assertEquals(Lang.HI, f.decisions[1].locked)
        assertEquals(Lang.HI, backend.understandRequests[1].reply_language)
        assertNull(backend.understandRequests[1].context.pending_question)
        assertEquals(listOf(Lang.HI, Lang.HI), confirm.prompts.map { it.lang })
    }

    @Test
    fun stopAnswerSpeaksStopped() = runTest {
        speechIn.queue(rideRequest)
        backend.understandReplies += rideHi()
        confirm.answers += YesNo.STOP
        val exec = RecordingExecutor(TaskOutcome.Done("", ""))
        controller(router = rideRouter(exec)).onMicPressed(); advanceUntilIdle()
        assertEquals(listOf(spoken("STOPPED[hi]")), speechOut.spoken)
        assertTrue(exec.runs.isEmpty())
        assertTrue(log.events.isEmpty())
    }

    @Test
    fun scamCheckSpeaksVerdictThenRunsExecutor() = runTest {
        val scam = fixture<UnderstandResponse>("understand.response.scam-hi")
        speechIn.queue(Heard("ye message dekho", Lang.HI, 0.9f))
        backend.understandReplies += Result.success(scam)
        val exec = RecordingExecutor(TaskOutcome.Done("", "Message looks like a scam"))
        controller(router = MapTaskRouter(mapOf(Intent.SCAM_CHECK to exec), null)).onMicPressed(); advanceUntilIdle()
        assertEquals(listOf(spoken(scam.say)), speechOut.spoken) // the executor's blank sayParent is not spoken
        assertEquals(Intent.SCAM_CHECK, exec.runs.single().intent)
        assertTrue(confirm.prompts.isEmpty())
        assertEquals(listOf("task_started", "task_done"), log.kinds())
        assertEquals(Risk.NONE, log.ofKind(EventKind.TASK_DONE).single().risk)
    }

    @Test
    fun noExecutorAfterYesSpeaksTryAgain() = runTest {
        speechIn.queue(rideRequest)
        backend.understandReplies += rideHi()
        confirm.answers += YesNo.YES
        controller().onMicPressed(); advanceUntilIdle()
        assertEquals(listOf(spoken("TRY_AGAIN[hi]")), speechOut.spoken)
        assertTrue(log.events.isEmpty())
    }

    @Test
    fun doneRideTakesSettingsAndLogsLowRisk() = runTest {
        f.settings.set(f.settings.settings.value.copy(rehearsalMode = false, spendingCapInr = 900))
        speechIn.queue(rideRequest)
        backend.understandReplies += rideHi()
        confirm.answers += YesNo.YES
        val exec = RecordingExecutor(TaskOutcome.Done("ऑटो बुक हो गया है।", "Uber auto booked, arriving in 4 min"))
        controller(router = rideRouter(exec)).onMicPressed(); advanceUntilIdle()
        val task = exec.runs.single()
        assertFalse(task.rehearsal)
        assertEquals(900, task.spendingCapInr)
        val done = log.ofKind(EventKind.TASK_DONE).single()
        assertEquals(Risk.LOW, done.risk)
        assertEquals("Uber auto booked, arriving in 4 min", done.summary_en)
        assertEquals(task.taskId, done.task_id)
        assertEquals(listOf(spoken("ऑटो बुक हो गया है।")), speechOut.spoken)
    }

    @Test
    fun failedTaskSpeaksWhyAndLogsTaskFailed() = runTest {
        speechIn.queue(rideRequest)
        backend.understandReplies += rideHi()
        confirm.answers += YesNo.YES
        val say = "यहाँ नकद में भुगतान नहीं हो सकता, इसलिए काम रोक दिया है।"
        val exec = RecordingExecutor(TaskOutcome.Failed("cash_unavailable", say))
        controller(router = rideRouter(exec)).onMicPressed(); advanceUntilIdle()
        assertEquals(listOf(spoken(say)), speechOut.spoken)
        assertEquals(listOf("task_started", "task_failed"), log.kinds())
        assertEquals(JsonPrimitive("cash_unavailable"), log.events.last().payload["reason"])
    }

    @Test
    fun stoppedTaskSpeaksStoppedAndLogsTaskStopped() = runTest {
        speechIn.queue(rideRequest)
        backend.understandReplies += rideHi()
        confirm.answers += YesNo.YES
        controller(router = rideRouter(RecordingExecutor(TaskOutcome.Stopped))).onMicPressed(); advanceUntilIdle()
        assertEquals(listOf(spoken("STOPPED[hi]")), speechOut.spoken)
        assertEquals(listOf("task_started", "task_stopped"), log.kinds())
    }

    @Test
    fun crashingExecutorEndsTheTaskAsFailed() = runTest {
        speechIn.queue(rideRequest)
        backend.understandReplies += rideHi()
        confirm.answers += YesNo.YES
        val crashing = object : TaskExecutor {
            override suspend fun run(task: TaskContext): TaskOutcome = error("flow bug")
        }
        val c = controller(router = rideRouter(crashing)); c.onMicPressed(); advanceUntilIdle()
        assertEquals(listOf(spoken("TRY_AGAIN[hi]")), speechOut.spoken)
        assertEquals(listOf("task_started", "task_failed"), log.kinds())
        assertEquals(ConvState.Idle, c.state.value)
    }

    @Test
    fun stopDuringExecutionCancels() = runTest {
        speechIn.queue(rideRequest)
        backend.understandReplies += rideHi()
        confirm.answers += YesNo.YES
        val exec = RecordingExecutor() // still working when the parent presses stop
        val c = controller(router = rideRouter(exec)); c.onMicPressed(); advanceUntilIdle()
        assertEquals(ConvState.Executing(Intent.RIDE), c.state.value)
        c.onStop(); advanceUntilIdle()
        assertTrue(exec.cancelled)
        assertEquals(1, speechOut.stopCalls)
        assertEquals(1, overlay.hideAllCalls)
        assertEquals(listOf(spoken("STOPPED[hi]")), speechOut.spoken)
        assertEquals(listOf("task_started", "task_stopped"), log.kinds())
        assertEquals(ConvState.Idle, c.state.value)
        assertEquals(MicState.IDLE to Lang.HI, overlay.micStates.last())
    }

    @Test
    fun stopWhileListeningLogsNothing() = runTest {
        speechIn.listenDelayMs = 10_000
        speechIn.queue(rideRequest)
        val c = controller(); c.onMicPressed(); advanceTimeBy(1_000)
        c.onStop(); advanceUntilIdle()
        assertEquals(listOf(spoken("STOPPED[hi]")), speechOut.spoken)
        assertTrue(backend.requests.isEmpty())
        assertTrue(log.events.isEmpty())
        assertEquals(ConvState.Idle, c.state.value)
    }

    @Test
    fun micPressWhileBusyIsIgnored() = runTest {
        speechIn.listenDelayMs = 5_000
        speechIn.queue(null)
        val c = controller(); c.onMicPressed(); advanceTimeBy(1_000)
        c.onMicPressed(); c.onTextSubmitted("mandir jana hai"); advanceUntilIdle()
        assertEquals(1, speechIn.listenCalls.size)
        assertTrue(backend.requests.isEmpty())
    }

    @Test
    fun everyExitUnlocksTheLanguage() = runTest {
        speechIn.queue(rideRequest, Heard("எனக்கு ஆட்டோ வேண்டும்", Lang.TA, 0.9f))
        backend.understandReplies += reply(Intent.SMALLTALK, "नमस्ते।")
        backend.understandReplies += reply(Intent.SMALLTALK, "வணக்கம்.", Lang.TA)
        val c = controller()
        c.onMicPressed(); advanceUntilIdle()
        c.onMicPressed(); advanceUntilIdle()
        assertNull(f.decisions[1].locked)
        assertEquals(Lang.TA, backend.understandRequests[1].reply_language)
        assertEquals(spoken("வணக்கம்.", Lang.TA), speechOut.spoken.last())
        assertEquals(listOf(MicState.IDLE to Lang.HI, MicState.IDLE to Lang.HI), overlay.micStates.filter { it.first == MicState.IDLE })
    }
}
