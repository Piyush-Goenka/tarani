package com.cohelper.a11y.overlay

import android.util.Log
import com.cohelper.a11y.service.CoHelperAccessibilityService
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.MicState
import com.cohelper.core.ports.OverlayEvent
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.YesNo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Co-helper drawn over any app (CH-12, plan > Android ports > OverlayUi): a big mic, a stop pill above it, a
 * banner naming the current step, a yellow frame around the next tap, and large Yes / No / Misheard buttons.
 * Taps come back on [events] as MicPressed, StopPressed and ChoiceTapped.
 *
 * - [service] is ServiceBridge.service. The windows are TYPE_ACCESSIBILITY_OVERLAY windows of the connected
 *   service, with the service as their context: they appear when it connects, showing whatever was last
 *   asked, and are removed when it disconnects.
 * - [suppressed] keeps setup clear without discarding what the overlay should show afterward.
 * - Calls are safe from any thread, and repeating one changes nothing. Every WindowManager call runs on [main].
 * - Nothing shows until a caller asks for it: CH-50 shows the mic at IDLE when the service connects.
 */
class AccessibilityOverlay(
    service: Flow<CoHelperAccessibilityService?>,
    phrases: Phrases,
    suppressed: Flow<Boolean>,
    main: CoroutineDispatcher = Dispatchers.Main,
) : OverlayUi by OverlayCoordinator(
    services = service,
    phrases = phrases,
    suppressed = suppressed,
    main = main,
    onError = { Log.w(OVERLAY_LOG_TAG, "Overlay drawing failed", it) },
    hostFor = { connected, tap -> OverlayWindows(connected, tap) },
)

/** Draws [OverlayLook]s on one connected service's windows. Only the main thread calls it. */
internal interface OverlayHost {
    /** Shows exactly [look], adding, updating and removing windows as needed; the same look twice changes nothing. */
    fun render(look: OverlayLook)

    /** Removes every window. The host is not used again. */
    fun clear()
}

/**
 * The overlay without Android, so it is unit-tested:
 * - Every OverlayUi call only records what was asked, in one [OverlayState]. Calls are safe from any thread,
 *   and repeating one changes nothing.
 * - One collector on [main] draws the latest state, on the windows of whichever service [services] holds.
 *   A service that disconnects has its windows removed, and the next one to connect draws the latest state.
 * - Taps go out on [events]: a MutableSharedFlow with room for 8 and no replay, so a collector that starts
 *   later never sees an old press.
 * - A window error is caught and handed to [onError], so it can never stop later drawing or crash the app.
 */
internal class OverlayCoordinator<S : Any>(
    services: Flow<S?>,
    private val phrases: Phrases,
    main: CoroutineDispatcher,
    suppressed: Flow<Boolean>,
    private val onError: (RuntimeException) -> Unit = {},
    private val hostFor: (service: S, tap: (OverlayEvent) -> Unit) -> OverlayHost,
) : OverlayUi {

    private val taps = MutableSharedFlow<OverlayEvent>(extraBufferCapacity = 8)
    override val events: SharedFlow<OverlayEvent> = taps.asSharedFlow()

    private val wanted = MutableStateFlow(OverlayState())

    init {
        CoroutineScope(SupervisorJob() + main).launch {
            var service: S? = null
            var host: OverlayHost? = null
            combine(services, wanted, suppressed, ::Triple).collect { (next, state, blocked) ->
                if (next !== service) {
                    host?.let { old -> guarded { old.clear() } }
                    host = null
                    service = next
                }
                if (host == null && next != null) host = guarded { hostFor(next, ::tap) }
                host?.let { current -> guarded { current.render(if (blocked) OverlayLook() else state.look(phrases)) } }
            }
        }
    }

    override fun showMic(state: MicState, lang: Lang) = wanted.update { it.copy(mic = state, micLang = lang) }

    override fun showBanner(text: String?) = wanted.update { it.copy(banner = text) }

    override fun highlight(bounds: List<Int>?) = wanted.update { it.copy(highlight = bounds?.toList()) }

    override fun showChoices(prompt: String, choices: List<YesNo>, lang: Lang) =
        wanted.update { it.copy(choices = OverlayState.Choices(prompt, choices.toList(), lang)) }

    override fun hideChoices() = wanted.update { it.copy(choices = null) }

    override fun hideAll() = wanted.update { OverlayState() }

    private fun tap(event: OverlayEvent) {
        taps.tryEmit(event)
    }

    private inline fun <T> guarded(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: RuntimeException) {
        onError(e) // the next state is drawn as usual
        null
    }
}
