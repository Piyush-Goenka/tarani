---
id: CH-58
title: Demo rehearsal and phone preparation
status: todo
priority: P0
lane: integration
suggested_owner: teammate-a
owner: none
estimate: M
depends_on: [CH-51, CH-52, CH-53]
owns_paths: [docs/pitch/demo-checklist.md]
---

# CH-58: Demo rehearsal and phone preparation

**Goal:** Two phones that run the demo the same way every time, a laptop with the dashboard, and a rehearsed fallback for each thing that can go wrong.

**Read first:** `docs/pitch/demo-script.md` (CH-61); the integration notes in `docs/research/integration/` (one file per card); spec › the alert at the top and "A dozen failure points".

**Files**
- Create: `docs/pitch/demo-checklist.md`, a printable checklist with one tick box per item below.

**Steps**
- [ ] 1. Prepare phone 1 (Samsung) and phone 2 (Xiaomi, Redmi or another Indian-market brand). On each:
  - The APK is installed over ADB, accessibility is on (restricted settings done), and the mic, notifications, exact alarms and battery Unrestricted are set, with autostart where the OEM needs it.
  - Uber and the grocery app are logged in, the demo address is set, and Cash and Cash on Delivery are confirmed.
  - The saved places and the reminder are set up, rehearsal is on, and the cap is ₹1,500.
  - It is paired, and a third phone runs Co-helper in family mode, joined with the pair code, with notifications allowed and battery set to Unrestricted.
- [ ] 2. On the laptop: the dashboard is open on the real `dashboard_url`, the scrcpy mirror is ready, and the backup video file is on the desktop.
- [ ] 3. Run the full demo script twice per phone, timing each run. Expected: every flow works in both runs, or the fallback is used and noted.
- [ ] 4. Rehearse the fallback ladder once each: Level 0/1 switch, laptop ADB mode, the video.
- [ ] 5. For the finale (13 Dec): Supabase free projects pause after 7 idle days. Note the plan to keep it active (a daily digest or a manual call) or to upgrade before then.
- [ ] 6. Privacy pass: no real phone numbers, addresses or names on any screen that will be shown or recorded.

**Done when**
- Two clean runs per phone are logged.
- The checklist exists and is printed or saved for the finale.

## Log
- 2026-11-28 04:57 minSdk is now 29: on the POCO F1 (Android 10, MIUI 12) there are no restricted settings; set Autostart on and battery saver to 'No restrictions' for Co-helper instead
- 2026-11-28 05:34 from CH-61: /pair makes a new family per parent phone and a family phone joins one family, so a spare parent phone (phone 3) would not feed phone 1's family view or dashboard. Plan for it in rehearsal: pair the spare as its own family with its own family phone, or carry the primary pairing over (lead agent:claude-lead-2)
- 2026-11-28 05:42 heads-up from lead agent:claude-lead-2: docs/pitch/demo-checklist.md (this card's owns_paths) is already merged on main (8045ca7 via baa3770), although this card was never claimed. Build on it; don't redo it
