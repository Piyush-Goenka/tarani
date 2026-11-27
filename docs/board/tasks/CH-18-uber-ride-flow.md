---
id: CH-18
title: Uber ride flow (Level 1)
status: todo
priority: P0
lane: android-flows
suggested_owner: teammate-a
owner: none
estimate: M
depends_on: [CH-02, CH-04, CH-10]
owns_paths: [android/app/src/main/java/com/cohelper/flows/uber/, android/app/src/test/java/com/cohelper/flows/uber/]
---

# CH-18: Uber ride flow (Level 1)

**Goal:** Demo flow 1, as a scripted executor. It books an Uber to a saved place: open Uber through the deep link, choose the ride type, make sure Cash is selected, read the fare and arrival time aloud, get two "yes" answers, and press the final button. In rehearsal mode it stops one tap before the request.

**Read first:**
- Plan: Global Constraints, Android ports (including the Consent pattern and the `core/screen` helpers).
- Spec: "Deep links shorten rides and routes".
- `docs/research/device-spike.md` (CH-04).

Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create in `flows/uber/`: `UberDeepLink.kt`, `UberSelectors.kt`, `UberRideFlow.kt`
- Modify: `flows/uber/UberModule.kt`
- Test in `flows/uber/`: `UberDeepLinkTest.kt`, `UberSelectorsTest.kt`, `UberRideFlowTest.kt`

**Interfaces**
- Consumes (CH-02): `ScreenReader`, `GuardedExecutor`, `Consent`, `SettingsStore`, `Phrases`, `OverlayUi`, `TaskExecutor`, `TaskOutcome`, `RideSlots`, `decodeSlots`, `waitFor`, `findText`, `clickableSelfOrAncestor`, `textBelow`.
- Consumes (CH-10, tests only): `FixturePhone`, `Fixtures.preferReal`.
- Consumes (CH-02 fakes): `FakeGuardedExecutor`, `FakeConsent`.
- Produces:
  - **`object UberDeepLink { fun build(place: SavedPlace): String }`.** The format is exactly `uber://?action=setPickup&pickup=my_location&dropoff[latitude]=<lat>&dropoff[longitude]=<lng>&dropoff[nickname]=<label>&dropoff[formatted_address]=<address>`. Label and address are percent-encoded (RFC 3986: a space becomes `%20`, a comma `%2C`), and the brackets stay literal.
  - **`object UberSelectors`**, with starting values matching the synthetic screens. Replace them with what the real dumps in `contracts/fixtures/screens/real/` show, and note every change in the Log:
```kotlin
object UberSelectors {
  val PICKUP_CONFIRM = Regex("(?i)^confirm pickup$")
  val RIDE_LIST_MARKER = Regex("(?i)choose a (ride|trip)")
  val RIDE_AUTO = Regex("(?i)^(uber )?auto$")
  val RIDE_CAR = Regex("(?i)^(uber ?go|go sedan|premier)$")
  val PAYMENT_ROW = Regex("(?i)^(cash|upi|paytm|card|payment)")
  val CASH_OPTION = Regex("(?i)^cash$")
  val REQUEST_BUTTON = Regex("(?i)^(confirm (uber go|auto|go sedan|premier)|request|book)")
  val SEARCHING_MARKER = Regex("(?i)finding your ride|looking for|connecting you")
  val POPUP_DISMISS = Regex("(?i)^(not now|skip|close|dismiss|later)$")
  val FARE = Regex("₹\\s?[0-9][0-9,]*")
  val ETA = Regex("(\\d+)\\s*min")
}
```
  - **`class UberRideFlow(reader: ScreenReader, guarded: GuardedExecutor, consent: Consent, settings: SettingsStore, phrases: Phrases, overlay: OverlayUi, waitTimeoutMs: Long = 12_000) : TaskExecutor`.**
- Behaviour:
  1. **Find the place.** Decode `RideSlots`. Match `place_label` against `settings.savedPlaces` by label, ignoring case. Failing that, take the first saved place whose label appears in `destination_query`. If nothing matches, return `Failed("place_unknown", PLACE_UNKNOWN(lang, destination_query))` and open nothing.
  2. **Open Uber.** `guarded.perform(OpenUrl(UberDeepLink.build(place)))`.
  3. **Get to the ride list.** Wait until `PICKUP_CONFIRM` or `RIDE_LIST_MARKER` is visible, tapping a `POPUP_DISMISS` node once if one appears first. If only `PICKUP_CONFIRM` shows, tap it and wait for `RIDE_LIST_MARKER`.
  4. **Choose the ride.** Tap the row for the requested type: `auto` uses `RIDE_AUTO` and `car` uses `RIDE_CAR`. For `any`, take `RIDE_AUTO`, or `RIDE_CAR` when there is no auto.
  5. **Make sure it is Cash.** If the payment row's text does not match `CASH_OPTION`, tap the payment row, wait for `CASH_OPTION`, tap it, and wait for `RIDE_LIST_MARKER` again. If it still is not Cash, return `Failed("cash_unavailable", CASH_UNAVAILABLE)`.
  6. **Read out the price.** `fareText` is the first `FARE` match in the chosen row, `fareInr` is its digits, and `etaText` is the first `ETA` match in the row.
  7. **Ask twice.** `consent.obtain(task, RIDE_REQUEST, RIDE_SUMMARY(lang, rideName, fareText, etaText), fareInr)`. A false answer returns `Failed("denied", CANCELLED_OK)`.
  8. **Press the final button.** Tap `REQUEST_BUTTON` through `guarded`.
     - REHEARSAL_STOP returns `RehearsalComplete(REHEARSAL_DONE)`.
     - BLOCKED returns a `Failed` whose phrase matches the block reason (see CH-17).
     - OK waits up to 15 s for `SEARCHING_MARKER`, then returns `Done(RIDE_BOOKED(lang, rideName, etaText), "Ride requested: <ride> to <place label>, <fareText>")`.
  9. **Time-outs.** Any wait that times out returns `Failed("screen_not_found", TRY_AGAIN)`.
  - Every exit clears the banner and the highlight.

**Steps**
- [ ] 1. Write the failing `UberDeepLinkTest`:
```kotlin
@Test fun encodesPlace() = assertEquals(
  "uber://?action=setPickup&pickup=my_location&dropoff[latitude]=28.6315&dropoff[longitude]=77.2167" +
  "&dropoff[nickname]=Hanuman%20Mandir&dropoff[formatted_address]=Hanuman%20Mandir%2C%20CP",
  UberDeepLink.build(SavedPlace("Hanuman Mandir", "Hanuman Mandir, CP", 28.6315, 77.2167)))
```
- [ ] 2. Write the failing `UberSelectorsTest`. Each selector matches its node in `Fixtures.preferReal(...)` for the screens it applies to: `PICKUP_CONFIRM` on `uber-after-deeplink`; `RIDE_LIST_MARKER`, `RIDE_AUTO`, `RIDE_CAR`, `PAYMENT_ROW`, `FARE`, `ETA` and `REQUEST_BUTTON` on `uber-ride-select`; `CASH_OPTION` on `uber-payment-picker`; `SEARCHING_MARKER` on `uber-requesting`.
- [ ] 3. Write the failing `UberRideFlowTest`, using `FixturePhone` with transitions between the Uber screens and a `FakeGuardedExecutor` that delegates to the phone:
```kotlin
@Test fun happyPathRehearsal() = runTest {
  // after-deeplink -(tap Confirm pickup)-> ride-select; tapping REQUEST_BUTTON is scripted as REHEARSAL_STOP
  consent.answers += true
  assertEquals(TaskOutcome.RehearsalComplete(phrases.get(REHEARSAL_DONE, Lang.HI)), flow().run(rideTask(rideType = "auto")))
  assertEquals("uber://", (phone.performed.first() as AgentAction.OpenUrl).url.take(7))
  assertEquals("Auto ₹120 3 min", consent.lastSummaryArgs())     // RIDE_SUMMARY args: ride, fare, eta
}
@Test fun switchesToCash() = runTest { /* start on ride-select-upi -(tap UPI row)-> payment-picker -(tap Cash)-> ride-select; then consent is asked */ }
@Test fun noCashFails() = runTest { /* the payment picker has no Cash (use ride-select-upi as the picker) -> Failed("cash_unavailable", CASH_UNAVAILABLE); consent never asked */ }
@Test fun unknownPlaceFailsBeforeOpening() = runTest { /* place_label "Dadi ka ghar" not saved -> Failed("place_unknown", ...); phone.performed is empty */ }
@Test fun deniedConsentEndsWithoutRequest() = runTest { /* consent false -> Failed("denied", CANCELLED_OK); no tap on REQUEST_BUTTON */ }
@Test fun bookedWhenNotRehearsal() = runTest { /* the guarded tap returns OK -> ride-select -(tap)-> requesting -> Done(RIDE_BOOKED(...)) */ }
```
- [ ] 4. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.flows.uber.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [ ] 5. Fill in `UberModule`: `executor` (an `UberRideFlow` built from the graph) and the debug action "Uber rehearsal to first saved place".
- [ ] 6. Ask the human to approve the commit `feat(flows): uber ride flow`.

**Done when**
- All Uber tests pass against real dumps where they exist, and synthetic dumps otherwise.
- Every selector change made for the real dumps is in the Log.

## Log
