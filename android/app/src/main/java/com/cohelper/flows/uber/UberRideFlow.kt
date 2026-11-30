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
import com.cohelper.rules.AmountParser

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
 * 8. **The final tap**, after rechecking the ride, fare and payment the parent approved.
 *    Rehearsal stops it (REHEARSAL_DONE); otherwise Uber has 15 s to show that it is finding a ride.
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
            if (quote.fareInr > task.spendingCapInr) return failed("over_cap", PhraseKey.OVER_CAP)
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

        /** Step 3: dismiss a popup once and confirm the pickup only on the pickup-spot screen. */
        private suspend fun reachRideList() {
            var pickupTapped = false
            var popupTapped = false
            while (true) {
                val screen = awaitScreen { s ->
                    s.has(UberSelectors.RIDE_LIST_MARKER) ||
                        (!pickupTapped && s.isPickupStage()) ||
                        (!popupTapped && s.has(UberSelectors.POPUP_DISMISS))
                }
                when {
                    screen.has(UberSelectors.RIDE_LIST_MARKER) -> return
                    !pickupTapped && screen.isPickupStage() -> {
                        pickupTapped = true
                        tap(screen, UberSelectors.PICKUP_CONFIRM, check = {
                            if (!it.isPickupStage()) throw End(screenNotFound())
                        })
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
            tap(screen, rideName(quote.ride))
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
                if (!saysCash(back)) throw End(cashUnavailable())
            }
            return awaitRead { s ->
                val quote = quoteOn(s, rideName(chosen.ride)) ?: return@awaitRead null
                val requestLabel = requestFor(s, quote) ?: return@awaitRead null
                if (!saysCash(s)) throw End(cashUnavailable())
                quote.copy(requestLabel = requestLabel)
            }.second
        }

        /** Step 8: the final tap, then Uber's searching screen. A rehearsal stop or a block ends the ride in [tap]. */
        private suspend fun request(place: SavedPlace, quote: Quote): TaskOutcome {
            val button = rideName(quote.requestLabel)
            val screen = awaitScreen { it.has(UberSelectors.REQUEST_BUTTON) }
            tap(screen, button, check = { fresh ->
                val current = quoteOn(fresh, rideName(quote.ride))
                if (current == null || current.fareText != quote.fareText || requestFor(fresh, current) != quote.requestLabel) {
                    throw End(failed("ride_changed", PhraseKey.TRY_AGAIN))
                }
                if (!saysCash(fresh)) throw End(cashUnavailable())
            })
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
         * Sends the labelled node to the guard and the executor, which clicks its nearest clickable ancestor.
         * Ends the ride unless the tap went through.
         *
         * - **stale_node** (CH-11): the node changed or moved between the snapshot and the tap, and nothing was
         *   pressed. The tap is retried once, on a fresh snapshot, and only on a node that [selector] finds there
         *   with the same label. Never a different button: a relabelled request button may be another ride or
         *   price than the parent agreed to, so it ends the ride instead.
         * - Any other failure, such as click_failed (never retried, because a second press could land on what
         *   replaced the button), is TRY_AGAIN with the executor's reason. With [optional] a failure is ignored.
         * - A block, a stop, a refusal or a rehearsal stop ends the ride with its own outcome.
         */
        private suspend fun tap(
            screen: ScreenSnapshot,
            selector: Regex,
            optional: Boolean = false,
            check: (ScreenSnapshot) -> Unit = {},
        ) {
            check(screen)
            val node = screen.findText(selector) ?: throw End(screenNotFound())
            val label = labelOf(node, selector)
            var result = step(AgentAction.Tap(node.id), screen)
            if (result.outcome == StepOutcome.FAILED && result.note == STALE_NODE) {
                val fresh = reader.snapshot()
                val again = fresh?.takeIf { it.pkg == UBER_PACKAGE }?.findText(selector)?.takeIf { labelOf(it, selector) == label }
                if (fresh != null && again != null) {
                    check(fresh)
                    result = step(AgentAction.Tap(again.id), fresh)
                }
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
        ): ScreenSnapshot = reader.waitFor(timeoutMs) { it.pkg == UBER_PACKAGE && matches(it) } ?: throw End(timedOut)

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

    /** The chosen ride as its row reads: Uber's name for it, fare, arrival time and checkout label. */
    private data class Quote(
        val ride: String,
        val fareText: String,
        val fareInr: Int,
        val etaText: String,
        val requestLabel: String = "",
    )

    /** [selector]'s ride on [screen], or null while its row shows no fare or no arrival time yet. */
    private fun quoteOn(screen: ScreenSnapshot, selector: Regex): Quote? {
        val label = screen.findText(selector) ?: return null
        val row = screen.clickableSelfOrAncestor(label) ?: label
        val texts = screen.textBelow(row) + listOf(row.text, row.desc)
        val fare = texts.firstNotNullOfOrNull { UberSelectors.FARE.find(it) }?.value ?: return null
        val eta = texts.firstNotNullOfOrNull { UberSelectors.ETA.find(it) }?.value ?: return null
        val fareInr = AmountParser.amounts(fare).singleOrNull() ?: return null
        return Quote(labelOf(label, selector), fare, fareInr, eta)
    }

    /** A named checkout button must match the quoted ride. A generic button needs a selected row. */
    private fun requestFor(screen: ScreenSnapshot, quote: Quote): String? {
        val button = screen.findText(UberSelectors.REQUEST_BUTTON) ?: return null
        val label = labelOf(button, UberSelectors.REQUEST_BUTTON)
        val namedRide = label.substringAfter(' ', "")
        if (rideKey(namedRide) == rideKey(quote.ride)) return label
        if (!GENERIC_REQUEST.matches(label)) return null
        val ride = screen.findText(rideName(quote.ride)) ?: return null
        val row = screen.clickableSelfOrAncestor(ride) ?: ride
        return label.takeIf { row.selected || row.checked == true || ride.selected || ride.checked == true }
    }

    private fun rideName(label: String) = Regex("^" + Regex.escape(label) + "$", RegexOption.IGNORE_CASE)

    private fun rideKey(label: String): String = label.lowercase().filterNot(Char::isWhitespace).removePrefix("uber")

    private fun ScreenSnapshot.isPickupStage(): Boolean = has(UberSelectors.PICKUP_STAGE) && has(UberSelectors.PICKUP_CONFIRM)

    /** True when the payment row's label is Cash. */
    private fun saysCash(payment: ScreenNode): Boolean =
        UberSelectors.CASH_OPTION.containsMatchIn(labelOf(payment, UberSelectors.PAYMENT_ROW))

    private fun saysCash(screen: ScreenSnapshot): Boolean =
        screen.findText(UberSelectors.PAYMENT_ROW)?.let(::saysCash) == true

    /** Whichever of [node]'s text and desc [selector] matches, trimmed. */
    private fun labelOf(node: ScreenNode, selector: Regex): String =
        (if (selector.containsMatchIn(node.text)) node.text else node.desc).trim()

    private fun ScreenSnapshot.has(selector: Regex): Boolean = findText(selector) != null

    private companion object {
        const val UBER_PACKAGE = "com.ubercab"
        val GENERIC_REQUEST = Regex("(?i)^(request|book)( a ride| now)?$")

        /** How long Uber has to show that it is finding a ride once the request is pressed. */
        const val SEARCHING_TIMEOUT_MS = 15_000L

        /** The executor's reason for a node that changed or moved before the tap (CH-11's A11yActionExecutor). */
        const val STALE_NODE = "stale_node"
    }
}

/** Ends a ride early with [outcome]: thrown by the steps and caught in [UberRideFlow.run]. Not an error, so no stack trace. */
private class End(val outcome: TaskOutcome) : RuntimeException(null, null, false, false)
