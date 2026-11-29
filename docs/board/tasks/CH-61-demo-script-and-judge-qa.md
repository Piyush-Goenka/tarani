---
id: CH-61
title: Demo script and judge Q&A sheet
status: done
priority: P0
lane: pitch
suggested_owner: teammate-b
owner: agent:claude-ch-61
estimate: S
depends_on: []
owns_paths: [docs/pitch/demo-script.md, docs/pitch/judge-qa.md]
---

# CH-61: Demo script and judge Q&A sheet

**Goal:** A demo script that fits the 2-minute video and the live finale, and a one-page answer sheet for every hard question. Both come straight from the research report, so the team never improvises a claim the evidence does not support.

**Read first:** spec (`docs/research/Elderly voice agent landscape and tools.md`), especially:
- "Three rehearsed flows, not nine, should carry the demo"
- The judge answer table
- "Rebuttals when a judge says the app cannot go on the Play Store"
- The three claims that backfire
- The Maitri framing in "Nobody ships own-language voice..."

**Files**
- Create: `docs/pitch/demo-script.md`, `docs/pitch/judge-qa.md`

**Steps**
- [ ] 1. Paste the exact Round 2 problem statement from the dashboard at the top of `demo-script.md`, and write one sentence mapping Co-helper onto its wording.
- [x] 2. Write the 2-minute video beats, with seconds per beat:
  1. The problem, in 15 s: one family story and two numbers (149 million people aged 60+; ₹4,005 crore lost by seniors to cyber fraud in 2025).
  2. Flow 1, the Uber ride in Hindi, with the banner and the two "haan" answers.
  3. The same request in Tamil or Bengali, where the reply follows the language.
  4. Flow 2, a Cash on Delivery grocery order.
  5. Flow 3, a missed reminder, cutting to the notification on the family phone and the dashboard.
  6. The close: "Built for a parent who speaks their own language on the phone they already have, with their child in the loop, and it never touches their money."
- [x] 3. Write the live finale script: the same flows plus the optional scam check, with who holds which phone and the fallback cue at each step (from CH-54's ladder).
- [x] 4. Write `judge-qa.md`: one row per question, a 2-sentence answer and one fact with its source. Cover:
  - Why not Gemini, Siri, ChatGPT, "Dot", Perplexity or Jio CallAgent.
  - The Play Store question.
  - Whether an accessibility agent is safe.
  - Maitri: same audience, a WhatsApp chat front end that never does the task.
  - Why not a helper or Elderline.
  - The business model (the adult child pays, employer channels).
  - Language coverage (about 10 Indian languages plus English).
- [x] 5. Add a "Never say" box: "nobody else operates apps", "nobody else speaks Indian languages", "cheaper than ChatGPT", "we are an accessibility tool", "people can just download the APK".
- [ ] 6. Read the script aloud once against a timer, and trim it to 2:00.

**Done when**
- Both files exist.
- The video script times at 2:00 or less.
- Every answer in `judge-qa.md` cites a fact from the report.

## Log
- 2026-11-28 05:05 claimed by agent:claude-ch-61
- 2026-11-28 05:05 lead agent:claude-lead-2: docs-only card, runs in the main checkout (no worktree), touching only its owns_paths
- 2026-11-28 05:33 pending: paste the exact Round 2 problem statement
- 2026-11-28 05:33 pending: read the video script aloud against a timer
- 2026-11-28 05:33 status -> in_review: demo-script.md (provisional Round 2 mapping, 6-beat video script, live finale with roles and CH-54 planned fallback cues, Flow shown on the Mac only) and judge-qa.md (17 two-sentence answers, each citing one report fact, Play Store follow-ups, Never say box) exist; video estimated at 1:53 (203 spoken words at 130 wpm plus 19.5 s of pauses and silent shots); pending human steps: paste the exact Round 2 problem statement (step 1) and read the video script aloud against a timer (step 6)
- 2026-11-28 05:34 status -> done: committed 1c83571 after lead review (sources checked against the report, 1:53 estimate, no em dashes or personal data). Still for a human: step 1 paste the exact Round 2 problem statement and reword the mapping; step 6 read the video script aloud against a timer
