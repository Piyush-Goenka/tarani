# Co-helper task board

A Linear-style board kept as plain files, so two people and several coding agents can split the build without stepping on each other.

- `tasks/CH-XX-<slug>.md`: one card per task. The card's frontmatter holds its status and owner, and its body holds the full instructions.
- `BOARD.md`: the generated view (Ready now, In progress, In review, Blocked, Waiting, Backlog, Done, per-lane counts, problems). Never edit it by hand.
- `render_board.py`: renders `BOARD.md` and safely claims and updates cards. Python 3 standard library only.
- The plan behind every card: `docs/plans/2026-11-28-co-helper-build-plan.md`. Read its Global Constraints and the contract and port sections your card names before you start.

## Statuses

| Status | Meaning | Who moves it |
|---|---|---|
| `backlog` | Later or optional (P2). Not offered as ready. | A human promotes it to `todo` |
| `todo` | Planned. Shown under "Ready now" once every dependency is `done` | `claim` moves it on |
| `in_progress` | Someone owns it and is working | The owner |
| `in_review` | The steps are done and the card's checks pass; waiting for a human to review and approve the commit | The owner |
| `blocked` | Cannot continue: needs a human decision, a contract change, an account or a device | Anyone, with the reason in the Log |
| `done` | Reviewed, committed with approval, and merged into the main branch | The reviewing human |

**Priorities:**
- P0: needed for the demo.
- P1: strong extra.
- P2: nice to have.

**Estimates (agent-hours):**
- S: under 1.
- M: 1 to 3.
- L: 3 to 6.

**Suggested owners:**
- `teammate-a` owns the agent side.
- `teammate-b` owns everything around it.
- The `owner` field is whoever actually holds the card: a teammate or `agent:<name>`.

## Card anatomy

```
---
id: CH-10
title: Screen serializer
status: todo
priority: P0
lane: android-a11y
suggested_owner: teammate-a
owner: none
estimate: M
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/a11y/screen/, ...]
---
# CH-10: ...
Goal, Read first, Files, Interfaces (Consumes / Produces), Steps (checkboxes), Done when
## Log
- 2026-11-28 14:05 claimed by agent:alpha
```

`owns_paths` lists the only files and folders this card may change. `render_board.py` reports a problem when two in-progress cards overlap.

## Commands

Run these against the **main checkout's** board, even when you code in a worktree. That way, every agent sees every claim at once.

```bash
B=<main checkout>/docs/board            # set this once per terminal or agent
python3 $B/render_board.py              # rebuild BOARD.md and list problems
python3 $B/render_board.py status       # who is doing what, step progress, each card's newest Log line
python3 $B/render_board.py watch        # keep BOARD.md fresh (every 30 s) and print a line on every change
python3 $B/render_board.py ready        # cards you can start now (add --lane android-flows to filter)
python3 $B/render_board.py claim CH-10 agent:alpha
python3 $B/render_board.py log CH-10 "selector for Cash differs on Samsung, used desc instead"
python3 $B/render_board.py set CH-10 in_review --note "ScreenSerializerTest 6/6 green"
python3 $B/render_board.py set CH-10 blocked --note "contract change needed: ScreenNode needs 'hint'"
python3 $B/render_board.py set CH-10 done        # humans only, after review and an approved commit
python3 $B/render_board.py check        # exit 1 if anything is inconsistent
```

`claim` is atomic. It refuses a card that is already taken or still waiting on dependencies, unless you pass `--force`, which you should not do without a human's say-so.

## Seeing progress

- In VS Code, open `docs/board/BOARD.md` and press Cmd+Shift+V for the preview. The preview updates by itself whenever the file changes, and every `claim`, `set` and `log` command rewrites the file. Run `watch` in a terminal to refresh it on a timer as well.
- `status` prints the same picture in the terminal: in progress, in review, blocked, ready, waiting and done.
- The Steps column counts a card's ticked checkboxes. Some agents tick them only at the end, so 0/9 can still mean work is under way: the Last update column shows the newest Log line.
- Open any card in `tasks/` to read its full Log.

## Protocol for agents

1. Run `ready`. Pick the highest-priority card in your lane, or the lane you were given. Check that no in-progress card's `owns_paths` overlaps with yours.
2. `claim` it with your name.
3. Create a git worktree and branch `ch-XX-<slug>` for the code (superpowers:using-git-worktrees). Never code in the main checkout while other agents are running.
4. Read the plan sections named in the card, then do the steps in order, ticking the checkboxes in the main checkout's copy of the card as you go.
5. Change only files under your card's `owns_paths`. Shared files (the Android manifest, Gradle files, `AppGraph.kt`, module and route stubs, `supabase/config.toml`) are declared up front by CH-02 and CH-03. If you still must touch one, keep the change additive and say so in the Log.
6. Contracts in `contracts/` are frozen. If your card needs a change, set it to `blocked` with the reason and stop.
7. When every step and check passes, set the card to `in_review` with a note listing what you verified. Then ask the human to approve the commit. **Never run `git commit` or `git push` without that approval**, and never rewrite history.
8. If you get stuck, log what you tried and set the card to `blocked`. Do not guess around a missing account, key, device or decision.
9. Keep every file free of em dash characters, and keep real names, emails, phone numbers and addresses out of tracked files.

## Protocol for humans

- Assign by lane: teammate A takes the agent side, teammate B takes the rest (see the plan's "Suggested split").
- Review `in_review` cards, approve the commit, merge the branch in wave order, then `set <ID> done`.
- Unblock `blocked` cards by deciding, providing the account or key, or approving a contract change. Then set the card back to `in_progress` or `todo`.
- Device cards (CH-04 and CH-50 to CH-58) need a person with the phone, with an agent alongside running `adb`.

## Running several agents

- Each agent gets one card, one worktree and one branch.
- Up to about six agents at a time works well after CH-02 and CH-03 land, as long as their lanes do not overlap.
- Use the starting prompt at the end of the plan.
- If the teammates work on two laptops, sync the board through git: pull before you claim, claim only in your own lanes, and push board changes when commits are approved.
