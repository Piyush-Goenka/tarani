package com.cohelper.flows.scam

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.Risk
import com.cohelper.core.model.UnderstandRequest
import com.cohelper.core.model.UnderstandResponse
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.SpeechOutput
import com.cohelper.fakes.FakeBackendClient
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeConfirmationUi
import com.cohelper.fakes.FakeIdSource
import com.cohelper.fakes.FakeSettingsStore
import com.cohelper.fakes.FakeSpeechOutput
import com.cohelper.fakes.RecordingEventLog
import com.cohelper.fakes.fixture
import java.time.OffsetDateTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A shared message, from the text to the verdict: one /understand call in scam_check mode, `say`
 * spoken, then the scam flow. The golden pair is contracts/fixtures/understand.{request,response}.scam-hi.
 */
class ScamShareHandlerTest {

    private val goldenRequest = fixture<UnderstandRequest>("understand.request.scam-hi")
    private val goldenReply = fixture<UnderstandResponse>("understand.response.scam-hi")

    private val phrases = DefaultPhrases
    private val backend = FakeBackendClient()
    private val clock = FakeClock(OffsetDateTime.parse("2026-11-28T11:30:00+05:30").toInstant().toEpochMilli())
    private val settings = FakeSettingsStore(AppSettings(homeLanguage = Lang.HI))
    private val confirm = FakeConfirmationUi()
    private val dialed = mutableListOf<String>()

    /** Speech and log events in one timeline, to check what happens in which order. */
    private val timeline = mutableListOf<String>()
    private val speech = FakeSpeechOutput()
    private val timedSpeech = object : SpeechOutput {
        override suspend fun speak(text: String, lang: Lang) {
            timeline += "speak: $text"
            speech.speak(text, lang)
        }

        override fun stop() = speech.stop()
    }
    private val log = RecordingEventLog()
    private val timedLog = object : EventLog {
        override fun append(event: LogEvent) {
            timeline += "log: ${event.kind.code}"
            log.append(event)
        }
    }
    private val flow = ScamCheckFlow(timedLog, EventFactory(clock, FakeIdSource("event-")), phrases, confirm) { dialed += it }

    private val decisions = mutableListOf<Pair<Heard, Lang?>>()

    private fun handler(
        decide: (Heard, Lang?, Lang) -> Lang = { heard, locked, home ->
            decisions += heard to locked
            locked ?: heard.language ?: home
        },
    ) = ScamShareHandler(backend, timedSpeech, decide, settings, flow, clock, FakeIdSource("task-"), phrases)

    private fun phrase(key: PhraseKey, lang: Lang = Lang.HI) = phrases.get(key, lang)

    // The card's four tests.

    @Test
    fun usesScamMode() = runTest {
        backend.understandReplies += Result.success(goldenReply)
        handler().handle(goldenRequest.transcript)
        val sent = backend.understandRequests.single()
        assertEquals("scam_check", sent.context.mode)
        assertEquals(goldenRequest.transcript, sent.transcript)
        // The golden request, without the installed apps and saved places a scam check has no use for.
        val minimal = goldenRequest.copy(
            context = goldenRequest.context.copy(installed_apps = emptyList(), saved_places = emptyList()),
        )
        assertEquals(minimal, sent)
    }

    @Test
    fun speaksSayThenRunsFlow() = runTest {
        backend.understandReplies += Result.success(goldenReply)
        handler().handle(goldenRequest.transcript)
        assertEquals(listOf("speak: ${goldenReply.say}", "log: scam_flagged"), timeline)
        assertEquals(Risk.HIGH, log.events.single().risk)
        assertEquals(listOf(phrase(PhraseKey.OFFER_1930)), confirm.promptTexts)
        assertTrue(dialed.isEmpty()) // no answer, no dialer
    }

    @Test
    fun networkFailureSpeaksFallbackAdvice() = runTest {
        backend.down = true
        handler().handle(goldenRequest.transcript)
        assertEquals(listOf(phrase(PhraseKey.NETWORK_PROBLEM), phrase(PhraseKey.SCAM_FALLBACK_ADVICE)), speech.spokenTexts)
        assertTrue(log.events.isEmpty())
        assertTrue(confirm.prompts.isEmpty())
    }

    @Test
    fun longTextIsCut() = runTest {
        backend.understandReplies += Result.success(goldenReply)
        handler().handle("a".repeat(5_000))
        assertEquals(2_000, backend.understandRequests.single().transcript.length)
    }

    // Beyond the card.

    @Test
    fun cutNeverSplitsACharacter() = runTest {
        backend.understandReplies += Result.success(goldenReply)
        handler().handle("a".repeat(1_999) + "😀" + "b".repeat(100)) // an emoji across the limit
        val transcript = backend.understandRequests.single().transcript
        assertEquals(2_000, transcript.codePointCount(0, transcript.length))
        assertTrue(transcript.endsWith("😀"))
    }

    @Test
    fun repliesInTheHomeLanguageWhateverTheMessageLanguage() = runTest {
        // The message is in English, as bank and scam texts mostly are; the parent's language is Tamil.
        settings.set(AppSettings(homeLanguage = Lang.TA))
        backend.understandReplies += Result.success(goldenReply.copy(reply_language = Lang.TA))
        val readsEverythingAsEnglish: (Heard, Lang?, Lang) -> Lang = { _, locked, _ -> locked ?: Lang.EN }
        handler(readsEverythingAsEnglish).handle("Your KYC is pending. Your account will be blocked today.")
        assertEquals(Lang.TA, backend.understandRequests.single().reply_language)
        assertEquals(Lang.TA, speech.spoken.first().lang)
        assertEquals(Lang.TA, log.events.single().parent_language)
        assertEquals(Lang.TA, confirm.prompts.single().lang)
    }

    @Test
    fun languageIsDecidedWithoutSpeechToTextWithHomeLocked() = runTest {
        backend.understandReplies += Result.success(goldenReply)
        handler().handle("  ${goldenRequest.transcript}\n")
        val (heard, locked) = decisions.single()
        assertEquals(Heard(goldenRequest.transcript, null, 0f), heard)
        assertEquals(Lang.HI, locked)
        assertTrue(backend.sttRequests.isEmpty())
    }

    @Test
    fun sharedCheckStandsAloneInTheLog() = runTest {
        backend.understandReplies += Result.success(goldenReply)
        handler().handle(goldenRequest.transcript)
        val event = log.events.single()
        assertNull(event.task_id)
        assertEquals(ScamLog.excerpt(goldenRequest.transcript), event.payload["excerpt"]?.jsonPrimitive?.content)
    }

    @Test
    fun replyWithoutAVerdictGivesTheGeneralAdvice() = runTest {
        // The server answers a message of stop words, or a reply it could not validate, without a verdict.
        val apology = UnderstandResponse(Intent.UNKNOWN, JsonObject(emptyMap()), Lang.HI, "कृपया फिर से बोलिए।", false, null)
        backend.understandReplies += Result.success(apology)
        handler().handle("ruko")
        assertEquals(listOf(phrase(PhraseKey.TRY_AGAIN), phrase(PhraseKey.SCAM_FALLBACK_ADVICE)), speech.spokenTexts)
        assertTrue(log.events.isEmpty())
    }

    @Test
    fun unreadableVerdictStillEndsWithTheAdvice() = runTest {
        backend.understandReplies += Result.success(goldenReply.copy(slots = JsonObject(emptyMap())))
        handler().handle(goldenRequest.transcript)
        assertEquals(listOf(goldenReply.say, phrase(PhraseKey.SCAM_FALLBACK_ADVICE)), speech.spokenTexts)
        assertTrue(log.events.isEmpty())
    }

    @Test
    fun blankShareSkipsTheBackend() = runTest {
        handler().handle("  \n ")
        assertTrue(backend.requests.isEmpty())
        assertEquals(listOf(phrase(PhraseKey.TRY_AGAIN), phrase(PhraseKey.SCAM_FALLBACK_ADVICE)), speech.spokenTexts)
    }

    @Test
    fun shareTextJoinsSubjectAndText() {
        assertEquals("Win a prize now", sharedTextOf("Win a prize now", null))
        assertEquals("KYC pending\nUpdate at https://example.com/kyc", sharedTextOf(" Update at https://example.com/kyc ", "KYC pending"))
        assertEquals("KYC pending: update now", sharedTextOf("KYC pending: update now", "KYC pending"))
        assertEquals("KYC pending", sharedTextOf(null, "KYC pending"))
        assertEquals("", sharedTextOf(null, null))
    }
}
