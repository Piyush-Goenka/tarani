---
id: CH-03
title: Supabase scaffold: schema, shared utilities, test harness
status: in_progress
priority: P0
lane: backend
suggested_owner: teammate-b
owner: agent:claude-ch-03
estimate: M
depends_on: [CH-01]
owns_paths: [supabase/config.toml, supabase/migrations/20261128000001_init.sql, supabase/.env.example, supabase/sync-contracts.sh, supabase/functions/deno.json, supabase/functions/_shared/env.ts, supabase/functions/_shared/http.ts, supabase/functions/_shared/auth.ts, supabase/functions/_shared/lang.ts, supabase/functions/_shared/phrases.ts, supabase/functions/_shared/repo.ts, supabase/functions/_shared/repo_supabase.ts, supabase/functions/_shared/repo_memory.ts, supabase/functions/_shared/alerter.ts, supabase/functions/_shared/llm.ts, supabase/functions/_shared/stt.ts, supabase/functions/_shared/tts.ts, supabase/functions/_shared/deps.ts, supabase/functions/_shared/ids.ts, supabase/functions/_shared/contracts/, supabase/functions/_shared/tests/lang_test.ts, supabase/functions/_shared/tests/http_test.ts, supabase/functions/_shared/tests/auth_test.ts, supabase/functions/_shared/tests/repo_memory_test.ts, supabase/functions/_shared/tests/contracts_sync_test.ts]
---

# CH-03: Supabase scaffold: schema, shared utilities, test harness

**Goal:** Stand up the Supabase project folder, the database schema and the shared backend utilities, so every endpoint card can be written and tested against an in-memory repo with no Docker and no live keys.

**Read first:** plan › Global Constraints, Contracts v1, Backend shapes, Database.

**Files**
- Create:
  - `supabase/config.toml`: from `supabase init`, with `[functions.<name>] verify_jwt = false` for stt, tts, understand, agent-step, pair, log-action, family-feed, family-join, family-token and daily-digest.
  - `supabase/migrations/20261128000001_init.sql` (plan › Database).
  - `supabase/.env.example` (every variable from the env table below, with empty values).
  - `supabase/sync-contracts.sh`: copies `contracts/ts/*.ts`, `contracts/schemas/*.json` and `contracts/allowlist.json` into `supabase/functions/_shared/contracts/`.
  - `supabase/functions/deno.json`, with:
    - Imports: `"@supabase/supabase-js": "npm:@supabase/supabase-js@2"`, `"ajv": "npm:ajv@8/dist/2020.js"`, `"ajv-formats": "npm:ajv-formats@3"`, `"@std/assert": "jsr:@std/assert@1"`, `"@anthropic-ai/sdk": "npm:@anthropic-ai/sdk"` (pin the version the first install resolves, and log it) and `"jose": "npm:jose@5"`. CH-01's Log records the Ajv import form that type-checks on the team's Deno version; use the same form.
    - Task `"test": "deno test --allow-env --allow-read"`.
- Create in `supabase/functions/_shared/`:
  - `env.ts`, `http.ts`, `auth.ts`, `lang.ts`, `phrases.ts`, `ids.ts`, `deps.ts`
  - `repo.ts` (interfaces), `repo_supabase.ts`, `repo_memory.ts`
  - `alerter.ts`: the `Alerter` interface, `NoopAlerter` and `alerterFromEnv(): Alerter`, which returns `NoopAlerter` (CH-35 replaces it).
  - `llm.ts`: the `Llm` interface and `llmFromEnv(): Llm`, which returns an unwired stub (CH-30 replaces it).
  - `stt.ts`: the `Stt` interface and `sttFromEnv(): Stt`, which returns an unwired stub (CH-31 replaces it).
  - `tts.ts`: the `Tts` interface and `ttsFromEnv(): Tts`, which returns an unwired stub (CH-31 replaces it).
  - `deps.ts`: `Deps` and `depsFromEnv()`, which calls the four `*FromEnv()` functions. Later cards never edit `deps.ts`.
- Test: `supabase/functions/_shared/tests/{lang,http,auth,repo_memory,contracts_sync}_test.ts`

**Environment variables** (Supabase secrets in production; never commit real values):

| Purpose | Variables |
|---|---|
| Database | `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY` |
| Gemini (switch) | `GEMINI_API_KEY`, `GEMINI_MODEL` |
| Claude (default) | `ANTHROPIC_API_KEY`, `CLAUDE_MODEL` (`claude-sonnet-5-5`), `CLAUDE_UNDERSTAND_EFFORT` (`low`), `CLAUDE_AGENT_EFFORT` (`medium`) |
| Model choice | `LLM_PROVIDER` (`claude`, the default, or `gemini`) |
| ElevenLabs | `ELEVENLABS_API_KEY`, `ELEVENLABS_STT_MODEL`, `ELEVENLABS_TTS_MODEL`, `ELEVENLABS_VOICE_ID` |
| Sarvam | `SARVAM_API_KEY` |
| Speech choice | `STT_PROVIDER`, `TTS_PROVIDER` (`elevenlabs` or `sarvam`) |
| Family push | `FCM_PROJECT_ID`, `FCM_SERVICE_ACCOUNT_JSON` (the service-account key JSON as one secret) |
| App and cron | `APP_KEY`, `DASHBOARD_BASE_URL`, `CRON_SECRET` |

**Interfaces**
- Consumes: `contracts/` (through the synced copy).
- Produces, exactly as named in plan › Backend shapes:
  - Types: `Repo`, `Family`, `Deps`, `HttpError`, `ProviderError`, `Alerter`, `NoopAlerter`, `MemoryRepo`, `SupabaseRepo`.
  - `json(status: number, body: unknown): Response` and `errorResponse(err: unknown): Response`. The latter maps `HttpError` to its status and code, `ProviderError` to 502 `provider_error` (or 429 `rate_limited`), and anything else to 500 `internal`.
  - `readJson<T>(req: Request, schema: string, def: string): Promise<T>`: validates against the synced schema and throws `HttpError(400, "bad_request", <ajv errors>)`.
  - `requireDevice(req: Request, repo: Repo): Promise<{ deviceId: string; familyId: string }>`: reads `x-device-token`, hashes it with `sha256Hex` and throws `HttpError(401, "unauthorized", ...)` when it does not match.
  - `requireAppKey(req: Request, env: (n: string) => string | undefined): void`.
  - `normalizeLanguage(raw: string | null | undefined): Lang | null` (plan › Contracts v1 › Language code normalization).
  - `phrase(key: "apology" | "network" | "no_payment" | "stopped", lang: Lang): string` (Hindi and English now; CH-53 fills the rest; missing languages fall back to English).
  - `sha256Hex(s: string): Promise<string>`, `newToken(bytes?: number): string` (base64url, default 32 bytes), `newPairCode(): string` (6 characters from `ABCDEFGHJKMNPQRSTUVWXYZ23456789`).
  - `depsFromEnv(): Deps` builds the deps from `llmFromEnv()`, `sttFromEnv()`, `ttsFromEnv()` and `alerterFromEnv()`. Until CH-30, CH-31 and CH-35 land, the stubs throw `ProviderError("unwired", 501, ...)`, apart from the alerter, which is a no-op.

**Steps**
- [ ] 1. Run `supabase init` at the repo root (needs the Supabase CLI; if it is not installed, block the card and ask). Set `verify_jwt = false` for the ten functions.
- [ ] 2. Write `sync-contracts.sh` and run it. Write the failing `contracts_sync_test.ts`, which asserts that every file in `_shared/contracts/` is byte-identical to its source in `contracts/`. Run it, then make it pass.
- [ ] 3. Write the failing `lang_test.ts`:
```ts
for (const [raw, want] of [["hin","hi"],["hi-IN","hi"],["hi","hi"],["eng","en"],["od-IN","or"],["ory","or"],["ben","bn"],
  ["tam","ta"],["tel","te"],["mar","mr"],["guj","gu"],["kan","kn"],["mal","ml"],["pan","pa"],["pa-IN","pa"],["urd",null],[null,null]])
  Deno.test(`normalizeLanguage(${raw})`, () => assertEquals(normalizeLanguage(raw as string | null), want));
```
- [ ] 4. Write the failing `http_test.ts`, `auth_test.ts` and `repo_memory_test.ts`:
```ts
Deno.test("readJson rejects a body that breaks the schema", async () => {
  const err = await assertRejects(() => readJson(post({ mime: "audio/wav" }), "stt", "request"), HttpError);
  assertEquals([err.status, err.code], [400, "bad_request"]); });
Deno.test("readJson accepts the golden fixture", async () => assertEquals((await readJson(post(fixture("stt.request.hindi")), "stt", "request")).mime, "audio/wav"));
Deno.test("requireDevice accepts a known token", async () => { const repo = await repoWithDevice("tok123");
  assertEquals((await requireDevice(withHeader("x-device-token", "tok123"), repo)).familyId, repo.familyIdForTest); });
Deno.test("requireDevice rejects a missing token with 401", ...);
Deno.test("requireDevice rejects a wrong token with 401", ...);
Deno.test("insertAction reports a conflict on a duplicate seq", async () => assertEquals(await insertTwiceSameSeq(new MemoryRepo()), "conflict"));
Deno.test("listActions returns rows after after_seq in ascending order", ...);
Deno.test("actionByEventId finds a stored row", ...);
```
- [ ] 5. Run `cd supabase/functions && deno task test`. Expected: FAIL. Implement the `_shared` files, then run again. Expected: PASS.
- [ ] 6. Write the migration (plan › Database), including `create extension if not exists pgcrypto;`, the append-only trigger and RLS on every table with no policies.
- [ ] 7. With the human: `supabase link --project-ref <ref>` and `supabase db push`. The human supplies the project ref and the database password; never write them into a tracked file.
- [ ] 8. Check append-only on the hosted database. In the SQL editor, insert one family and one action row, then run `update public.actions set risk = 'low'`. Expected error: `actions is append-only`. Record it in the Log, then delete the test family (the cascade removes the row; use the service role in the SQL editor).
- [ ] 9. Ask the human to approve the commit `feat(backend): supabase scaffold, schema, shared utilities`.

**Done when**
- `deno task test` passes in `supabase/functions`.
- The migration is applied to the hackathon project, and the append-only check is recorded.

## Log
- 2026-11-28 04:43 claimed by agent:claude-ch-03 (forced)
- 2026-11-28 04:43 force-start approved by the human on 2026-11-28 to run in parallel with CH-01; works in the main checkout inside its own owns_paths (no worktree until the first commit exists); contract-dependent tests run once CH-01's files land
