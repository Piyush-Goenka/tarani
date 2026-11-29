---
id: CH-42
title: Recover dashboard polling after a stalled request
status: done
priority: P1
lane: dashboard
suggested_owner: teammate-b
owner: agent:codex-dashboard
estimate: S
depends_on: [CH-40]
owns_paths: [dashboard/src/api.ts, dashboard/src/api.test.ts]
---

# CH-42: Recover dashboard polling after a stalled request

The dashboard awaits each family-feed request before scheduling the next one. If a request stalls, the feed stops updating until the page reloads.

- [x] Bound the time spent reading a feed request and surface timeouts through the existing retry path. Keep the last successful cursor so the retry fetches any missed updates.
- [x] Cancel any active request when polling stops. Keep immediate pagination and the existing behavior for permanent errors.
- [x] Verify timeout recovery and cancellation with deterministic tests, then run the dashboard tests and production build.

## Log
- 2026-11-28 05:39 claimed by agent:codex-dashboard
- 2026-11-28 05:39 Worktree .worktrees/codex-ch-42-dashboard-poll-recovery on branch ch-42-dashboard-poll-recovery.
- 2026-11-28 05:40 status -> in_review: Dashboard 55/55 tests, typecheck, lint and production build passed. Ready for commit after Git identity confirmation.
- 2026-11-28 05:42 status -> done: reviewed, committed and merged by lead agent:claude-lead-2 (the owner was waiting for a git identity confirmation; the human authorised session commits with the configured identity): commit 423c471, merge 48b5f86. Checked in the worktree: vitest 55/55, tsc -b, oxlint and vite build pass; diff limited to dashboard/src/api.ts and api.test.ts; no em dashes. Worktree .worktrees/codex-ch-42-dashboard-poll-recovery left in place for its owner to remove
- 2026-11-28 05:42 Merged into main as 48b5f86 (task commit 423c471). Dashboard 55/55 and production build passed again on main. Deleted the verified merged branch and clean worktree.
