package com.cohelper.a11y.overlay

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.YesNo

/** What callers last asked the overlay to show. Every OverlayUi call folds into one of these. */
internal data class OverlayState(
    val mic: MicState = MicState.HIDDEN,
    val micLang: Lang = Lang.EN,
    val banner: String? = null,
    val highlight: List<Int>? = null,
    val choices: Choices? = null,
) {
    data class Choices(val prompt: String, val options: List<YesNo>, val lang: Lang)

    /**
     * What to draw, with every label in its language:
     * - The mic reads TAP_TO_SPEAK, LISTENING or THINKING, in a colour per state. SPEAKING has no phrase of its
     *   own and looks like THINKING, because "Tap to speak" or "Listening" would invite the parent to talk.
     * - The stop pill (STOP_LABEL, in the mic's language) shows whenever the mic is neither IDLE nor HIDDEN.
     * - A blank banner is no banner. A highlight needs four numbers.
     * - Choices get one button each, in the choices' language. TIMEOUT has no button, and repeats collapse.
     */
    fun look(phrases: Phrases): OverlayLook {
        val busy = mic != MicState.HIDDEN && mic != MicState.IDLE
        return OverlayLook(
            mic = micLook(mic)?.let { (key, color) -> OverlayLook.Mic(phrases.get(key, micLang), color) },
            stopLabel = if (busy) phrases.get(PhraseKey.STOP_LABEL, micLang) else null,
            banner = banner?.trim()?.ifEmpty { null },
            highlight = highlight?.takeIf { it.size == 4 },
            panel = choices?.let { asked ->
                OverlayLook.Panel(
                    prompt = asked.prompt.trim(),
                    buttons = asked.options.distinct().mapNotNull { choice ->
                        buttonLook(choice)?.let { (key, color) -> OverlayLook.Button(choice, phrases.get(key, asked.lang), color) }
                    },
                )
            },
        )
    }

    private companion object {
        fun micLook(state: MicState): Pair<PhraseKey, Int>? = when (state) {
            MicState.HIDDEN -> null
            MicState.IDLE -> PhraseKey.TAP_TO_SPEAK to OverlayColors.CHARCOAL
            MicState.LISTENING -> PhraseKey.LISTENING to OverlayColors.GREEN
            MicState.THINKING, MicState.SPEAKING -> PhraseKey.THINKING to OverlayColors.SLATE
        }

        fun buttonLook(choice: YesNo): Pair<PhraseKey, Int>? = when (choice) {
            YesNo.YES -> PhraseKey.YES_LABEL to OverlayColors.GREEN
            YesNo.NO -> PhraseKey.NO_LABEL to OverlayColors.CHARCOAL
            YesNo.MISHEARD -> PhraseKey.MISHEARD_LABEL to OverlayColors.SLATE
            YesNo.STOP -> PhraseKey.STOP_LABEL to OverlayColors.RED
            YesNo.TIMEOUT -> null
        }
    }
}

/** What the overlay draws for one [OverlayState]. A null part is not drawn. */
internal data class OverlayLook(
    val mic: Mic? = null,
    val stopLabel: String? = null,
    val banner: String? = null,
    val highlight: List<Int>? = null,
    val panel: Panel? = null,
) {
    data class Mic(val label: String, val color: Int)
    data class Panel(val prompt: String, val buttons: List<Button>)
    data class Button(val choice: YesNo, val label: String, val color: Int)
}

/**
 * The overlay's colours as ARGB, from the app theme (ui/theme/Color.kt) plus the highlight yellow. White text
 * on each of CHARCOAL, GREEN, SLATE, RED and INK stays above 7:1.
 */
internal object OverlayColors {
    const val CHARCOAL = 0xFF3F3B34.toInt()
    const val GREEN = 0xFF1B5E20.toInt()
    const val SLATE = 0xFF3A3F47.toInt()
    const val RED = 0xFFB00020.toInt()
    const val INK = 0xFF111111.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val YELLOW = 0xFFFFD23F.toInt()
}
