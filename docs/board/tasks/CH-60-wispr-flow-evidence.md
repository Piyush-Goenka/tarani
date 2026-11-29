---
id: CH-60
title: Wispr Flow evidence pack
status: blocked
priority: P0
lane: pitch
suggested_owner: teammate-b
owner: agent:claude-ch-60
estimate: S
depends_on: []
owns_paths: [docs/pitch/wispr-flow-evidence.md, docs/pitch/flow-evidence/]
---

# CH-60: Wispr Flow evidence pack

**Goal:** Show the judges that Co-helper was built by voice with Wispr Flow, since the round asks for it and sister hackathons scored it. This card runs the whole time: start it now and keep adding to it.

**Read first:** spec › "Wispr Flow belongs in the build process and a text field, not behind the mic button" (WeMakeDevs usage cards, Product Space's 20% weighting).

**Files**
- Create: `docs/pitch/wispr-flow-evidence.md` (a running log)
- Create: `docs/pitch/flow-evidence/` (screenshots and recordings; check every image for personal data before saving it)

**Steps**
- [ ] 1. Make sure Flow is signed in with the email registered for the hackathon on every laptop and phone the team uses. The call already moved one account.
- [ ] 2. Dictate prompts, specs and card notes to the coding agents through Flow throughout the build. In the running log, note which board cards were driven mainly by voice.
- [ ] 3. Take a screenshot of Flow's usage or insights view each day, saved as `flow-evidence/YYYY-MM-DD-<name>.png`, and log the word count.
- [ ] 4. Record one 60 to 90 second screen clip of dictating a real prompt into the coding agent, and the agent acting on it. Save it as `flow-evidence/dictation-demo.mp4`.
- [ ] 5. Record the Android side: the Flow bubble typing into Co-helper's home text box (from CH-53).
- [x] 6. Draft the "How we used Wispr Flow" section (5 to 8 lines) for the root README (CH-63) and the submission text.

**Done when**
- At least one usage screenshot per build day, the dictation clip and the README section draft all exist.

## Log
- 2026-11-28 05:05 claimed by agent:claude-ch-60
- 2026-11-28 05:05 lead agent:claude-lead-2: docs-only card, runs in the main checkout (no worktree), touching only its owns_paths
- 2026-11-28 05:15 pending: step 1 (human): sign Flow in with the hackathon-registered email on every laptop and phone the team uses, then tick each device block in section 1 of docs/pitch/wispr-flow-evidence.md (never write the email there). Flow on Android needs Android 13 or later, so the Android 10 test phone is n/a for Flow
- 2026-11-28 05:15 pending: step 2 (human): dictate prompts, specs and card notes to the coding agents through Flow during the build, and add a row for each card driven mainly by voice to section 2 of docs/pitch/wispr-flow-evidence.md
- 2026-11-28 05:15 pending: step 3 (human): each build day, screenshot Flow's usage or insights view, run the personal-data checklist in docs/pitch/flow-evidence/README.md, save it as docs/pitch/flow-evidence/YYYY-MM-DD-name.png (name is the device label, such as laptop-1) and log the word count exactly as shown in section 3
- 2026-11-28 05:15 pending: step 4 (human): record a 60 to 90 s screen clip of dictating a real prompt through Flow into the coding agent and the agent acting on it, check it for personal data, save it as docs/pitch/flow-evidence/dictation-demo.mp4 and fill in its row in section 4
- 2026-11-28 05:15 pending: step 5 (human, during CH-53 step 7): on a phone with Android 13 or later, record the Flow bubble typing into the Co-helper home text box, check it for personal data, save it as docs/pitch/flow-evidence/android-bubble-demo.mp4 and fill in its row in section 4. The Android 10 test phone cannot run Flow
- 2026-11-28 05:15 status -> in_review: scaffolding exists: docs/pitch/wispr-flow-evidence.md (per-device Flow sign-in checklist with Laptop 1-2 and Phone 1-2 placeholders, cards-driven-by-voice table keyed by card id, daily usage table, recordings checklist with expected file names, a personal-data check column for every image and clip, running notes) and docs/pitch/flow-evidence/README.md (naming convention and personal-data checklist). Step 6 done: a 6-line How we used Wispr Flow draft for CH-63 and the submission, with placeholders, per-line sources and claims to avoid. No em dash, no personal data. Pending human steps 1 to 5: Flow sign-in on every device, dictating during the build, daily insights screenshots, dictation-demo.mp4, and android-bubble-demo.mp4 (needs a phone on Android 13 or later, during CH-53 step 7)
- 2026-11-28 05:19 status -> blocked: scaffold and How-we-used-Flow draft committed ae1122b; waiting on human steps 1-5: Flow sign-in on each device, daily insights screenshots, dictation clip, Android bubble clip (needs a phone on Android 13+)
