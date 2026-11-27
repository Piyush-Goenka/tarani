---
id: CH-63
title: Submission write-up and root README
status: todo
priority: P1
lane: pitch
suggested_owner: teammate-b
owner: none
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
- [ ] 1. Write `submission.md`:
  - **Idea** (50 to 500 words, the form's limit): the problem, the product, why voice, and why now.
  - **Builder prompt:** one paragraph a builder could use to recreate the prototype.
  - **Impact:** who benefits and how much, with 3 numbers cited from the report.
  - **Links:** the video, the repo, and the dashboard demo (`?key=demo`).
- [ ] 2. Rewrite `README.md` with these sections:
  - What Co-helper is (3 lines) and a screenshot.
  - The architecture diagram, from the plan.
  - "Run it": the ADB install, `secrets.properties`, Supabase deploy and the dashboard.
  - The safety rules.
  - The languages.
  - "How we used Wispr Flow" (from CH-60).
  - Credits.
- [ ] 3. Scrub both files: placeholders only, no keys, tokens, emails or phone numbers, and no em dashes.
- [ ] 4. Ask the human to approve the commit `docs: submission and readme`.

**Done when**
- `submission.md` fits the form's limits.
- The README's "Run it" steps work on a clean checkout, checked by one teammate.

## Log
