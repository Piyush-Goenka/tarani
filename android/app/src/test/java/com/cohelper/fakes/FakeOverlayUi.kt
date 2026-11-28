package com.cohelper.fakes

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.YesNo
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first

/**
 * Records every overlay call, and keeps the current state ([banner], [highlight], [choices], [micState])
 * so a test can assert that a flow cleaned up after itself. Taps are simulated with [emitWhenCollected].
 */
class FakeOverlayUi : OverlayUi {
    data class Choices(val prompt: String, val choices: List<YesNo>, val lang: Lang)

    private val flow = MutableSharedFlow<OverlayEvent>(extraBufferCapacity = 8)
    override val events: SharedFlow<OverlayEvent> = flow.asSharedFlow()

    val micStates = mutableListOf<Pair<MicState, Lang>>()
    val banners = mutableListOf<String?>()
    val highlights = mutableListOf<List<Int>?>()
    val choicesShown = mutableListOf<Choices>()
    var hideChoicesCalls = 0
    var hideAllCalls = 0

    var micState: MicState = MicState.HIDDEN
        private set
    var banner: String? = null
        private set
    var highlight: List<Int>? = null
        private set
    var choices: Choices? = null
        private set

    /** How many collectors [events] has right now. */
    val subscribers: StateFlow<Int> get() = flow.subscriptionCount

    override fun showMic(state: MicState, lang: Lang) {
        micStates += state to lang
        micState = state
    }

    override fun showBanner(text: String?) {
        banners += text
        banner = text
    }

    override fun highlight(bounds: List<Int>?) {
        highlights += bounds
        highlight = bounds
    }

    override fun showChoices(prompt: String, choices: List<YesNo>, lang: Lang) {
        val shown = Choices(prompt, choices, lang)
        choicesShown += shown
        this.choices = shown
    }

    override fun hideChoices() {
        hideChoicesCalls++
        choices = null
    }

    override fun hideAll() {
        hideAllCalls++
        micState = MicState.HIDDEN
        banner = null
        highlight = null
        choices = null
    }

    /**
     * Simulates a tap: waits until something collects [events], then emits. Launch it next to the code
     * under test: `launch { overlay.emitWhenCollected(OverlayEvent.ChoiceTapped(YesNo.YES)) }`.
     */
    suspend fun emitWhenCollected(event: OverlayEvent) {
        flow.subscriptionCount.first { it > 0 }
        flow.emit(event)
    }

    /** Emits now; dropped when nothing is collecting. */
    fun tryEmit(event: OverlayEvent): Boolean = flow.tryEmit(event)
}
