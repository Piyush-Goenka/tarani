package com.cohelper.a11y.overlay

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.YesNo
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long the demo keeps the overlay up. */
internal const val DEMO_SHOW_MS = 10_000L

private const val DEMO_BANNER = "Uber खुल रहा है"
private const val DEMO_PROMPT = "डेमो: हनुमान मंदिर के लिए ऑटो बुलाऊँ?"
private val DEMO_BOUNDS = listOf(100, 800, 980, 1000)
private val DEMO_CHOICES = listOf(YesNo.YES, YesNo.NO, YesNo.MISHEARD)

/**
 * The debug action "Overlay demo" (CH-12 step 4): the overlay as it looks mid-task, in Hindi, held for
 * [showMs] so a tester can open Uber under it and try it. The mic shows LISTENING (so the stop pill shows
 * too), the banner reads "Uber खुल रहा है", [100, 800, 980, 1000] is highlighted and Yes / No / Misheard are
 * offered. Afterwards, or when the debug screen cancels it, the overlay goes back to a ready mic in [home].
 * Returns every tap the overlay reported meanwhile.
 *
 * Mic and stop presses also reach ConversationController as usual, so a mic press starts listening.
 */
internal suspend fun overlayDemo(overlay: OverlayUi, home: Lang, showMs: Long = DEMO_SHOW_MS): String {
    val taps = mutableListOf<OverlayEvent>()
    coroutineScope {
        // Listen before anything shows, so even the quickest tap is reported.
        val listening = launch(start = CoroutineStart.UNDISPATCHED) { overlay.events.collect { taps += it } }
        try {
            overlay.showMic(MicState.LISTENING, Lang.HI)
            overlay.showBanner(DEMO_BANNER)
            overlay.highlight(DEMO_BOUNDS)
            overlay.showChoices(DEMO_PROMPT, DEMO_CHOICES, Lang.HI)
            delay(showMs)
        } finally {
            listening.cancel()
            overlay.hideChoices()
            overlay.highlight(null)
            overlay.showBanner(null)
            overlay.showMic(MicState.IDLE, home)
        }
    }
    return buildString {
        appendLine("Overlay demo: shown for ${showMs / 1000} s, then back to a ready mic.")
        if (taps.isEmpty()) {
            append("Taps reported: none. Run it again and tap a choice and the stop button while it shows.")
        } else {
            appendLine("Taps reported (${taps.size}):")
            append(taps.joinToString("\n") { "- ${describe(it)}" })
        }
    }
}

private fun describe(event: OverlayEvent): String = when (event) {
    OverlayEvent.MicPressed -> "MicPressed"
    OverlayEvent.StopPressed -> "StopPressed"
    is OverlayEvent.ChoiceTapped -> "ChoiceTapped(${event.choice})"
}
