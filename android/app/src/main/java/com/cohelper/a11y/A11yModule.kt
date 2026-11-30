package com.cohelper.a11y

import android.os.Build
import com.cohelper.AppGraph
import com.cohelper.a11y.exec.A11yActionExecutor
import com.cohelper.a11y.exec.AndroidAppLauncher
import com.cohelper.a11y.exec.AndroidNodeActions
import com.cohelper.a11y.exec.AppLauncher
import com.cohelper.a11y.exec.NodeActions
import com.cohelper.a11y.overlay.AccessibilityOverlay
import com.cohelper.a11y.overlay.overlayDemo
import com.cohelper.a11y.screen.NodeView
import com.cohelper.a11y.service.A11yScreenReader
import com.cohelper.a11y.service.CoHelperAccessibilityService
import com.cohelper.a11y.service.ServiceBridge
import com.cohelper.core.allowlist.Allowlist
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Lang
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.ActionExecutor
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.ScreenReader
import com.cohelper.core.ports.YesNo
import com.cohelper.core.screen.findText
import com.cohelper.core.screen.waitFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The accessibility lane. CH-11: the service (reached through [ServiceBridge]) reads the screen into
 * [screenReader] and acts through [executor]. CH-12: [overlay] draws Tarani over any app.
 *
 * CH-50 wiring: the overlay steps out of the way of every gesture the executor makes ([GestureSafeOverlay],
 * [GestureClearingNodeActions]), because its mic, stop pill and Yes / No buttons take touches.
 */
class A11yModule(private val graph: AppGraph) {

    private val service: () -> CoHelperAccessibilityService? = { ServiceBridge.service.value }

    /** Prefers the service as the context: a bound accessibility service may start activities from the background. */
    private val launcher: AppLauncher by lazy { AndroidAppLauncher { service() ?: graph.context } }

    /** The live screen; null while the service is off or no window is active. */
    val screenReader: ScreenReader by lazy { A11yScreenReader(service, graph.clock) }

    private val setupOpen = MutableStateFlow(false)

    /** Keep setup clear when revisiting it from Home or stepping out to Android Settings. */
    internal fun setSetupOpen(open: Boolean) {
        setupOpen.value = open
    }

    private val gestureSafeOverlay: GestureSafeOverlay by lazy {
        val suppressOverlay = combine(graph.settings.settings, setupOpen) { settings, open ->
            settings.parentSetupInProgress || open
        }.distinctUntilChanged()
        GestureSafeOverlay(AccessibilityOverlay(ServiceBridge.service, graph.phrases, suppressOverlay))
    }

    /**
     * Performs one action on the phone, and refuses (`stale_node`) when the target has left the screen since
     * the snapshot. It applies no safety rules: every flow and the agent loop wrap it with
     * `rules.guardedExecutor(...)` (CH-16). Its gestures (the tapAt fallback, tap_xy, a swipe) clear the
     * overlay's touchable windows first, so they reach the app underneath.
     */
    val executor: ActionExecutor by lazy {
        A11yActionExecutor(GestureClearingNodeActions(AndroidNodeActions(service), gestureSafeOverlay), launcher)
    }

    /** True while the accessibility service is connected. */
    val serviceReady: () -> Boolean = { ServiceBridge.isConnected() }

    /** [serviceReady] as a flow: true when the service connects, false when it goes away. */
    val serviceConnected: Flow<Boolean> = ServiceBridge.service.map { it != null }.distinctUntilChanged()

    /** Tarani over any app (CH-12). Every module draws through this one instance. */
    val overlay: OverlayUi get() = gestureSafeOverlay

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
            if (snapshot.pkg == own) appendLine("(Tarani's own screen: open the app to read within ${DUMP_WAIT_MS / 1000} s of tapping.)")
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
        const val SERVICE_OFF = "The accessibility service is off. Switch on Tarani in Settings > Accessibility, then try again."
    }
}

/**
 * The overlay every module draws on: [inner] (CH-12's AccessibilityOverlay), able to step aside for a gesture.
 * The mic, the stop pill and the Yes / No / Misheard buttons take touches, so a gesture aimed under them would
 * land on Tarani instead of the app underneath.
 *
 * - Every call is passed on as it comes, and the last mic and choices asked for are remembered.
 * - [pauseTouches] hides those three windows with the overlay's own calls: the mic as HIDDEN (which hides the
 *   stop pill too) and hideChoices. The banner and the highlight never take touches, so they stay.
 * - While paused, a mic or choices call is only remembered; [resumeTouches] shows the latest of each again.
 *   hideChoices and hideAll still go through at once.
 * - Pauses nest, and every call is safe from any thread.
 */
internal class GestureSafeOverlay(private val inner: OverlayUi) : OverlayUi {

    private data class Choices(val prompt: String, val options: List<YesNo>, val lang: Lang)

    private val lock = Any()
    private var mic: Pair<MicState, Lang>? = null
    private var choices: Choices? = null
    private var pauses = 0
    private var hidSomething = false

    /** While paused: the drawn mic or choices differ from the last ones asked for, so resuming shows them. */
    private var micOwed = false
    private var choicesOwed = false

    override val events: SharedFlow<OverlayEvent> get() = inner.events

    override fun showMic(state: MicState, lang: Lang) {
        synchronized(lock) {
            mic = state to lang
            micOwed = pauses > 0
            if (!micOwed) inner.showMic(state, lang)
        }
    }

    override fun showBanner(text: String?) {
        inner.showBanner(text)
    }

    override fun highlight(bounds: List<Int>?) {
        inner.highlight(bounds)
    }

    override fun showChoices(prompt: String, choices: List<YesNo>, lang: Lang) {
        synchronized(lock) {
            this.choices = Choices(prompt, choices.toList(), lang)
            choicesOwed = pauses > 0
            if (!choicesOwed) inner.showChoices(prompt, choices, lang)
        }
    }

    override fun hideChoices() {
        synchronized(lock) {
            choices = null
            choicesOwed = false
            inner.hideChoices()
        }
    }

    override fun hideAll() {
        synchronized(lock) {
            mic = null
            choices = null
            micOwed = false
            choicesOwed = false
            inner.hideAll()
        }
    }

    /**
     * Hides every window that takes touches. True when one was showing, so the caller should give the overlay a
     * moment to take it off the screen (it draws on the main thread, after this returns).
     */
    fun pauseTouches(): Boolean = synchronized(lock) {
        if (pauses++ == 0) {
            mic?.takeIf { (state, _) -> state != MicState.HIDDEN }?.let { (_, lang) ->
                inner.showMic(MicState.HIDDEN, lang)
                micOwed = true
            }
            if (choices != null) {
                inner.hideChoices()
                choicesOwed = true
            }
            hidSomething = micOwed || choicesOwed
        }
        hidSomething
    }

    /** Ends one [pauseTouches]; after the last one, shows the latest mic and choices asked for. */
    fun resumeTouches() {
        synchronized(lock) {
            if (pauses == 0) return
            pauses--
            if (pauses > 0) return
            if (micOwed) mic?.let { (state, lang) -> inner.showMic(state, lang) }
            if (choicesOwed) choices?.let { inner.showChoices(it.prompt, it.options, it.lang) }
            micOwed = false
            choicesOwed = false
        }
    }
}

/**
 * [NodeActions] that clears the overlay's touchable windows out of the way of every gesture: [tapAt] (the
 * executor's fallback for a node with no clickable self or ancestor, and tap_xy) and the swipe that a scroll
 * without a node makes. Clicks, typing and node scrolls are accessibility actions on the node itself, which no
 * overlay window can intercept, so they pass straight through.
 *
 * Around a gesture it pauses the overlay's touches, waits [HIDE_SETTLE_MS] for the windows to leave the screen,
 * dispatches the gesture, waits it out (dispatchGesture returns before the finger lifts), then shows the windows
 * again, also when the gesture fails or throws. With nothing touchable on screen nothing waits. The executor
 * calls in on an IO thread, so the waits [sleep].
 */
internal class GestureClearingNodeActions(
    private val inner: NodeActions,
    private val overlay: GestureSafeOverlay,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
) : NodeActions by inner {

    override fun tapAt(x: Int, y: Int): Boolean = clearOverlay(TAP_GESTURE_MS) { inner.tapAt(x, y) }

    override fun scroll(node: NodeView?, direction: String): Boolean =
        if (node != null) inner.scroll(node, direction) else clearOverlay(SWIPE_GESTURE_MS) { inner.scroll(null, direction) }

    private inline fun clearOverlay(gestureMs: Long, gesture: () -> Boolean): Boolean {
        val hid = overlay.pauseTouches()
        try {
            if (hid) sleep(HIDE_SETTLE_MS)
            val dispatched = gesture()
            if (hid && dispatched) sleep(gestureMs + GESTURE_MARGIN_MS)
            return dispatched
        } finally {
            overlay.resumeTouches()
        }
    }

    companion object {
        /** Time for the overlay to take its windows off the screen before the gesture starts. */
        const val HIDE_SETTLE_MS = 250L

        /** AndroidNodeActions' tap and swipe strokes last this long. */
        const val TAP_GESTURE_MS = 50L
        const val SWIPE_GESTURE_MS = 300L

        /** Kept after the stroke ends, before the windows come back. */
        const val GESTURE_MARGIN_MS = 150L
    }
}
