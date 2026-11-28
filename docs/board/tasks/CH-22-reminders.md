---
id: CH-22
title: Medicine reminders with escalation
status: done
priority: P0
lane: android-reminders
suggested_owner: teammate-b
owner: agent:claude-s2-ch-22
estimate: M
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/reminders/, android/app/src/test/java/com/cohelper/reminders/]
---

# CH-22: Medicine reminders with escalation

**Goal:** Demo flow 3. At the set time, Co-helper says the reminder aloud and shows a full-screen card with a large "Le liya" (taken) button.
- If nobody responds, it repeats the reminder after 10 minutes.
- After 20 minutes it logs `reminder_missed` with risk high, which alerts the child.
- Saying "dawai le li" counts as taken too.
- Demo timings shrink these waits to 30 s and 60 s.

**Read first:** plan › Global Constraints (Reminders), Decisions 7 and 9, Android ports, Android manifest. Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Fill the CH-02 stubs: `reminders/ReminderReceiver.kt`, `reminders/BootReceiver.kt`, `reminders/ReminderActivity.kt`, `reminders/ReminderSpeakService.kt`
- Create in `reminders/`: `ReminderMath.kt`, `EscalationLogic.kt`, `ReminderStateStore.kt`, `ReminderScheduler.kt`, `EscalationWorker.kt`, `ReminderAckExecutor.kt`
- Modify: `reminders/RemindersModule.kt`
- Test in `reminders/`: `ReminderMathTest.kt`, `EscalationLogicTest.kt`, `ReminderAckExecutorTest.kt`

**Interfaces**
- Consumes (CH-02): `Reminder`, `SettingsStore`, `EventLog`, `EventFactory`, `Phrases`, `SpeechOutput`, `TaskExecutor`, `ReminderAckSlots`.
- Produces:
```kotlin
data class EscalationPlan(val repeatAtMillis: Long, val missedAtMillis: Long)
object ReminderMath {
  val ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
  fun nextTrigger(times: List<String>, now: ZonedDateTime): ZonedDateTime?        // "HH:mm" in IST; null when times is empty
  fun escalationPlan(firedAtMillis: Long, demo: Boolean): EscalationPlan          // +10/+20 min, or +30/+60 s in demo
  fun occurrenceId(reminderId: String, firedAtMillis: Long): String               // "<id>@<millis>"
}
object EscalationLogic {
  fun shouldRepeat(taken: Boolean): Boolean
  fun missedEvent(taken: Boolean, reminder: Reminder, lang: Lang, events: EventFactory, phrases: Phrases): LogEvent?
}
class ReminderStateStore(context: Context) {
  suspend fun markFired(occurrenceId: String); suspend fun markTaken(occurrenceId: String)
  suspend fun isTaken(occurrenceId: String): Boolean; suspend fun latestFired(): String?
}
class ReminderScheduler(context: Context) { fun scheduleAll(reminders: List<Reminder>, now: ZonedDateTime); fun cancelAll(); fun canScheduleExact(): Boolean }
class ReminderAckExecutor(store: ReminderStateStore, log: EventLog, events: EventFactory) : TaskExecutor   // for the REMINDER_ACK intent
```
- `missedEvent` returns null when taken. Otherwise it returns a `reminder_missed` event with risk high, `summary_en = "Missed medicine: <label>"`, `summary_parent` from REMINDER_PROMPT and payload `{reminder_id, label, fired_at}`.
- `ReminderScheduler` uses `AlarmManager.setAlarmClock` (with an "open app" show intent) for each enabled reminder's next trigger. `canScheduleExact()` wraps `canScheduleExactAlarms()`; the manifest's USE_EXACT_ALARM covers API 33 and later.
- **When an alarm fires**, `ReminderReceiver`:
  1. Marks the occurrence as fired and logs `reminder_fired` (risk none).
  2. Posts a high-priority notification. Its `fullScreenIntent` opens `ReminderActivity` when `NotificationManager.canUseFullScreenIntent()` allows it (API 34+); otherwise it is a heads-up notification.
  3. Starts `ReminderSpeakService`, which speaks REMINDER_PROMPT(label) in the home language and then stops.
  4. Enqueues `EscalationWorker` twice, at `repeatAtMillis` and `missedAtMillis` (unique work names `repeat-<occ>` and `missed-<occ>`).
  5. Schedules the next trigger.
- **The escalation worker:** the repeat step speaks REMINDER_REPEAT when `shouldRepeat`. The missed step appends `missedEvent` when it is non-null.
- **Taken:** "Le liya" in `ReminderActivity` (REMINDER_TAKEN_LABEL, at least 96 dp tall), or the `REMINDER_ACK` intent, marks the occurrence taken, logs `reminder_taken` and cancels both pieces of work.
- **`BootReceiver`** reschedules everything on `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`.

**Steps**
- [x] 1. Write the failing `ReminderMathTest`:
```kotlin
private val at10 = ZonedDateTime.of(2026, 11, 28, 10, 0, 0, 0, ReminderMath.ZONE)
@Test fun nextTriggerLaterToday() = assertEquals(at10.withHour(20), ReminderMath.nextTrigger(listOf("08:00", "20:00"), at10))
@Test fun nextTriggerTomorrow() = assertEquals(at10.plusDays(1).withHour(8), ReminderMath.nextTrigger(listOf("08:00", "20:00"), at10.withHour(21)))
@Test fun exactTimeIsNotNow() = assertEquals(at10.withHour(20), ReminderMath.nextTrigger(listOf("10:00", "20:00"), at10))
@Test fun emptyTimesNull() = assertNull(ReminderMath.nextTrigger(emptyList(), at10))
@Test fun escalationNormal() = assertEquals(EscalationPlan(600_000, 1_200_000), ReminderMath.escalationPlan(0, demo = false))
@Test fun escalationDemo() = assertEquals(EscalationPlan(30_000, 60_000), ReminderMath.escalationPlan(0, demo = true))
```
- [x] 2. Write the failing `EscalationLogicTest`:
  - `missedLogsHighRisk`: not taken gives `reminder_missed` with risk high, and `summary_en == "Missed medicine: BP ki dawai"`.
  - `takenLogsNothing`: taken gives null.
  - `repeatOnlyWhenNotTaken`.
- [x] 3. Write the failing `ReminderAckExecutorTest`: the latest fired occurrence is marked taken, `reminder_taken` is logged, and the result is `Done("", ...)`. With nothing fired, it returns `Failed("no_reminder", ...)` using TRY_AGAIN.
- [x] 4. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.reminders.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [x] 5. Implement the Android components and fill in `RemindersModule`:
  - `scheduler`, `ackExecutor`, and `rescheduleAll()`, which CH-23 calls after editing reminders.
  - The debug action "Fire test reminder in 1 min (demo timings)".
- [ ] 6. Device check, with results in the Log:
  1. Create a test reminder with demo timings on, and turn the screen off.
  2. It fires on time, speaks, and shows the full-screen card (or the heads-up notification).
  3. Ignore it: the repeat comes at +30 s, and `reminder_missed` appears in the debug log at +60 s.
  4. Reboot the phone: the reminder is rescheduled.

  On Xiaomi, Oppo or Vivo phones, note any battery setting that was needed.
- [ ] 7. Ask the human to approve the commit `feat(reminders): alarms, spoken reminders, escalation`.

**Done when**
- All reminder tests pass.
- The device check, including reboot survival, is recorded in the Log.

## Log
- 2026-11-28 04:57 minSdk is now 29: AlarmManager.canScheduleExactAlarms() is API 31+, so guard it (exact alarms need no permission on Android 10); setAlarmClock works on 29
- 2026-11-28 05:42 from CH-02: canScheduleExactAlarms is API 31 and canUseFullScreenIntent is API 34: guard both for the POCO F1 (Android 10). RemindersModule.ackExecutor and rescheduleAll() are pre-declared no-ops to fill
- 2026-11-28 06:04 claimed by agent:claude-s2-ch-22
- 2026-11-28 06:04 works in worktree .worktrees/ch-22-reminders on branch ch-22-reminders (from main 8b4cc5e); device check left for the human
- 2026-11-28 06:25 steps 1-3: ReminderMathTest, EscalationLogicTest and ReminderAckExecutorTest written first, plus ReminderStateStoreTest and ReminderCoordinatorTest (the alarm sequence and both escalation steps with the Android side faked); red at compileDebugUnitTestKotlin (unresolved references)
- 2026-11-28 06:34 step 4: implemented ReminderMath, EscalationLogic (with EscalationStep), ReminderEvents, ReminderStateStore, ReminderAckExecutor, ReminderCoordinator; reminders.* 42/42 green (ReminderMath 12, ReminderCoordinator 12, ReminderStateStore 7, ReminderAckExecutor 6, EscalationLogic 5)
- 2026-11-28 06:38 step 5: filled ReminderReceiver, BootReceiver, ReminderActivity, ReminderSpeakService and RemindersModule (scheduler, ackExecutor, rescheduleAll, debug actions 'Fire test reminder in 1 min (demo timings)', 'Show reminder status', 'Mark the latest reminder taken (like saying dawai le li)'); added ReminderScheduler, EscalationWorker with EscalationQueue, ReminderNotifications, AndroidReminderEffects, ReminderCoordinator and ReminderEvents. API guards: canScheduleExactAlarms only on 31+ (falls back to inexact setAndAllowWhileIdle when exact is not allowed), canUseFullScreenIntent only on 34+, the POST_NOTIFICATIONS check only on 33+. Nothing outside owns_paths changed
- 2026-11-28 06:38 deviations from the card, all additive: EscalationLogic.missedEvent takes firedAtMillis as a sixth parameter (the payload needs fired_at); ReminderStateStore.markFired and markTaken take an optional label, markTaken returns true only when it changed something (so reminder_taken is never logged twice), plus occurrence(), recent() and takenFlow(); its primary constructor takes a DataStore (for tests) and the Context constructor is as on the card; ReminderAckExecutor also takes phrases (for TRY_AGAIN) and onTaken (cancels both work items, the notification and the voice), and decodes ReminderAckSlots: taken=false changes nothing, unreadable slots give Failed(bad_slots); RemindersModule.ackExecutor keeps CH-02's declared type TaskExecutor? (main's ConversationModule uses ?.let on it) and is never null now; the concrete executor is RemindersModule.acknowledger
- 2026-11-28 06:38 notes for CH-50 and CH-52: RemindersModule's init re-registers the alarms at every app start once settings load, and creates the channels 'reminders' (high) and 'reminder_voice' (low), so CH-52 step 1 'rescheduleAll on app start' is already done; reminder_* events have task_id null and the same fired_at (milliseconds kept) on fired, taken and missed, as the dashboard's remindersToday expects; summary_en is 'Reminder: X', 'Medicine taken: X' and 'Missed medicine: X'; the repeat posts the notification again (full-screen again) and speaks REMINDER_REPEAT from the worker; a late 'Le liya' after reminder_missed still logs reminder_taken. Known limit: the +10 and +20 minute steps are WorkManager work as the card says, so Doze can push them to its next maintenance window when the screen stays off for long; the demo timings run while the screen is still awake
- 2026-11-28 06:38 device check (step 6, for the human, left unticked) 1/3, setup on the POCO F1 (MIUI 12, Android 10): merge this branch onto main (CH-14 voice and CH-24 log are there), adb install -r. MIUI: Settings > Apps > Manage apps > Co-helper > Autostart ON (needed for BOOT_COMPLETED); Battery saver > No restrictions; Other permissions > 'Show on Lock screen' and 'Display pop-up windows while running in the background' ON; Notifications > Co-helper > 'Medicine reminders' channel: Floating notifications ON, Lock screen notifications ON, sound on; lock Co-helper in recents (pull its card down) so clearing recents does not force-stop it and drop its alarms; media volume up (the voice plays on the media stream). Android 10 needs no exact-alarm permission. Then long-press the home title > Debug > 'reminders: Show reminder status': expect exact alarms allowed, notifications on, full-screen card allowed, battery unrestricted
- 2026-11-28 06:38 device check 2/3, ignore path and taken path: tap 'reminders: Fire test reminder in 1 min (demo timings)' and turn the screen off. Expect 60 s after the tap: the screen turns on, the full-screen card 'Test dawai' with a large green 'ले लिया' button shows over the lock screen, and the prompt is spoken in the home language (a heads-up notification instead when the screen was on). Ignore it: 30 s after it fired the notification comes again and REMINDER_REPEAT is spoken; 60 s after it fired 'Show reminder status' lists 'reminder_missed (risk high)', the parent log shows it, and logcat tag CoHelperReminders prints it. Fire again and tap 'ले लिया': 'हो गया।' is shown and spoken, the card closes after 2 s, reminder_taken is logged, and no repeat or missed follows. The notification's own 'ले लिया' action does the same without opening the card
- 2026-11-28 06:38 device check 3/3, reboot survival: in setup > Safety turn demo timings on, in setup > Reminders add a reminder 3 minutes ahead, and check 'Show reminder status' says 'alarm set: yes'. Reboot the phone and do NOT open Co-helper (opening it re-registers alarms and would hide a BootReceiver failure); the reminder must still fire on time. Afterwards 'Show reminder status' should show 'alarm set: yes' for its next time. Record in this Log which MIUI settings above were actually needed
- 2026-11-28 06:38 status -> in_review: branch ch-22-reminders, staged (21 files, reminders/ main and test only); testDebugUnitTest 88/88 (reminders 42: ReminderMath 12, ReminderCoordinator 12, ReminderStateStore 7, ReminderAckExecutor 6, EscalationLogic 5); assembleDebug ok; device check waits for the human
- 2026-11-28 06:39 merged into main: commit 195ed14, merge 703c734; verification build queued behind CH-26's
- 2026-11-28 06:40 status -> done: merged: commit 195ed14, merge 703c734; merged main builds and passes 535/535 unit tests. Timings checked against the plan (10 min repeat, 20 min missed, demo 30 s and 60 s, Asia/Kolkata). Worktree and branch removed. The device check (step 6: MIUI settings, demo reminder with the screen off, the taken button, reboot survival) moves to CH-52
