package com.cohelper.flows.uber

import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Category
import com.cohelper.core.model.RideSlots
import com.cohelper.core.model.SavedPlace
import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.model.decodeSlots
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.ScreenReader
import com.cohelper.core.ports.SettingsStore
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.StepResult
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.core.screen.clickableSelfOrAncestor
import com.cohelper.core.screen.findText
import com.cohelper.core.screen.textBelow
import com.cohelper.core.screen.waitFor

/**
 * Demo flow 1 (CH-18): books a Cash auto or car on Uber to a saved place, as the scripted executor for the
 * RIDE intent. It reads Uber's screens through [UberSelectors] only.
 *
 * 1. **The place.** `place_label` matches a saved place's label, ignoring case; failing that, the first saved
 *    place whose label appears in `destination_query`. No match is PLACE_UNKNOWN, before anything opens.
 * 2. **Uber opens** through [UberDeepLink], with the drop filled in.
 * 3. **The ride list.** A popup that shows first is dismissed once. "Confirm pickup" (Uber shows the drop only
 *    once the pickup spot is set) is tapped once when it shows without the list.
 * 4. **The ride.** The row for `ride_type`: "auto", "car", or "any" (an auto, or a car when the list has no
 *    auto), as soon as the row shows a fare and an arrival time.
 * 5. **Cash.** A payment row that does not say Cash is changed in Uber's payment picker. No Cash there, or
 *    still no Cash on the list after picking it, is CASH_UNAVAILABLE.
 * 6. **The price**, read again from the chosen row as the list now stands: its first fare and arrival time.
 * 7. **Two yeses.** [Consent.obtain] asks with RIDE_SUMMARY, and a no is CANCELLED_OK. The yes goes into the
 *    task's confirmationsGranted, so the guarded executor does not ask a second time (CH-16).
 * 8. **The final tap**, through [guarded] like every step. Rehearsal stops it (REHEARSAL_DONE) and a block says
 *    why; otherwise Uber has 15 s to show that it is finding a ride, and the ride is RIDE_BOOKED.
 *
 * Every step carries on with the task the step before returned. A wait that runs out is TRY_AGAIN
 * (screen_not_found). A tap the phone could not make ends the ride with TRY_AGAIN and the executor's reason,
 * after one careful retry for a stale node (see `Ride.tap`). Every exit, cancellation included, clears the
 * banner and the highlight. The banners are language-neutral: the place as the family saved it, and Uber's
 * own ride name, fare and arrival time.
 */
class UberRideFlow(
    private val reader: ScreenReader,
    private val guarded: GuardedExecutor,
    private val consent: Consent,
    private val settings: SettingsStore,
    private val phrases: Phrases,
    private val overlay: OverlayUi,
    private val waitTimeoutMs: Long = 12_000,
) : TaskExecutor {

    override suspend fun run(task: TaskContext): TaskOutcome = try {
        Ride(task).book()
    } catch (end: End) {
        end.outcome
    } finally {
        overlay.showBanner(null)
        overlay.highlight(null)
    }

    /** One ride: the task as the steps update it, and the steps. A step that ends the ride throws [End]. */
    private inner class Ride(private var task: TaskContext) {
        private val lang = task.lang

        suspend fun book(): TaskOutcome {
            val slots = rideSlots()
            val place = placeFor(slots) ?: return TaskOutcome.Failed(
                "place_unknown",
                phrases.get(PhraseKey.PLACE_UNKNOWN, lang, slots.destination_query.ifBlank { slots.place_label.orEmpty() }),
            )
            val here = reader.snapshot() ?: return failed("no_screen", PhraseKey.SERVICE_OFF)
            overlay.showBanner("Uber → ${place.label}")
            perform(AgentAction.OpenUrl(UberDeepLink.build(place)), here)
            reachRideList()
            val quote = payByCash(chooseRide(slots.ride_type))
            overlay.showBanner("${place.label} · ${quote.ride} · ${quote.fareText} · ${quote.etaText} · Cash")
            val summary = phrases.get(PhraseKey.RIDE_SUMMARY, lang, quote.ride, quote.fareText, quote.etaText)
            if (!consent.obtain(task, Category.RIDE_REQUEST, summary, quote.fareInr)) return failed("denied", PhraseKey.CANCELLED_OK)
            task = task.copy(confirmationsGranted = task.confirmationsGranted + Category.RIDE_REQUEST)
            return request(place, quote)
        }

        private fun rideSlots(): RideSlots = try {
            task.slots.decodeSlots<RideSlots>()
        } catch (e: IllegalArgumentException) { // a SerializationException: these slots are not a ride
            throw End(failed("bad_slots", PhraseKey.TRY_AGAIN))
        }

        /** Step 1: the saved place the parent means, or null. */
        private fun placeFor(slots: RideSlots): SavedPlace? {
            val places = settings.settings.value.savedPlaces
            val label = slots.place_label?.trim().orEmpty()
            return places.firstOrNull { label.isNotEmpty() && it.label.trim().equals(label, ignoreCase = true) }
                ?: places.firstOrNull { it.label.isNotBlank() && slots.destination_query.contains(it.label.trim(), ignoreCase = true) }
        }

        /** Step 3: on to the ride list, dismissing a popup once and confirming the pickup spot once on the way. */
        private suspend fun reachRideList() {
            var pickupTapped = false
            var popupTapped = false
            while (true) {
                val screen = awaitScreen { s ->
                    s.has(UberSelectors.RIDE_LIST_MARKER) ||
                        (!pickupTapped && s.has(UberSelectors.PICKUP_CONFIRM)) ||
                        (!popupTapped && s.has(UberSelectors.POPUP_DISMISS))
                }
                when {
                    screen.has(UberSelectors.RIDE_LIST_MARKER) -> return
                    !pickupTapped && screen.has(UberSelectors.PICKUP_CONFIRM) -> {
                        pickupTapped = true
                        tap(screen, UberSelectors.PICKUP_CONFIRM)
                    }
                    else -> {
                        popupTapped = true
                        tap(screen, UberSelectors.POPUP_DISMISS, optional = true)
                    }
                }
            }
        }

        /** Step 4: taps the row of the requested ride once it shows a fare and an arrival time. */
        private suspend fun chooseRide(rideType: String): Quote {
            val wanted = when (rideType.trim().lowercase()) {
                "auto" -> listOf(UberSelectors.RIDE_AUTO)
                "car" -> listOf(UberSelectors.RIDE_CAR)
                else -> listOf(UberSelectors.RIDE_AUTO, UberSelectors.RIDE_CAR) // "any": a car only when there is no auto
            }
            val (screen, quote) = awaitRead { s -> wanted.firstOrNull { s.has(it) }?.let { quoteOn(s, it) } }
            tap(screen, quote.selector)
            return quote
        }

        /** Steps 5 and 6: makes the payment Cash, then reads the chosen ride again from the list as it now is. */
        private suspend fun payByCash(chosen: Quote): Quote {
            val (list, payment) = awaitRead { it.findText(UberSelectors.PAYMENT_ROW) }
            if (!saysCash(payment)) {
                tap(list, UberSelectors.PAYMENT_ROW)
                // A picker that never offers Cash means Cash is not available for this ride.
                val picker = awaitScreen(timedOut = cashUnavailable()) { it.has(UberSelectors.CASH_OPTION) }
                tap(picker, UberSelectors.CASH_OPTION)
                val back = awaitScreen { it.has(UberSelectors.RIDE_LIST_MARKER) }
                if (back.findText(UberSelectors.PAYMENT_ROW)?.let { saysCash(it) } != true) throw End(cashUnavailable())
            }
            return awaitRead { quoteOn(it, chosen.selector) }.second
        }

        /** Step 8: the final tap, then Uber's searching screen. A rehearsal stop or a block ends the ride in [tap]. */
        private suspend fun request(place: SavedPlace, quote: Quote): TaskOutcome {
            val screen = awaitScreen { it.has(UberSelectors.REQUEST_BUTTON) }
            tap(screen, UberSelectors.REQUEST_BUTTON)
            // The request may have gone out even when Uber never shows it, so this is not "try again" as usual.
            awaitScreen(timedOut = failed("request_unconfirmed", PhraseKey.TRY_AGAIN), timeoutMs = SEARCHING_TIMEOUT_MS) {
                it.has(UberSelectors.SEARCHING_MARKER)
            }
            return TaskOutcome.Done(
                phrases.get(PhraseKey.RIDE_BOOKED, lang, quote.ride, quote.etaText),
                "Ride requested: ${quote.ride} to ${place.label}, ${quote.fareText}",
            )
        }

        /**
         * Taps the node [selector] finds on [screen] (its clickable row or button, when something clickable holds
         * it) through the guarded executor, and ends the ride unless the tap went through.
         *
         * - **stale_node** (CH-11): the node changed or moved between the snapshot and the tap, and nothing was
         *   pressed. The tap is retried once, on a fresh snapshot, and only on a node that [selector] finds there
         *   with the same label. Never a different button: a relabelled request button may be another ride or
         *   price than the parent agreed to, so it ends the ride instead.
         * - Any other failure, such as click_failed (never retried, because a second press could land on what
         *   replaced the button), is TRY_AGAIN with the executor's reason. With [optional] a failure is ignored.
         * - A block, a stop, a refusal or a rehearsal stop ends the ride with its own outcome.
         */
        private suspend fun tap(screen: ScreenSnapshot, selector: Regex, optional: Boolean = false) {
            val node = screen.findText(selector) ?: throw End(screenNotFound())
            val label = labelOf(node, selector)
            var result = step(tapOn(screen, node), screen)
            if (result.outcome == StepOutcome.FAILED && result.note == STALE_NODE) {
                val fresh = reader.snapshot()
                val again = fresh?.findText(selector)?.takeIf { labelOf(it, selector) == label }
                if (fresh != null && again != null) result = step(tapOn(fresh, again), fresh)
            }
            val done = result.outcome == StepOutcome.OK || (optional && result.outcome == StepOutcome.FAILED)
            if (!done) throw End(outcomeOf(result))
        }

        /** Runs [action] and ends the ride unless it went through. */
        private suspend fun perform(action: AgentAction, screen: ScreenSnapshot) {
            val result = step(action, screen)
            if (result.outcome != StepOutcome.OK) throw End(outcomeOf(result))
        }

        /** One action through the guarded executor; the ride carries on with the task it returns. */
        private suspend fun step(action: AgentAction, screen: ScreenSnapshot): StepResult =
            guarded.perform(action, screen, task).also { task = it.task }

        /** The first screen that [matches] within [timeoutMs]; when none does, the ride ends with [timedOut]. */
        private suspend fun awaitScreen(
            timedOut: TaskOutcome = screenNotFound(),
            timeoutMs: Long = waitTimeoutMs,
            matches: (ScreenSnapshot) -> Boolean,
        ): ScreenSnapshot = reader.waitFor(timeoutMs, predicate = matches) ?: throw End(timedOut)

        /** The first screen on which [read] finds something within the wait, with what it found. */
        private suspend fun <T : Any> awaitRead(timedOut: TaskOutcome = screenNotFound(), read: (ScreenSnapshot) -> T?): Pair<ScreenSnapshot, T> {
            val screen = awaitScreen(timedOut) { read(it) != null }
            return screen to checkNotNull(read(screen))
        }

        /** The ride's outcome for a step that did not go through. */
        private fun outcomeOf(result: StepResult): TaskOutcome = when (result.outcome) {
            StepOutcome.REHEARSAL_STOP -> TaskOutcome.RehearsalComplete(phrases.get(PhraseKey.REHEARSAL_DONE, lang))
            StepOutcome.STOPPED -> TaskOutcome.Stopped
            StepOutcome.DENIED -> failed("denied", PhraseKey.CANCELLED_OK)
            StepOutcome.BLOCKED -> failed(result.blockReason?.name?.lowercase() ?: "blocked", phraseFor(result.blockReason))
            StepOutcome.FAILED -> failed(result.note ?: "action_failed", PhraseKey.TRY_AGAIN)
            StepOutcome.OK -> error("a step that went through does not end the ride")
        }

        /** The phrase for a blocked step, as in the agent loop (CH-17) and the transit flow (CH-20). */
        private fun phraseFor(reason: BlockReason?): PhraseKey = when (reason) {
            BlockReason.PAYMENT_SCREEN, BlockReason.BLOCKED_APP, BlockReason.BLOCKED_URL -> PhraseKey.NOT_ALLOWED_PAYMENT
            BlockReason.CASH_NOT_SELECTED -> PhraseKey.CASH_UNAVAILABLE
            BlockReason.OVER_CAP -> PhraseKey.OVER_CAP
            else -> PhraseKey.TRY_AGAIN
        }

        private fun failed(reason: String, key: PhraseKey) = TaskOutcome.Failed(reason, phrases.get(key, lang))

        private fun screenNotFound() = failed("screen_not_found", PhraseKey.TRY_AGAIN)

        private fun cashUnavailable() = failed("cash_unavailable", PhraseKey.CASH_UNAVAILABLE)
    }

    /** The chosen ride as its row reads: Uber's name for it, and the first fare and arrival time in the row. */
    private class Quote(val selector: Regex, val ride: String, val fareText: String, val fareInr: Int, val etaText: String)

    /** [selector]'s ride on [screen], or null while its row shows no fare or no arrival time yet. */
    private fun quoteOn(screen: ScreenSnapshot, selector: Regex): Quote? {
        val label = screen.findText(selector) ?: return null
        val row = screen.clickableSelfOrAncestor(label) ?: label
        val texts = screen.textBelow(row) + listOf(row.text, row.desc)
        val fare = texts.firstNotNullOfOrNull { UberSelectors.FARE.find(it) }?.value ?: return null
        val eta = texts.firstNotNullOfOrNull { UberSelectors.ETA.find(it) }?.value ?: return null
        val fareInr = fare.filter { it in '0'..'9' }.toIntOrNull() ?: return null
        return Quote(selector, labelOf(label, selector), fare, fareInr, eta)
    }

    /** True when the payment row's label is Cash. */
    private fun saysCash(payment: ScreenNode): Boolean =
        UberSelectors.CASH_OPTION.containsMatchIn(labelOf(payment, UberSelectors.PAYMENT_ROW))

    /** A tap on [node]'s clickable row or button, or on [node] itself when nothing clickable holds it. */
    private fun tapOn(screen: ScreenSnapshot, node: ScreenNode) = AgentAction.Tap((screen.clickableSelfOrAncestor(node) ?: node).id)

    /** Whichever of [node]'s text and desc [selector] matches, trimmed. */
    private fun labelOf(node: ScreenNode, selector: Regex): String =
        (if (selector.containsMatchIn(node.text)) node.text else node.desc).trim()

    private fun ScreenSnapshot.has(selector: Regex): Boolean = findText(selector) != null

    private companion object {
        /** How long Uber has to show that it is finding a ride once the request is pressed. */
        const val SEARCHING_TIMEOUT_MS = 15_000L

        /** The executor's reason for a node that changed or moved before the tap (CH-11's A11yActionExecutor). */
        const val STALE_NODE = "stale_node"
    }
}

/** Ends a ride early with [outcome]: thrown by the steps and caught in [UberRideFlow.run]. Not an error, so no stack trace. */
private class End(val outcome: TaskOutcome) : RuntimeException(null, null, false, false)
