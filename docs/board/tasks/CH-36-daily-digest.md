---
id: CH-36
title: Daily digest
status: in_review
priority: P1
lane: backend
suggested_owner: teammate-b
owner: agent:codex-digest
estimate: S
depends_on: [CH-35]
owns_paths: [supabase/functions/daily-digest/, supabase/migrations/20261128000002_cron.sql]
---

# CH-36: Daily digest

**Goal:** At 21:00 IST, each joined family phone gets one calm push notification summing up the day: what Co-helper did, which reminders were taken or missed, and anything that was blocked. Real-time alerts stay reserved for high-risk events.

**Read first:** plan › Global Constraints (Family layer), Decisions 9; spec › the "Family audit log" row in the product table.

**Files**
- Create: `supabase/functions/daily-digest/{index,handler,digest}.ts`, `supabase/migrations/20261128000002_cron.sql`
- Test: `supabase/functions/daily-digest/digest_test.ts`

**Interfaces**
- Consumes: `Repo` (`allFamilies`, `actionsSince`, `membersOf`), `PushSender` (`FcmSender`, CH-35), `Deps`.
- Produces:
  - `export function buildDigest(family: Family, rows: ActionRow[], dashboardBase: string): PushMessage | null`. It returns null when `rows` is empty. Otherwise the message uses channel `digest`, the title `Today with Co-helper for <parent_name>`, data `{ kind: "digest", dashboard_url }`, and a body of at most 400 characters that holds:
    - Counts: tasks done, rides, orders, reminders taken and missed, blocked actions, scam checks.
    - Up to 3 `summary_en` lines from rows of risk low or high.
  - The handler needs `x-cron-secret == CRON_SECRET` (otherwise 401). For each family it takes `actionsSince(now - 24h)`, builds the digest and sends it with `PushSender` to every member that has an FCM token. It returns `{ sent: <messages sent> }`.
  - The cron migration enables `pg_cron` and `pg_net`, and schedules `daily-digest` at `30 15 * * *` UTC (21:00 IST). The job calls `net.http_post` with the function URL and the `x-cron-secret` header, both read from Supabase Vault (`vault.decrypted_secrets`, names `digest_url` and `cron_secret`). No secret ever appears in the SQL file.

**Steps**
- [x] 1. Write the failing `digest_test.ts`:
  - `countsKinds`: from fixture rows, the body's counts line equals `Tasks done: 2 | Rides: 1 | Orders: 1 | Reminders taken: 1, missed: 1 | Blocked: 1 | Scam checks: 0`.
  - `nullWhenEmpty`.
  - `badCronSecret401`.
  - `sendsOnePerMember`.
- [x] 2. Run `cd supabase/functions && deno task test`. Expected: FAIL. Implement the files, then run again. Expected: PASS.
- [ ] 3. With the human:
  1. Add the Vault secrets `digest_url` and `cron_secret` in the dashboard.
  2. Run `supabase db push` for the cron migration.
  3. Run `supabase functions deploy daily-digest`.
  4. Trigger it once by hand with curl. Expected: the digest notification arrives on a joined family phone (CH-26).
- [ ] 4. Ask the human to approve the commit `feat(backend): daily digest`.

**Done when**
- The tests pass.
- A manual run delivers a digest.

## Log
- 2026-11-28 05:39 claimed by agent:codex-digest (forced)
- 2026-11-28 05:39 Formatter merged as 5b521ed. Starting handler and Vault-backed schedule with a fake push sender in .worktrees/codex-ch-36-daily-digest. Production FCM wiring and live delivery wait for CH-35.
- 2026-11-28 05:41 Handler, production entry point and Vault-backed cron migration implemented. Backend worktree 208/208 tests. Production entry checks against the current CH-35 provider in a disposable snapshot. Keep the branch unmerged until CH-35 lands, then verify against main. Live cron and phone delivery remain pending.
- 2026-11-28 05:44 from CH-35 (2026-11-28): FcmSender (supabase/functions/_shared/fcm.ts) and PushAlerter (_shared/alerter_push.ts) are on main at merge efe6107; wire the digest's production PushSender to FcmSender
- 2026-11-28 05:44 status -> in_review: 287/287 backend tests against main efe6107 with merged CH-35. Production entry type-check and mocked Supabase/OAuth/FCM delivery passed. Awaiting Git identity for commit and merge. Live Supabase migration and family phone receipt remain pending.
- 2026-11-28 05:45 Merged as 9f2a2f3 (commit 0288c71, Piyush-Goenka). Production entry type-check and 287/287 backend tests passed on main. Deleted the verified merged branch and clean worktree. Live Supabase migration and family phone delivery remain in review.
