---
id: CH-34
title: Family data plane: pair, log-action, family-feed
status: todo
priority: P0
lane: backend
suggested_owner: teammate-b
owner: none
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
- [ ] 1. Write the failing tests (with `MemoryRepo`, a fixed `deps.now`, and a recording alerter):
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
- [ ] 2. Run `cd supabase/functions && deno task test`. Expected: FAIL. Implement the handlers, then run again. Expected: PASS.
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
