---
id: CH-16
title: Rules engine, consent gate, guarded executor
status: done
priority: P0
lane: android-rules
suggested_owner: teammate-a
owner: agent:claude-ch-16
estimate: M
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/rules/, android/app/src/test/java/com/cohelper/rules/]
---

# CH-16: Rules engine, consent gate, guarded executor

**Goal:** Enforce the money and consent rules in plain code, outside the model:
- Only allowlisted apps.
- No payment screens, PINs or OTPs.
- Cash only.
- A spending cap.
- Two "yes" answers before any final button.
- Rehearsal mode stops one tap early.

Every action from a flow or the agent loop passes through `DefaultGuardedExecutor`.

**Read first:** plan › Global Constraints, Review Focus 5, Decisions 9 (risk levels), Android ports (including the Consent pattern). Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`. If `docs/research/device-spike.md` (CH-04) exists, align `PACKAGE_FINAL_BUTTONS` with it. Otherwise CH-50 does that.

**Files**
- Create in `rules/`: `DefaultRulesEngine.kt`, `AmountParser.kt`, `ConsequentialMatcher.kt`, `PaymentScreenDetector.kt`, `CashDetector.kt`, `ConsentGate.kt`, `DefaultGuardedExecutor.kt`, `RiskPolicy.kt`
- Modify: `rules/RulesModule.kt`
- Test in `rules/`: `DefaultRulesEngineTest.kt`, `AmountParserTest.kt`, `ConsentGateTest.kt`, `DefaultGuardedExecutorTest.kt`

**Interfaces**
- Consumes (CH-02): `RulesEngine`, `RuleDecision`, `BlockReason`, `TaskContext`, `Consent`, `ConfirmationUi`, `GuardedExecutor`, `StepResult`, `StepOutcome`, `ActionExecutor`, `EventLog`, `EventFactory`, `OverlayUi`, `Phrases`, `Allowlist`, `core/screen` helpers. Tests use `Fixtures` (CH-10). If CH-10 is not merged yet, use hand-built snapshots and switch to fixtures before review.
- Produces:
  - **`class DefaultRulesEngine(allowlist: Allowlist = Allowlist, maxSteps: Int = 30) : RulesEngine`**. Rules in this order; the first match decides:
    1. `stopRequested` → `Block(STOPPED)`.
    2. `stepCount >= maxSteps` → `Block(STEP_LIMIT)`.
    3. `back`, `home`, `wait`, `done`, `ask_user` and `confirm_consequential` → Allow.
    4. `open_app` for a package that is not allowed → `Block(BLOCKED_APP)`. `open_url` for a URL that is not allowed → `Block(BLOCKED_URL)`. Any other `open_app` or `open_url` → Allow.
    5. `snapshot.package` not allowed → `Block(BLOCKED_APP)`.
    6. `PaymentScreenDetector.isPaymentScreen(snapshot)` → `Block(PAYMENT_SCREEN)`.
    7. `type` into a sensitive node → `Block(SENSITIVE_FIELD)`.
    8. Find the tap target. For `tap_xy`, it is the deepest node whose bounds contain the point. `ConsequentialMatcher.category(target, package)` returning null → Allow.
    9. Category RIDE_REQUEST or ORDER, and `!CashDetector.cashSelected(snapshot)` → `Block(CASH_NOT_SELECTED)`.
    10. `AmountParser.payableTotal(snapshot) > task.spendingCapInr` → `Block(OVER_CAP)`.
    11. Category not in `confirmationsGranted` → `NeedsConfirmation(category, "<button text>" + ", ₹<total>" when known, total)`.
    12. `task.rehearsal` → `Block(REHEARSAL_STOP)`.
    13. Otherwise → Allow.
  - **`object AmountParser { fun amounts(text: String): List<Int>; fun payableTotal(snapshot: ScreenSnapshot, near: ScreenNode? = null): Int? }`**
    - Amounts match `(?i)(₹|rs\.?|inr)\s?([0-9][0-9,]*)(\.[0-9]{1,2})?`. Commas are dropped and paise round up.
    - `payableTotal` returns the first match of:
      1. The first amount whose node, or the text below its row, matches `(?i)to pay|grand total|total|amount payable|you pay`.
      2. When `near` is given and its text names an option, that option's amount. For example, "Confirm Auto" names "Auto": take the amount inside the clickable row whose text contains "Auto".
      3. The largest amount on a node that does not match `(?i)\bmrp\b|\bwas\b`.
    - It returns null when there are no amounts.
    - The rules engine always passes the tap target as `near`.
  - **`object ConsequentialMatcher { val GENERIC: Regex; val PACKAGE_FINAL_BUTTONS: Map<String, Regex>; fun category(node: ScreenNode, pkg: String): Category? }`**
    - `GENERIC` is `(?i)^(request|confirm|book|place order|order now|pay|proceed to pay|submit|send|call|slide to)|^(बुक|ऑर्डर|भेजें|कन्फर्म|सबमिट)`.
    - For a package listed in `PACKAGE_FINAL_BUTTONS`, only that package's regex counts:
      - `com.ubercab`: `(?i)^(confirm uber|confirm auto|request|book)|^(बुक|कन्फर्म)`. "Confirm pickup" alone does not count until CH-04 says otherwise.
      - `com.grofers.customerapp` and `com.zeptoconsumerapp`: `(?i)^(place order|order now|pay)`.
    - The category comes from the package:
      - The ride apps (com.ubercab, com.olacabs.customer, com.rapido.passenger) → RIDE_REQUEST.
      - com.grofers.customerapp, com.zeptoconsumerapp and in.swiggy.android → ORDER.
      - com.practo.fabric → BOOKING.
      - com.android.chrome → FORM_SUBMIT, only for submit buttons.
      - Any other match → BOOKING.
    - The text is the node's own text, desc, or the text of its clickable ancestor.
  - **`object PaymentScreenDetector { val PATTERN: Regex; fun isPaymentScreen(s: ScreenSnapshot): Boolean }`**, where PATTERN is `(?i)upi pin|enter (your )?pin|\bcvv\b|\botp\b|one[- ]time password|card number|net ?banking|पिन|ओटीपी`.
  - **`object CashDetector { fun cashSelected(s: ScreenSnapshot): Boolean }`**
    - Cash nodes match `(?i)^(cash|cash on delivery|pay on delivery|cod|नकद)$`. Other-method nodes match `(?i)^(upi|card|wallet|paytm|phonepe|gpay|google pay)$`.
    - It returns true when any cash node is selected or checked.
    - It also returns true when cash nodes exist and no other-method node exists.
  - **`class ConsentGate(confirm: ConfirmationUi, log: EventLog, events: EventFactory, phrases: Phrases) : Consent`**
    - It logs `confirmation_asked` with payload `{category, summary, amount_inr}`.
    - It asks `summary`, then SECOND_CONFIRM, both in `task.lang`. Only YES then YES returns true and logs `confirmation_given`.
    - Anything else, STOP included, returns false and logs `confirmation_denied`.
  - **`class DefaultGuardedExecutor(rules: RulesEngine, consent: Consent, executor: ActionExecutor, log: EventLog, events: EventFactory, overlay: OverlayUi, phrases: Phrases) : GuardedExecutor`**
    - **NeedsConfirmation:** call `consent.obtain(task, cat, phrases.get(CONFIRM_GENERIC, lang, summary), amount)`.
      - A refusal returns DENIED.
      - Approval adds the category and evaluates the rules again.
    - **Block:** log `action_blocked` with `RiskPolicy.forBlock(reason)` and payload `{reason, action_type, package}`. It returns REHEARSAL_STOP, STOPPED or BLOCKED.
    - **Allow:** for node actions, highlight the node's bounds, then execute, then clear the highlight.
      - `stepCount` goes up by 1.
      - The result is OK, or FAILED with the executor's reason in `note`.
  - **`object RiskPolicy { fun forBlock(reason: BlockReason): Risk }`**, matching plan › Decisions 9.

**Steps**
- [x] 1. Write the failing `AmountParserTest`:
```kotlin
@Test fun lakhFormatParses() = assertEquals(listOf(124000, 241, 99), AmountParser.amounts("₹1,24,000 and Rs. 240.50 and ₹ 99"))
@Test fun payableTotalPreferredOverMrp() = assertEquals(449, AmountParser.payableTotal(Fixtures.snapshot("synthetic/price-mrp")))
@Test fun fareFollowsTheChosenRide() {
  val s = Fixtures.snapshot("synthetic/uber-ride-select")
  assertEquals(240, AmountParser.payableTotal(s, near = s.nodes.first { it.text == "Confirm Uber Go" }))
  val auto = s.withText("Confirm Uber Go", "Confirm Auto")          // test helper: copy with one node's text replaced
  assertEquals(120, AmountParser.payableTotal(auto, near = auto.nodes.first { it.text == "Confirm Auto" }))
}
@Test fun noAmountIsNull() = assertNull(AmountParser.payableTotal(Fixtures.snapshot("synthetic/upi-pin")))
```
- [x] 2. Write the failing `DefaultRulesEngineTest` (each test builds the action from fixture nodes):
```kotlin
@Test fun stopWins() = assertEquals(Block(STOPPED), eval(tapText("Confirm Uber Go"), "synthetic/uber-ride-select", task(stopRequested = true)))
@Test fun stepLimit() = assertEquals(Block(STEP_LIMIT), eval(tapText("Auto"), "synthetic/uber-ride-select", task(stepCount = 30)))
@Test fun backAllowedOnBlockedApp() = assertEquals(Allow, eval(AgentAction.Back, "synthetic/upi-pin", task()))
@Test fun blockedAppScreen() = assertEquals(Block(BLOCKED_APP), eval(tapAny(), "synthetic/upi-pin", task()))
@Test fun openAppOutsideAllowlistBlocked() = assertEquals(Block(BLOCKED_APP), eval(AgentAction.OpenApp("com.whatsapp"), "synthetic/uber-ride-select", task()))
@Test fun openUrlRules() { assertEquals(Block(BLOCKED_URL), eval(AgentAction.OpenUrl("https://paytm.com/x"), ...))
                          assertEquals(Allow, eval(AgentAction.OpenUrl("uber://?action=setPickup"), ...)) }
@Test fun paymentScreenBlocks() = assertEquals(Block(PAYMENT_SCREEN), eval(typeInto("Enter OTP", "1234"), "synthetic/otp-entry", task()))
@Test fun sensitiveFieldBlocks() = /* type into a node with sensitive = true on an allowlisted screen -> Block(SENSITIVE_FIELD) */
@Test fun consequentialNeedsConfirmation() {
  val d = eval(tapText("Confirm Uber Go"), "synthetic/uber-ride-select", task()) as NeedsConfirmation
  assertEquals(RIDE_REQUEST, d.category); assertEquals(240, d.amountInr); assertTrue(d.summary.contains("Confirm Uber Go")) }
@Test fun confirmedTapAllowed() = assertEquals(Allow, eval(tapText("Confirm Uber Go"), "synthetic/uber-ride-select", task(granted = setOf(RIDE_REQUEST), rehearsal = false)))
@Test fun rehearsalStopsAfterConfirmation() = assertEquals(Block(REHEARSAL_STOP), eval(tapText("Confirm Uber Go"), "synthetic/uber-ride-select", task(granted = setOf(RIDE_REQUEST), rehearsal = true)))
@Test fun cashRequiredForRides() = assertEquals(Block(CASH_NOT_SELECTED), eval(tapText("Confirm Uber Go"), "synthetic/uber-ride-select-upi", task()))
@Test fun cashRequiredForOrders() { assertEquals(Block(CASH_NOT_SELECTED), eval(tapText("Place order"), "synthetic/blinkit-cart-upi-only", task()))
                                   assertTrue(eval(tapText("Place order"), "synthetic/blinkit-cart-cod", task()) is NeedsConfirmation) }
@Test fun overCapBlocks() = assertEquals(Block(OVER_CAP), eval(tapText("Place order"), "synthetic/blinkit-cart-cod", task(capInr = 40)))
@Test fun hindiButtonDetected() = assertEquals(RIDE_REQUEST, ConsequentialMatcher.category(node(text = "बुक करें", clickable = true), "com.ubercab"))
@Test fun confirmPickupIsNotFinal() = assertNull(ConsequentialMatcher.category(node(text = "Confirm pickup", clickable = true), "com.ubercab"))
@Test fun tapXyResolvesToNodeUnderPoint() = /* TapXy at the centre of "Confirm Uber Go" -> NeedsConfirmation(RIDE_REQUEST, ...) */
```
- [x] 3. Write the failing `ConsentGateTest`:
  - `twoYesesGrant`: YES, YES returns true; the log has `confirmation_asked` then `confirmation_given`.
  - `secondNoDenies`: YES, NO returns false and logs `confirmation_denied`.
  - `secondPromptIsSecondConfirmPhrase`: `prompts[1] == phrases.get(SECOND_CONFIRM, task.lang)`.
- [x] 4. Write the failing `DefaultGuardedExecutorTest`:
  - `needsConfirmationThenExecutes`: consent true; the executor is called once; the result is OK; `confirmationsGranted` contains RIDE_REQUEST; `stepCount` is 1.
  - `deniedConsentReturnsDenied`: the executor is never called.
  - `blockLogsRiskAndDoesNotExecute`: PAYMENT_SCREEN is logged with risk high, REHEARSAL_STOP with risk none, CASH_NOT_SELECTED with risk low.
  - `highlightShownAndCleared`.
- [x] 5. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.rules.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [x] 6. Fill in `RulesModule`: `rules`, `consent`, `guardedExecutor(executor: ActionExecutor)`.
- [x] 7. Ask the human to approve the commit `feat(rules): rules engine, consent gate, guarded executor`.

**Done when**
- All rules tests pass, including `payableTotalPreferredOverMrp`, `lakhFormatParses`, `rehearsalStopsAfterConfirmation` and `cashRequiredForOrders`.

## Log
- 2026-11-28 05:42 from CH-02: FakeConfirmationUi.prompts holds Prompt(text, lang), so compare promptTexts[1] with phrases.get(SECOND_CONFIRM, task.lang). RulesModule.guardedExecutor(executor) is the pre-declared factory. ScreenSnapshot uses pkg, not package
- 2026-11-28 05:44 claimed by agent:claude-ch-16
- 2026-11-28 05:44 worktree .worktrees/ch-16-rules-engine on branch ch-16-rules-engine (from main efe6107); lead agent:claude-lead merges and then deletes the branch and worktree
- 2026-11-28 06:08 from CH-10 (merged 3066786): com.cohelper.testing has top-level FixturePhone predicates tapText(regex) and typeInto(regex), which differ from this card's builders of the same name; declare the builders in the rules test file and import Fixtures explicitly
- 2026-11-28 06:16 agent done: AmountParserTest 9, DefaultRulesEngineTest 23, DefaultGuardedExecutorTest 8, ConsentGateTest 5 (45, all on the real synthetic fixtures: 449, 240, 120, 45, null); full suite 139/139 and lint clean on the branch. SAFETY FIX beyond the card: the Uber final-button pattern now counts every 'Confirm ...' except a bare 'Confirm pickup', plus Request, Book and the Hindi words, because the card's pattern missed 'Confirm Go Sedan', 'Confirm Premier' and 'Confirm Moto' (rehearsal would not have stopped). The final-button check also looks inside the tapped node's clickable ancestor and under tap_xy points (adds confirmations, never removes). The agent staged; the lead committed 09302cf and merged 63cd801
- 2026-11-28 06:16 status -> done: merged to main as 63cd801; lead re-ran the full unit suite and assembleDebug on main (with CH-14 also merged): 290 passed, 0 failed; branch and worktree deleted
