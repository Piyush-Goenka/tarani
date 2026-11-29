---
id: CH-04
title: Device spike: real screen dumps and feasibility facts
status: in_progress
priority: P0
lane: device
suggested_owner: teammate-a
owner: agent:claude-lead
estimate: M
depends_on: []
owns_paths: [contracts/fixtures/screens/real/, docs/research/device-spike.md]
---

# CH-04: Device spike: real screen dumps and feasibility facts

**Goal:** Replace guesses with facts from the team's own phone before anyone scripts a flow. That means real UI dumps of the target screens, plus answers to the open questions the research could not settle.

This card needs a human with the phone, logged into Uber and Blinkit or Zepto. An agent alongside runs `adb` and writes the findings.

**Read first:** plan › Global Constraints; spec › "A dozen failure points, most of them testable today".

**Files**
- Create: `contracts/fixtures/screens/real/*.xml` (scrubbed dumps).
- Create: `docs/research/device-spike.md`, a findings table: item, result, consequence, affected card.

**Interfaces**
- Produces real dumps under the same names as the synthetic ones in CH-01, where the screen exists. CH-18 and CH-19 load `real/<name>.xml` first and fall back to `synthetic/<name>.xml`.

**Steps**
- [ ] 1. Turn on developer options and USB debugging. Check that `adb devices` lists the phone. Record the model, Android version and OEM skin.
- [ ] 2. Package names. Run `adb shell pm list packages | grep -iE "uber|olacabs|rapido|grofers|zepto|swiggy|apps.maps|chrome|practo"` and compare with `contracts/allowlist.json`. Put any differences under an "Allowlist corrections" heading in `device-spike.md`. Do not edit the allowlist here: CH-50 applies the corrections everywhere at once.
- [ ] 3. Dump each screen with `adb shell uiautomator dump /sdcard/w.xml && adb pull /sdcard/w.xml contracts/fixtures/screens/real/<name>.xml`:
  - **Uber:**
    - `uber-after-deeplink.xml`, after running `adb shell am start -a android.intent.action.VIEW -d "uber://?action=setPickup&pickup=my_location&dropoff[latitude]=28.6315&dropoff[longitude]=77.2167&dropoff[nickname]=Mandir"`
    - `uber-ride-select.xml`, `uber-payment-picker.xml`
    - `uber-confirm.xml`: stop before Request and never tap it
  - **Blinkit:** `blinkit-home.xml`, `blinkit-search-results.xml`, `blinkit-cart-cod.xml` (or whatever the cart shows)
  - **Zepto:** the same three screens, as `zepto-*.xml`
  - **Maps:** `maps-transit.xml`, from `https://www.google.com/maps/dir/?api=1&origin=New%20Delhi%20Railway%20Station&destination=Rajiv%20Chowk&travelmode=transit`
- [ ] 4. Scrub every dump before saving it. Replace names, phone numbers, saved addresses and order ids with placeholders such as "Asha", "9999999999" and "Hanuman Mandir, CP". Grep the files for the account owner's real name and number, and confirm there are no hits.
- [ ] 5. Visibility. For each checkout or confirm screen, record whether the dump contains the price, the payment method and the final button text. Also record any dump that fails or comes back empty, since that points to FLAG_SECURE or sensitive views.
- [ ] 6. Cash. Record whether Uber offers Cash and whether Blinkit and Zepto offer Cash on Delivery at the demo address.
- [ ] 7. Uber deep link. Record which screen appears without a `client_id`, whether the drop location is prefilled, and what has to be tapped to reach ride selection.
- [ ] 8. Popups. List any sheet or dialog that appeared (rate-your-trip, location permission, offers), with its dismiss button text.
- [ ] 9. Write up `device-spike.md`, ending with "Consequences for cards" (for example "CH-18: REQUEST_BUTTON text is 'Confirm Uber Go' on this phone").

**Done when**
- Real, scrubbed dumps exist for Uber (at least ride select and payment) and for one grocery app (search results and cart).
- `device-spike.md` answers steps 2 and 5 to 8.

## Log
- 2026-11-28 04:43 claimed by agent:claude-lead
- 2026-11-28 04:50 device: Xiaomi POCO F1 (beryllium), Android 10 (API 29), MIUI 12 (V12), security patch 2020-12-01, arm64-v8a, 1080x2246 at 440 dpi. Android 10 is below the plan's minSdk 30, so a minSdk 30 APK will not install on this phone (human decision pending)
- 2026-11-28 04:50 installed target apps: only com.android.chrome (157.0.8103.80) and com.google.android.apps.maps (26.46.00.1016872485). Uber, Ola, Rapido, Blinkit, Zepto and Swiggy are not installed, so their package names are unverified until the human installs and logs in
- 2026-11-28 04:50 uiautomator dump fails with 'could not get idle state' on the MIUI launcher and in Maps (constant animation). adb cannot turn animations off: MIUI denies WRITE_SECURE_SETTINGS unless 'USB debugging (Security settings)' is on. Asked the human to turn the three animation scales off by hand; nothing on the phone was changed
- 2026-11-28 06:49 when the real Uber dumps exist, re-check CH-18's UberSelectors against them (and the expected texts and fares at the bottom of UberRideFlowTest): PICKUP_CONFIRM (does the real 'Confirm pickup' send the request?), REQUEST_BUTTON (real Uber may say 'Choose ...'), PAYMENT_ROW (start-of-label match; a 'Cashback' promo would match first), SEARCHING_MARKER, ETA, FARE (ranges or struck-out prices), and whether the confirm button follows the chosen ride
