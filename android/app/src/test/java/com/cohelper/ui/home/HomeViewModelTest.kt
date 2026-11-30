package com.cohelper.ui.home

import com.cohelper.conversation.ConvState
import com.cohelper.conversation.ConversationFakes
import com.cohelper.conversation.KeyPhrases
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.UnderstandResponse
import com.cohelper.core.ports.Heard
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class) // advanceUntilIdle, advanceTimeBy: virtual time
class HomeViewModelTest {

    private val f = ConversationFakes()

    private fun smalltalk(say: String, lang: Lang) =
        Result.success(UnderstandResponse(Intent.SMALLTALK, JsonObject(emptyMap()), lang, say, false, null))

    @Test
    fun micLabelAndStopButtonFollowTheConversation() {
        fun ui(state: ConvState) = homeUiState(state, lastSaid = "", lang = Lang.HI, phrases = KeyPhrases)
        assertEquals("TAP_TO_SPEAK[hi]", ui(ConvState.Idle).micLabel)
        assertEquals("LISTENING[hi]", ui(ConvState.Listening).micLabel)
        assertEquals("LISTENING[hi]", ui(ConvState.Clarifying("आपको कहाँ जाना है?")).micLabel)
        assertEquals("LISTENING[hi]", ui(ConvState.ReadBack("हनुमान मंदिर के लिए ऑटो बुलाऊँ?")).micLabel)
        assertEquals("THINKING[hi]", ui(ConvState.Understanding).micLabel)
        assertEquals("THINKING[hi]", ui(ConvState.Executing(Intent.RIDE)).micLabel)
        assertFalse(ui(ConvState.Idle).busy)
        assertTrue(ui(ConvState.Listening).busy)
        assertTrue(ui(ConvState.Executing(Intent.RIDE)).busy)
    }

    @Test
    fun sendSubmitsTrimmedTextAndClearsTheBox() = runTest {
        f.backend.understandReplies += smalltalk("ठीक है।", Lang.HI)
        val vm = HomeViewModel(f.controller(this), f.settings, KeyPhrases, onScreenVisible = {})
        vm.onDraftChange("   ")
        vm.onSend()
        vm.onDraftChange("  mujhe dawai yaad dilao  ")
        vm.onSend(); advanceUntilIdle()
        assertEquals("mujhe dawai yaad dilao", f.backend.understandRequests.single().transcript)
        assertEquals("", vm.draft)
    }

    @Test
    fun sendWhileBusyKeepsTheText() = runTest {
        f.speechIn.listenDelayMs = 10_000
        val vm = HomeViewModel(f.controller(this), f.settings, KeyPhrases, onScreenVisible = {})
        vm.onMicTap(); advanceTimeBy(1_000)
        vm.onDraftChange("mandir jana hai")
        vm.onSend(); advanceTimeBy(1_000)
        assertEquals("mandir jana hai", vm.draft)
        assertTrue(f.backend.requests.isEmpty())
    }

    @Test
    fun screenShowsWhatWasSaidInTheHomeLanguage() = runTest {
        val english = ConversationFakes(homeLanguage = Lang.EN)
        english.speechIn.queue(Heard("how are you", Lang.EN, 0.9f))
        english.backend.understandReplies += smalltalk("I am well, thank you.", Lang.EN)
        val vm = HomeViewModel(english.controller(this), english.settings, KeyPhrases, onScreenVisible = {})
        vm.onMicTap(); advanceUntilIdle()
        val ui = vm.ui.first()
        assertEquals("I am well, thank you.", ui.lastSaid)
        assertEquals("TAP_TO_SPEAK[en]", ui.micLabel)
        assertEquals("TYPE_OR_FLOW_HINT[en]", ui.typeHint)
        assertEquals("ELDERLINE_LABEL[en]", ui.helpLabel)
    }
}
