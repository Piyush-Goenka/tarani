---
id: CH-56
title: Google Form through the agent loop
status: backlog
priority: P2
lane: integration
suggested_owner: teammate-a
owner: none
estimate: M
depends_on: [CH-54]
owns_paths: [android/app/src/main/java/com/cohelper/agent/GoalWriter.kt, android/app/src/test/java/com/cohelper/agent/GoalWriterTest.kt, docs/research/integration/CH-56.md]
---

# CH-56: Google Form through the agent loop

**Goal:** The team's origin story, made real. With a Google Form open in Chrome, the parent says "yeh form bhar do". The agent reads each question aloud, fills in the spoken answers, reads the whole form back, asks twice, and stops before Submit in rehearsal mode.

**Read first:** CH-17 and CH-54 and their Logs; the call transcript (`docs/trascript.md`, the Google Form story).

**Steps**
- [ ] 1. Update `GoalWriter` for FORM when `url` is null: "Fill in the Google Form that is open on the screen: ask the user each question, type their answers, read all answers back, then submit." Add the test `formGoalWithoutUrl`. Run the agent tests. Expected: PASS.
- [ ] 2. Create a test Google Form with 3 short questions: name (use a placeholder), village, and "Will you attend?". Open it in Chrome on phone 1.
- [ ] 3. Say "yeh form bhar do" with rehearsal on. Expected:
  - Each question is asked by voice, and the answers are typed into the right fields.
  - The read-back covers all answers.
  - A `confirm_consequential` with category FORM_SUBMIT is asked twice.
  - It stops before Submit.
- [ ] 4. Record the steps, the time and the issues in `docs/research/integration/CH-56.md`. If it works reliably, add it to the demo script as an optional clip (CH-61). Then ask the human to approve the commit.

**Done when**
- One full rehearsal run is recorded. The card is P2: skip it if time is short.

## Log
- 2026-11-28 06:36 from CH-17: GoalWriter.kt's unknownSlotsAreLeftOut test asserts the current FORM goal sentence when the URL is null; update that line when you change the FORM goal
- 2026-11-29 23:36 Added the on-screen form goal and a regression that checks keyboard typing does not skip guarded Submit. Live rehearsal with a staged Google Form is pending.
