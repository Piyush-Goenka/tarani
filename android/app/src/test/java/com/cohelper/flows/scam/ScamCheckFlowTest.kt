package com.cohelper.flows.scam

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.Risk
import com.cohelper.core.model.ScamSlots
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.core.ports.YesNo
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeConfirmationUi
import com.cohelper.fakes.FakeIdSource
import com.cohelper.fakes.RecordingEventLog
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The scam check executor: risk per verdict (plan > Decisions 9), the 1930 offer, and what reaches the log. */
class ScamCheckFlowTest {

    private val log = RecordingEventLog()
    private val events = EventFactory(FakeClock(), FakeIdSource("event-"))
    private val phrases = DefaultPhrases
    private val confirm = FakeConfirmationUi()
    private val dialed = mutableListOf<String>()
    private val flow = ScamCheckFlow(log, events, phrases, confirm) { dialed += it }

    private fun scamTask(
        verdict: String,
        reasons: List<String> = listOf("Asks for an urgent KYC update"),
        lang: Lang = Lang.HI,
    ) = TaskContext(
        taskId = "task-1",
        intent = Intent.SCAM_CHECK,
        slots = encodeSlots(ScamSlots(verdict, reasons)),
        lang = lang,
        rehearsal = true,
        spendingCapInr = 1500,
    )

    private fun LogEvent.text(key: String): String? = payload[key]?.jsonPrimitive?.content

    private fun LogEvent.reasons(): List<String>? = payload["reasons"]?.jsonArray?.map { it.jsonPrimitive.content }

    // The card's four tests.

    @Test
    fun likelyScamLogsHighAndOffers1930() = runTest {
        confirm.answers += YesNo.YES
        flow.run(scamTask(verdict = "likely_scam"))
        assertEquals(Risk.HIGH, log.events.single().risk)
        assertEquals(listOf("tel:1930"), dialed)
    }

    @Test
    fun dialOnlyAfterYes() = runTest {
        confirm.answers += YesNo.NO
        flow.run(scamTask("likely_scam"))
        assertTrue(dialed.isEmpty())
    }

    @Test
    fun suspiciousLogsLowWithoutOffer() = runTest {
        flow.run(scamTask("suspicious"))
        assertEquals(Risk.LOW, log.events.single().risk)
        assertTrue(confirm.prompts.isEmpty())
    }

    @Test
    fun looksSafeLogsNone() = runTest {
        flow.run(scamTask("looks_safe"))
        assertEquals(Risk.NONE, log.events.single().risk)
        assertTrue(confirm.prompts.isEmpty())
    }

    // Beyond the card.

    @Test
    fun onlyYesOpensTheDialer() = runTest {
        for (answer in listOf(YesNo.NO, YesNo.MISHEARD, YesNo.STOP, YesNo.TIMEOUT)) {
            confirm.answers += answer
            flow.run(scamTask("likely_scam"))
        }
        assertTrue(dialed.isEmpty())
        assertEquals(4, confirm.prompts.size)
    }

    @Test
    fun offerIsAskedInTheTaskLanguage() = runTest {
        flow.run(scamTask("likely_scam", lang = Lang.EN))
        assertEquals(
            listOf(FakeConfirmationUi.Prompt(phrases.get(PhraseKey.OFFER_1930, Lang.EN), Lang.EN)),
            confirm.prompts,
        )
    }

    @Test
    fun familyIsToldBeforeTheOfferIsAsked() = runTest {
        val order = mutableListOf<String>()
        val orderedLog = object : EventLog {
            override fun append(event: LogEvent) {
                order += "log ${event.kind.code}"
            }
        }
        val orderedConfirm = object : ConfirmationUi {
            override suspend fun askYesNo(prompt: String, lang: Lang): YesNo {
                order += "ask"
                return YesNo.YES
            }
        }
        ScamCheckFlow(orderedLog, events, phrases, orderedConfirm) { order += "dial $it" }.run(scamTask("likely_scam"))
        assertEquals(listOf("log scam_flagged", "ask", "dial tel:1930"), order)
    }

    @Test
    fun doneWithNothingMoreToSay() = runTest {
        assertEquals(TaskOutcome.Done("", "Scam check: likely_scam"), flow.run(scamTask("likely_scam")))
        assertEquals(TaskOutcome.Done("", "Scam check: suspicious"), flow.run(scamTask("suspicious")))
        assertEquals(TaskOutcome.Done("", "Scam check: looks_safe"), flow.run(scamTask("looks_safe")))
    }

    @Test
    fun conversationCheckIsLoggedUnderItsTask() = runTest {
        val reasons = listOf("Threatens to close the bank account today", "Sends a link to an unknown website")
        flow.run(scamTask("likely_scam", reasons = reasons))
        val event = log.events.single()
        assertEquals(EventKind.SCAM_FLAGGED, event.kind)
        assertEquals("task-1", event.task_id)
        assertEquals(Lang.HI, event.parent_language)
        assertEquals("likely_scam", event.text("verdict"))
        assertEquals(reasons, event.reasons())
        assertEquals("", event.text("excerpt")) // read aloud: the phone never had the message's text
        assertEquals(
            "Checked a message: likely a scam. Reasons: Threatens to close the bank account today; " +
                "Sends a link to an unknown website",
            event.summary_en,
        )
        assertTrue(event.summary_parent.orEmpty().any { it in 'ऀ'..'ॿ' }, "summary_parent is in Hindi")
    }

    @Test
    fun sharedMessageStandsAloneWithAShortSafeExcerpt() = runTest {
        val message = "Your OTP is 482913. A/c 123456789012 will be blocked today.\n" +
            "Verify now: https://example.com/kyc?id=99887766 or call 98765 43210"
        flow.checkShared(scamTask("likely_scam"), message)
        val event = log.events.single()
        assertNull(event.task_id) // a share is not part of a conversation task
        assertEquals("Your OTP is ######. A/c ############ will be blocked...", event.text("excerpt"))
        val everything = event.toString()
        for (secret in listOf("482913", "123456789012", "99887766", "example.com", "43210")) {
            assertFalse(secret in everything, "the log event carries $secret")
        }
    }

    @Test
    fun excerptIsOneShortLineCutAtAWord() {
        val excerpt = ScamLog.excerpt(
            "Dear customer,\n\n   your electricity will be cut tonight at 9:30 because your last bill is not updated",
        )
        assertEquals("Dear customer, your electricity will be cut tonight at...", excerpt)
        assertTrue(excerpt.codePointCount(0, excerpt.length) <= ScamLog.EXCERPT_MAX)
        assertEquals("[link] is your parcel", ScamLog.excerpt("bit.ly/x9Kq2 is your parcel"))
    }

    @Test
    fun reasonsAreFewShortAndHideNumbers() = runTest {
        flow.run(scamTask("suspicious", reasons = listOf("Shares the OTP 482913", "  ", "b", "c", "d")))
        assertEquals(listOf("Shares the OTP ######", "b", "c"), log.events.single().reasons())
    }

    @Test
    fun unknownVerdictIsLoggedAsSuspicious() = runTest {
        flow.run(scamTask("maybe"))
        val event = log.events.single()
        assertEquals(Risk.LOW, event.risk)
        assertEquals("suspicious", event.text("verdict"))
        assertTrue(confirm.prompts.isEmpty())
    }

    @Test
    fun unreadableSlotsGiveTheFallbackAdvice() = runTest {
        val outcome = flow.run(scamTask("likely_scam").copy(slots = JsonObject(emptyMap())))
        assertEquals(
            TaskOutcome.Failed(ScamCheckFlow.BAD_SLOTS, phrases.get(PhraseKey.SCAM_FALLBACK_ADVICE, Lang.HI)),
            outcome,
        )
        assertTrue(log.events.isEmpty())
        assertTrue(confirm.prompts.isEmpty())
        assertTrue(dialed.isEmpty())
    }
}
