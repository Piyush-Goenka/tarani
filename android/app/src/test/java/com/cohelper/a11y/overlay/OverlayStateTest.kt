package com.cohelper.a11y.overlay

import com.cohelper.a11y.overlay.OverlayLook.Button
import com.cohelper.a11y.overlay.OverlayLook.Mic
import com.cohelper.a11y.overlay.OverlayLook.Panel
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.YesNo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OverlayStateTest {

    /** Echoes the key and language, so each test sees exactly which phrase was looked up in which language. */
    private val phrases = object : Phrases {
        override fun get(key: PhraseKey, lang: Lang, vararg args: String): String = "${key.name}:${lang.code}"
    }

    private fun look(state: OverlayState) = state.look(phrases)

    @Test
    fun nothingIsDrawnByDefault() {
        assertEquals(OverlayLook(), look(OverlayState()))
    }

    @Test
    fun micLabelAndColourFollowTheState() {
        assertEquals(Mic("TAP_TO_SPEAK:hi", OverlayColors.CHARCOAL), look(OverlayState(mic = MicState.IDLE, micLang = Lang.HI)).mic)
        assertEquals(Mic("LISTENING:hi", OverlayColors.GREEN), look(OverlayState(mic = MicState.LISTENING, micLang = Lang.HI)).mic)
        assertEquals(Mic("THINKING:en", OverlayColors.SLATE), look(OverlayState(mic = MicState.THINKING, micLang = Lang.EN)).mic)
        assertNull(look(OverlayState(mic = MicState.HIDDEN, micLang = Lang.HI)).mic)
    }

    @Test
    fun speakingLooksBusyLikeThinking() {
        // There is no SPEAKING phrase, and "Tap to speak" or "Listening" would invite the parent to talk over it.
        assertEquals(Mic("THINKING:hi", OverlayColors.SLATE), look(OverlayState(mic = MicState.SPEAKING, micLang = Lang.HI)).mic)
    }

    @Test
    fun stopShowsOnlyWhileBusyInTheMicsLanguage() {
        val shown = MicState.entries.filter { look(OverlayState(mic = it, micLang = Lang.HI)).stopLabel != null }
        assertEquals(listOf(MicState.LISTENING, MicState.THINKING, MicState.SPEAKING), shown)
        assertEquals("STOP_LABEL:hi", look(OverlayState(mic = MicState.LISTENING, micLang = Lang.HI)).stopLabel)
    }

    @Test
    fun blankBannerIsHidden() {
        assertNull(look(OverlayState(banner = "  ")).banner)
        assertEquals("Uber खुल रहा है", look(OverlayState(banner = "Uber खुल रहा है")).banner)
    }

    @Test
    fun highlightPassesOnlyWellFormedBounds() {
        assertEquals(listOf(100, 800, 980, 1000), look(OverlayState(highlight = listOf(100, 800, 980, 1000))).highlight)
        assertNull(look(OverlayState(highlight = listOf(100, 800, 980))).highlight)
    }

    @Test
    fun eachChoiceGetsALabelledButtonInTheChoicesLanguage() {
        val state = OverlayState(
            mic = MicState.THINKING,
            micLang = Lang.EN,
            choices = OverlayState.Choices("  हनुमान मंदिर के लिए ऑटो बुलाऊँ?  ", listOf(YesNo.YES, YesNo.NO, YesNo.MISHEARD), Lang.HI),
        )
        val expected = Panel(
            prompt = "हनुमान मंदिर के लिए ऑटो बुलाऊँ?",
            buttons = listOf(
                Button(YesNo.YES, "YES_LABEL:hi", OverlayColors.GREEN),
                Button(YesNo.NO, "NO_LABEL:hi", OverlayColors.CHARCOAL),
                Button(YesNo.MISHEARD, "MISHEARD_LABEL:hi", OverlayColors.SLATE),
            ),
        )
        assertEquals(expected, look(state).panel)
        assertEquals("STOP_LABEL:en", look(state).stopLabel, "the stop pill keeps the mic's language")
    }

    @Test
    fun stopChoiceIsRedTimeoutIsNoButtonAndRepeatsCollapse() {
        val state = OverlayState(choices = OverlayState.Choices("?", listOf(YesNo.STOP, YesNo.TIMEOUT, YesNo.YES, YesNo.YES), Lang.EN))
        assertEquals(
            listOf(Button(YesNo.STOP, "STOP_LABEL:en", OverlayColors.RED), Button(YesNo.YES, "YES_LABEL:en", OverlayColors.GREEN)),
            look(state).panel?.buttons,
        )
    }
}
