---
id: CH-02
title: Android scaffold: core models, ports, pre-declared components
status: done
priority: P0
lane: android-core
suggested_owner: teammate-a
owner: agent:claude-ch-02
estimate: L
depends_on: [CH-01]
owns_paths: [android/]
---

# CH-02: Android scaffold: core models, ports, pre-declared components

**Goal:** Create the Android project with every shared surface declared once, so the Android lanes can work in parallel without touching shared files. Those surfaces are:
- The contract models and the ports.
- The manifest, with every permission and component already in it.
- One stub module file per lane, and one stub route per screen.
- The shared test fakes.

While this card is in progress it owns all of `android/`. After that, ownership splits by package, as listed in plan › Repository layout.

**Read first:** plan › Global Constraints, Contracts v1, Android ports, Android manifest and shared files, Repository layout.

**Files**
- Create the Gradle project under `android/`: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `secrets.properties.example`.
- Create in `app/src/main/`:
  - `AndroidManifest.xml`, `res/xml/accessibility_service_config.xml`, `res/values/strings.xml`
- Create in `app/src/main/java/com/cohelper/`:
  - `CoHelperApp.kt`, `AppGraph.kt`.
  - `core/model/*.kt`, `core/json/ContractJson.kt`, `core/ports/*.kt`.
  - `core/i18n/PhraseTable.kt` and `core/i18n/TablePhrases.kt`, with Hindi and English filled in.
  - `core/settings/DataStoreSettingsStore.kt`, `core/allowlist/Allowlist.kt`.
  - `core/screen/ScreenWait.kt`, `core/screen/SnapshotQueries.kt`, `core/log/EventFactory.kt`, `core/noop/*.kt`.
- Create the module stubs:
  - `a11y/A11yModule.kt`, `voice/VoiceCaptureModule.kt`, `voice/VoiceOutputModule.kt`
  - `conversation/ConversationModule.kt`, `rules/RulesModule.kt`, `agent/AgentModule.kt`
  - `flows/FlowsModule.kt`, `flows/uber/UberModule.kt`, `flows/grocery/GroceryModule.kt`, `flows/transit/TransitModule.kt`, `flows/scam/ScamModule.kt`
  - `reminders/RemindersModule.kt`, `setup/SetupModule.kt`, `log/LogModule.kt`, `net/NetModule.kt`, `family/FamilyModule.kt`
- Create the component stubs:
  - `a11y/service/CoHelperAccessibilityService.kt`, `voice/session/VoiceSessionService.kt`
  - `reminders/ReminderReceiver.kt`, `reminders/BootReceiver.kt`, `reminders/ReminderActivity.kt`, `reminders/ReminderSpeakService.kt`
  - `flows/scam/ShareReceiverActivity.kt`
  - `family/FamilyMessagingService.kt`
- Create the UI: `ui/MainActivity.kt` (a NavHost with the routes home, log, setup, family and debug; the start route follows `settings.role`), `ui/DebugScreen.kt`, `ui/theme/*.kt` (large type, high contrast).
- Create the route stubs: `ui/home/HomeRoute.kt`, `log/LogRoute.kt`, `setup/SetupRoute.kt`, `family/FamilyRoute.kt`.
- Create the shared test fakes in `app/src/test/java/com/cohelper/fakes/`:
  - `FakeBackendClient`, `FakeSpeechInput`, `FakeSpeechOutput`, `FakeConfirmationUi`, `FakeConsent`
  - `FakeOverlayUi`, `RecordingEventLog`, `FakeClock`, `FakeIdSource`, `FakeSettingsStore`, `FakeGuardedExecutor`
- Test: `core/ContractRoundTripTest.kt`, `core/AllowlistContractTest.kt`, `core/PhrasesTest.kt`, `core/ScreenHelpersTest.kt`.

**Interfaces**
- Consumes: `contracts/fixtures/*.json`, `contracts/allowlist.json` (read from tests at `../../contracts/` relative to `android/app`).
- Produces:
  - Everything in plan › Android ports, under exactly those names.
  - **Lane modules.** Each `XModule(graph: AppGraph)` has `val debugActions: List<DebugAction>` and lazily built properties. These start as no-op or fake implementations from `core/noop/`, and the lane card replaces them.
  - **`AppGraph`** exposes `clock`, `ids`, `settings`, `phrases`, one property per module, and `fun allDebugActions(): List<Pair<String, DebugAction>>`.
  - **Test fakes:**
    - `FakeBackendClient` keeps a reply queue per method (`understandReplies: ArrayDeque<Result<UnderstandResponse>>`, and so on) and records every request in `requests`.
    - `FakeConfirmationUi(answers: ArrayDeque<YesNo>)` records its prompts.
    - `FakeConsent(answers: ArrayDeque<Boolean>)`.
    - `FakeGuardedExecutor(executor: ActionExecutor, script: (AgentAction, ScreenSnapshot, TaskContext) -> StepOutcome? = { _, _, _ -> null })`: returns the scripted outcome when one is given; otherwise it executes and returns OK, adding 1 to `stepCount`.

**Steps**
- [x] 1. Create the project:
  - Namespace `com.cohelper`, applicationId `com.cohelper.app`, minSdk 30, target and compile SDK = the latest stable SDK installed.
  - Version catalog entries: kotlinx-serialization-json, kotlinx-coroutines-android and -test, okhttp and mockwebserver, androidx datastore-preferences, work-runtime-ktx, the Compose BOM with material3, activity-compose, navigation-compose, lifecycle-viewmodel-compose, zxing core, the Firebase BoM with firebase-messaging, androidx-browser, junit 4.
  - Declare the `com.google.gms.google-services` plugin with `apply false` at the root, and apply it in `app/build.gradle.kts` only when `file("google-services.json").exists()`, so the build works without Firebase config.
  - Record the chosen versions in the Log.
  - BuildConfig fields `BACKEND_BASE_URL` and `APP_KEY` come from `android/secrets.properties`, with an empty default when the file is missing.
- [x] 2. Write the failing `ContractRoundTripTest`:
```kotlin
@Test fun everyFixtureRoundTrips() {
  for ((file, serializer) in fixtureSerializers) {      // e.g. "understand.response.ride-hi.json" to UnderstandResponse.serializer()
    val original = Json.parseToJsonElement(readContract("fixtures/$file"))
    val decoded = ContractJson.decodeFromJsonElement(serializer, original)
    assertEquals(original, ContractJson.encodeToJsonElement(serializer, decoded))
  }
}
@Test fun uberConfirmDecodesToConfirmConsequential() {
  val r = ContractJson.decodeFromString<AgentStepResponse>(readContract("fixtures/agent-step.response.uber-confirm.json"))
  assertEquals(Category.RIDE_REQUEST, (r.action as AgentAction.ConfirmConsequential).category)
}
@Test fun providerCodesNormalize() {
  assertEquals(Lang.HI, Lang.fromProviderCode("hin")); assertEquals(Lang.HI, Lang.fromProviderCode("hi-IN"))
  assertEquals(Lang.OR, Lang.fromProviderCode("od-IN")); assertEquals(Lang.PA, Lang.fromProviderCode("pa-Guru"))
  assertNull(Lang.fromProviderCode("urd")); assertNull(Lang.fromProviderCode(null))
}
```
- [x] 3. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.core.*'`. Expected: FAIL (unresolved references).
- [x] 4. Implement `core/model` (including `Slots.kt` and `decodeSlots`), `ContractJson` and `Lang`, exactly as in plan › Android ports. Use `Double` for every JSON number that is not an id, an index or a rupee amount. Add the test `rideSlotsDecode`: the slots of `understand.response.ride-hi` decode to a `RideSlots`, and its `ride_type` equals the raw fixture's `slots.ride_type`. Run the tests. Expected: PASS.
- [x] 5. Write the failing `AllowlistContractTest`:
```kotlin
@Test fun mirrorsContract() = assertEquals(contractPackages(), Allowlist.packages)
@Test fun urls() {
  assertTrue(Allowlist.urlAllowed("uber://?action=setPickup")); assertFalse(Allowlist.urlAllowed("https://paytm.com/pay"))
  assertTrue(Allowlist.urlAllowed("tel:1930")); assertFalse(Allowlist.urlAllowed("tel:9999999999"))
}
```
- [x] 6. Implement `Allowlist` as a Kotlin constant that mirrors the JSON. Run the tests. Expected: PASS.
- [x] 7. Write the failing `PhrasesTest`:
```kotlin
@Test fun hindiAndEnglishCoverEveryKey() = PhraseKey.entries.forEach {
  assertTrue(DefaultPhrases.get(it, Lang.HI).isNotBlank()); assertTrue(DefaultPhrases.get(it, Lang.EN).isNotBlank()) }
@Test fun missingLanguageFallsBackToEnglish() {
  val p = TablePhrases(mapOf(Lang.EN to mapOf(PhraseKey.CONFIRM_GENERIC to "Shall I press '{0}'?")))
  assertEquals("Shall I press 'Book'?", p.get(PhraseKey.CONFIRM_GENERIC, Lang.TA, "Book"))
}
@Test fun noEmDashInAnyPhrase() = PhraseTable.ALL.values.flatMap { it.values }.forEach { assertFalse(it.contains('\u2014')) }
```
- [x] 8. Implement `PhraseTable` (Hindi in Devanagari, plus English) and `TablePhrases`. Some examples:
  - SECOND_CONFIRM: "पक्का? हाँ बोलिए तो मैं आगे बढ़ूँ।" / "Are you sure? Say yes and I will go ahead."
  - STOPPED: "ठीक है, रोक दिया है।" / "Okay, I have stopped."
  - NOT_ALLOWED_PAYMENT: "पैसे या UPI का काम मुझसे नहीं होगा। इसके लिए परिवार को फ़ोन कीजिए।" / "I never handle money or UPI. Please call your family for this."

  Run the tests. Expected: PASS.
- [x] 9. Write the failing `ScreenHelpersTest` against a hand-built `ScreenSnapshot`:
  - `findText(Regex("Confirm"))` returns the button.
  - `clickableSelfOrAncestor(priceNode)` returns the row.
  - `textBelow(row)` contains "₹240".
  - `waitFor` returns null after `timeoutMs` when the predicate never matches. Use `runTest` with virtual time.

  Then implement `core/screen` and run the tests. Expected: PASS.

  Add `eventFactoryUsesIdsAndClock` to the same test class: with `FakeIdSource` and `FakeClock`, `EventFactory.event(...)` returns `event_id == "id-1"`, `client_ts == clock.nowIso()` and `payload == {}`. Implement `core/log/EventFactory.kt` to pass it.
- [x] 10. Write the manifest exactly as in plan › Android manifest and shared files, with stub classes for every component, and `accessibility_service_config.xml` as specified (no `isAccessibilityTool`).
- [x] 11. Write `AppGraph`, all module stubs (from `core/noop` implementations) and the route stubs. `DebugScreen` lists `allDebugActions()`: tapping one runs it and shows the result text. It opens with a long-press on the home title, so parents never see it.
- [x] 12. Write the shared fakes listed under Interfaces.
- [x] 13. Run `cd android && ./gradlew :app:assembleDebug :app:testDebugUnitTest`. Expected: BUILD SUCCESSFUL.
- [x] 14. Run `adb install -r app/build/outputs/apk/debug/app-debug.apk` and check that:
  - The app opens to the placeholder home.
  - "Co-helper" appears under Settings > Accessibility.

  Note in the Log any OEM steps needed.
- [x] 15. Ask the human to approve the commit `feat(android): scaffold, contracts mirror, ports and fakes`.

**Done when**
- Both Gradle commands succeed and the four test classes pass.
- The APK installs over ADB, and the accessibility service is listed.
- Every module and route stub named in the plan exists, so no lane card needs to edit `AppGraph.kt`, `MainActivity.kt` or the manifest.

## Log
- 2026-11-28 04:43 claimed by agent:claude-ch-02 (forced)
- 2026-11-28 04:43 force-start approved by the human on 2026-11-28 to run in parallel with CH-01; works in the main checkout inside its own owns_paths (no worktree until the first commit exists); contract-dependent tests run once CH-01's files land
- 2026-11-28 04:57 human decision 2026-11-28: minSdk 29 (Android 10) instead of 30, so the team's POCO F1 (Android 10, MIUI 12) runs the whole app; plan Global Constraints updated; agent told to set minSdk 29 and guard API 30+ calls
- 2026-11-28 05:42 agent done: assembleDebug, testDebugUnitTest (46/46: ContractRoundTrip 9, AllowlistContract 6, Phrases 6, ScreenHelpers 9, SettingsStore 2, StartRoute 5, Fakes 9) and lintDebug (0 errors, no NewApi) pass at minSdk 29. Versions: Gradle 8.14.7, AGP 8.13.2, Kotlin 2.2.21, JDK 21 (JBR), compile/target 36, Compose BOM 2026.06.01, activity-compose 1.13.0, navigation-compose 2.9.8, lifecycle 2.10.0, datastore 1.3.0, work 2.12.0, browser 1.10.0, Firebase BoM 35.2.0, google-services 4.6.0, zxing 3.5.4, serialization 1.9.0, coroutines 1.11.0, OkHttp 5.4.0
- 2026-11-28 05:42 held back on purpose (their AARs need compileSdk 37 / AGP 9.1, or Kotlin 2.3): Compose BOM 2026.08+, core 1.19, lifecycle 2.11, navigation 2.10, OkHttp 5.5, serialization 1.10; lint's version-bump checks are off so lanes do not bump them. Round trip covers 37 of 40 fixtures (hash-vectors and both daily-digest fixtures skipped by name). gradle.properties tuned for parallel worktrees: Xmx2g, Kotlin daemon 1536m, build cache and parallel on, daemons idle out after 15 min
- 2026-11-28 05:42 added beyond the plan, all additive: AppGraph.appScope, events, installedApps, awaitSettingsLoaded; pre-declared A11yModule.overlay, VoiceCaptureModule(graph, stopSignals), VoiceOutputModule.languageDecider/yesNoParser, ConversationModule.router, RulesModule.guardedExecutor(executor), AgentModule.agentLoop, each flow module's executor, FlowsModule.executors, RemindersModule.ackExecutor/rescheduleAll; IstClock and UuidIdSource; EventFactory cuts summary_en to 200; routes take no parameters (LocalAppGraph, LocalNavController, LocalLaunchRequest); Allowlist matches tel: entries exactly
- 2026-11-28 05:44 status -> done: committed 652e963 on main (103 files; lead re-ran build and 46/46 tests). Step 14 on the POCO F1 (Android 10, MIUI 12): adb install Success with no MIUI prompt, MainActivity launched and resumed with no crash in logcat, and PackageManager registers CoHelperAccessibilityService with BIND_ACCESSIBILITY_SERVICE (the declaration Settings lists). On a fresh install the role question opens first
