package com.cohelper.conversation

import com.cohelper.AppGraph
import com.cohelper.core.model.Intent
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.TaskRouter
import com.cohelper.ui.home.homeUiState
import kotlinx.coroutines.launch

/**
 * The conversation lane (CH-15): the controller, its router and the voice yes/no, built from whatever the
 * graph provides today. Until the other lanes land those parts are CH-02's no-ops: the mic hears nothing,
 * nothing is spoken aloud, and typed text ends with the network phrase on screen (no backend configured).
 *
 * CH-50 replaces the no-ops inside the other modules. Here it only has to point [onHomeVisible] at
 * VoiceSessionService.start: the router and the overlay's mic and stop buttons are already wired below.
 */
class ConversationModule(private val graph: AppGraph) {

    /**
     * Intent to executor: every flow that has one (FlowsModule.executors), the reminder answer
     * (RemindersModule.ackExecutor) and the agent loop as the fallback for ride, grocery, route and form.
     * Each part is picked up as its card lands; with none of them the parent hears TRY_AGAIN after a yes.
     */
    val router: TaskRouter by lazy {
        val reminder = graph.reminders.ackExecutor?.let { Intent.REMINDER_ACK to it }
        MapTaskRouter(executors = graph.flows.executors + listOfNotNull(reminder), fallback = graph.agent.agentLoop)
    }

    /** Yes or no by voice and overlay buttons. CH-50 also hands this to RulesModule's ConsentGate. */
    val confirmationUi: ConfirmationUi by lazy {
        VoiceConfirmationUi(
            overlay = graph.a11y.overlay,
            speechIn = graph.voiceCapture.speechInput,
            speechOut = graph.voiceOutput.speechOutput,
            parse = graph.voiceOutput.yesNoParser,
        )
    }

    val controller: ConversationController by lazy {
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

    /** Runs each time the parent's home screen becomes visible. CH-50: `{ VoiceSessionService.start(graph.context) }`. */
    val onHomeVisible: () -> Unit = {}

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
