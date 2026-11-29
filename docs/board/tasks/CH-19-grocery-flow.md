---
id: CH-19
title: Grocery flow with Cash on Delivery
status: done
priority: P0
lane: android-flows
suggested_owner: teammate-a
owner: agent:claude-ch-19
estimate: L
depends_on: [CH-02, CH-04, CH-10]
owns_paths: [android/app/src/main/java/com/cohelper/flows/grocery/, android/app/src/test/java/com/cohelper/flows/grocery/]
---

# CH-19: Grocery flow with Cash on Delivery

**Goal:** Demo flow 2, as a scripted executor. It orders groceries in Blinkit or Zepto:
- Search for each item and add it.
- Open the cart and read the items and total aloud.
- Make sure Cash on Delivery is selected.
- Get two "yes" answers, then place the order.

In rehearsal mode it stops one tap before "Place order".

**Read first:** plan › Global Constraints, Android ports (including the Consent pattern); `docs/research/device-spike.md` (CH-04). Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create in `flows/grocery/`: `GroceryApp.kt`, `GrocerySelectors.kt`, `GroceryFlow.kt`
- Modify: `flows/grocery/GroceryModule.kt`
- Test in `flows/grocery/`: `GrocerySelectorsTest.kt`, `GroceryFlowTest.kt`

**Interfaces**
- Consumes: the same as CH-18, plus `GrocerySlots` and `GroceryItem`.
- Produces:
  - `enum class GroceryApp(val pkg: String, val label: String) { BLINKIT("com.grofers.customerapp", "Blinkit"), ZEPTO("com.zeptoconsumerapp", "Zepto") }`, with the package names corrected from CH-04 if they differ.
  - `class GrocerySelectors(val app: GroceryApp)`, one instance per app. Starting values match the synthetic Blinkit screens; correct them from the real dumps (override per app where they differ) and note each change in the Log:
```kotlin
class GrocerySelectors(val app: GroceryApp) {
  val SEARCH_ENTRY = Regex("(?i)search")
  val ADD_BUTTON = Regex("(?i)^add$")
  val QTY_PLUS = Regex("(?i)^\\+$|increase")
  val CART_BUTTON = Regex("(?i)view cart|go to cart|^cart$")
  val CART_MARKER = Regex("(?i)to pay|bill details")
  val PAYMENT_ROW = Regex("(?i)payment|pay using|cash on delivery|^upi$")
  val COD_OPTION = Regex("(?i)^(cash on delivery|pay on delivery|cash)$")
  val PLACE_ORDER = Regex("(?i)^(place order|order now)")
  val ORDER_PLACED_MARKER = Regex("(?i)order (placed|confirmed)|arriving in")
  val TOTAL = Regex("(?i)to pay\\s*₹\\s?[0-9][0-9,]*")
}
```
  - `class GroceryFlow(reader: ScreenReader, guarded: GuardedExecutor, consent: Consent, phrases: Phrases, overlay: OverlayUi, installedApps: () -> List<String>, waitTimeoutMs: Long = 12_000) : TaskExecutor`.
- Behaviour:
  1. **Pick the app.**
     - Use `slots.app` when that app is installed.
     - Otherwise use Blinkit if installed, then Zepto.
     - With neither installed, return `Failed("no_grocery_app", TRY_AGAIN)`.
  2. **Open it.** `open_app`.
  3. **Add each item, in order:**
     1. Tap `SEARCH_ENTRY`.
     2. Type the item name with `submit = true`.
     3. Wait for an `ADD_BUTTON`.
     4. Tap the ADD in the first result row whose text contains the item name, ignoring case. If no row matches, tap the first ADD and log it.
     5. Tap `QTY_PLUS` `(qty rounded up) - 1` times.
  4. **Open the cart.** Tap `CART_BUTTON` and wait for `CART_MARKER`. Read the item names in the cart and `TOTAL`.
  5. **Make sure it is Cash on Delivery.**
     - If the payment row does not match `COD_OPTION`, tap it, wait for `COD_OPTION`, tap that, and return to the cart.
     - If it still is not Cash on Delivery, return `Failed("cash_unavailable", CASH_UNAVAILABLE)` without asking for consent.
  6. **Ask twice.** `consent.obtain(task, ORDER, CART_SUMMARY(lang, itemsJoined, totalText), totalInr)`. A false answer returns `Failed("denied", CANCELLED_OK)`.
  7. **Place the order.** Tap `PLACE_ORDER` through `guarded`.
     - REHEARSAL_STOP returns `RehearsalComplete(REHEARSAL_DONE)`.
     - OK waits for `ORDER_PLACED_MARKER`, then returns `Done(ORDER_PLACED(lang, app.label), "Order placed in <app>: <items>, <total>, cash on delivery")`.
  8. **Time-outs.** Any wait that times out returns `Failed("screen_not_found", TRY_AGAIN)`.

**Steps**
- [x] 1. Write the failing `GrocerySelectorsTest`. Each selector matches its node on the Blinkit screens from `Fixtures.preferReal` (`blinkit-search-results`, `blinkit-cart-cod`), and on Zepto's real dumps when they exist.
- [x] 2. Write the failing `GroceryFlowTest`, using `FixturePhone` with transitions between the grocery screens and a `FakeGuardedExecutor`:
```kotlin
@Test fun searchAddAndCartReadback() = runTest {
  consent.answers += true
  assertTrue(flow(installed = listOf(BLINKIT.pkg)).run(groceryTask(items = listOf(GroceryItem("capsicum", 1.0, "kg")))) is TaskOutcome.RehearsalComplete)
  assertTrue(phone.performed.any { it is AgentAction.Type && it.text == "capsicum" && it.submit })
  assertTrue(consent.lastSummary().contains("₹45"))
}
@Test fun codSelectedBeforePlaceOrder() = runTest { /* consent is asked only after the cart shows Cash on Delivery */ }
@Test fun noCodFailsBeforeOrder() = runTest { /* cart-upi-only, picker without COD -> Failed("cash_unavailable", CASH_UNAVAILABLE); consent never asked */ }
@Test fun prefersRequestedApp() = runTest { /* slots.app = "zepto", both installed -> OpenApp(ZEPTO.pkg) */ }
@Test fun fallsBackToInstalledApp() = runTest { /* slots.app = "zepto", only Blinkit installed -> OpenApp(BLINKIT.pkg) */ }
@Test fun multipleItemsAddedInOrder() = runTest { /* two items -> two Type actions, in slot order */ }
@Test fun noGroceryAppFails() = runTest { /* nothing installed -> Failed("no_grocery_app", TRY_AGAIN); nothing performed */ }
```
- [x] 3. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.flows.grocery.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [x] 4. Fill in `GroceryModule`: `executor`, plus the debug action "Grocery rehearsal: 1 kg capsicum".
- [x] 5. Ask the human to approve the commit `feat(flows): grocery flow with cash on delivery`.

**Done when**
- All grocery tests pass.
- Every selector change made for the real dumps is in the Log.

## Log
- 2026-11-28 05:01 gaps found while writing the CH-01 screens: (1) QTY_PLUS exists only on blinkit-cart-cod; after ADD, no synthetic search screen shows a stepper, so a FixturePhone test with qty above 1 needs a hand-built snapshot or a real dump; (2) no synthetic screen shows an order-placed state, so ORDER_PLACED_MARKER cannot be matched against the synthetic fixtures. Blinkit nodes have blank resource-ids except the EditTexts
- 2026-11-28 05:42 from CH-02: installed apps come from AppGraph.installedApps; ScreenSnapshot.pkg and OpenApp.pkg; pass propagateExecutorFailures = true to FakeGuardedExecutor where a no_transition must fail
- 2026-11-28 06:08 from CH-10 (merged 3066786): use openApp(pkg) for opening the grocery app, typeInto(regex) for the search field, Fixtures.preferReal for real-or-synthetic screens, and propagateExecutorFailures = true where a no_transition must fail
- 2026-11-28 06:16 from CH-16 (merged 63cd801): after consent.obtain, pass the task with ORDER added to confirmationsGranted into guarded.perform; always continue with result.task; select Cash on Delivery before Place order. Watch out: the grocery final-button pattern's leading 'pay' also matches rows like 'Payment method', 'Pay using UPI' and 'Pay on delivery', so tapping one through the guarded executor asks for consent; check the real dumps
- 2026-11-28 06:16 claimed by agent:claude-ch-19 (forced)
- 2026-11-28 06:16 force-started by agent:claude-lead (the human asked the lead to be proactive): CH-04 is blocked on the human's phone setup, and this card falls back to the synthetic screens by design (Fixtures.preferReal), so it is built against synthetic dumps now and its selectors are re-checked against the real dumps when CH-04 lands. Worktree .worktrees/ch-19-grocery-flow on branch ch-19-grocery-flow (from main f364906); the agent stages, the lead commits and merges
- 2026-11-28 06:38 from CH-11: submit_unsupported means the text is typed but the keyboard has no Search/Go/Done/Enter key (or it is not English), so tap the first suggestion; a node with no resId and no text or desc (such as a Blinkit product card) can never be found again, so tap its name or use tap_xy
- 2026-11-28 06:58 agent done: GroceryFlowTest 29 and GrocerySelectorsTest 17 (+2 Zepto real-dump checks skipped until CH-04); full suite 602 and lint clean in its files. One test runs CH-16's real guarded executor: consent asked once (cart summary), Place order ends in REHEARSAL_STOP. Handles submit_unsupported (tap the matching row's ADD or the first suggestion), stale_node (retry once on a fresh screen, re-checking total and COD before a retried Place order), and never taps a bare card. Grams and millilitres round to packs; an unconfirmed order returns Done with a 'no confirmation seen' summary so the parent never orders twice. The agent staged; the lead committed and merged 2b41c71
- 2026-11-28 06:59 status -> done: merged to main as 2b41c71; lead verified in a worktree pinned at 2b41c71: full unit suite and assembleDebug, tests 690 passed, 0 failed (2 Zepto real-dump checks skipped by design); branch and worktree deleted. Selectors are synthetic guesses: the real-dump pass is on CH-04 and CH-51; the 'pay' pattern flag is on CH-50
