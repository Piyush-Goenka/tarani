---
id: CH-23
title: Setup wizard and pairing
status: in_progress
priority: P0
lane: android-setup
suggested_owner: teammate-b
owner: agent:claude-s2-ch-23
estimate: L
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/setup/, android/app/src/test/java/com/cohelper/setup/]
---

# CH-23: Setup wizard and pairing

**Goal:** The one-time setup an adult child does on the parent's phone:
- Choose the languages.
- Pair with the family backend, and show the family join code and the dashboard link.
- Turn on every permission, including restricted settings and battery exemptions.
- Add saved places and reminders.
- Set the safety options.

It also reports whether the accessibility service is off (Review Focus 4).

**Read first:** plan › Global Constraints, Android ports (`AppSettings`, `SettingsStore`), Contracts v1 › `/pair`; spec › Alert at the top (restricted settings). Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Modify (fill the CH-02 stub): `setup/SetupRoute.kt`
- Create in `setup/`: `SetupScreens.kt` (Compose), `PermissionChecklist.kt`, `OemAutostart.kt`, `PlaceParser.kt`, `PairingService.kt`, `QrCode.kt` (ZXing core to a Bitmap)
- Modify: `setup/SetupModule.kt`
- Test in `setup/`: `PermissionChecklistTest.kt`, `OemAutostartTest.kt`, `PlaceParserTest.kt`, `PairingServiceTest.kt`

**Interfaces**
- Consumes: `BackendClient`, `PairRequest`, `PairResponse`, `SettingsStore`, `AppSettings`, `SavedPlace`, `Reminder`, `Phrases` (CH-02); `RemindersModule.rescheduleAll()` (CH-22, through the graph; a no-op until it lands).
- Produces:
```kotlin
enum class ChecklistKey { MIC, NOTIFICATIONS, ACCESSIBILITY, EXACT_ALARM, BATTERY, PAIRED }
data class PermissionStatus(val mic: Boolean, val notifications: Boolean, val accessibility: Boolean,
                            val exactAlarm: Boolean, val batteryUnrestricted: Boolean, val paired: Boolean)
data class ChecklistItem(val key: ChecklistKey, val ok: Boolean, val fixAction: String)   // an Intent action or "runtime:<permission>"
object PermissionChecklist { fun evaluate(s: PermissionStatus): List<ChecklistItem> }      // always all six, in enum order
object OemAutostart { fun components(manufacturer: String): List<Pair<String, String>> }    // (package, activity) candidates
object PlaceParser { fun parseLatLng(text: String): Pair<Double, Double>? }                // "28.6315, 77.2167" or a maps URL with @lat,lng
class PairingService(backend: BackendClient, settings: SettingsStore) {
  suspend fun pair(parentName: String, home: Lang, deviceName: String): Result<PairResponse>   // stores token and links in settings
}
```
- `fixAction` values:
  - MIC and NOTIFICATIONS: `runtime:android.permission.RECORD_AUDIO` and `runtime:android.permission.POST_NOTIFICATIONS`.
  - ACCESSIBILITY: `android.settings.ACCESSIBILITY_SETTINGS`.
  - EXACT_ALARM: `android.settings.REQUEST_SCHEDULE_EXACT_ALARM`.
  - BATTERY: `android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
  - PAIRED: `setup:pair`.
- `OemAutostart.components` returns:
  - Xiaomi, Redmi or Poco: `com.miui.securitycenter` / `com.miui.permcenter.autostart.AutoStartManagementActivity`.
  - Oppo or realme: `com.coloros.safecenter` / `com.coloros.safecenter.permission.startup.StartupAppListActivity`.
  - Vivo: `com.vivo.permissionmanager` / `com.vivo.permissionmanager.activity.BgStartUpManagerActivity`.
  - Anything else: an empty list, and the screen falls back to App info.
- **The screens**, in order. Every screen uses large type and has a Back button. Text is in the home language where a phrase exists, and in plain English for the child's setup steps otherwise.
  1. **Who uses this phone, then welcome:** first, two large buttons. "This phone is for my parent" sets `role = PARENT` and continues here; "I am family" sets `role = FAMILY` and opens the "family" route (CH-26). Then the parent's name, plus a home-language picker showing all 11 languages in their own script.
  2. **Pair:** `PairingService.pair`. Show the 6-character pair code in very large type, a QR code of the `join_link`, and a "Share with family" button (ACTION_SEND text: "Install Co-helper, choose 'I am family' and enter code <code>"). Also show a QR code of the `dashboard_url` for anyone without the app.
  3. **Permissions:** the checklist with live status. Each row gets a "Fix" button that runs its `fixAction`.
     - The Accessibility row also has a "Restricted settings help" panel: "Settings > Apps > Co-helper > three-dot menu > Allow restricted settings", with buttons that open App info (`ACTION_APPLICATION_DETAILS_SETTINGS`) and Accessibility settings.
     - The Battery row also offers the OEM autostart screen.
  4. **Saved places:** a label and an address. Look up the latitude and longitude with `Geocoder`, falling back to `PlaceParser` for a pasted "lat, lng" or Maps link. Show the result so the child can confirm it.
  5. **Reminders:** a label and up to 4 "HH:mm" times. Saving calls `rescheduleAll()`.
  6. **Safety:** rehearsal mode (on by default), the spending cap in ₹ (default 1500), demo timings, and "Use AI agent for rides".
  7. **Done:** a summary, and a "Test your voice" button that returns to Home.

**Steps**
- [x] 1. Write the failing tests:
```kotlin
@Test fun checklistReportsAccessibilityOff() {
  val item = PermissionChecklist.evaluate(allOn().copy(accessibility = false)).first { it.key == ChecklistKey.ACCESSIBILITY }
  assertFalse(item.ok); assertEquals("android.settings.ACCESSIBILITY_SETTINGS", item.fixAction) }
@Test fun allGreenWhenEverythingOn() = assertTrue(PermissionChecklist.evaluate(allOn()).all { it.ok })
@Test fun alwaysSixItemsInOrder() = assertEquals(ChecklistKey.entries.toList(), PermissionChecklist.evaluate(allOn()).map { it.key })
@Test fun xiaomiIncludesAutostart() = assertTrue(OemAutostart.components("Xiaomi").any { it.first == "com.miui.securitycenter" })
@Test fun unknownOemIsEmpty() = assertTrue(OemAutostart.components("Nothing").isEmpty())
@Test fun parsesPlainLatLng() = assertEquals(28.6315 to 77.2167, PlaceParser.parseLatLng("28.6315, 77.2167"))
@Test fun parsesMapsUrl() = assertEquals(28.6315 to 77.2167, PlaceParser.parseLatLng("https://www.google.com/maps/@28.6315,77.2167,17z"))
@Test fun rejectsGarbage() = assertNull(PlaceParser.parseLatLng("near the temple"))
@Test fun pairingStoresTokenAndLinks() = runTest { /* fake backend returns the pair.response fixture -> settings has deviceToken, familyJoinLink, dashboardUrl, and role PARENT */ }
@Test fun pairingFailureLeavesSettingsUntouched() = runTest { /* backend failure -> Result.failure, settings unchanged */ }
```
- [x] 2. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.setup.*'`. Expected: FAIL. Implement the pure classes and `PairingService`, then run again. Expected: PASS.
- [ ] 3. Implement the screens and `SetupRoute`. Live status comes from:
  - `ContextCompat.checkSelfPermission` for the mic and notifications.
  - `ServiceBridge.isConnected()` (through `A11yModule.serviceReady`, read from the graph) for accessibility.
  - `canScheduleExactAlarms()` for exact alarms.
  - `PowerManager.isIgnoringBatteryOptimizations` for the battery.
- [ ] 4. Fill in `SetupModule`: `pairing`, `checklist(): List<ChecklistItem>` (built from live status), and the debug action "Show checklist".
- [ ] 5. Device check, recording OEM quirks in the Log:
  1. Run the whole wizard on one phone over an ADB install.
  2. Pair against the deployed `/pair` (after CH-34), or a fake when that is not ready yet.
  3. Every checklist row turns green.
- [ ] 6. Ask the human to approve the commit `feat(setup): setup wizard, permissions checklist, pairing`.

**Done when**
- The setup tests pass, including `checklistReportsAccessibilityOff`.
- The wizard is completed once on a real phone.

## Log
- 2026-11-28 04:57 minSdk is now 29: the 'Allow restricted settings' help applies only on API 33+, and the notification permission request only on API 33+; on the team's MIUI 12 phone, show MIUI's Autostart and battery saver 'No restrictions' steps instead
- 2026-11-28 05:42 from CH-02: ACTION_REQUEST_SCHEDULE_EXACT_ALARM is API 31 and the POST_NOTIFICATIONS runtime request exists only on API 33+: guard both. <queries> lists the Xiaomi, Oppo and Vivo autostart packages. The setup stub already asks the role question; SetupRoute() takes no parameters
- 2026-11-28 05:46 claimed by agent:claude-s2-ch-23
- 2026-11-28 05:46 works in worktree .worktrees/ch-23-setup-wizard on branch ch-23-setup-wizard-and-pairing (from main 9f2a2f3); device check left for the human
- 2026-11-28 05:47 machine note from lead agent:claude-lead-2: 8 Android cards are now in progress at once (CH-10, 13, 14, 15, 16, 23, 24, 25) on a 16 GB Intel Mac that already shows load 52 and 11.4 GB swap. Each Gradle build can take about 4 GB (android/gradle.properties). Keep Gradle runs short and serial within this card (--max-workers=2, --tests filters), and let other builds finish first when the machine is swapping. The Android lane is coordinated by agent:claude-lead
- 2026-11-28 05:49 machine overload (load average 52, swap 11.4 of 12 GB): run every Gradle command through the shared build-slot wrapper, which allows 2 builds machine-wide: /Users/piyushgoenka/Desktop/New-Plans/Hackathons/WhisprFlow/.tools/bin/gradle-slot ./gradlew --max-workers=2 <tasks>. Prefer --tests filters; run the full suite and lint once, at the end. Logged by agent:claude-lead
- 2026-11-28 05:58 steps 1-2: setup tests written first (red: unresolved references), then PermissionChecklist, OemAutostart, PlaceParser, PairingService, QrCode and SetupForms; setup.* 32/32 green (the card's 10 plus extras: every fixAction, OEM case and <queries> check, Maps link forms, pair failure text, QR round trip, reminder times, rupee cap)
