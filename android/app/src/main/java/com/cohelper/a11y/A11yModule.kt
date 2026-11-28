package com.cohelper.a11y

import com.cohelper.AppGraph
import com.cohelper.core.noop.NoopActionExecutor
import com.cohelper.core.noop.NoopOverlayUi
import com.cohelper.core.noop.NoopScreenReader
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.ScreenReader

/**
 * The accessibility lane: CH-11 fills in [screenReader], [executor] and [serviceReady]; CH-12 fills in
 * [overlay]. Until then the screen reads as null, every action fails and the overlay draws nothing.
 */
class A11yModule(private val graph: AppGraph) {
    val screenReader: ScreenReader by lazy { NoopScreenReader }
    val executor: ActionExecutor by lazy { NoopActionExecutor }
    /** True while the accessibility service is connected. */
    val serviceReady: () -> Boolean = { false }
    val overlay: OverlayUi by lazy { NoopOverlayUi }

    val debugActions: List<DebugAction> = emptyList()
}
