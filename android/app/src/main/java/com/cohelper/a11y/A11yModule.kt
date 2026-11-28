package com.cohelper.a11y

import android.os.Build
import com.cohelper.AppGraph
import com.cohelper.a11y.exec.A11yActionExecutor
import com.cohelper.a11y.exec.AndroidAppLauncher
import com.cohelper.a11y.exec.AndroidNodeActions
import com.cohelper.a11y.exec.AppLauncher
import com.cohelper.a11y.overlay.AccessibilityOverlay
import com.cohelper.a11y.overlay.overlayDemo
import com.cohelper.a11y.service.A11yScreenReader
import com.cohelper.a11y.service.CoHelperAccessibilityService
import com.cohelper.a11y.service.ServiceBridge
import com.cohelper.core.allowlist.Allowlist
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.ScreenReader
import com.cohelper.core.screen.findText
import com.cohelper.core.screen.waitFor

/**
 * The accessibility lane. CH-11: the service (reached through [ServiceBridge]) reads the screen into
 * [screenReader] and acts through [executor]. CH-12 fills in [overlay]; until then it draws nothing.
 */
class A11yModule(private val graph: AppGraph) {

    private val service: () -> CoHelperAccessibilityService? = { ServiceBridge.service.value }

    /** Prefers the service as the context: a bound accessibility service may start activities from the background. */
    private val launcher: AppLauncher by lazy { AndroidAppLauncher { service() ?: graph.context } }

    /** The live screen; null while the service is off or no window is active. */
    val screenReader: ScreenReader by lazy { A11yScreenReader(service, graph.clock) }

    /**
     * Performs one action on the phone, and refuses (`stale_node`) when the target has left the screen since
     * the snapshot. It applies no safety rules: the GuardedExecutor wraps it (CH-16, wired by CH-50).
     */
    val executor: ActionExecutor by lazy { A11yActionExecutor(AndroidNodeActions(service), launcher) }

    /** True while the accessibility service is connected. */
    val serviceReady: () -> Boolean = { ServiceBridge.isConnected() }

    val overlay: OverlayUi by lazy { AccessibilityOverlay(ServiceBridge.service, graph.phrases) }

    val debugActions: List<DebugAction> = listOf(
        DebugAction("Dump screen") { dumpScreen() },
        DebugAction("Tap 'Where to?' (Uber home)") { tapWhereTo() },
        DebugAction("Overlay demo") { if (serviceReady()) overlayDemo(overlay, graph.settings.settings.value.homeLanguage) else SERVICE_OFF },
    )

    /**
     * Gives the tester [DUMP_WAIT_MS] to open an allowlisted app such as Uber (the home screen on the way
     * does not count), then reports the screen's package, node count, screenshot and first 10 texts. When
     * no allowlisted app comes to the front in time, it dumps whatever is on screen then.
     */
    private suspend fun dumpScreen(): String {
        if (!serviceReady()) return SERVICE_OFF
        val own = graph.context.packageName
        val allowlisted = screenReader.waitFor(DUMP_WAIT_MS) { it.pkg != own && Allowlist.packageAllowed(it.pkg) }
        val snapshot = screenReader.snapshot(includeScreenshot = true) ?: allowlisted ?: return "No active window to read."
        return buildString {
            if (snapshot.pkg == own) appendLine("(Co-helper's own screen: open the app to read within ${DUMP_WAIT_MS / 1000} s of tapping.)")
            appendLine("package: ${snapshot.pkg}")
            appendLine("nodes: ${snapshot.nodes.size}, screen ${snapshot.width} x ${snapshot.height}")
            appendLine("screenshot: ${screenshotNote(snapshot)}")
            appendLine("first texts:")
            texts(snapshot).take(10).forEach { appendLine("- $it") }
        }.trim()
    }

    /** Opens Uber, waits for its home screen's "Where to?", and taps it through the real executor. */
    private suspend fun tapWhereTo(): String {
        if (!serviceReady()) return SERVICE_OFF
        if (!launcher.openApp(UBER)) return "Could not open Uber ($UBER). Is it installed?"
        val home = screenReader.waitFor(WHERE_TO_WAIT_MS) { it.pkg == UBER && it.findText(WHERE_TO) != null }
        val target = home?.findText(WHERE_TO)
        if (home == null || target == null) {
            return "No 'Where to?' within ${WHERE_TO_WAIT_MS / 1000} s. On screen: ${describe(screenReader.snapshot())}"
        }
        val outcome = executor.execute(AgentAction.Tap(target.id), home)
        return buildString {
            appendLine("tap on node ${target.id} \"${target.text.ifBlank { target.desc }}\": $outcome")
            append("now on screen: ${describe(screenReader.snapshot())}")
        }
    }

    private fun screenshotNote(snapshot: ScreenSnapshot): String {
        val b64 = snapshot.screenshot_b64
        return when {
            b64 != null -> "${b64.length * 3 / 4 / 1024} KB JPEG"
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R ->
                "none (accessibility screenshots need Android 11; this phone is API ${Build.VERSION.SDK_INT})"
            else -> "none (the capture failed)"
        }
    }

    private fun texts(snapshot: ScreenSnapshot): List<String> =
        snapshot.nodes.mapNotNull { node -> node.text.ifBlank { node.desc }.ifBlank { null } }

    private fun describe(snapshot: ScreenSnapshot?): String =
        if (snapshot == null) "nothing (service off or no window)" else "${snapshot.pkg}: " + texts(snapshot).take(5).joinToString(" | ")

    private companion object {
        const val UBER = "com.ubercab"
        const val DUMP_WAIT_MS = 20_000L
        const val WHERE_TO_WAIT_MS = 15_000L
        val WHERE_TO = Regex("""(?i)^\s*where to\??\s*$""")
        const val SERVICE_OFF = "The accessibility service is off. Switch on Co-helper in Settings > Accessibility, then try again."
    }
}
