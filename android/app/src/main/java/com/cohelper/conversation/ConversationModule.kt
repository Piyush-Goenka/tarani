package com.cohelper.conversation

import com.cohelper.AppGraph
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.Role
import com.cohelper.core.ports.TaskRouter
import com.cohelper.ui.home.homeUiState
import com.cohelper.voice.session.VoiceSessionService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The conversation lane (CH-15): the controller, its router and the voice yes/no.
 *
 * CH-50 wiring: [onHomeVisible] starts the microphone session, the overlay mic rests at IDLE while the
 * accessibility service is connected on the parent's phone, and the overlay's mic and stop buttons drive the
 * controller over any app. RulesModule's consent gate asks through [confirmationUi] as well.
 */
class ConversationModule(private val graph: AppGraph) {

    /**
     * Intent to executor: every flow that has one (FlowsModule.executors), the reminder answer
     * (RemindersModule.ackExecutor), and the agent loop for rides when selected or when an app task has no flow.
     */
    val router: TaskRouter by lazy {
        val reminder = graph.reminders.ackExecutor?.let { Intent.REMINDER_ACK to it }
        val agent = graph.agent.agentLoop
        SwitchingTaskRouter(
            settings = graph.settings,
            defaultRouter = MapTaskRouter(executors = graph.flows.executors + listOfNotNull(reminder), fallback = agent),
            agent = agent,
        )
    }

    /** Yes or no by voice and overlay buttons, for the read-back here and for RulesModule's ConsentGate. */
    val confirmationUi: ConfirmationUi by lazy {
        VoiceConfirmationUi(
            overlay = graph.a11y.overlay,
            speechIn = graph.voiceCapture.speechInput,
            speechOut = graph.voiceOutput.speechOutput,
            parse = graph.voiceOutput.yesNoParser,
        )
    }

    private val controllerBuilt = lazy {
        ConversationController(
            scope = graph.appScope,
            speechIn = graph.voiceCapture.speechInput,
            speechOut = graph.voiceOutput.speechOutput,
            confirm = confirmationUi,
            backend = graph.net.backend,
            settings = graph.settings,
            log = graph.log.eventLog,
            events = graph.events,
            phrases = graph.phrases,
            router = router,
            overlay = graph.a11y.overlay,
            serviceReady = graph.a11y.serviceReady,
            installedApps = graph.installedApps,
            decideLanguage = graph.voiceOutput.languageDecider,
            clock = graph.clock,
            ids = graph.ids,
        )
    }

    val controller: ConversationController by controllerBuilt

    /**
     * Runs each time the parent's home screen becomes visible: starts (or refreshes) the microphone session, so
     * the overlay mic can record while Uber or another app is in front (plan > Decisions 6). Android allows the
     * start only while Co-helper is in front, which it is here.
     */
    val onHomeVisible: () -> Unit = { VoiceSessionService.start(graph.context) }

    val debugActions: List<DebugAction> = listOf(
        DebugAction("Home preview") { homePreview() },
        DebugAction("Typed request: auto to Hanuman Mandir (Hindi)") {
            controller.onTextSubmitted(SAMPLE_REQUEST)
            "Sent \"$SAMPLE_REQUEST\" as typed text. Listen for the read-back; \"Home preview\" shows where it got to."
        },
        DebugAction("Stop the conversation") {
            controller.onStop()
            "Stop sent. State now: ${controller.state.value}"
        },
    )

    init {
        // The overlay's mic and stop buttons (CH-12) drive the controller over any app. A mic press during a
        // conversation is ignored here; CH-13's recorder takes it as "done speaking".
        graph.appScope.launch {
            graph.a11y.overlay.events.collect { event ->
                when (event) {
                    OverlayEvent.MicPressed -> controller.onMicPressed()
                    OverlayEvent.StopPressed -> controller.onStop()
                    is OverlayEvent.ChoiceTapped -> Unit // VoiceConfirmationUi reads these
                }
            }
        }
        // The overlay mic at rest (CH-12 asks the app to show it): IDLE in the home language once the service
        // connects on the parent's phone. Read after the settings load, so the stored role and language count.
        graph.appScope.launch {
            graph.awaitSettingsLoaded()
            showMicAtRest(
                connected = graph.a11y.serviceConnected,
                settings = graph.settings.settings,
                overlay = graph.a11y.overlay,
                conversationIdle = { !controllerBuilt.isInitialized() || controller.state.value == ConvState.Idle },
            )
        }
    }

    /** What the home screen shows right now, as text: the state, its labels in the home language, the last sentence. */
    private fun homePreview(): String {
        val state = controller.state.value
        val lang = graph.settings.settings.value.homeLanguage
        val ui = homeUiState(state, controller.lastSaid.value, lang, graph.phrases)
        val routed = Intent.entries.filter { router.executorFor(it) != null }.joinToString { it.code }
        return buildString {
            appendLine("state: $state, home language: ${lang.code}")
            appendLine("mic: ${ui.micLabel}")
            appendLine("stop button: ${if (ui.busy) ui.stopLabel else "hidden"}")
            appendLine("last said: ${ui.lastSaid.ifBlank { "(nothing yet)" }}")
            appendLine("text box: ${ui.typeHint} [${ui.sendLabel}]")
            appendLine("buttons: ${ui.logLabel} | ${ui.helpLabel}")
            append("executors for: ${routed.ifEmpty { "none yet" }}")
        }
    }

    private companion object {
        const val SAMPLE_REQUEST = "हनुमान मंदिर के लिए ऑटो बुला दो"
    }
}

/**
 * Keeps the overlay mic at rest, until [connected] completes (never, in the app):
 * - When the accessibility service connects on the parent's phone, the mic shows IDLE in the home language,
 *   and again when the home language changes. On any other role it is HIDDEN: a family phone never shows it.
 * - While the service is off nothing is called: the overlay draws nothing then, and when the service connects
 *   again it redraws its last state, which this sets to IDLE once more.
 * - During a conversation ([conversationIdle] false) the mic is left alone: the controller shows IDLE itself
 *   when the conversation ends.
 */
internal suspend fun showMicAtRest(
    connected: Flow<Boolean>,
    settings: Flow<AppSettings>,
    overlay: OverlayUi,
    conversationIdle: () -> Boolean,
) {
    combine(connected, settings) { on, app -> if (on) RestingMic(app.role == Role.PARENT, app.homeLanguage) else null }
        .distinctUntilChanged()
        .collect { rest ->
            if (rest != null && conversationIdle()) overlay.showMic(if (rest.shown) MicState.IDLE else MicState.HIDDEN, rest.lang)
        }
}

/** How the mic rests while the service is connected: shown (IDLE) or not, labelled in [lang]. */
private data class RestingMic(val shown: Boolean, val lang: Lang)
