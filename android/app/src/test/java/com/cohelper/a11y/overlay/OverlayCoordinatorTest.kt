package com.cohelper.a11y.overlay

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.YesNo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class) // runCurrent and test dispatchers: the main thread in virtual time
class OverlayCoordinatorTest {

    private val phrases = object : Phrases {
        override fun get(key: PhraseKey, lang: Lang, vararg args: String): String = "${key.name}:${lang.code}"
    }

    /** One connected service's windows: records every look it was asked to draw. */
    private class FakeHost(val service: String, val tap: (OverlayEvent) -> Unit) : OverlayHost {
        val looks = mutableListOf<OverlayLook>()
        var clears = 0
        var failNextRender = false

        val last: OverlayLook? get() = looks.lastOrNull()

        override fun render(look: OverlayLook) {
            if (failNextRender) {
                failNextRender = false
                throw IllegalStateException("window token gone")
            }
            looks += look
        }

        override fun clear() {
            clears++
        }
    }

    private val services = MutableStateFlow<String?>(null)
    private val suppressed = MutableStateFlow(false)
    private val hosts = mutableListOf<FakeHost>()
    private val errors = mutableListOf<RuntimeException>()

    /** The overlay with its "main thread" on the test scheduler: nothing renders until the test runs it. */
    private fun TestScope.overlay() =
        OverlayCoordinator(services, phrases, StandardTestDispatcher(testScheduler), suppressed, onError = { errors += it }) { service, tap ->
            FakeHost(service, tap).also { hosts += it }
        }

    private val listeningHi = OverlayLook.Mic("LISTENING:hi", OverlayColors.GREEN)

    @Test
    fun drawsNothingUntilTheServiceConnects() = runTest {
        val overlay = overlay()
        overlay.showMic(MicState.IDLE, Lang.HI)
        runCurrent()
        assertTrue(hosts.isEmpty())

        services.value = "service-1"
        runCurrent()
        assertEquals(listOf("service-1"), hosts.map { it.service })
        assertEquals(OverlayLook(mic = OverlayLook.Mic("TAP_TO_SPEAK:hi", OverlayColors.CHARCOAL)), hosts.single().last)
    }

    @Test
    fun setupHidesTheMicAndKeepsItHiddenAcrossServiceReconnects() = runTest {
        val overlay = overlay()
        services.value = "first"
        overlay.showMic(MicState.IDLE, Lang.HI)
        runCurrent()
        assertEquals(OverlayLook.Mic("TAP_TO_SPEAK:hi", OverlayColors.CHARCOAL), hosts[0].last?.mic)

        suppressed.value = true
        runCurrent()
        assertEquals(OverlayLook(), hosts[0].last)

        services.value = "second"
        overlay.showMic(MicState.IDLE, Lang.EN)
        runCurrent()
        assertEquals(OverlayLook(), hosts[1].last)

        suppressed.value = false
        runCurrent()
        assertEquals(OverlayLook.Mic("TAP_TO_SPEAK:en", OverlayColors.CHARCOAL), hosts[1].last?.mic)
    }

    @Test
    fun callsDrawOnlyOnTheMainDispatcherAndTheLatestStateWins() = runTest {
        services.value = "service"
        val overlay = overlay()
        runCurrent()
        val host = hosts.single()
        val drawn = host.looks.size

        val bounds = mutableListOf(100, 800, 980, 1000)
        overlay.showMic(MicState.LISTENING, Lang.HI)
        overlay.showBanner("Uber खुल रहा है")
        overlay.highlight(bounds)
        bounds[0] = 0 // the caller's list changing later must not move the highlight
        assertEquals(drawn, host.looks.size, "nothing is drawn off the main dispatcher")

        runCurrent()
        val expected = OverlayLook(mic = listeningHi, stopLabel = "STOP_LABEL:hi", banner = "Uber खुल रहा है", highlight = listOf(100, 800, 980, 1000))
        assertEquals(expected, host.last)
    }

    @Test
    fun repeatingACallDrawsNothingNew() = runTest {
        services.value = "service"
        val overlay = overlay()
        overlay.showMic(MicState.IDLE, Lang.HI)
        runCurrent()
        val host = hosts.single()
        val drawn = host.looks.size

        overlay.showMic(MicState.IDLE, Lang.HI)
        overlay.showBanner(null)
        overlay.highlight(null)
        overlay.hideChoices()
        runCurrent()
        assertEquals(drawn, host.looks.size)
    }

    @Test
    fun hideChoicesKeepsTheRestAndHideAllClearsEverything() = runTest {
        services.value = "service"
        val overlay = overlay()
        overlay.showMic(MicState.LISTENING, Lang.HI)
        overlay.showBanner("Uber खुल रहा है")
        overlay.highlight(listOf(100, 800, 980, 1000))
        overlay.showChoices("ठीक है?", listOf(YesNo.YES, YesNo.NO), Lang.HI)
        runCurrent()
        val host = hosts.single()
        assertEquals(2, host.last?.panel?.buttons?.size)

        overlay.hideChoices()
        runCurrent()
        assertEquals(null, host.last?.panel)
        assertEquals(listeningHi, host.last?.mic)

        overlay.hideAll()
        runCurrent()
        assertEquals(OverlayLook(), host.last)
        assertEquals(0, host.clears, "hiding is drawing nothing; only a disconnect drops the windows")
    }

    @Test
    fun disconnectRemovesTheWindowsAndReconnectRedrawsTheLatestState() = runTest {
        services.value = "first"
        val overlay = overlay()
        overlay.showMic(MicState.LISTENING, Lang.HI)
        runCurrent()

        services.value = null
        runCurrent()
        assertEquals(1, hosts.single().clears)

        overlay.showBanner("Uber खुल रहा है") // asked while the service is off
        runCurrent()
        assertEquals(1, hosts.size)

        services.value = "second"
        runCurrent()
        assertEquals(listOf("first", "second"), hosts.map { it.service })
        assertEquals(OverlayLook(mic = listeningHi, stopLabel = "STOP_LABEL:hi", banner = "Uber खुल रहा है"), hosts[1].last)
        assertEquals(0, hosts[1].clears)
    }

    @Test
    fun aNewServiceInstanceReplacesTheOldOnesWindows() = runTest {
        services.value = "old"
        val overlay = overlay()
        overlay.showMic(MicState.IDLE, Lang.EN)
        runCurrent()

        services.value = "new" // reconnected without a disconnect in between
        runCurrent()
        assertEquals(1, hosts[0].clears)
        assertEquals(OverlayLook.Mic("TAP_TO_SPEAK:en", OverlayColors.CHARCOAL), hosts[1].last?.mic)
    }

    @Test
    fun tapsArriveAsEventsInOrder() = runTest {
        services.value = "service"
        val overlay = overlay()
        runCurrent()
        val got = mutableListOf<OverlayEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { overlay.events.collect { got += it } }

        val tap = hosts.single().tap
        tap(OverlayEvent.MicPressed)
        tap(OverlayEvent.ChoiceTapped(YesNo.YES))
        tap(OverlayEvent.StopPressed)
        runCurrent()
        assertEquals(listOf(OverlayEvent.MicPressed, OverlayEvent.ChoiceTapped(YesNo.YES), OverlayEvent.StopPressed), got)
    }

    @Test
    fun tapsAreNotReplayedToLaterCollectors() = runTest {
        // CH-13 ends a recording on a mic press, so the press that started a listen must not reach it later.
        services.value = "service"
        val overlay = overlay()
        runCurrent()
        hosts.single().tap(OverlayEvent.MicPressed)

        val got = mutableListOf<OverlayEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { overlay.events.collect { got += it } }
        runCurrent()
        assertEquals(emptyList(), got)
    }

    @Test
    fun aFailingWindowIsReportedAndDoesNotStopLaterDrawing() = runTest {
        services.value = "service"
        val overlay = overlay()
        runCurrent()
        val host = hosts.single()

        host.failNextRender = true
        overlay.showBanner("first")
        runCurrent()
        assertEquals(listOf("window token gone"), errors.map { it.message })

        overlay.showBanner("second")
        runCurrent()
        assertEquals("second", host.last?.banner)
    }
}
