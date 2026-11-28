package com.cohelper.flows.grocery

import com.cohelper.a11y.exec.A11yActionExecutor
import com.cohelper.core.model.AgentAction
import com.cohelper.core.model.Category
import com.cohelper.core.model.GroceryItem
import com.cohelper.core.model.GrocerySlots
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
import com.cohelper.core.ports.StepOutcome
import com.cohelper.core.ports.StepResult
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.core.screen.clickableSelfOrAncestor
import com.cohelper.core.screen.waitFor
import com.cohelper.flows.grocery.GrocerySelectors.Total
import com.cohelper.rules.CashDetector
import com.cohelper.rules.ConsequentialMatcher
import kotlin.math.ceil

/**
 * Demo flow 2 (CH-19), the executor for the GROCERY intent ("Ek kilo shimla mirch mangwa do"): it orders
 * in Blinkit or Zepto, paying by Cash on Delivery, after the parent's two yeses.
 *
 * 1. Picks the app: slots.app when it is installed, else Blinkit, else Zepto. Neither installed is
 *    Failed("no_grocery_app", TRY_AGAIN), with nothing done.
 * 2. Opens it. For each item, in order: taps the search entry, types the name with submit, taps the ADD in
 *    the first result row naming the item (the first ADD when none does, with a [logStep] note), then taps
 *    "+" until the row holds [packsFor] packs.
 * 3. Opens the cart and makes sure it pays by Cash on Delivery. When the payment row shows another method,
 *    it taps the row, picks Cash on Delivery and comes back, pressing Back if the picker stays open. Still no
 *    Cash on Delivery is Failed("cash_unavailable", CASH_UNAVAILABLE), and nobody is asked anything.
 * 4. Reads the item names (one per stepper row) and the total, then asks [consent] for the ORDER with
 *    CART_SUMMARY: two yeses. A no is Failed("denied", CANCELLED_OK).
 * 5. Taps Place order through [guarded] with ORDER granted. In rehearsal the rules stop that tap
 *    (REHEARSAL_STOP): RehearsalComplete. Otherwise it waits for the order confirmation: Done(ORDER_PLACED).
 *
 * Money safety beyond the card:
 * - A total over the spending cap fails before asking (the rules would block Place order anyway), and so
 *   does a Cash on Delivery cart that the rules' own cash check (CashDetector) does not accept.
 * - Place order is tapped only while the cart shows the total and the payment the parent agreed to;
 *   otherwise Failed("cart_changed", TRY_AGAIN).
 * - A payment tap the rules would take for a final button is never sent. CH-16's grocery pattern counts any
 *   label starting with "pay" ("Pay using UPI", "Pay on delivery"), and such a tap would bring a confusing
 *   consent question or a block. The flow taps a control in the row the rules do not count as final, or,
 *   with none, ends with cash_unavailable and a [logStep] note.
 * - A Place order that went through but shows no recognised confirmation is Done with DONE_GENERIC and an
 *   English summary saying so, never "try again", which could order twice.
 *
 * The real executor (CH-11):
 * - Every tap goes to a node it can find again by fingerprint (a resource-id, text or desc), never a bare
 *   container such as a product card.
 * - A step answered "stale_node" is retried once, on a fresh screen with the node found again.
 * - A search answered "submit_unsupported" (typed, but no keyboard key could send it, as on Android 10)
 *   carries on with the results already shown, or taps the first suggestion naming the item.
 *
 * Every wait gives up after [waitTimeoutMs] with Failed("screen_not_found", TRY_AGAIN). Every exit clears
 * the banner and the highlight.
 */
class GroceryFlow(
    private val reader: ScreenReader,
    private val guarded: GuardedExecutor,
    private val consent: Consent,
    private val phrases: Phrases,
    private val overlay: OverlayUi,
    private val installedApps: () -> List<String>,
    private val waitTimeoutMs: Long = 12_000,
    /** Notes about steps that went differently than asked; GroceryModule puts them in the family log. */
    private val logStep: (TaskContext, String) -> Unit = { _, _ -> },
) : TaskExecutor {

    override suspend fun run(task: TaskContext): TaskOutcome = try {
        start(task)
    } catch (abort: Abort) {
        abort.outcome
    } finally {
        overlay.showBanner(null)
        overlay.highlight(null)
    }

    private suspend fun start(task: TaskContext): TaskOutcome {
        val slots = try {
            task.slots.decodeSlots<GrocerySlots>()
        } catch (e: IllegalArgumentException) { // a SerializationException: these slots are not a grocery order
            return failed(task, "bad_slots", PhraseKey.TRY_AGAIN)
        }
        val items = slots.items.filter { it.name.isNotBlank() }
        if (items.isEmpty()) return failed(task, "no_items", PhraseKey.TRY_AGAIN)
        val app = pickGroceryApp(slots.app, installedApps()) ?: return failed(task, "no_grocery_app", PhraseKey.TRY_AGAIN)
        val screen = reader.snapshot() ?: return failed(task, "no_screen", PhraseKey.SERVICE_OFF)
        return Order(task, app).place(screen, items)
    }

    private fun failed(task: TaskContext, reason: String, phrase: PhraseKey) =
        TaskOutcome.Failed(reason, phrases.get(phrase, task.lang))

    /** Ends the order early with [outcome]; [run] catches it. */
    private class Abort(val outcome: TaskOutcome) : Exception(null, null, false, false)

    /** One order in one app. [task] follows every step's result.task (step count, granted confirmations). */
    private inner class Order(private var task: TaskContext, private val app: GroceryApp) {

        private val sel = GrocerySelectors(app)

        suspend fun place(start: ScreenSnapshot, items: List<GroceryItem>): TaskOutcome {
            overlay.showBanner(app.label)
            val opened = perform(AgentAction.OpenApp(app.pkg), start)
            if (opened.outcome == StepOutcome.FAILED) throw abort("open_failed", PhraseKey.TRY_AGAIN)
            opened.orAbort()
            val added = items.map { addItem(it) }.filterNotNull()

            act(awaitScreen { sel.cartButton(it) != null }, sel::cartButton) { AgentAction.Tap(it.id) }.orAbort()
            val cart = payByCashOnDelivery(awaitScreen(sel::cartReady))
            val total = sel.total(cart) ?: throw abort("screen_not_found", PhraseKey.TRY_AGAIN)
            val asked = items.map { it.name.trim() }
            val itemsText = sel.cartItemNames(cart, asked + added).ifEmpty { added }.ifEmpty { asked }.joinToString(", ")
            overlay.showBanner("${app.label}: ${total.text}")
            if (total.inr > task.spendingCapInr) throw abort("over_cap", PhraseKey.OVER_CAP)

            val summary = phrases.get(PhraseKey.CART_SUMMARY, task.lang, itemsText, total.text)
            if (!consent.obtain(task, Category.ORDER, summary, total.inr)) throw abort("denied", PhraseKey.CANCELLED_OK)
            task = task.copy(confirmationsGranted = task.confirmationsGranted + Category.ORDER)

            val ready = awaitScreen { sel.cartReady(it) && sel.placeOrderButton(it) != null }
            val placed = act(ready, sel::placeOrderButton, check = { stillAgreed(it, total) }) { AgentAction.Tap(it.id) }
            return when (placed.outcome) {
                StepOutcome.REHEARSAL_STOP -> TaskOutcome.RehearsalComplete(phrases.get(PhraseKey.REHEARSAL_DONE, task.lang))
                StepOutcome.OK -> confirmation("$itemsText, ${total.text}, cash on delivery")
                else -> outcomeOf(placed)
            }
        }

        /** Searches for [item], adds the product of the row naming it and taps "+" up to the packs asked. Returns the product name. */
        private suspend fun addItem(item: GroceryItem): String? {
            val name = item.name.trim()
            overlay.showBanner("${app.label}: $name")
            act(awaitScreen { sel.searchEntry(it) != null }, sel::searchEntry) { AgentAction.Tap(it.id) }.orAbort()
            val typed = act(awaitScreen { sel.searchField(it) != null }, sel::searchField) { AgentAction.Type(it.id, name, submit = true) }
            if (typed.failedWith(A11yActionExecutor.SUBMIT_UNSUPPORTED)) useResultsOrSuggestion(name) else typed.orAbort()

            // Results from the previous item can still be on screen, so the first ADD is taken only after the wait.
            val results = reader.waitFor(waitTimeoutMs) { inApp(it) && sel.productFor(it, name) != null }
                ?: reader.snapshot()?.takeIf { inApp(it) && sel.firstProduct(it) != null }
                ?: throw abort("screen_not_found", PhraseKey.TRY_AGAIN)
            val named = sel.productFor(results, name)
            val product = named ?: checkNotNull(sel.firstProduct(results)).also {
                logStep(task, "No ${app.label} result named \"$name\", so the first result was added: ${it.name ?: "unnamed"}")
            }
            val findAdd: (ScreenSnapshot) -> ScreenNode? =
                if (named != null) { s -> sel.productFor(s, name)?.add } else { s -> sel.firstProduct(s)?.add }
            act(results, findAdd) { AgentAction.Tap(it.id) }.orAbort()

            repeat(packsFor(item) - 1) {
                val screen = awaitScreen { sel.plusFor(it, product.name) != null }
                act(screen, { sel.plusFor(it, product.name) }) { AgentAction.Tap(it.id) }.orAbort()
            }
            return product.name
        }

        /**
         * The name is typed but no keyboard key could send it (CH-11's submit_unsupported): carry on when the
         * results already show a row naming the item, else tap the first suggestion that names it.
         */
        private suspend fun useResultsOrSuggestion(name: String) {
            val screen = awaitScreen { sel.productFor(it, name) != null || sel.suggestionFor(it, name) != null }
            if (sel.productFor(screen, name) != null) return
            act(screen, { sel.suggestionFor(it, name) }) { AgentAction.Tap(it.id) }.orAbort()
        }

        /** The cart once it pays by Cash on Delivery. Nobody is asked anything on the way. */
        private suspend fun payByCashOnDelivery(cart: ScreenSnapshot): ScreenSnapshot {
            if (sel.paymentSaysCod(cart)) {
                return cart.takeIf(CashDetector::cashSelected)
                    ?: throw cashUnavailable("${app.label}'s payment row names Cash on Delivery, but the rules' cash check does not see it selected, so nothing was asked")
            }
            if (sel.paymentRow(cart) == null) throw cashUnavailable()
            val rowTap: (ScreenSnapshot) -> ScreenNode? = { s -> sel.paymentRow(s)?.let { nonFinalTap(s, it) } }
            if (rowTap(cart) == null) {
                throw cashUnavailable("${app.label} does not show Cash on Delivery, and its payment row is a final button for the rules or has nothing to tap, so it was left alone")
            }
            act(cart, rowTap) { AgentAction.Tap(it.id) }.orAbort()

            val picker = reader.waitFor(waitTimeoutMs) { inApp(it) && sel.codOptions(it).isNotEmpty() } ?: throw cashUnavailable()
            val codTap: (ScreenSnapshot) -> ScreenNode? = { s -> sel.codOptions(s).firstNotNullOfOrNull { nonFinalTap(s, it) } }
            if (codTap(picker) == null) {
                throw cashUnavailable("${app.label}'s Cash on Delivery option is a final button for the rules or has nothing to tap, so it was not chosen")
            }
            act(picker, codTap) { AgentAction.Tap(it.id) }.orAbort()
            return backToCart().takeIf(::paysCash) ?: throw cashUnavailable()
        }

        /** The cart after choosing a payment method: the picker usually closes by itself, else Back once. */
        private suspend fun backToCart(): ScreenSnapshot {
            reader.waitFor(minOf(waitTimeoutMs, PICKER_CLOSE_MS)) { inApp(it) && sel.cartReady(it) }?.let { return it }
            val picker = reader.snapshot() ?: throw abort("screen_not_found", PhraseKey.TRY_AGAIN)
            perform(AgentAction.Back, picker).orAbort()
            return awaitScreen(sel::cartReady)
        }

        /**
         * What to tap for [node] so the rules (CH-16) see no final button: [node], its clickable row, or a
         * clickable control inside that row; the first that CH-11 can find again and that
         * [ConsequentialMatcher] does not count as final. Null when there is none.
         */
        private fun nonFinalTap(s: ScreenSnapshot, node: ScreenNode): ScreenNode? {
            val row = s.clickableSelfOrAncestor(node) ?: node
            val candidates = listOf(node, row) + Tree(s).descendants(row).filter { it.clickable }
            return candidates.distinctBy { it.id }.firstOrNull { candidate ->
                candidate.findable() && s.clickableSelfOrAncestor(candidate) != null &&
                    ConsequentialMatcher.finalButton(s, candidate) == null
            }
        }

        /** Cash on Delivery, as the flow's selectors and the rules' own cash check both see it. */
        private fun paysCash(s: ScreenSnapshot): Boolean = sel.paymentSaysCod(s) && CashDetector.cashSelected(s)

        /** The parent agreed to this total and Cash on Delivery: anything else on screen stops the order. */
        private fun stillAgreed(s: ScreenSnapshot, total: Total) {
            if (sel.total(s)?.inr != total.inr || !paysCash(s)) throw abort("cart_changed", PhraseKey.TRY_AGAIN)
        }

        /** After a real Place order: Done(ORDER_PLACED) once the confirmation shows. */
        private suspend fun confirmation(order: String): TaskOutcome {
            val confirmed = reader.waitFor(waitTimeoutMs) { inApp(it) && sel.orderPlaced(it) } != null
            if (confirmed) return TaskOutcome.Done(phrases.get(PhraseKey.ORDER_PLACED, task.lang, app.label), "Order placed in ${app.label}: $order")
            return TaskOutcome.Done(
                phrases.get(PhraseKey.DONE_GENERIC, task.lang),
                "Place order pressed in ${app.label} ($order), but no order confirmation was seen; please check the app",
            )
        }

        /**
         * Performs [action] on the node [find] picks in [screen]. When CH-11 answers stale_node (the node moved
         * or went), it reads a fresh screen, finds the node again and tries once more. [check] runs on each
         * screen before anything is done on it.
         */
        private suspend fun act(
            screen: ScreenSnapshot,
            find: (ScreenSnapshot) -> ScreenNode?,
            check: (ScreenSnapshot) -> Unit = {},
            action: (ScreenNode) -> AgentAction,
        ): StepResult {
            check(screen)
            val node = find(screen) ?: throw abort("screen_not_found", PhraseKey.TRY_AGAIN)
            val first = perform(action(node), screen)
            if (!first.failedWith(A11yActionExecutor.STALE_NODE)) return first
            val fresh = awaitScreen { find(it) != null }
            check(fresh)
            return perform(action(checkNotNull(find(fresh))), fresh)
        }

        private suspend fun perform(action: AgentAction, screen: ScreenSnapshot): StepResult =
            guarded.perform(action, screen, task).also { task = it.task }

        /** The first screen of the app for which [predicate] holds; screen_not_found after [waitTimeoutMs]. */
        private suspend fun awaitScreen(predicate: (ScreenSnapshot) -> Boolean): ScreenSnapshot =
            reader.waitFor(waitTimeoutMs) { inApp(it) && predicate(it) } ?: throw abort("screen_not_found", PhraseKey.TRY_AGAIN)

        private fun inApp(s: ScreenSnapshot): Boolean = s.pkg == app.pkg

        private fun StepResult.failedWith(note: String): Boolean = outcome == StepOutcome.FAILED && this.note == note

        private fun StepResult.orAbort(): StepResult = if (outcome == StepOutcome.OK) this else throw Abort(outcomeOf(this))

        private fun outcomeOf(result: StepResult): TaskOutcome = when (result.outcome) {
            StepOutcome.STOPPED -> TaskOutcome.Stopped
            StepOutcome.DENIED -> failed(task, "denied", PhraseKey.CANCELLED_OK)
            StepOutcome.REHEARSAL_STOP -> TaskOutcome.RehearsalComplete(phrases.get(PhraseKey.REHEARSAL_DONE, task.lang))
            StepOutcome.BLOCKED -> blocked(result.blockReason)
            StepOutcome.FAILED, StepOutcome.OK -> failed(task, "action_failed", PhraseKey.TRY_AGAIN)
        }

        /** The phrase follows the block reason, as in the agent loop (CH-17) and the transit flow (CH-20). */
        private fun blocked(reason: BlockReason?): TaskOutcome {
            val phrase = when (reason) {
                BlockReason.PAYMENT_SCREEN, BlockReason.BLOCKED_APP, BlockReason.BLOCKED_URL -> PhraseKey.NOT_ALLOWED_PAYMENT
                BlockReason.CASH_NOT_SELECTED -> PhraseKey.CASH_UNAVAILABLE
                BlockReason.OVER_CAP -> PhraseKey.OVER_CAP
                else -> PhraseKey.TRY_AGAIN
            }
            return failed(task, reason?.name?.lowercase() ?: "blocked", phrase)
        }

        private fun abort(reason: String, phrase: PhraseKey) = Abort(failed(task, reason, phrase))

        private fun cashUnavailable(note: String? = null): Abort {
            if (note != null) logStep(task, note)
            return abort("cash_unavailable", PhraseKey.CASH_UNAVAILABLE)
        }
    }

    private companion object {
        /** How long a payment picker may take to close by itself before the flow presses Back. */
        const val PICKER_CLOSE_MS = 3_000L
    }
}

/** The app to order in: [requested] ("blinkit", "zepto", "any") when it is installed, else Blinkit, else Zepto. */
internal fun pickGroceryApp(requested: String, installed: List<String>): GroceryApp? {
    val wanted = GroceryApp.fromSlot(requested)
    if (wanted != null && wanted.pkg in installed) return wanted
    return listOf(GroceryApp.BLINKIT, GroceryApp.ZEPTO).firstOrNull { it.pkg in installed }
}

/**
 * How many packs to add for [item]: its quantity rounded up (the card's rule, so "1 kg" is one pack), with
 * grams and millilitres counted in kilos and litres, so "500 g" is one pack rather than 500. At least 1.
 */
internal fun packsFor(item: GroceryItem): Int {
    val unit = item.unit?.trim()?.lowercase()
    val qty = if (unit in THOUSANDTHS) item.qty / 1000 else item.qty
    if (qty.isNaN() || qty <= 0) return 1
    return ceil(qty - 1e-9).coerceIn(1.0, Int.MAX_VALUE.toDouble()).toInt()
}

/** Units of a thousandth of a kilo or a litre. */
private val THOUSANDTHS = setOf("g", "gm", "gms", "gram", "grams", "ml", "millilitre", "millilitres", "milliliter", "milliliters")
