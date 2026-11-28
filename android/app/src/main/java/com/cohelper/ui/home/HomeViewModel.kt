package com.cohelper.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.cohelper.conversation.ConvState
import com.cohelper.conversation.ConversationController
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** How the big mic looks: ready for a tap, listening (also while a question waits for its answer), or thinking. */
enum class MicLook { READY, LISTENING, THINKING }

/** Everything the home screen shows, already in the home language, so [HomeScreen] is a plain function of it. */
data class HomeUiState(
    val micLabel: String,
    val micLook: MicLook,
    /** What Co-helper said or asked last: every prompt is shown as well as spoken. */
    val lastSaid: String,
    /** A conversation is running, so the stop button shows. */
    val busy: Boolean,
    val stopLabel: String,
    val typeHint: String,
    val sendLabel: String,
    val logLabel: String,
    val helpLabel: String,
)

/** The home screen for one moment of the conversation. */
fun homeUiState(conversation: ConvState, lastSaid: String, lang: Lang, phrases: Phrases): HomeUiState {
    val look = when (conversation) {
        ConvState.Idle -> MicLook.READY
        ConvState.Listening, is ConvState.Clarifying, is ConvState.ReadBack -> MicLook.LISTENING
        ConvState.Understanding, is ConvState.Executing -> MicLook.THINKING
    }
    val micKey = when (look) {
        MicLook.READY -> PhraseKey.TAP_TO_SPEAK
        MicLook.LISTENING -> PhraseKey.LISTENING
        MicLook.THINKING -> PhraseKey.THINKING
    }
    return HomeUiState(
        micLabel = phrases.get(micKey, lang),
        micLook = look,
        lastSaid = lastSaid,
        busy = conversation != ConvState.Idle,
        stopLabel = phrases.get(PhraseKey.STOP_LABEL, lang),
        typeHint = phrases.get(PhraseKey.TYPE_OR_FLOW_HINT, lang),
        sendLabel = sendLabel(lang),
        logLabel = phrases.get(PhraseKey.TODAY_LOG_LABEL, lang),
        helpLabel = phrases.get(PhraseKey.ELDERLINE_LABEL, lang),
    )
}

/**
 * The send button's label. PhraseKey has no send phrase yet, so it lives here, in Hindi and English like the
 * phrase table today; other languages show English until CH-53 adds a SEND_LABEL key to the table.
 */
internal fun sendLabel(lang: Lang): String = when (lang) {
    Lang.HI -> "भेजिए"
    else -> "Send"
}

/**
 * The parent's home screen: the conversation's state and the text box. [onScreenVisible] runs every time the
 * screen becomes visible; CH-50 points it at VoiceSessionService.start, so this card does not depend on CH-13.
 */
class HomeViewModel(
    private val controller: ConversationController,
    private val settings: SettingsStore,
    private val phrases: Phrases,
    private val onScreenVisible: () -> Unit,
) : ViewModel() {

    val ui: Flow<HomeUiState> = combine(controller.state, controller.lastSaid, settings.settings) { state, said, app ->
        homeUiState(state, said, app.homeLanguage, phrases)
    }

    /** [ui] right now, for the first frame. */
    fun currentUi(): HomeUiState =
        homeUiState(controller.state.value, controller.lastSaid.value, settings.settings.value.homeLanguage, phrases)

    /** The text box: typed text or Wispr Flow dictation. Compose state, so the cursor never lags the keyboard. */
    var draft by mutableStateOf("")
        private set

    fun onVisible() = onScreenVisible()

    fun onDraftChange(text: String) {
        draft = text
    }

    fun onMicTap() = controller.onMicPressed()

    fun onStopTap() = controller.onStop()

    /** Sends the text down the same path as speech. While a conversation runs it stays in the box, so nothing typed is lost. */
    fun onSend() {
        val text = draft.trim()
        if (text.isEmpty() || controller.state.value != ConvState.Idle) return
        controller.onTextSubmitted(text)
        draft = ""
    }
}
