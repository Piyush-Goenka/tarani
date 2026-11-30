package com.cohelper.conversation

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.YesNo
import com.cohelper.fakes.FakeOverlayUi
import com.cohelper.fakes.FakeSpeechInput
import com.cohelper.fakes.FakeSpeechOutput
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class) // currentTime, runCurrent: virtual time
class VoiceConfirmationUiTest {

    private val overlay = FakeOverlayUi()
    private val speechIn = FakeSpeechInput()
    private val speechOut = FakeSpeechOutput()

    /** Stands in for CH-14's YesNoParser: only these two words are understood. */
    private val parse: (String, Lang) -> YesNo? = { text, _ ->
        when (text) {
            "haan" -> YesNo.YES
            "nahi" -> YesNo.NO
            else -> null
        }
    }

    private val prompt = "हनुमान मंदिर के लिए ऑटो बुलाऊँ?"
    private fun ui() = VoiceConfirmationUi(overlay, speechIn, speechOut, parse)
    private fun heard(text: String) = Heard(text, Lang.HI, 0.9f)

    @Test
    fun buttonTapWins() = runTest {
        speechOut.speakDelayMs = 2_000 // the prompt takes 2 s to say
        speechIn.listenDelayMs = 5_000 // and the spoken "nahi" would only arrive at 7 s
        speechIn.queue(heard("nahi"))
        launch {
            delay(3_000)
            overlay.emitWhenCollected(OverlayEvent.ChoiceTapped(YesNo.YES)) // tapped while listening
        }
        assertEquals(YesNo.YES, ui().askYesNo(prompt, Lang.HI))
        assertEquals(3_000, currentTime)
    }

    @Test
    fun spokenAnswerParsed() = runTest {
        speechIn.queue(heard("haan"))
        assertEquals(YesNo.YES, ui().askYesNo(prompt, Lang.HI))
        assertEquals(
            listOf(FakeOverlayUi.Choices(prompt, listOf(YesNo.YES, YesNo.NO, YesNo.MISHEARD), Lang.HI)),
            overlay.choicesShown,
        )
        assertEquals(listOf(FakeSpeechOutput.Spoken(prompt, Lang.HI)), speechOut.spoken)
        assertEquals(listOf(7_000L), speechIn.listenCalls)
    }

    @Test
    fun unclearAsksOnceMore() = runTest {
        speechIn.queue(heard("hmm"), heard("nahi"))
        assertEquals(YesNo.NO, ui().askYesNo(prompt, Lang.HI))
        assertEquals(listOf(prompt, prompt), speechOut.spokenTexts)
    }

    @Test
    fun silenceTimesOut() = runTest {
        speechIn.queue(null, null)
        assertEquals(YesNo.TIMEOUT, ui().askYesNo(prompt, Lang.HI))
        assertEquals(2, speechIn.listenCalls.size)
        assertEquals(listOf(prompt, prompt), speechOut.spokenTexts)
    }

    @Test
    fun alwaysHidesChoices() = runTest {
        val ui = ui()

        speechIn.queue(heard("haan"))
        ui.askYesNo(prompt, Lang.HI) // answered aloud

        speechIn.queue(heard("hmm"), null)
        ui.askYesNo(prompt, Lang.HI) // never answered clearly

        speechIn.listenDelayMs = 5_000
        launch { overlay.emitWhenCollected(OverlayEvent.ChoiceTapped(YesNo.NO)) }
        ui.askYesNo(prompt, Lang.HI) // tapped

        speechIn.listenDelayMs = 0
        speechIn.queueError()
        assertFailsWith<BackendError> { ui.askYesNo(prompt, Lang.HI) } // speech-to-text failed, so the caller can say so

        speechIn.listenDelayMs = 5_000
        val asking = launch { ui.askYesNo(prompt, Lang.HI) }
        runCurrent()
        asking.cancel() // the parent pressed stop
        asking.join()

        assertEquals(5, overlay.choicesShown.size)
        assertEquals(5, overlay.hideChoicesCalls)
        assertNull(overlay.choices)
    }
}
