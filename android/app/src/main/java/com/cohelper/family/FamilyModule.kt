package com.cohelper.family

import com.cohelper.AppGraph
import com.cohelper.core.ports.DebugAction

/**
 * Family mode (CH-26). CH-26 adds the join service and the alert inbox here, and creates the
 * notification channels in this module's init block (AppGraph builds every module at app start,
 * whatever the role).
 */
class FamilyModule(private val graph: AppGraph) {
    val debugActions: List<DebugAction> = emptyList()
}
