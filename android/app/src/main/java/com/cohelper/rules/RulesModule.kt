package com.cohelper.rules

import com.cohelper.AppGraph
import com.cohelper.core.noop.NoopConfirmationUi
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.RulesEngine

/**
 * The rules engine, consent gate and guarded executor (CH-16): the money and consent rules, in code.
 *
 * Until CH-50 wires the voice, [consent] asks through NoopConfirmationUi, whose every question times
 * out, so nothing consequential is ever confirmed. CH-50 passes
 * `VoiceConfirmationUi(overlay, speechInput, speechOutput, yesNoParser)` (CH-15) instead.
 */
class RulesModule(private val graph: AppGraph) {
    val rules: RulesEngine by lazy { DefaultRulesEngine() }

    val consent: Consent by lazy { ConsentGate(NoopConfirmationUi, graph.log.eventLog, graph.events, graph.phrases) }

    /** Wraps [executor] with the rules and consent; CH-50 passes `graph.a11y.executor`. */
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
