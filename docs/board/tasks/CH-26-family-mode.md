---
id: CH-26
title: Family mode: join, push notifications, family view
status: todo
priority: P0
lane: android-family
suggested_owner: teammate-b
owner: none
estimate: M
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/family/, android/app/src/test/java/com/cohelper/family/, .gitignore]
---

# CH-26: Family mode: join, push notifications, family view

**Goal:** The same APK, installed on the adult child's phone, becomes the alert channel.
- The child picks "I am family", enters the 6-character code from the parent's setup screen, and allows notifications.
- From then on, every high-risk event arrives as a push notification, even with the app closed.
- Tapping a notification opens the family view: recent alerts, plus the full log.

**Read first:** plan › Global Constraints (Family layer), Decisions 8, Contracts v1 › `/family-join` and `/family-token`, Android ports (`Role`, `AppSettings`, `BackendClient`), Android manifest and shared files (Firebase). Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Fill the CH-02 stubs: `family/FamilyRoute.kt`, `family/FamilyMessagingService.kt`, `family/FamilyModule.kt`
- Create in `family/`: `JoinCode.kt`, `FamilyJoinService.kt`, `AlertInbox.kt`, `PushPayload.kt`, `PushChannels.kt`, `FamilyScreens.kt`
- Modify: `.gitignore` (add `android/app/google-services.json`)
- Test in `family/`: `JoinCodeTest.kt`, `FamilyJoinServiceTest.kt`, `AlertInboxTest.kt`, `PushPayloadTest.kt`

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
```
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
     - "<parent_name>'s Co-helper", and a large "Open the full log" button that opens `dashboardUrl` in a Custom Tab.
     - The inbox list, newest first, with high-risk items in red and a text label.
     - A "Notifications are off" banner with a fix button, shown when the permission or the alerts channel is turned off.
  3. **Error states:**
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
```
  In `normalizesCodes`, "ABCI23" is rejected because the letter I is not in the alphabet.
- [ ] 2. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.family.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [ ] 3. Implement `FamilyMessagingService`, `PushChannels`, the screens and `FamilyModule`, with the debug actions "Show FCM token" and "Post a test notification".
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
- The family tests pass.
- A test push from the Firebase console reaches the joined phone with the app closed.

## Log
