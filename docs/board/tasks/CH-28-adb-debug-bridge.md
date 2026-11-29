---
id: CH-28
title: adb debug bridge (screen dumps and debug actions over adb)
status: in_progress
priority: P0
lane: android-a11y
suggested_owner: teammate-a
owner: agent:claude-ch-28
estimate: S
depends_on: [CH-11, CH-50]
owns_paths: [android/app/src/main/java/com/cohelper/debug/, android/app/src/test/java/com/cohelper/debug/, android/app/src/main/AndroidManifest.xml]
---

# CH-28: adb debug bridge (screen dumps and debug actions over adb)

**Goal:** Let the lead drive device checks over adb on the team's POCO F1 (Android 10, MIUI 12). Three facts force it:
- MIUI blocks `adb shell input` ("Injecting to another application requires INJECT_EVENTS permission") unless "USB debugging (Security settings)" is on, which needs a Mi account.
- `adb shell uiautomator dump` fails with "could not get idle state" while anything animates.
- The debug screen can only be reached by a long press.

With Co-helper's accessibility service on, the app itself can dump the current screen and run any debug action when adb sends a broadcast.

Created by the lead on 2026-11-28.

**Read first:** plan › Global Constraints and Android manifest; CH-04 (dump file names and format); CH-10 (`AccessibilityNodeView`, `ScreenSerializer`, `XmlNodeView`); CH-11 (`ServiceBridge`); CH-02 (`AppGraph.allDebugActions()`, `DebugAction`).

**Files**
- Create: `debug/DebugBridgeReceiver.kt`, `debug/UiautomatorXml.kt` (and tests)
- Modify: `AndroidManifest.xml` (one additive `<receiver>` entry)

**Interfaces**
- `object UiautomatorXml { fun write(root: NodeView, rotation: Int = 0): String }`
  - Writes the exact `uiautomator dump` format: the XML header, `<hierarchy rotation>`, and nested `<node>` elements with the 17 attributes in uiautomator's order.
  - Indentation is allowed, because XmlNodeView skips whitespace.
  - Password nodes keep `password="true"`, with their text written as "".
  - Round trip: `XmlNodeView.parse(UiautomatorXml.write(XmlNodeView.parse(x)))` serializes to the same ScreenSnapshot as `x`, for every synthetic fixture.
- `DebugBridgeReceiver`, exported and protected by `android:permission="android.permission.DUMP"` so only the adb shell (or system) can send to it. It is active only when `BuildConfig.DEBUG`.
  - Action `com.cohelper.debug.DUMP`, extra `name`:
    - Writes the active window to `getExternalFilesDir("dumps")/<name>.xml` through UiautomatorXml (via ServiceBridge's service and `rootInActiveWindow`).
    - Writes `<name>.json`, the ScreenSnapshot.
    - Logs the paths under tag `CoHelperDebug`.
    - If the service is off, it writes nothing and logs "service off".
  - Action `com.cohelper.debug.RUN`, extra `label`:
    - Runs the debug action whose label matches exactly, from `allDebugActions()`, on the app scope.
    - Logs `RUN <label>: <result>` under `CoHelperDebug`, and writes the result to `getExternalFilesDir("dumps")/last-run.txt`.
  - Action `com.cohelper.debug.LIST`: writes every debug action label to `getExternalFilesDir("dumps")/actions.txt`.
- Usage, recorded in the card's Log when done:
  - `adb shell am broadcast -n com.cohelper.app/com.cohelper.debug.DebugBridgeReceiver -a com.cohelper.debug.DUMP --es name uber-ride-select`
  - `adb pull /sdcard/Android/data/com.cohelper.app/files/dumps/uber-ride-select.xml`

**Steps**
- [ ] 1. Failing tests: UiautomatorXml round trip on all 12 synthetic screens; the attribute order; password blanking; XML escaping of `& < > "` and of Devanagari text.
- [ ] 2. Implement UiautomatorXml and the receiver; add the manifest entry.
- [ ] 3. Run the full suite, assembleDebug and lintDebug through gradle-slot.
- [ ] 4. Stage. The lead commits, merges, installs the APK and checks it on the phone.

**Done when**
- The tests pass.
- On the phone, with the service on, a DUMP broadcast over Google Maps produces an XML that XmlNodeView parses, and a RUN of "a11y: Overlay demo" logs its result.

## Log
- 2026-11-28 13:36 claimed by agent:claude-ch-28 (forced)
- 2026-11-28 13:36 force-claimed (CH-50 is still in progress for its device steps, but its code part is merged, which is all this card needs). Worktree .worktrees/ch-28-adb-bridge on branch ch-28-adb-bridge (from main 55ec4db); the agent stages, the lead commits and merges
- 2026-11-28 13:54 merged 91e7746 (39 new tests); lead verified the pinned merge: 787 passed, 2 skipped; installed on the POCO F1 and LIST answered over adb (33 actions). DUMP and RUN checks wait for the human to switch on Co-helper's accessibility service. Usage: adb shell am broadcast -n com.cohelper.app/com.cohelper.debug.DebugBridgeReceiver -a com.cohelper.debug.DUMP --es name <name>; RUN with --es label '<module>: <label>'; files in /sdcard/Android/data/com.cohelper.app/files/dumps/
- 2026-11-29 23:41 Android 14 emulator confirmed LIST (33 actions), DUMP with parseable XML and a ScreenSnapshot from the Co-helper window, and RUN of the overlay demo. The POCO/Google Maps check remains open.
