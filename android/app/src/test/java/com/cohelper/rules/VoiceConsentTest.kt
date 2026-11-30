package com.cohelper.rules

import com.cohelper.conversation.VoiceConfirmationUi
import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.Category
import com.cohelper.core.model.Lang
import com.cohelper.core.noop.NoopConfirmationUi
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.YesNo
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeConfirmationUi
import com.cohelper.fakes.FakeIdSource
import com.cohelper.fakes.FakeOverlayUi
import com.cohelper.fakes.FakeSpeechInput
import com.cohelper.fakes.FakeSpeechOutput
import com.cohelper.fakes.RecordingEventLog
import com.cohelper.voice.lang.YesNoParser
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * CH-50: RulesModule.consent is [voiceConsent] over ConversationModule's confirmationUi, no longer
 * ConsentGate(NoopConfirmationUi). Building the real AppGraph needs an Android Context (DataStore, the main
 * looper, the microphone), so these tests build the consent gate from the same parts the two modules use:
 * VoiceConfirmationUi(overlay, speech in, speech out, YesNoParser), as ConversationModule constructs it.
 */
class VoiceConsentTest {

    private val log = RecordingEventLog()
    private val events = EventFactory(FakeClock(), FakeIdSource())
    private val overlay = FakeOverlayUi()
    private val speechIn = FakeSpeechInput()
    private val speechOut = FakeSpeechOutput()

    /** ConversationModule.confirmationUi, over fakes. */
    private fun conversationConfirmationUi() =
        VoiceConfirmationUi(overlay = overlay, speechIn = speechIn, speechOut = speechOut, parse = YesNoParser::parse)

    private fun heard(text: String) = Heard(text, Lang.HI, 0.9f)

    @Test
    fun twoSpokenHaanGrantARideThroughTheConversationsYesNo() = runTest {
        speechIn.queue(heard("haan"), heard("haan"))
        val consent = voiceConsent({ conversationConfirmationUi() }, log, events, DefaultPhrases)

        assertTrue(consent.obtain(task(), Category.RIDE_REQUEST, SUMMARY, 240))

        assertEquals(listOf(SUMMARY, DefaultPhrases.get(PhraseKey.SECOND_CONFIRM, Lang.HI)), speechOut.spokenTexts)
        assertEquals(2, overlay.choicesShown.size) // the Yes / No / Misheard buttons, with each question
        assertNull(overlay.choices)
        assertEquals(listOf("confirmation_asked", "confirmation_given"), log.kinds())
    }

    @Test
    fun nahiRefusesAfterOneQuestion() = runTest {
        speechIn.queue(heard("nahi"))
        val consent = voiceConsent({ conversationConfirmationUi() }, log, events, DefaultPhrases)

        assertFalse(consent.obtain(task(), Category.RIDE_REQUEST, SUMMARY, 240))
        assertEquals(listOf(SUMMARY), speechOut.spokenTexts)
        assertEquals(listOf("confirmation_asked", "confirmation_denied"), log.kinds())
    }

    @Test
    fun theNoOpGateRulesModuleBuiltBeforeNeverGrants() = runTest {
        // The same two answers would have gone unheard: NoopConfirmationUi times out every question.
        assertFalse(ConsentGate(NoopConfirmationUi, log, events, DefaultPhrases).obtain(task(), Category.RIDE_REQUEST, SUMMARY, 240))
        assertEquals(listOf("confirmation_asked", "confirmation_denied"), log.kinds())
    }

    @Test
    fun theConfirmationUiIsLookedUpAtTheFirstQuestionThenKept() = runTest {
        var lookups = 0
        val ui = FakeConfirmationUi(ArrayDeque(listOf(YesNo.YES, YesNo.YES, YesNo.NO)))
        val consent = voiceConsent({ lookups++; ui }, log, events, DefaultPhrases)
        // Building the gate reads nothing, so RulesModule never touches ConversationModule while AppGraph is built.
        assertEquals(0, lookups)

        assertTrue(consent.obtain(task(), Category.RIDE_REQUEST, SUMMARY, 240))
        assertFalse(consent.obtain(task(), Category.RIDE_REQUEST, SUMMARY, 240))
        assertEquals(1, lookups)
        assertEquals(3, ui.prompts.size)
    }

    private companion object {
        const val SUMMARY = "Uber Auto ₹120, 4 मिनट में। बुक कर दूँ?"
    }
}
