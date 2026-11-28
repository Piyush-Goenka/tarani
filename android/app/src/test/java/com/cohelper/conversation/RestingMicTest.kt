package com.cohelper.conversation

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.Role
import com.cohelper.fakes.FakeOverlayUi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CH-50: the overlay mic rests at IDLE in the home language while the service is connected on the parent's phone. */
@OptIn(ExperimentalCoroutinesApi::class) // runCurrent
class RestingMicTest {

    private val overlay = FakeOverlayUi()
    private val connected = MutableStateFlow(false)
    private val settings = MutableStateFlow(AppSettings(role = Role.PARENT, homeLanguage = Lang.HI))
    private var idle = true

    private fun TestScope.start() {
        backgroundScope.launch { showMicAtRest(connected, settings, overlay) { idle } }
        runCurrent()
    }

    private fun TestScope.set(on: Boolean) {
        connected.value = on
        runCurrent()
    }

    @Test
    fun theMicRestsAtIdleInTheHomeLanguageOnceTheServiceConnects() = runTest {
        start()
        assertTrue(overlay.micStates.isEmpty()) // service off: the overlay draws nothing anyway
        set(true)
        assertEquals(listOf(MicState.IDLE to Lang.HI), overlay.micStates)
    }

    @Test
    fun aReconnectShowsItAgainAndADisconnectTouchesNothing() = runTest {
        start()
        set(true)
        set(false)
        assertEquals(1, overlay.micStates.size)
        set(true)
        assertEquals(listOf(MicState.IDLE to Lang.HI, MicState.IDLE to Lang.HI), overlay.micStates)
    }

    @Test
    fun aFamilyPhoneNeverShowsTheMic() = runTest {
        settings.value = AppSettings(role = Role.FAMILY)
        start()
        set(true)
        assertTrue(overlay.micStates.none { it.first == MicState.IDLE }, overlay.micStates.toString())
        assertEquals(MicState.HIDDEN, overlay.micState)
    }

    @Test
    fun theMicAppearsWhenSetupPicksTheParentRole() = runTest {
        settings.value = AppSettings(role = Role.UNSET, homeLanguage = Lang.MR)
        start()
        set(true)
        assertEquals(MicState.HIDDEN, overlay.micState)
        settings.value = settings.value.copy(role = Role.PARENT)
        runCurrent()
        assertEquals(MicState.IDLE to Lang.MR, overlay.micStates.last())
    }

    @Test
    fun aNewHomeLanguageRelabelsItAndOtherSettingsDoNot() = runTest {
        start()
        set(true)
        settings.value = settings.value.copy(homeLanguage = Lang.TA)
        runCurrent()
        settings.value = settings.value.copy(spendingCapInr = 1000, rehearsalMode = false)
        runCurrent()
        assertEquals(listOf(MicState.IDLE to Lang.HI, MicState.IDLE to Lang.TA), overlay.micStates)
    }

    @Test
    fun aConversationKeepsItsOwnMic() = runTest {
        idle = false
        start()
        set(true)
        assertTrue(overlay.micStates.isEmpty()) // the controller shows IDLE itself when the conversation ends
    }
}
