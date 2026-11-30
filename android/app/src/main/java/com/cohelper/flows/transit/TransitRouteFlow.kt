package com.cohelper.flows.transit

import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Lang
import com.cohelper.core.model.RouteSlots
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.model.decodeSlots
import com.cohelper.core.ports.BlockReason
import com.cohelper.core.ports.GuardedExecutor
import com.cohelper.core.ports.OverlayUi
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.ScreenReader
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.core.screen.findText
import com.cohelper.core.screen.waitFor

/**
 * The transit route flow (CH-20), the executor for the ROUTE intent ("Metro se Rajiv Chowk kaise jaun?").
 * It opens Google Maps directions through a [MapsLinks] URL and reads back the first trip time.
 *
 * 1. The URL goes through [guarded], like every action. Opening a URL needs no consent.
 * 2. It waits until Maps is on screen. Maps opens before its trip list has loaded, so the flow keeps
 *    reading the screen until a trip time shows, for at most [waitTimeoutMs] in all.
 * 3. The trip time comes from the first node matching `(\d+)\s*min`, such as "32 min", and keeps an hour
 *    part ("1 hr 5 min"). Maps on screen with no trip time when the time runs out still counts as done,
 *    with the time left out ("").
 *
 * Maps never showing up in that time is Failed("screen_not_found", TRY_AGAIN). Every exit clears the
 * banner and the highlight.
 */
class TransitRouteFlow(
    private val reader: ScreenReader,
    private val guarded: GuardedExecutor,
    private val phrases: Phrases,
    private val overlay: OverlayUi,
    private val waitTimeoutMs: Long = 10_000,
) : TaskExecutor {

    override suspend fun run(task: TaskContext): TaskOutcome = try {
        openAndRead(task)
    } finally {
        overlay.showBanner(null)
        overlay.highlight(null)
    }

    private suspend fun openAndRead(task: TaskContext): TaskOutcome {
        val lang = task.lang
        val slots = try {
            task.slots.decodeSlots<RouteSlots>()
        } catch (e: IllegalArgumentException) { // a SerializationException: these slots are not a route
            null
        }
        if (slots == null || slots.to_query.isBlank()) return failed("no_destination", PhraseKey.TRY_AGAIN, lang)
        val current = reader.snapshot() ?: return failed("no_screen", PhraseKey.SERVICE_OFF, lang)

        val url = MapsLinks.directions(slots.from_query, slots.to_query, slots.mode)
        val opened = guarded.perform(AgentAction.OpenUrl(url), current, task)
        when (opened.outcome) {
            StepOutcome.OK -> Unit
            StepOutcome.FAILED -> return failed("open_failed", PhraseKey.TRY_AGAIN, lang)
            StepOutcome.BLOCKED -> return blocked(opened.blockReason, lang)
            StepOutcome.DENIED -> return failed("denied", PhraseKey.CANCELLED_OK, lang)
            StepOutcome.REHEARSAL_STOP -> return TaskOutcome.RehearsalComplete(phrases.get(PhraseKey.REHEARSAL_DONE, lang))
            StepOutcome.STOPPED -> return TaskOutcome.Stopped
        }

        // The last screen read decides. Maps with a trip time ends the wait at once; Maps without one when
        // the time runs out still counts. (When the wait ends early, waitFor returns that same screen.)
        var maps: ScreenSnapshot? = null
        reader.waitFor(waitTimeoutMs) { screen ->
            maps = screen.takeIf { it.pkg == MAPS_PACKAGE }
            maps?.findText(ROUTE_TIME) != null
        }
        val routes = maps ?: return failed("screen_not_found", PhraseKey.TRY_AGAIN, lang)
        return TaskOutcome.Done(
            phrases.get(PhraseKey.ROUTE_OPENED, lang, slots.to_query, tripTime(routes)),
            "Opened ${slots.mode} directions to ${slots.to_query}",
        )
    }

    /** The first trip time on [screen], or "" when none shows. */
    private fun tripTime(screen: ScreenSnapshot): String {
        val node = screen.findText(ROUTE_TIME) ?: return ""
        val label = if (ROUTE_TIME.containsMatchIn(node.text)) node.text else node.desc
        return TRIP_TIME.find(label)?.value.orEmpty()
    }

    /** The phrase follows the block reason, as in the agent loop (CH-17). */
    private fun blocked(reason: BlockReason?, lang: Lang): TaskOutcome {
        val phrase = when (reason) {
            BlockReason.PAYMENT_SCREEN, BlockReason.BLOCKED_APP, BlockReason.BLOCKED_URL -> PhraseKey.NOT_ALLOWED_PAYMENT
            BlockReason.CASH_NOT_SELECTED -> PhraseKey.CASH_UNAVAILABLE
            BlockReason.OVER_CAP -> PhraseKey.OVER_CAP
            else -> PhraseKey.TRY_AGAIN
        }
        return failed(reason?.name?.lowercase() ?: "blocked", phrase, lang)
    }

    private fun failed(reason: String, phrase: PhraseKey, lang: Lang) =
        TaskOutcome.Failed(reason, phrases.get(phrase, lang))

    private companion object {
        const val MAPS_PACKAGE = "com.google.android.apps.maps"

        /** A node showing a trip time, such as "32 min". */
        val ROUTE_TIME = Regex("(\\d+)\\s*min")

        /**
         * The trip time inside that node's label, with its hour part when there is one: "1 hr 5 min" rather
         * than "5 min", and "32 min" out of a whole sentence such as "Trip 1 of 3, 32 minutes, Blue Line".
         */
        val TRIP_TIME = Regex("(?:\\d+\\s*(?:hours?|hrs?|h)\\s*)?\\d+\\s*min")
    }
}
