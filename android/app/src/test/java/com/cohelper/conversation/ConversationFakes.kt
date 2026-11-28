package com.cohelper.conversation

import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.Lang
import com.cohelper.core.model.SavedPlace
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.Role
import com.cohelper.core.ports.TaskRouter
import com.cohelper.fakes.FakeBackendClient
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeConfirmationUi
import com.cohelper.fakes.FakeIdSource
import com.cohelper.fakes.FakeOverlayUi
import com.cohelper.fakes.FakeSettingsStore
import com.cohelper.fakes.FakeSpeechInput
import com.cohelper.fakes.FakeSpeechOutput
import com.cohelper.fakes.RecordingEventLog
import kotlinx.coroutines.CoroutineScope

/**
 * Every fake a [ConversationController] needs, wired the same way for the conversation tests and the
 * home screen tests. The parent is the placeholder "Asha", home language Hindi, with one saved place.
 */
internal class ConversationFakes(homeLanguage: Lang = Lang.HI) {
    val speechIn = FakeSpeechInput()
    val speechOut = FakeSpeechOutput()
    val confirm = FakeConfirmationUi()
    val backend = FakeBackendClient()
    val settings = FakeSettingsStore(
        AppSettings(role = Role.PARENT, parentName = "Asha", homeLanguage = homeLanguage, savedPlaces = listOf(TEMPLE)),
    )
    val log = RecordingEventLog()
    val clock = FakeClock()
    val ids = FakeIdSource()
    val overlay = FakeOverlayUi()
    var serviceReady = true
    val installedApps = listOf("com.ubercab", "com.google.android.apps.maps")

    /** One call of the language decider, as the controller made it. */
    data class Decision(val heard: Heard, val locked: Lang?, val home: Lang)

    val decisions = mutableListOf<Decision>()

    fun controller(
        scope: CoroutineScope,
        router: TaskRouter = MapTaskRouter(emptyMap(), null),
        confirmUi: ConfirmationUi = confirm,
        decide: (Heard, Lang?, Lang) -> Lang = ::likeLanguagePolicy,
    ) = ConversationController(
        scope = scope,
        speechIn = speechIn,
        speechOut = speechOut,
        confirm = confirmUi,
        backend = backend,
        settings = settings,
        log = log,
        events = EventFactory(clock, ids),
        phrases = KeyPhrases,
        router = router,
        overlay = overlay,
        serviceReady = { serviceReady },
        installedApps = { installedApps },
        decideLanguage = { heard, locked, home ->
            decisions += Decision(heard, locked, home)
            decide(heard, locked, home)
        },
        clock = clock,
        ids = ids,
    )

    companion object {
        val TEMPLE = SavedPlace("Hanuman Mandir", "Hanuman Mandir, CP", 28.6315, 77.2167)
    }
}

/** The first rules of CH-14's LanguagePolicy: the locked language wins, then the detected one, then home. */
internal fun likeLanguagePolicy(heard: Heard, locked: Lang?, home: Lang): Lang = locked ?: heard.language ?: home

/** Phrases that read back their own key and language, such as "TRY_AGAIN[hi]", so tests never depend on wording. */
internal object KeyPhrases : Phrases {
    override fun get(key: PhraseKey, lang: Lang, vararg args: String): String = "${key.name}[${lang.code}]"
}
