package com.cohelper.flows.scam

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.YesNo
import com.cohelper.fakes.FakeSpeechOutput
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The share screen under virtual time: what it shows, its yes/no question (spoken, shown, answered by a
 * tap or a spoken answer), and its one running check. Checks run on the test scope itself, so runTest
 * waits for each one to end.
 */
@OptIn(ExperimentalCoroutinesApi::class) // runCurrent, advanceTimeBy and currentTime drive virtual time
class ShareScreenTest {

    private val speech = FakeSpeechOutput()
    private val warnings = mutableListOf<String>()

    private fun TestScope.screen(listen: (suspend (Lang) -> YesNo?)? = null) =
        ShareScreen(this, speech, listen, questionTimeoutMs = 30_000, lingerMs = 4_000, warn = { warnings += it })

    @Test
    fun aTapAnswersTheQuestionShownAndSpoken() = runTest {
        val screen = screen()
        val answer = async { screen.askYesNo("Shall I open the dialer for 1930?", Lang.EN) }
        runCurrent()
        assertEquals(ShareScreen.Question("Shall I open the dialer for 1930?", Lang.EN), screen.state.value.question)
        assertEquals(listOf("Shall I open the dialer for 1930?"), speech.spokenTexts)
        screen.tap(YesNo.YES)
        assertEquals(YesNo.YES, answer.await())
        assertNull(screen.state.value.question)
    }

    @Test
    fun noAnswerTimesOut() = runTest {
        val screen = screen()
        assertEquals(YesNo.TIMEOUT, screen.askYesNo("Shall I?", Lang.EN))
        assertEquals(30_000L, currentTime)
        assertNull(screen.state.value.question)
    }

    @Test
    fun aTapWithNoQuestionIsIgnored() = runTest {
        val screen = screen()
        screen.tap(YesNo.YES)
        assertEquals(YesNo.TIMEOUT, screen.askYesNo("Shall I?", Lang.EN))
    }

    @Test
    fun aSpokenAnswerCountsToo() = runTest {
        val screen = screen(listen = { lang -> if (lang == Lang.HI) YesNo.YES else null })
        assertEquals(YesNo.YES, screen.askYesNo("1930 pe call karoon?", Lang.HI))
    }

    @Test
    fun silenceKeepsListeningAndATapStillWins() = runTest {
        var listens = 0
        val screen = screen(listen = {
            listens++
            delay(7_000)
            null
        })
        val answer = async { screen.askYesNo("Shall I?", Lang.EN) }
        advanceTimeBy(15_000)
        runCurrent()
        screen.tap(YesNo.NO)
        assertEquals(YesNo.NO, answer.await())
        assertTrue(listens >= 2, "listened $listens times")
    }

    @Test
    fun aBrokenMicrophoneLeavesTheButtons() = runTest {
        val screen = screen(listen = { error("no microphone") })
        val answer = async { screen.askYesNo("Shall I?", Lang.EN) }
        runCurrent()
        screen.tap(YesNo.YES)
        assertEquals(YesNo.YES, answer.await())
        assertEquals(1, warnings.size)
    }

    @Test
    fun spokenSentencesAreShownWhileTheCheckRuns() = runTest {
        val screen = screen()
        val id = screen.start { screen.speechOutput.speak("This message looks like a fraud.", Lang.EN) }
        assertEquals(id, screen.state.value.checkId)
        assertTrue(screen.state.value.running)
        runCurrent()
        assertEquals(listOf("This message looks like a fraud."), screen.state.value.said)
        assertEquals(listOf("This message looks like a fraud."), speech.spokenTexts)
        advanceTimeBy(3_999)
        runCurrent()
        assertTrue(screen.state.value.running, "the text stays up a little, to be read")
        advanceTimeBy(1)
        runCurrent()
        assertFalse(screen.state.value.running)
        assertTrue(screen.state.value.said.isEmpty())
    }

    @Test
    fun leavingTheScreenAnswersNoAndSkipsLaterQuestions() = runTest {
        val screen = screen()
        val answers = mutableListOf<YesNo>()
        val id = screen.start {
            answers += screen.askYesNo("Shall I?", Lang.EN)
            answers += screen.askYesNo("Again?", Lang.EN)
        }
        runCurrent()
        screen.dismiss(id)
        runCurrent()
        assertEquals(listOf(YesNo.NO, YesNo.NO), answers)
        assertEquals(listOf("Shall I?"), speech.spokenTexts)
    }

    @Test
    fun aNewShareReplacesTheRunningCheck() = runTest {
        val screen = screen()
        val first = screen.start {
            screen.speechOutput.speak("first", Lang.EN)
            awaitCancellation()
        }
        runCurrent()
        var answer: YesNo? = null
        val second = screen.start {
            screen.speechOutput.speak("second", Lang.EN)
            answer = screen.askYesNo("Shall I?", Lang.EN)
        }
        runCurrent()
        assertNotEquals(first, second)
        assertEquals(second, screen.state.value.checkId)
        assertEquals(listOf("second"), screen.state.value.said)
        screen.dismiss(first) // the older share's screen closing leaves the new check alone
        screen.tap(YesNo.YES)
        runCurrent()
        assertEquals(YesNo.YES, answer)
        assertTrue(screen.state.value.running)
    }

    @Test
    fun aFailingCheckStillEnds() = runTest {
        val screen = screen()
        screen.start { error("boom") }
        runCurrent()
        assertFalse(screen.state.value.running)
        assertEquals(1, warnings.size)
    }
}
