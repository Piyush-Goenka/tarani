---
id: CH-36
title: Daily digest
status: todo
priority: P1
lane: backend
suggested_owner: teammate-b
owner: none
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
- [ ] 1. Write the failing `digest_test.ts`:
  - `countsKinds`: from fixture rows, the body's counts line equals `Tasks done: 2 | Rides: 1 | Orders: 1 | Reminders taken: 1, missed: 1 | Blocked: 1 | Scam checks: 0`.
  - `nullWhenEmpty`.
  - `badCronSecret401`.
  - `sendsOnePerMember`.
- [ ] 2. Run `cd supabase/functions && deno task test`. Expected: FAIL. Implement the files, then run again. Expected: PASS.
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
