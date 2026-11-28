package com.cohelper.rules

import com.cohelper.AppGraph
import com.cohelper.core.noop.NoopConsent
import com.cohelper.core.noop.NoopGuardedExecutor
import com.cohelper.core.noop.NoopRulesEngine
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.RulesEngine

/**
 * The rules engine, consent gate and guarded executor (CH-16). Until then every action is blocked
 * and consent is never given.
 */
class RulesModule(private val graph: AppGraph) {
    val rules: RulesEngine by lazy { NoopRulesEngine }
    val consent: Consent by lazy { NoopConsent }

    /** Wraps [executor] with the rules and consent; CH-50 passes `graph.a11y.executor`. */
    fun guardedExecutor(executor: ActionExecutor): GuardedExecutor = NoopGuardedExecutor

    val debugActions: List<DebugAction> = emptyList()
}
