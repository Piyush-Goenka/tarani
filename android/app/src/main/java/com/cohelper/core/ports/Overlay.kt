package com.cohelper.core.ports

import com.cohelper.core.model.Lang
import kotlinx.coroutines.flow.SharedFlow

enum class MicState { HIDDEN, IDLE, LISTENING, THINKING, SPEAKING }

/** A parsed answer to a yes/no question. MISHEARD means the parent said "galat suna" or tapped it. */
enum class YesNo { YES, NO, MISHEARD, STOP, TIMEOUT }

sealed interface OverlayEvent {
    data object MicPressed : OverlayEvent
    data object StopPressed : OverlayEvent
    data class ChoiceTapped(val choice: YesNo) : OverlayEvent
}

/** Co-helper drawn over any app: mic, stop, banner, highlight and choices (CH-12). */
interface OverlayUi {
    val events: SharedFlow<OverlayEvent>
    fun showMic(state: MicState, lang: Lang)
    /** null hides the banner. */
    fun showBanner(text: String?)
    /** [left, top, right, bottom], or null to clear the highlight. */
    fun highlight(bounds: List<Int>?)
    fun showChoices(prompt: String, choices: List<YesNo>, lang: Lang)
    fun hideChoices()
    fun hideAll()
}
