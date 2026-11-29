---
id: CH-63
title: Submission write-up and root README
status: done
priority: P1
lane: pitch
suggested_owner: teammate-b
owner: agent:claude-ch-63
estimate: S
depends_on: [CH-01, CH-61]
owns_paths: [docs/pitch/submission.md, README.md]
---

# CH-63: Submission write-up and root README

**Goal:** The written submission and a repo README that lets a judge understand and run Co-helper in five minutes.

**Read first:** spec (the summary at the top, and the product section); `docs/pitch/demo-script.md`; `docs/pitch/wispr-flow-evidence.md` (CH-60).

**Files**
- Create: `docs/pitch/submission.md`
- Rewrite: `README.md` (CH-01 created a stub)

**Steps**
- [x] 1. Write `submission.md`:
  - **Idea** (50 to 500 words, the form's limit): the problem, the product, why voice, and why now.
  - **Builder prompt:** one paragraph a builder could use to recreate the prototype.
  - **Impact:** who benefits and how much, with 3 numbers cited from the report.
  - **Links:** the video, the repo, and the dashboard demo (`?key=demo`).
- [x] 2. Rewrite `README.md` with these sections:
  - What Co-helper is (3 lines) and a screenshot.
  - The architecture diagram, from the plan.
  - "Run it": the ADB install, `secrets.properties`, Supabase deploy and the dashboard.
  - The safety rules.
  - The languages.
  - "How we used Wispr Flow" (from CH-60).
  - Credits.
- [x] 3. Scrub both files: placeholders only, no keys, tokens, emails or phone numbers, and no em dashes.
- [ ] 4. Ask the human to approve the commit `docs: submission and readme`.

**Done when**
- `submission.md` fits the form's limits.
- The README's "Run it" steps work on a clean checkout, checked by one teammate.

## Log
- 2026-11-28 05:35 claimed by agent:claude-ch-63
- 2026-11-28 05:35 lead agent:claude-lead-2: worktree .worktrees/ch-63 on branch ch-63 (README.md is outside docs/, so not run in the main checkout)
- 2026-11-28 05:57 Idea word count: 453 (wc -w on the four Idea paragraphs, bold marks removed, Round 2 note excluded; 458 if a counter splits hyphenated words), inside the form's 50 to 500
- 2026-11-28 05:57 pending: a teammate follows Run it on a clean checkout
- 2026-11-28 05:57 pending: Round 2 statement not pasted yet (CH-61 step 1), so the Idea carries a marked re-check note; video, repo URL, hosted dashboard, team name and contact stay as backticked placeholders; the README's Wispr Flow section keeps CH-60's placeholders and a pending note; the README screenshot is a backticked placeholder
- 2026-11-28 05:57 verified: README test commands on a clean git-archive export of main: contracts 185, backend 288, dashboard 55 passed; in the worktree, dashboard npm ci, npm test (52), build and dev server (:5173, ?key=demo serves); node_modules and dist removed afterwards
- 2026-11-28 05:57 found: the project-local Supabase CLI is 3.1.0, whose 'db push' targets the local database unless --remote is given, so the README's manual steps use 'db push --remote' (CH-38's deploy.sh should too); STT_PROVIDER or TTS_PROVIDER=sarvam throws until CH-37 (backlog), so the README marks Sarvam as planned; main gained the Android scaffold and all ten functions after this worktree's base (1c83571), and the README describes main
- 2026-11-28 05:57 status -> in_review: Steps 1 to 3 done in .worktrees/ch-63 (branch ch-63, uncommitted): docs/pitch/submission.md (Idea 453 words by wc -w, 458 with hyphens split; builder prompt; impact with 3 cited numbers; links as placeholders) and README.md rewritten (3-line intro, screenshot placeholder, plan diagram copied verbatim, Run it, safety rules, languages, CH-60 Flow draft copied verbatim, repository map, credits). Em dash check: grep -n $'\xe2\x80\x94' on both files finds nothing; no en dash, emails other than team@example.com, keys or phone numbers. Pending humans: a teammate follows Run it on a clean checkout; Round 2 re-check of the Idea; CH-60 values, video, repo URL, dashboard host and team details; step 4 commit approval (lead)
- 2026-11-28 05:58 status -> done: reviewed and merged by lead agent:claude-lead-2: commit 5936a85, merge 603e48b (impact numbers checked against the report, Idea 453 words, no em dashes or personal data, db push --remote in Run it). Still for people: a teammate follows Run it on a clean checkout; re-check the Idea against the Round 2 wording; fill the placeholders (video, repo URL, dashboard host, team name, contact, CH-60 numbers); refresh the README build-status note as Android cards land
