---
id: CH-20
title: Transit route flow (Google Maps)
status: done
priority: P1
lane: android-flows
suggested_owner: teammate-a
owner: agent:claude-ch-20
estimate: S
depends_on: [CH-02, CH-10]
owns_paths: [android/app/src/main/java/com/cohelper/flows/transit/, android/app/src/test/java/com/cohelper/flows/transit/]
---

# CH-20: Transit route flow (Google Maps)

**Goal:** A 15-second extra for the demo. For something like "Metro se Rajiv Chowk kaise jaun?", it opens Google Maps transit directions with no API key and reads out the first route time.

**Read first:** plan › Android ports; spec › "Deep links shorten rides and routes". Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create in `flows/transit/`: `MapsLinks.kt`, `TransitRouteFlow.kt`
- Modify: `flows/transit/TransitModule.kt`
- Test in `flows/transit/`: `MapsLinksTest.kt`, `TransitRouteFlowTest.kt`

**Interfaces**
- Consumes: `ScreenReader`, `GuardedExecutor`, `Phrases`, `OverlayUi`, `RouteSlots`, `waitFor` (CH-02); `FixturePhone` (CH-10, tests).
- Produces:
  - `object MapsLinks { fun directions(from: String?, to: String, mode: String = "transit"): String }`. The format is `https://www.google.com/maps/dir/?api=1` + (`&origin=<enc>` when `from` is not null) + `&destination=<enc>&travelmode=<mode>`, with percent-encoding (a space becomes `%20`).
  - `class TransitRouteFlow(reader: ScreenReader, guarded: GuardedExecutor, phrases: Phrases, overlay: OverlayUi, waitTimeoutMs: Long = 10_000) : TaskExecutor`. It:
    1. Opens the URL through `guarded`.
    2. Waits until the screen package is `com.google.android.apps.maps`.
    3. Reads the first node matching `(\d+)\s*min`.
    4. Returns `Done(ROUTE_OPENED(lang, to, minutesText), "Opened <mode> directions to <to>")`. `minutesText` is `""` when there is no match.

    A time-out returns `Failed("screen_not_found", TRY_AGAIN)`.

**Steps**
- [x] 1. Write the failing tests:
```kotlin
@Test fun transitLinkWithOrigin() = assertEquals(
  "https://www.google.com/maps/dir/?api=1&origin=New%20Delhi%20Railway%20Station&destination=Rajiv%20Chowk&travelmode=transit",
  MapsLinks.directions("New Delhi Railway Station", "Rajiv Chowk"))
@Test fun linkWithoutOrigin() = assertEquals("https://www.google.com/maps/dir/?api=1&destination=Rajiv%20Chowk&travelmode=transit", MapsLinks.directions(null, "Rajiv Chowk"))
@Test fun opensAndReadsMinutes() = runTest { /* FixturePhone: any open_url -> synthetic maps-transit; Done says ROUTE_OPENED(hi, "Rajiv Chowk", "32 min") */ }
@Test fun timeoutFails() = runTest { /* the phone never leaves a non-Maps screen -> Failed("screen_not_found", TRY_AGAIN) */ }
```
- [x] 2. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.flows.transit.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [x] 3. Fill in `TransitModule`, and ask the human to approve the commit `feat(flows): transit route via maps link`.

**Done when**
- The transit tests pass.

## Log
- 2026-11-28 06:08 from CH-10 (merged 3066786): openUrlStarting("") matches any open_url, so 'any open_url -> synthetic maps-transit' is one Transition
- 2026-11-28 06:09 claimed by agent:claude-ch-20
- 2026-11-28 06:09 worktree .worktrees/ch-20-transit-route-flow on branch ch-20-transit-route-flow (from main 3066786); the agent stages, and lead agent:claude-lead commits, merges, then deletes the branch and worktree
- 2026-11-28 06:25 agent done: MapsLinksTest 3 and TransitRouteFlowTest 12 (the card's 4 included; opensAndReadsMinutes gives ROUTE_OPENED(hi, Rajiv Chowk, 32 min) and checks the exact URL); full suite and lint clean on the branch. Deviations: waits until a trip time shows (Maps opens before its list loads), within the same 10 s; keeps hours ('1 hr 5 min'); explicit exits for no destination, no screen, open failure, blocked, stopped, denied and rehearsal; a debug action 'Open metro route to Rajiv Chowk in Maps'. The real Maps layout is untested (no real dump yet). The agent staged; the lead committed bc39983 and merged b9551c8
- 2026-11-28 06:26 status -> done: merged to main as b9551c8; lead re-ran the full unit suite and assembleDebug on main after the merge: tests 346 passed, 0 failed; branch and worktree deleted. The real Maps layout check moves to CH-50 or CH-53 (debug action 'Open metro route to Rajiv Chowk in Maps')
