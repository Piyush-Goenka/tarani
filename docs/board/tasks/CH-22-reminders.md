---
id: CH-22
title: Medicine reminders with escalation
status: in_progress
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
- [ ] 1. Write the failing `ReminderMathTest`:
```kotlin
private val at10 = ZonedDateTime.of(2026, 11, 28, 10, 0, 0, 0, ReminderMath.ZONE)
@Test fun nextTriggerLaterToday() = assertEquals(at10.withHour(20), ReminderMath.nextTrigger(listOf("08:00", "20:00"), at10))
@Test fun nextTriggerTomorrow() = assertEquals(at10.plusDays(1).withHour(8), ReminderMath.nextTrigger(listOf("08:00", "20:00"), at10.withHour(21)))
@Test fun exactTimeIsNotNow() = assertEquals(at10.withHour(20), ReminderMath.nextTrigger(listOf("10:00", "20:00"), at10))
@Test fun emptyTimesNull() = assertNull(ReminderMath.nextTrigger(emptyList(), at10))
@Test fun escalationNormal() = assertEquals(EscalationPlan(600_000, 1_200_000), ReminderMath.escalationPlan(0, demo = false))
@Test fun escalationDemo() = assertEquals(EscalationPlan(30_000, 60_000), ReminderMath.escalationPlan(0, demo = true))
```
- [ ] 2. Write the failing `EscalationLogicTest`:
  - `missedLogsHighRisk`: not taken gives `reminder_missed` with risk high, and `summary_en == "Missed medicine: BP ki dawai"`.
  - `takenLogsNothing`: taken gives null.
  - `repeatOnlyWhenNotTaken`.
- [ ] 3. Write the failing `ReminderAckExecutorTest`: the latest fired occurrence is marked taken, `reminder_taken` is logged, and the result is `Done("", ...)`. With nothing fired, it returns `Failed("no_reminder", ...)` using TRY_AGAIN.
- [ ] 4. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.reminders.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [ ] 5. Implement the Android components and fill in `RemindersModule`:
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
