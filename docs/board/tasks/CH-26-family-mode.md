---
id: CH-26
title: Family mode: join, push notifications, family view
status: done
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
- [x] 1. Write the failing tests:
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
- [x] 2. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.family.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [x] 3. Implement `FamilyMessagingService`, `PushChannels`, the screens (including `FamilyLogScreen`) and `FamilyModule`, with the debug actions "Show FCM token", "Post a test notification" and "Check the demo log chain" (runs `ChainCheck` over the bundled demo feed and shows the result).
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
- 2026-11-28 06:14 from CH-25: familyFeed is not on the BackendClient port. Call GET {base}/family-feed?key=<url-encoded view key>&after_seq=<n> with no auth header; errors come back as ErrorBody (400 bad_request, 404 not_found for an unknown key, 405 for non-GET). Reuse graph.net.http (shared OkHttpClient), the internal backendErrorFor(status, body) and Call.awaitReply() from net/HttpBackendClient.kt, and graph.net.backendNote for 'backend not set up yet'
- 2026-11-28 06:16 from CH-16: action_blocked payload reasons are BlockReason names in capitals (PAYMENT_SCREEN, OVER_CAP...), while CH-15 logs the payment request as lowercase payment_request (the plan's spelling); the family view should compare reasons case-insensitively
- 2026-11-28 06:31 steps 1-2: family tests written first and seen failing (115 unresolved references), then implemented: 45/45 green in 8 classes (JoinCode 7, FamilyJoinService 7, AlertInbox 3, PushPayload 4, FamilyFeedClient 6, ChainCheck 10, ChainCheckOracle 2, FamilyLog 6). ChainCheck also matches the real contracts/ts/hash.ts run under Node 24 on a hostile payload and 144 number literals (ChainCheckOracleTest, generated, ASCII only)
- 2026-11-28 06:37 step 3 done: FamilyMessagingService; PushChannels (alerts IMPORTANCE_HIGH with sound, vibration and public on the lock screen; digest DEFAULT; both made in FamilyModule's init whatever the role); FamilyRoute, FamilyScreens and FamilyLogScreen (join with 6 code boxes prefilled from the join link and POST_NOTIFICATIONS asked after joining on Android 13+; home with the Full log button, red 'High risk' inbox rows and a notifications-off banner with a fix button; full log with 5 s refresh, pull to refresh, the chain line and 'Phone last seen'); FamilyModule with the debug actions Show FCM token, Post a test notification and Check the demo log chain
- 2026-11-28 06:37 deviations: (1) FamilyMessagingService also overrides handleIntent. CH-35 sends notification messages, which the FCM SDK shows itself while the app is in the background without calling onMessageReceived, so every message is recorded in the inbox there (deduplicated by message id); onMessageReceived runs only for messages the SDK did not show, so it always posts. (2) onNewToken returns Boolean (the server took it); joined means role FAMILY plus a member token. (3) getToken() is deprecated in firebase-messaging 26 (register() hands the token only to onRegistered); kept with @Suppress because joining needs the value. (4) Extra files in family/: DemoFeed.kt (the demo feed bundled byte for byte; ChainCheckTest catches drift) and ChainCheckOracleTest.kt; viewKeyFromDashboardUrl sits in FamilyFeedClientTest. (5) Extras: debug action 'Leave the family on this phone', a 'This is my parent's phone' button on the join screen (role back to UNSET, opens setup), a notice when a PARENT phone opens a join link, and a joined family phone re-sends its FCM token at each app start
- 2026-11-28 06:37 for CH-25 and CH-50: FamilyFeedClient keeps its own OkHttpClient and a copy of CH-25's error mapping, because graph.net.http, backendErrorFor and Call.awaitReply are not on main yet and this branch must build alone; once CH-25 is merged, FamilyModule can pass graph.net.http to FamilyFeedClient (one line). Check before merging CH-25: family phones never pair, so HttpBackendClient.familyJoin must not require x-device-token (the card's 'every call except pair' rule would make every join fail with unauthorized), and familyToken needs only x-member-token. Test note: OkHttp 5.4's legacy MockWebServer does not drop the socket for SocketPolicy.DISCONNECT_AT_START (it served an empty 200), so the dropped-connection test shuts a server down instead
- 2026-11-28 06:37 for the human, step 4 (Firebase): 1) console.firebase.google.com > Add project (Analytics can stay off). 2) Project settings > General > Add app > Android, package com.cohelper.app > Register > download google-services.json. 3) Save it as android/app/google-services.json (git-ignored) and rebuild; the google-services plugin then applies by itself. 4) For real alerts from the backend: Project settings > Service accounts > Generate new private key, then set the Supabase secrets FCM_PROJECT_ID (the project id) and FCM_SERVICE_ACCOUNT_JSON (the whole key file) and redeploy. Never commit either file
- 2026-11-28 06:37 for the human, step 5 (second phone): 1) adb install -r android/app/build/outputs/apk/debug/app-debug.apk, built with google-services.json and android/secrets.properties. 2) Open it, choose 'I am family', type your name and the code from the parent's phone (or open the cohelper://join link), Join, allow notifications. Expect 'You will get alerts for <parent> here.' and no 'Notifications are not set up' banner. 3) Long-press the title > Debug > 'family: Show FCM token': expect 'The family backend has this token.'; on the laptop, adb logcat -d -s CoHelperFamily shows the token to copy. 4) Swipe the app away; do not force-stop it (a force-stopped app gets no pushes until it is opened). 5) Firebase console > Messaging > new notification campaign > Send test message with that token; under Additional options set the Android notification channel to 'alerts'. Expect sound and vibration with the app closed; tapping opens the family home with the alert in red under Recent alerts. 6) Full log: expect the family's events and 'Log checked: nothing was changed'. 7) Record the phone model and any battery or autostart setting needed (on MIUI: Autostart on, battery saver 'No restrictions'). Optional manifest tweak for the lead: meta-data com.google.firebase.messaging.default_notification_icon = @drawable/ic_launcher_foreground, so pushes the system shows use the mic icon instead of a plain square
- 2026-11-28 06:37 status -> in_review: branch ch-26-family-mode, staged (23 files, family/ main and test only); family tests 45/45 (JoinCode 7, FamilyJoinService 7, AlertInbox 3, PushPayload 4, FamilyFeedClient 6, ChainCheck 10, ChainCheckOracle 2, FamilyLog 6) and full testDebugUnitTest 91/91; assembleDebug ok without google-services.json; Firebase setup and the second-phone check wait for the human
- 2026-11-28 06:38 merged into main: commit 56adf86, merge 3269d46; verification build running. Checked the coordinator side of the agent's warning: CH-25's familyJoin sends x-app-key (no device token), so family phones can join without pairing. Optional cleanup for CH-50: FamilyFeedClient can take graph.net.http instead of its own OkHttpClient
- 2026-11-28 06:39 status -> done: merged: commit 56adf86, merge 3269d46; merged main builds and passes 493/493 unit tests. Worktree and branch removed. Steps 4 (Firebase project, google-services.json, FCM secrets) and 5 (second phone: join, close the app, console test message on channel alerts) move to CH-52, together with CH-35's live push
