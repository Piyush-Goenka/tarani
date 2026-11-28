package com.cohelper.rules

import com.cohelper.AppGraph
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.RulesEngine
import com.cohelper.core.ports.YesNo

/**
 * The rules engine, consent gate and guarded executor (CH-16): the money and consent rules, in code.
 *
 * [consent] asks its two questions through ConversationModule's confirmationUi (CH-15's VoiceConfirmationUi:
 * spoken, and on the overlay's Yes / No / Misheard buttons). AppGraph builds ConversationModule after this
 * module, so the confirmation UI is looked up at the first question ([voiceConsent]), never while the graph
 * is being built.
 */
class RulesModule(private val graph: AppGraph) {
    val rules: RulesEngine by lazy { DefaultRulesEngine() }

    val consent: Consent by lazy {
        voiceConsent({ graph.conversation.confirmationUi }, graph.log.eventLog, graph.events, graph.phrases)
    }

    /** Wraps [executor] with the rules and consent. Every flow and the agent loop pass `graph.a11y.executor`. */
    fun guardedExecutor(executor: ActionExecutor): GuardedExecutor = DefaultGuardedExecutor(
        rules = rules,
        consent = consent,
        executor = executor,
        log = graph.log.eventLog,
        events = graph.events,
        overlay = graph.a11y.overlay,
        phrases = graph.phrases,
    )

    val debugActions: List<DebugAction> = emptyList()
}

/**
 * The consent gate the app uses: the double confirmation asked through [confirmation], the conversation's
 * yes/no. [confirmation] is called once, at the first question, so a module built later in AppGraph (or one
 * that itself needs the rules) can provide it without an initialization order problem or cycle.
 */
internal fun voiceConsent(
    confirmation: () -> ConfirmationUi,
    log: EventLog,
    events: EventFactory,
    phrases: Phrases,
): ConsentGate = ConsentGate(DeferredConfirmationUi(confirmation), log, events, phrases)

/** A [ConfirmationUi] looked up when it is first asked, then kept. */
internal class DeferredConfirmationUi(resolve: () -> ConfirmationUi) : ConfirmationUi {
    private val target: ConfirmationUi by lazy(resolve)

    override suspend fun askYesNo(prompt: String, lang: Lang): YesNo = target.askYesNo(prompt, lang)
}
