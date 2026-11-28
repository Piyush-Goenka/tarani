---
id: CH-26
title: Family mode: join, push notifications, family view
status: in_progress
priority: P0
lane: android-family
suggested_owner: teammate-b
owner: agent:claude-s2-ch-26
estimate: L
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/family/, android/app/src/test/java/com/cohelper/family/, .gitignore]
---

# CH-26: Family mode: join, push notifications, family view

**Goal:** The same APK, installed on the adult child's phone, becomes the alert channel.
- The child picks "I am family", enters the 6-character code from the parent's setup screen, and allows notifications.
- From then on, every high-risk event arrives as a push notification, even with the app closed.
- Tapping a notification opens the family view: recent alerts, plus the full log.
- The full log is shown inside the app, not in a browser: the family app reads `/family-feed` itself and checks the hash chain (human decision, 2026-11-28: the family app is the family's dashboard, so the web dashboard needs no hosting for family members).

**Read first:** plan › Global Constraints (Family layer), Decisions 8, Contracts v1 › `/family-join`, `/family-token`, `/family-feed` and Hash chain, `contracts/ts/hash.ts`, Android ports (`Role`, `AppSettings`, `BackendClient`), Android manifest and shared files (Firebase). Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Fill the CH-02 stubs: `family/FamilyRoute.kt`, `family/FamilyMessagingService.kt`, `family/FamilyModule.kt`
- Create in `family/`: `JoinCode.kt`, `FamilyJoinService.kt`, `AlertInbox.kt`, `PushPayload.kt`, `PushChannels.kt`, `FamilyScreens.kt`, `ViewKey.kt`, `FamilyFeedClient.kt`, `ChainCheck.kt`, `FamilyLog.kt`, `FamilyLogScreen.kt`
- Modify: `.gitignore` (add `android/app/google-services.json`)
- Test in `family/`: `JoinCodeTest.kt`, `FamilyJoinServiceTest.kt`, `AlertInboxTest.kt`, `PushPayloadTest.kt`, `FamilyFeedClientTest.kt`, `ChainCheckTest.kt`, `FamilyLogTest.kt`

**Interfaces**
- Consumes (CH-02): `BackendClient` (`familyJoin`, `familyToken`), `SettingsStore`, `AppSettings`, `Role`, and the fakes. Consumes `FamilyJoinRequest`, `FamilyJoinResponse` and `FamilyTokenRequest` (plan › Contracts v1).
- Produces:
```kotlin
object JoinCode {
  const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
  fun normalize(input: String): String?     // trims, uppercases, drops spaces and dashes; null unless exactly 6 chars from ALPHABET
  fun fromLink(uri: String): String?       // "cohelper://join?code=ABC234" -> "ABC234"
}
class FamilyJoinService(backend: BackendClient, settings: SettingsStore, fcmToken: suspend () -> String?) {
  suspend fun join(code: String, displayName: String): Result<FamilyJoinResponse>  // saves role FAMILY, memberToken, familyParentName, dashboardUrl
  suspend fun onNewToken(token: String)                                        // calls familyToken only when joined
}
data class InboxItem(val title: String, val body: String, val kind: String, val receivedAtMillis: Long, val url: String?)
class AlertInbox(capacity: Int = 50) { val items: StateFlow<List<InboxItem>>; fun add(item: InboxItem) }   // newest first; FamilyModule persists it in DataStore
object PushPayload { fun toInboxItem(data: Map<String, String>, title: String?, body: String?, now: Long): InboxItem? }
object PushChannels { const val ALERTS = "alerts"; const val DIGEST = "digest"; fun create(context: Context) }

// The in-app full log (replaces opening dashboardUrl in a Custom Tab)
object ViewKey { fun fromDashboardUrl(url: String?): String? }   // "https://x.example/?key=abc" -> "abc"; null when the url or its key is missing
class FamilyFeedClient(baseUrl: String, http: OkHttpClient = OkHttpClient()) {
  suspend fun fetch(viewKey: String, afterSeq: Int): Result<FamilyFeedResponse>  // GET {baseUrl}/family-feed?key=<url-encoded>&after_seq=<n>; IOException -> BackendError("network"), an ErrorBody -> BackendError(its code)
}
object ChainCheck {                                    // a Kotlin port of contracts/ts/hash.ts; the format is frozen
  const val GENESIS_HASH: String                       // "0" repeated 64 times
  fun canonicalRow(familyId: String, row: ActionRow): String
  fun chainHash(prev: String, familyId: String, row: ActionRow): String   // lowercase hex SHA-256 of prev + "|" + canonicalRow
  fun firstBrokenSeq(familyId: String, rows: List<ActionRow>): Int?       // rows ascending by seq; null when every row's hash matches and each prev_hash equals the previous row's hash (GENESIS_HASH for seq 1)
}
data class FamilyLogState(val parentName: String?, val events: List<ActionRow>, val lastSeen: String?,
                          val brokenAtSeq: Int?, val error: String?, val loading: Boolean)
class FamilyLog(fetch: suspend (afterSeq: Int) -> Result<FamilyFeedResponse>) {
  val state: StateFlow<FamilyLogState>  // events newest first, deduplicated by seq
  suspend fun refresh()                 // fetches after the highest seq held and keeps paging while a page returns 200 events
}
```
- **Matching JavaScript exactly in `ChainCheck`:** the oracle is `contracts/fixtures/hash-vectors.json` (each vector's `canonical` and `hash`) plus the 13 chained events in `family-feed.response.demo.json`. Strings and numbers must come out as `JSON.stringify` writes them (for example `1500`, never `1500.0`, and the same escapes), and payload keys sort at every depth as in `stableStringify`. Load the fixtures the same way CH-02's `ContractRoundTripTest` does.
- **Channels:**
  - `alerts` has IMPORTANCE_HIGH, with sound and vibration, and shows on the lock screen.
  - `digest` has IMPORTANCE_DEFAULT.
  - Both are created at app start, through `FamilyModule`'s init, whatever the role, because FCM can show a message before the family screen has ever opened.
- **`FamilyMessagingService : FirebaseMessagingService`:**
  - `onNewToken(token)` calls `FamilyJoinService.onNewToken(token)` through the graph.
  - `onMessageReceived(message)` turns the message into an `InboxItem` with `PushPayload.toInboxItem(message.data, message.notification?.title, message.notification?.body, now)` and adds it to the inbox.
  - When the app is in the foreground, it also posts the notification itself on the message's channel. The system shows `notification` messages on its own only when the app is in the background.
  - Tapping any notification opens `MainActivity` on the "family" route.
- **The family screens** (`FamilyRoute`):
  1. **Join**, shown when `role == FAMILY` and there is no `memberToken`:
     - A name field ("Your name, as your parent's family sees it").
     - A large 6-box code field, prefilled when the app is opened through a `cohelper://join?code=` link.
     - A Join button. On success it asks for POST_NOTIFICATIONS on Android 13 and later, and shows "You will get alerts for <parent_name> here."
  2. **Family home:**
     - "<parent_name>'s Co-helper", and a large "Full log" button that opens the in-app full log screen.
     - The inbox list, newest first, with high-risk items in red and a text label. Tapping an item opens the full log.
     - A "Notifications are off" banner with a fix button, shown when the permission or the alerts channel is turned off.
  3. **Full log** (`FamilyLogScreen`), built from the view key in `settings.dashboardUrl` and `FamilyFeedClient(BuildConfig.BACKEND_BASE_URL)` by `FamilyModule`:
     - Every event, newest first: the time, `summary_en`, and the risk in words ("High risk" in red, "Low risk", or nothing).
     - "Phone last seen <time>" from `last_seen`.
     - A chain line: "Log checked: nothing was changed" when `firstBrokenSeq` is null, or a red "This log was changed after it was written (event <seq>)".
     - It refreshes every 5 s while open and on pull to refresh, and keeps showing the last loaded events when the network drops.
     - "The backend is not set up yet" when `BACKEND_BASE_URL` is blank, and "Join your family first" when there is no view key.
  4. **Error states:**
     - A wrong code (404): "Code not found. Check the code on your parent's phone."
     - No network.
     - "Notifications are not set up" when Firebase is not configured (`FirebaseApp.getApps(context).isEmpty()`).
- These screens are for adult family members, so they are in plain English, at normal sizes. Every button still carries a text label.

**Steps**
- [ ] 1. Write the failing tests:
```kotlin
@Test fun normalizesCodes() { assertEquals("ABC234", JoinCode.normalize(" abc-234 ")); assertNull(JoinCode.normalize("ABC23")); assertNull(JoinCode.normalize("ABCI23")) }
@Test fun readsCodeFromLink() = assertEquals("ABC234", JoinCode.fromLink("cohelper://join?code=ABC234"))
@Test fun joinStoresFamilyState() = runTest { /* the fake backend returns the family-join fixture -> role FAMILY, memberToken set, familyParentName == the fixture's parent_name */ }
@Test fun joinSendsTheFcmToken() = runTest { /* fcmToken returns "tok" -> request.fcm_token == "tok"; a null token is sent as null */ }
@Test fun wrongCodeLeavesSettingsUntouched() = runTest { /* BackendError("not_found") -> Result.failure, role unchanged */ }
@Test fun newTokenIsSentOnlyWhenJoined() = runTest { /* not joined -> no call; joined -> familyToken(FamilyTokenRequest("t2")) */ }
@Test fun payloadBecomesInboxItem() { /* data {kind: "reminder_missed", dashboard_url: "https://..."} plus title and body -> an InboxItem with those fields */ }
@Test fun inboxKeepsNewestFifty() { /* 60 adds -> 50 items, newest first */ }
@Test fun viewKeyFromDashboardUrl() { assertEquals("abc", ViewKey.fromDashboardUrl("https://dash.example.com/?key=abc")); assertNull(ViewKey.fromDashboardUrl("https://dash.example.com/")); assertNull(ViewKey.fromDashboardUrl(null)) }
@Test fun feedClientCallsFamilyFeed() = runTest { /* MockWebServer serves family-feed.response.demo.json -> request path "/family-feed?key=abc&after_seq=0", 13 events decoded; a 401 ErrorBody -> BackendError("unauthorized"); a dropped connection -> BackendError("network") */ }
@Test fun chainMatchesHashVectors() { /* for every vector in hash-vectors.json: canonicalRow equals `canonical`, chainHash(prev_hash, ...) equals `hash` */ }
@Test fun demoFeedChainIsIntact() { /* family-feed.response.demo.json -> firstBrokenSeq == null */ }
@Test fun editedRowIsDetected() { /* change one event's summary_en in the demo feed -> firstBrokenSeq == that event's seq; swap two events' prev_hash -> not null */ }
@Test fun logMergesPagesBySeq() = runTest { /* two refreshes returning overlapping seqs -> no duplicates, newest first, and the second fetch asks for after_seq = the highest seq held */ }
@Test fun logKeepsEventsWhenOffline() = runTest { /* a refresh that fails with BackendError("network") -> events unchanged, error set */ }
```
  In `normalizesCodes`, "ABCI23" is rejected because the letter I is not in the alphabet.
- [ ] 2. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.family.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [ ] 3. Implement `FamilyMessagingService`, `PushChannels`, the screens (including `FamilyLogScreen`) and `FamilyModule`, with the debug actions "Show FCM token", "Post a test notification" and "Check the demo log chain" (runs `ChainCheck` over the bundled demo feed and shows the result).
- [ ] 4. Add `android/app/google-services.json` to `.gitignore`. With the human:
  1. Create a free Firebase project.
  2. Add an Android app with package `com.cohelper.app`.
  3. Put the downloaded `google-services.json` in `android/app/`. It is git-ignored.
- [ ] 5. Device check on a second phone, with the phone model and any battery setting needed recorded in the Log:
  1. Install over ADB, choose "I am family", join with the code from the parent's phone, and allow notifications.
  2. Close the app.
  3. Send a test message from the Firebase console ("Send test message", using the token from "Show FCM token") on channel `alerts`.

  Expected: it shows with sound while the app is closed, and tapping it opens the family view.
- [ ] 6. Ask the human to approve the commit `feat(family): family mode with push notifications`.

**Done when**
- The family tests pass, including the chain check against `hash-vectors.json` and the demo feed.
- A test push from the Firebase console reaches the joined phone with the app closed.
- On the joined phone, "Full log" shows the family's events with "Log checked: nothing was changed".

## Log
- 2026-11-28 05:16 human decision 2026-11-28: the family app shows the full log itself (in-app, from /family-feed with the view key in dashboardUrl, plus a Kotlin port of the hash chain check), instead of opening the web dashboard in a Custom Tab. Card updated (Files, Interfaces, screens, tests, Done when) and estimate M -> L. Recorded by lead agent:claude-lead-2
- 2026-11-28 05:22 done early by the lead (commit on main): .gitignore now ignores android/app/google-services.json and *firebase-adminsdk*.json / *service-account*.json, so the human can drop the Firebase files in place before CH-26 starts; skip that part of step 4. Note: Wispr Flow's Android app needs Android 13+, so it cannot run on the team's POCO F1 (Android 10)
- 2026-11-28 05:42 from CH-02: firebase-messaging 26 deprecates onNewToken and adds onRegistered; the FamilyMessagingService stub overrides both, so handle both. The join link arrives through LocalLaunchRequest. android/.gitignore and the root .gitignore already ignore app/google-services.json
- 2026-11-28 06:04 claimed by agent:claude-s2-ch-26
- 2026-11-28 06:04 works in worktree .worktrees/ch-26-family-mode on branch ch-26-family-mode (from main 8b4cc5e); device check left for the human
