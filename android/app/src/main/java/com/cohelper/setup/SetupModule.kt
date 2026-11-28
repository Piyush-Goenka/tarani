package com.cohelper.setup

import com.cohelper.AppGraph
import com.cohelper.core.ports.DebugAction

/** The setup wizard and pairing (CH-23). CH-23 adds `pairing` and `checklist()` here. */
class SetupModule(private val graph: AppGraph) {
    val debugActions: List<DebugAction> = emptyList()
}
