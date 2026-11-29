---
id: CH-52
title: Reminder escalation end to end
status: todo
priority: P0
lane: integration
suggested_owner: teammate-b
owner: none
estimate: M
depends_on: [CH-50, CH-22, CH-26, CH-35, CH-40]
owns_paths: [android/app/src/main/java/com/cohelper/reminders/RemindersModule.kt, docs/research/integration/CH-52.md]
---

# CH-52: Reminder escalation end to end

**Goal:** Demo flow 3, from the phone to the child. A missed medicine reminder repeats, then lands as a push notification on the family phone and as a red row on the dashboard, in front of the judges.

**Read first:** CH-22, CH-26 and CH-35 and their Logs; plan › Global Constraints (Reminders), Decisions 9.

**Steps**
- [ ] 1. Wire `RemindersModule` into the graph, if CH-50 did not already: `rescheduleAll` on app start, and the ack executor for REMINDER_ACK. Rebuild and install over ADB.
- [ ] 2. Set up a reminder "BP ki dawai" two minutes ahead, with demo timings on. A second phone runs Co-helper in family mode and has joined with the pair code, with notifications allowed. The dashboard is open on a laptop.
- [ ] 3. **Ignore path:** it fires and speaks, the repeat comes at +30 s, and `reminder_missed` follows at +60 s. Expected:
  - The family phone's notification arrives within 10 s of the missed event, with the app closed, and tapping it opens the family view.
  - The dashboard shows a red alert and "missed: 1".

  Record the times.
- [ ] 4. **Taken path:** tap "Le liya". Expected: `reminder_taken` is logged, there is no repeat and no alert. Repeat the run, saying "dawai le li" instead of tapping. Expected: it counts as taken too.
- [ ] 5. **Robustness:**
  - Screen off: it still fires.
  - Reboot: it is rescheduled.
  - On a Xiaomi, Oppo or Vivo phone with battery set to Unrestricted: it fires on time.

  Note the settings each phone needed.
- [ ] 6. Record the results in `docs/research/integration/CH-52.md`, then ask the human to approve any wiring commit.

**Done when**
- The ignore path delivers a push notification to the family phone, the dashboard updates live, and the taken path stays quiet, all on at least one phone.

## Log
- 2026-11-28 06:39 from CH-26 and CH-35 (2026-11-28): needs the Firebase project (Android app com.cohelper.app, android/app/google-services.json, Supabase secrets FCM_PROJECT_ID and FCM_SERVICE_ACCOUNT_JSON) and a second phone joined in family mode; first send a Firebase console test message on channel alerts with the family app closed, then log a high-risk event and expect the push within 10 s. From CH-22: MIUI needs Autostart on, Battery saver No restrictions, Show on Lock screen and pop-up windows allowed, the Medicine reminders channel's floating and lock-screen notifications on, and the app locked in recents; Debug > Fire test reminder in 1 min (demo timings), screen off: card and speech at +60 s, repeat 30 s after firing, reminder_missed 60 s after firing; a real reminder must survive a reboot without opening the app
- 2026-11-29 23:43 Android 14 emulator fired a synthetic one-shot reminder with demo timings and recorded reminder_fired and reminder_missed locally. Physical-phone timing, spoken acknowledgement, live dashboard and Firebase delivery still need the paired-device rehearsal.
