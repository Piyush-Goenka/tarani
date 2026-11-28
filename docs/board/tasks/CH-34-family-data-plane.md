---
id: CH-34
title: Family data plane: pair, log-action, family-feed
status: done
priority: P0
lane: backend
suggested_owner: teammate-b
owner: agent:claude-s2-ch-34
estimate: M
depends_on: [CH-03]
owns_paths: [supabase/functions/pair/, supabase/functions/log-action/, supabase/functions/family-feed/]
---

# CH-34: Family data plane: pair, log-action, family-feed

**Goal:** The trust layer's backend. It has three endpoints:
- `/pair` creates a family and a device.
- `/log-action` appends each event to the hash-chained, append-only log, and never stores the same event twice.
- `/family-feed` serves the log to the dashboard.

**Read first:** plan › Global Constraints (Family layer), Review Focus 3, Contracts v1 › `/pair`, `/log-action`, `/family-feed` and the hash chain, Backend shapes, Database.

**Files**
- Create: `supabase/functions/pair/{index,handler}.ts`, `supabase/functions/log-action/{index,handler}.ts`, `supabase/functions/family-feed/{index,handler}.ts`
- Test: `supabase/functions/pair/pair_test.ts`, `supabase/functions/log-action/log_action_test.ts`, `supabase/functions/family-feed/family_feed_test.ts`

**Interfaces**
- Consumes (CH-03): `Repo`, `MemoryRepo`, `Deps`, `readJson`, `requireDevice`, `requireAppKey`, `json`, `errorResponse`, `newToken`, `newPairCode`, `sha256Hex`, `Alerter` (a `NoopAlerter` until CH-35), and the synced `hash.ts` (`chainHash`, `GENESIS_HASH`, `verifyChain`).
- Produces three handlers, each `handle(req: Request, deps: Deps): Promise<Response>`.
- **`pair`:**
  1. `requireAppKey`, then `readJson(req, "pair", "request")`.
  2. Generate `pair_code` with `newPairCode()`, retrying while `familyByPairCode` finds it taken. `view_key` is `newToken(16)` and `device_token` is `newToken(32)`.
  3. `createFamily`, then `createDevice` with `token_hash = sha256Hex(device_token)`.
  4. Return 200 with `PairResponse`. `join_link` is `cohelper://join?code=${pair_code}` and `dashboard_url` is `${DASHBOARD_BASE_URL}/?key=${view_key}`.
- **`log-action`:**
  1. `requireDevice`, then `readJson(req, "log-event", "request")`.
  2. If `actionByEventId(family, event_id)` finds a row, return `{ seq, hash, alerted: false, duplicate: true }`.
  3. Otherwise `last = lastAction(family)`. `seq` is `(last?.seq ?? 0) + 1`, `prev_hash` is `last?.hash ?? GENESIS_HASH`, `server_ts` is `deps.now().toISOString()`, and `hash` is `await chainHash(prev_hash, row)`.
  4. `insertAction`. On `"conflict"`, read `last` again and retry, up to 3 tries. After that, return 500 `internal`.
  5. `touchDevice(deviceId, server_ts)`.
  6. When `risk === "high"`, `alerted = await deps.alerter.alert(family, row)`. An alerter error is logged to the console and counts as `alerted: false`; it never fails the request.
  7. Return `{ seq, hash, alerted, duplicate: false }`.
- **`family-feed`:**
  1. A GET with `key` and `after_seq` (default 0).
  2. `familyByViewKey(key)`, or 404 `not_found`.
  3. `listActions(family.id, after_seq, 200)`.
  4. Return `{ family: { id, parent_name, home_language }, events, last_seen: await repo.lastSeen(family.id) }`.
  5. Send `Cache-Control: no-store` and permissive CORS headers (`Access-Control-Allow-Origin: *`), and answer `OPTIONS` preflights. The dashboard is static, and the view key is the only secret.

**Steps**
- [x] 1. Write the failing tests (with `MemoryRepo`, a fixed `deps.now`, and a recording alerter):
```ts
Deno.test("pair creates a family and a device", async () => { const r = await pairCall(fixture("pair.request.default"));
  assertEquals((await repo.deviceByTokenHash(await sha256Hex(r.device_token)))?.family_id, r.family_id);
  assertMatch(r.pair_code, /^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}$/); assertEquals(r.join_link, `cohelper://join?code=${r.pair_code}`); });
Deno.test("pair requires the app key", ...);                    // 401
Deno.test("first event uses the genesis hash", async () => { const r = await logCall(event("e1"));
  assertEquals(r.seq, 1); assertEquals((await repo.listActions(fam, 0, 10))[0].prev_hash, "0".repeat(64)); });
Deno.test("the chain continues", ...);                          // the second event's prev_hash === the first's hash
Deno.test("duplicateEventIdReturnsExistingRow", async () => { const a = await logCall(event("e1")); const b = await logCall(event("e1"));
  assertEquals([b.seq, b.hash, b.duplicate], [a.seq, a.hash, true]); assertEquals((await repo.listActions(fam, 0, 10)).length, 1); });
Deno.test("a conflict is retried", ...);                        // MemoryRepo forced to return "conflict" once -> success with the next seq
Deno.test("high risk calls the alerter", ...);                  // alerted: true, the alerter saw the row
Deno.test("low risk does not alert", ...);
Deno.test("an alerter error does not fail logging", ...);       // the alerter throws -> 200, alerted false
Deno.test("feed returns events after after_seq", ...);
Deno.test("feed with an unknown key is 404", ...);
Deno.test("stored rows verify with contracts hash.ts", async () => { /* log 3 events */
  assertEquals((await verifyChain(await withFamilyId(repo.listActions(fam, 0, 10)))).ok, true); });
```
- [x] 2. Run `cd supabase/functions && deno task test`. Expected: FAIL. Implement the handlers, then run again. Expected: PASS.
- [ ] 3. Deploy with `supabase functions deploy pair log-action family-feed`. Set `APP_KEY`, `DASHBOARD_BASE_URL` (a placeholder until CH-40 deploys). Smoke test with curl:
  1. Pair.
  2. Log two events.
  3. Fetch the feed. Expected: 2 events, chained.
  4. Log the same `event_id` again. Expected: `duplicate: true`.

  Record the commands in the Log, with every token replaced by `<token>`.
- [ ] 4. Ask the human to approve the commit `feat(backend): pair, hash-chained log-action, family-feed`.

**Done when**
- The tests pass, including `duplicateEventIdReturnsExistingRow`.
- The deployed smoke test is recorded in the Log.

## Log
- 2026-11-28 05:05 from CH-01: LogEvent.event_id has format uuid, so test helpers like event("e1") must produce a real UUID or readJson returns 400; task_id stays free-form
- 2026-11-28 05:07 contract change approved 2026-11-28: canonicalRow now also hashes task_id (null as "") and client_ts, after event_id and before server_ts respectively (see plan Hash chain); use contracts/ts/hash.ts, never a local copy of the formula
- 2026-11-28 05:15 claimed by agent:claude-s2-ch-34 (forced)
- 2026-11-28 05:15 force-start approved by the human 2026-11-28 to run in parallel with CH-03 (in progress, its shared files and interfaces exist); works in the main checkout inside owns_paths (no code commit to branch from yet)
- 2026-11-28 05:18 prerequisite carried over from CH-03: before deploying, apply supabase/migrations/20261128000001_init.sql to the hosted project (SQL editor, or the project-local CLI at .tools/bin/supabase with link and db push), then run CH-03's append-only check and corrected cleanup SQL (see the CH-03 Log) and record the result
- 2026-11-28 05:24 moved to worktree .worktrees/ch-34-family-data-plane on branch ch-34-family-data-plane from main d08c4c8 (coordinator's process change); nothing had been written in ROOT yet; WT baseline deno task test 75 passed, 0 failed. MemoryRepo.forceConflicts exists, so the conflict test uses it; synced _shared/contracts/hash.ts matches contracts/ts/hash.ts (task_id and client_ts included), no lag
- 2026-11-28 05:32 step 1 done: 32 tests written (pair 8, log-action 16, family-feed 8) with stub handlers and final index.ts files, so the tree type-checks; red run: 32 of 32 fail at runtime on 'not implemented'. Beyond the card's 12: pair-code retry and give-up, bad body, missing DASHBOARD_BASE_URL, a competing event taking the seq, a retry racing its first attempt, the 3-try limit, auth and UUID 400s, touchDevice failure, feed headers on errors and preflights, after_seq validation, the 200-event page, and the step 3 smoke test rehearsed in memory
- 2026-11-28 05:37 log-action decisions: (1) on a conflict the retry re-runs the actionByEventId check before re-reading lastAction, so a resend that races its own first attempt is answered duplicate: true instead of failing with 500 after three event_id conflicts; INSERT_TRIES is 3 attempts in total; server_ts is taken per attempt. (2) Once the row is stored, a touchDevice or familyById/alerter error is logged and the phone still gets 200: a 500 there would make the phone resend, get duplicate: true, and the high-risk alert would never go out. (3) Duplicates return before touchDevice, in the card's order, so a resend does not move last_seen. (4) The alerter gets the contract ActionRow (toActionRow), without family_id or device_id
- 2026-11-28 05:37 pair and family-feed decisions: pair answers 500 internal when DASHBOARD_BASE_URL is unset, checked before anything is stored, and strips a trailing slash; pair codes are drawn at most 10 times, then 500; join_link uses the contract's JOIN_LINK_PREFIX. family-feed puts Cache-Control no-store and Access-Control-Allow-Origin * on every answer, errors included (otherwise the browser hides a 404 from the dashboard, which treats 400 and 404 as permanent); OPTIONS answers 204; a non-GET is 405 with code bad_request (the frozen ErrorBody enum has no method code); a missing key is 400; after_seq must be 0 to 2147483647 (actions.seq is a Postgres int); pages hold LIMITS.feedMaxEvents (200); events and last_seen are read in parallel. All names the card lists match the real CH-03 exports
- 2026-11-28 05:37 verified in the worktree: my folders 32 passed, 0 failed (pair 8, log-action 16, family-feed 8); full deno task test 107 passed, 0 failed; deno check of the three index.ts files and deno lint clean; no em or en dashes. Mutation check: 14 deliberate bugs in the handlers (duplicate check outside the loop, stale lastAction on retry, 2 or 4 tries, hash without family_id, alerter row shape, uncaught touchDevice, alert on low risk, wall clock instead of deps.now, CORS only on success, page size 100, family leak, unchecked pair code, missing base URL check) each fail at least one test. Test deps use throwing Proxies for llm, stt and tts, so later CH-30 or CH-31 interface changes cannot break these tests' type-check
- 2026-11-28 05:37 status -> in_review: branch ch-34-family-data-plane (worktree .worktrees/ch-34-family-data-plane, base d08c4c8): 9 files staged, not committed (the agent's own rules forbid it running git commit; the coordinator commits with the card's message feat(backend): pair, hash-chained log-action, family-feed). Verified: 32 of 32 CH-34 tests, full deno task test 107 of 107, deno check and lint clean, 14 of 14 handler mutations caught. Deploy, migration apply and smoke test wait for the human: they need a linked Supabase project, CH-03's migration applied first (05:18 entry), APP_KEY and DASHBOARD_BASE_URL; the smoke test is rehearsed in memory by family_feed_test's last test
- 2026-11-28 05:39 status -> done: merged into main: commit ae8747a, merge baa0de0; main backend 199/199. Deploy, migration apply and the curl smoke test (step 3) move to CH-38 step 4. Answers: a duplicate resend keeps the card's order (no last_seen touch); 405 bad_request for a non-GET feed call is fine
- 2026-11-28 05:44 merged branch ch-34-family-data-plane and worktree .worktrees/ch-34-family-data-plane deleted on the human's instruction (card done, branch already in main, worktree clean and unused); by lead agent:claude-lead-2
