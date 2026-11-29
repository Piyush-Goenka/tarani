---
id: CH-01
title: Repo skeleton and contracts v1
status: done
priority: P0
lane: contracts
suggested_owner: teammate-a
owner: agent:claude-lead
estimate: M
depends_on: []
owns_paths: [README.md, .gitignore, contracts/README.md, contracts/deno.json, contracts/allowlist.json, contracts/schemas/, contracts/ts/, contracts/fixtures/*.json, contracts/fixtures/screens/synthetic/]
---

# CH-01: Repo skeleton and contracts v1

**Goal:** Initialize the git repo and freeze the shared contracts (JSON Schemas, golden fixtures, TypeScript types, the hash chain and the allowlist), so every other lane can build against them in parallel.

**Read first:** plan › Global Constraints, Contracts v1, Repository layout.

**Files**
- Create: `README.md`, `.gitignore`, `contracts/README.md`, `contracts/deno.json`, `contracts/allowlist.json`
- Create: `contracts/schemas/` with `common`, `screen-snapshot`, `agent-action`, `stt`, `tts`, `understand`, `agent-step`, `log-event`, `pair`, `family-feed` and `error` (each a `.schema.json`)
- Create: golden fixtures in `contracts/fixtures/`, named `<schema>.<kind>.<case>.json` where `<kind>` is `request`, `response` or `action`. At minimum:
  - `stt.request.hindi`, `stt.response.hindi`
  - `tts.request.tamil`, `tts.response.tamil`
  - `understand.request.ride-hi`, `understand.response.ride-hi`, `understand.response.grocery-bn`, `understand.response.clarify-hi`, `understand.response.scam-hi`
  - `agent-step.request.uber-confirm`, `agent-step.response.uber-confirm`
  - `log-event.request.task-done`, `log-event.response.first`
  - `pair.request.default`, `pair.response.default`
  - `family-feed.response.demo` (at least 6 chained events, with `prev_hash` and `hash` computed by `hash.ts`)
  - `error.response.unauthorized`
- Create: `contracts/fixtures/hash-vectors.json`
- Create: synthetic uiautomator dumps in `contracts/fixtures/screens/synthetic/` (table below)
- Create: `contracts/ts/types.ts`, `contracts/ts/hash.ts`
- Test: `contracts/ts/schemas_test.ts`, `contracts/ts/hash_test.ts`

**Synthetic screens.** Hand-written in the `uiautomator dump` format (`<hierarchy rotation="0"><node index text resource-id class package content-desc checkable checked clickable enabled focusable focused scrollable long-clickable password selected bounds="[l,t][r,b]">`), with a 1080x2400 screen. Later cards assert on these exact texts:

| File | package | Must contain |
|---|---|---|
| `uber-after-deeplink.xml` | com.ubercab | clickable "Confirm pickup", text "Hanuman Mandir" |
| `uber-ride-select.xml` | com.ubercab | "Choose a ride"; clickable row "Uber Go" with child texts "₹240" and "5 min away"; clickable row "Auto" with "₹120" and "3 min away"; clickable payment row "Cash"; clickable button "Confirm Uber Go"; one promo text node of exactly 300 characters |
| `uber-ride-select-upi.xml` | com.ubercab | same as `uber-ride-select.xml`, but the payment row reads "UPI" and there is no "Cash" |
| `uber-payment-picker.xml` | com.ubercab | "Payment options", clickable "UPI", clickable "Cash" |
| `uber-requesting.xml` | com.ubercab | "Finding your ride" |
| `blinkit-search-results.xml` | com.grofers.customerapp | editable search field, result "Capsicum (Shimla Mirch)" with "₹45" and a clickable "ADD" |
| `blinkit-cart-cod.xml` | com.grofers.customerapp | "Capsicum (Shimla Mirch)", "To pay ₹45", selected "Cash on Delivery", clickable "Place order" |
| `blinkit-cart-upi-only.xml` | com.grofers.customerapp | same items, selected "UPI", no Cash option, clickable "Place order" |
| `upi-pin.xml` | com.phonepe.app | "Enter UPI PIN", one EditText with `password="true"` |
| `otp-entry.xml` | com.grofers.customerapp | "Enter OTP", one ordinary EditText |
| `price-mrp.xml` | com.zeptoconsumerapp | "MRP ₹999", "To pay ₹449", "Cash on Delivery", clickable "Place order" |
| `maps-transit.xml` | com.google.android.apps.maps | "Rajiv Chowk", "32 min", "Blue Line" |

**Interfaces**
- Consumes: nothing.
- Produces: every type in plan › Contracts v1, as JSON Schema and as TypeScript. `contracts/ts/hash.ts` exports:
  - `GENESIS_HASH: string`
  - `stableStringify(value: unknown): string`
  - `canonicalRow(row: HashInput): string`
  - `chainHash(prevHash: string, row: HashInput): Promise<string>`
  - `verifyChain(rows: (HashInput & { prev_hash: string; hash: string })[]): Promise<{ ok: boolean; brokenAtSeq: number | null }>`

  `HashInput` is `{ family_id, seq, event_id, task_id, kind, risk, summary_en, summary_parent, parent_language, payload, client_ts, server_ts }` (`task_id` and `client_ts` added by the human on 2026-11-28).

**Steps**
- [x] 1. Run `git init` at the repo root. Do not commit yet.
- [x] 2. Write `.gitignore`. It covers:
  - Android and editor output: `android/.gradle/`, `android/build/`, `android/app/build/`, `android/local.properties`, `android/secrets.properties`, `*.keystore`, `.idea/`, `.DS_Store`.
  - Node: `node_modules/`, `dashboard/dist/`.
  - Supabase: `supabase/.temp/`, `supabase/.branches/`.
  - Env files: `.env` and `.env.*`, keeping `!.env.example`.
  - Board locks: `docs/board/tasks/.locks/`.
- [x] 3. Write `README.md`: one paragraph on what Co-helper is, plus links to `docs/README.md`, the plan and the board.
- [x] 4. Write `contracts/allowlist.json` exactly as in plan › Contracts v1 › Allowlist.
- [x] 5. Write the failing `contracts/ts/schemas_test.ts`. For every fixture except `hash-vectors.json`, it loads `schemas/<schema>.schema.json` and validates against `$defs.<kind>` with Ajv 2020 (`import Ajv2020 from "npm:ajv@8/dist/2020.js"`, plus `npm:ajv-formats@3`). It also includes these negative tests:
```ts
Deno.test("tap without node is rejected", () => assertInvalid("agent-action", "action", { type: "tap" }));
Deno.test("unknown reply language is rejected", () =>
  assertInvalid("understand", "response", { ...fixture("understand.response.ride-hi"), reply_language: "xx" }));
Deno.test("tts speed above 1.2 is rejected", () =>
  assertInvalid("tts", "request", { text: "namaste", language: "hi", speed: 2 }));
Deno.test("ride slots must have the ride shape", () =>
  assertInvalid("understand", "response", { ...fixture("understand.response.ride-hi"), slots: { items: [] } }));
Deno.test("risk must be none, low or high", () =>
  assertInvalid("log-event", "request", { ...fixture("log-event.request.task-done"), risk: "medium" }));
```
- [x] 6. Run `cd contracts && deno test --allow-read`. Expected: FAIL, because the schemas do not exist yet.
- [x] 7. Write the schemas: draft 2020-12, one `$defs` entry per request, response or action, and `additionalProperties: false` on every object except `slots` and `payload`. `AgentAction` is a `oneOf` keyed by a `type` const, and `understand.response` checks `slots` with `if`/`then` on `intent`. Then write the fixtures, using placeholder people and places only (for example the parent "Asha" and the place "Hanuman Mandir").
- [x] 8. Run the tests. Expected: PASS.
- [x] 9. Write the failing `contracts/ts/hash_test.ts`:
```ts
Deno.test("stableStringify sorts keys at every depth", () =>
  assertEquals(stableStringify({ b: 1, a: { d: 2, c: [3, { f: 1, e: 2 }] } }), '{"a":{"c":[3,{"e":2,"f":1}],"d":2},"b":1}'));
Deno.test("canonicalRow matches the frozen vectors", () => { for (const v of vectors) assertEquals(canonicalRow(v.row), v.canonical); });
Deno.test("chainHash matches hashes computed outside TypeScript", async () => {
  for (const v of vectors) assertEquals(await chainHash(v.prev_hash, v.row), v.hash); });
Deno.test("verifyChain accepts the vector chain", async () => assertEquals(await verifyChain(chain), { ok: true, brokenAtSeq: null }));
Deno.test("verifyChain reports the first tampered row", async () =>
  assertEquals(await verifyChain(withSummary(chain, 2, "edited")), { ok: false, brokenAtSeq: 2 }));
```
- [x] 10. Create `fixtures/hash-vectors.json` with three chained rows (seq 1 to 3):
  - Write each `canonical` string by hand from the plan's definition.
  - Compute each `hash` outside TypeScript: `printf '%s' '<prev_hash>|<canonical>' | shasum -a 256`.
  - Store `prev_hash`, `row`, `canonical` and `hash` for every vector.
- [x] 11. Implement `hash.ts` (Web Crypto `crypto.subtle.digest("SHA-256")`, lowercase hex output) and `types.ts`. Run `cd contracts && deno test --allow-read`. Expected: PASS.
- [x] 12. Write `contracts/README.md`, covering:
  - What each file is.
  - The freeze rule: changes go through a blocked card and the human.
  - That CH-02 mirrors the contracts in Kotlin and CH-03 copies them into `supabase/functions/_shared/contracts/` with `sync-contracts.sh`.
- [x] 13. Ask the human to approve the commit `chore: repo skeleton and contracts v1`.

**Done when**
- `cd contracts && deno test --allow-read` passes.
- Every request and response in plan › Contracts v1 has a schema and at least one fixture.
- Every synthetic screen in the table exists and contains its texts.

## Log
- 2026-11-28 04:21 claimed by agent:claude-lead
- 2026-11-28 04:21 split into three parallel sub-agents on disjoint files: (a) schemas, fixtures, types.ts, schemas_test.ts; (b) hash.ts, hash_test.ts, hash-vectors.json, family-feed.response.demo.json; (c) synthetic screens and screens_test.ts. Lead did git init (branch main), .gitignore, README.md, allowlist.json, deno.json
- 2026-11-28 04:21 Deno 2.9.8 downloaded to .tools/bin (gitignored, checksum verified), no global install. Card's default imports of ajv and ajv-formats fail type-checking on Deno 2.9.8; working form: import { Ajv2020 } from 'ajv' and a typed cast of the ajv-formats default import
- 2026-11-28 04:43 plan revised at 04:36 (FCM family push replaces Telegram): told sub-agent (a) to follow it, so PairResponse uses join_link, and schemas plus fixtures are added for family-join, family-token and daily-digest, beyond the card's list of 11 schemas, so every endpoint in Contracts v1 has a schema
- 2026-11-28 05:01 sub-agent (b) done: hash.ts, hash_test.ts (12/12), hash-vectors.json (computed in Python, cross-checked with printf and shasum), family-feed.response.demo.json (13 chained events). Sub-agent (c) done: 12 synthetic screens (xmllint clean) and screens_test.ts (55/55), which simulates the CH-10, CH-11, CH-16, CH-18, CH-19 and CH-20 rules against the XML. Lead re-ran both test files: green
- 2026-11-28 05:05 sub-agent (a) done: 14 schemas (the card's 11 plus family-join, family-token, daily-digest per the 04:36 plan revision), 38 fixtures (including one per AgentAction type), types.ts, schemas_test.ts (116/116). The agent-step uber-confirm snapshot equals the serializer output of synthetic/uber-ride-select.xml. Deviation: FamilyJoinRequest.pair_code accepts lower case, spaces and dashes because CH-35 normalizes after readJson
- 2026-11-28 05:05 status -> in_review: cd contracts && deno test --allow-read: 183 passed, 0 failed (schemas 116, hash 12, screens 55), also from the repo root; 40 fixtures validate; all 12 synthetic screens pass xmllint; no em or en dash and no personal data in README.md, .gitignore or contracts/; contracts/README.md written. Open for the human: whether the hash should also cover task_id and client_ts, and approval of the commit 'chore: repo skeleton and contracts v1'
- 2026-11-28 05:07 status -> in_progress: reopened: the human approved adding task_id and client_ts to canonicalRow (plan Hash chain section updated), and keeping docs/trascript.md untracked; then the commit 'chore: repo skeleton and contracts v1' is approved, pending the final confirmation
- 2026-11-28 05:13 status -> in_review: hash change applied: canonicalRow covers task_id and client_ts; vectors regenerated in Python and cross-checked with shasum; demo re-chained with only prev_hash and hash changed; lead re-verified vectors and demo with an independent Python implementation; full suite 185 passed, 0 failed; docs/trascript.md added to .gitignore
- 2026-11-28 05:16 status -> done: the human approved; committed as b5e8224 'chore: repo skeleton and contracts v1' on main (76 files, path-limited, no co-author trailer)
