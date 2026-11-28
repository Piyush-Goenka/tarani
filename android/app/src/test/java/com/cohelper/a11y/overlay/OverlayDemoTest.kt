package com.cohelper.a11y.overlay

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.YesNo
import com.cohelper.fakes.FakeOverlayUi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class) // currentTime, advanceTimeBy, runCurrent: virtual time
class OverlayDemoTest {

    private val overlay = FakeOverlayUi()

    private fun reported(text: String) = text.lines().filter { it.startsWith("- ") }

    @Test
    fun showsTheHindiOverlayForTenSecondsAndReportsTheTaps() = runTest {
        val result = async { overlayDemo(overlay, home = Lang.EN) }
        runCurrent()
        assertEquals(listOf(MicState.LISTENING to Lang.HI), overlay.micStates)
        assertEquals("Uber खुल रहा है", overlay.banner)
        assertEquals(listOf(100, 800, 980, 1000), overlay.highlight)
        assertEquals(listOf(YesNo.YES, YesNo.NO, YesNo.MISHEARD), overlay.choices?.choices)
        assertEquals(Lang.HI, overlay.choices?.lang)

        launch {
            delay(3_000)
            overlay.emitWhenCollected(OverlayEvent.ChoiceTapped(YesNo.YES))
            delay(3_000)
            overlay.emitWhenCollected(OverlayEvent.StopPressed)
        }
        advanceTimeBy(9_999)
        assertFalse(result.isCompleted, "still showing just before 10 s")

        val text = result.await()
        assertEquals(10_000, currentTime)
        assertEquals(listOf("- ChoiceTapped(YES)", "- StopPressed"), reported(text))
    }

    @Test
    fun putsTheOverlayBackToAReadyMicInTheHomeLanguage() = runTest {
        overlayDemo(overlay, home = Lang.EN)
        assertNull(overlay.choices)
        assertNull(overlay.banner)
        assertNull(overlay.highlight)
        assertEquals(MicState.IDLE to Lang.EN, overlay.micStates.last())
    }

    @Test
    fun saysSoWhenNothingWasTapped() = runTest {
        val text = overlayDemo(overlay, home = Lang.HI)
        assertEquals(emptyList(), reported(text))
        assertTrue("none" in text, text)
    }

    @Test
    fun cleansUpWhenTheDebugScreenCancelsIt() = runTest {
        val demo = launch { overlayDemo(overlay, home = Lang.HI) }
        advanceTimeBy(2_000)
        demo.cancel()
        runCurrent()
        assertNull(overlay.choices)
        assertNull(overlay.banner)
        assertNull(overlay.highlight)
        assertEquals(MicState.IDLE to Lang.HI, overlay.micStates.last())
    }
}
