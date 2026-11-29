---
id: CH-38
title: Backend deploy script and contract smoke test
status: blocked
priority: P0
lane: backend
suggested_owner: teammate-b
owner: agent:claude-s2-ch-38
estimate: M
depends_on: [CH-03]
owns_paths: [supabase/deploy.sh, supabase/functions/_smoke/]
---

# CH-38: Backend deploy script and contract smoke test

**Goal:** Turn the backend cards' separate deploy steps (CH-03's migration, then CH-30 to CH-36) into two commands the human runs once the Supabase project exists and `supabase/.env` is filled in:
- `supabase/deploy.sh` links the project, applies the migrations, sets the secrets from `supabase/.env`, and deploys every function that exists.
- `supabase/functions/_smoke/smoke.ts` calls every deployed endpoint with the contract fixtures, validates each reply against its contract schema, checks the hash chain, and prints one PASS, FAIL or SKIP line per check with its latency.

Without this, CH-50 step 3 ("check that the backend is deployed") waits on six separate manual deploy steps.

**Read first:** plan › Global Constraints (Secrets and personal data), Backend shapes, Database, Contracts v1; `supabase/.env.example` (every variable the functions read), `supabase/config.toml` (the ten functions); the deploy steps and Logs of CH-03, CH-30, CH-31, CH-32, CH-33, CH-34, CH-35 and CH-36.

**Files**
- Create: `supabase/deploy.sh`
- Create: `supabase/functions/_smoke/smoke.ts`, `supabase/functions/_smoke/checks.ts`
- Test: `supabase/functions/_smoke/smoke_test.ts`

The `_smoke` folder sits beside `_shared`, so it shares the functions' import map (`functions/deno.json`), `deno task test` runs its test, and the CLI never deploys it (folders that start with `_` are not functions).

**deploy.sh**
- Bash with `set -euo pipefail`. It works from any directory, because it resolves the repo root from its own path.
- The CLI is `$SUPABASE_BIN`, else `<repo>/.tools/bin/supabase`, else `supabase` on PATH. With none, it exits with a clear message.
- **Preflight.** Every failure prints what the human must do next:
  - `supabase/.env` exists (copy it from `.env.example`).
  - These values are set: `ANTHROPIC_API_KEY`, `ELEVENLABS_API_KEY`, `ELEVENLABS_VOICE_ID`, `APP_KEY`, `DASHBOARD_BASE_URL`.
  - These are optional, each with a warning when empty:
    - `FCM_PROJECT_ID` and `FCM_SERVICE_ACCOUNT_JSON`: without them, push alerts stay off. When set, the JSON must parse and be on one line.
    - `CRON_SECRET`: without it, the daily digest stays off.
  - The project is linked (`supabase/.temp/project-ref` exists). If it is not, the script links with `SUPABASE_PROJECT_REF` when that is set, and otherwise stops and says how to link.
- **Steps.** Each command is printed before it runs:
  1. `db push` applies the migrations. The database password comes from `SUPABASE_DB_PASSWORD`, or the CLI prompts for it.
  2. **Secrets.** Build a temporary env file from `supabase/.env`:
     - Drop empty values, and drop names that start with `SUPABASE_` (the platform sets those and rejects them as secrets).
     - Run `secrets set --env-file <tmp>`.
     - Delete the file through a `trap`, even on failure.
     - Never print a value.
  3. `functions deploy <name>` for each `[functions.<name>]` in `config.toml` whose `functions/<name>/index.ts` exists. Pass the flags the installed CLI needs so `verify_jwt = false` and the shared import map apply (check `functions deploy --help` on the local binary). List the functions it skipped because they do not exist yet.
  4. Print the functions base URL, `https://<ref>.supabase.co/functions/v1`, and the exact smoke command to run next.
  5. Print the steps that stay manual:
     - The Vault secrets `digest_url` and `cron_secret` for CH-36.
     - Choosing the ElevenLabs voice.
     - `android/secrets.properties` (`BACKEND_BASE_URL`, `APP_KEY`).
- **Flags:**
  - `--dry-run`: the preflight still runs, and every other command is printed instead of run.
  - `--only a,b`: deploy only those functions.
  - `--skip-db`, `--skip-secrets`.

**smoke.ts**
- Run: `deno run --allow-net --allow-env --allow-read --config supabase/functions/deno.json supabase/functions/_smoke/smoke.ts --base https://<ref>.supabase.co/functions/v1`.
  - `APP_KEY` comes from the environment, or else from `supabase/.env`.
  - `--wav <file>` adds the stt check.
  - `--with-push` logs one high-risk event, so joined family phones get a real alert.
- The request bodies come from the fixtures in `contracts/fixtures/`. Every response is validated with Ajv against its schema in `contracts/schemas/`, loaded the same way the existing tests load them.
- **Checks**, in order:
  1. `pair` (with `x-app-key`) returns `device_token` and `pair_code`, and the `view_key` comes from `dashboard_url`. The family uses placeholder data only.
  2. `log-action`, twice, with fresh UUID `event_id`s and risk `low` and `none`. Expected: consecutive `seq` values.
  3. `log-action` again with the same `event_id`. Expected: `duplicate: true`, with the same `seq` and `hash`.
  4. `family-feed`: both events come back, and `verifyChain` from `contracts/ts/hash.ts` is ok on the returned events.
  5. `understand` with `understand.request.ride-hi`: valid, with intent `ride`. Then the transcript "ruko": intent `stop`.
  6. `agent-step` with `agent-step.request.uber-confirm`: valid.
  7. `tts` with `tts.request.tamil`: valid, and the decoded audio is non-empty and starts with an MP3 frame or an ID3 header.
  8. `stt`, only with `--wav`: valid, and it prints the detected language.
  9. `family-join` with the pair code from step 1, then `family-token` with a dummy FCM token: both valid.
- **Output:**
  - A function that answers 404 from the gateway counts as not deployed: SKIP, and the checks that need it are skipped too.
  - Every token in the output is redacted to its first 4 characters.
  - The exit code is 1 when any check fails.
- Each run creates one throwaway family. The `actions` table is append-only, so say in the script header that smoke data stays in the database.

**Steps**
- [x] 1. Write the failing `smoke_test.ts`. It uses a fake `fetchFn` that routes by path and answers with the contract response fixtures, so no test touches the network:
  - `allPassAgainstFixtures`: every check is PASS, or SKIP for stt without `--wav`, and the exit code is 0.
  - `brokenReplyFails`: a reply with a required field missing is FAIL, and the exit code is 1.
  - `missingFunctionSkips`: a 404 for `agent-step` gives SKIP and no FAIL.
  - `tokensRedacted`: no full token appears in the output.
  - `envFileFiltering`: a pure helper, also used by `deploy.sh`'s documentation, drops empty values and `SUPABASE_*` names.
- [x] 2. Run `cd supabase/functions && deno test --allow-env --allow-read _smoke/`. Expected: FAIL. Implement the files, then run again. Expected: PASS. Then run the full `deno task test`.
- [x] 3. Check `deploy.sh`:
  - `bash -n supabase/deploy.sh`.
  - `--dry-run` with a throwaway env file and no linked project. Expected: the preflight messages for the missing values and link.
  - `--dry-run` with every value filled with placeholders and a fake `project-ref`. Expected: every command printed, no secret value printed, and nothing run.
  - Run `shellcheck` too if it is already installed. Never install it globally.
- [ ] 4. With the human, once the project exists: run `deploy.sh`, then `smoke.ts`. Record the PASS/FAIL table without tokens in this Log, then tick the deploy steps this covers on CH-34, CH-31, CH-32, CH-33 and CH-35.
- [ ] 5. Commit `feat(backend): one-shot deploy script and contract smoke test`.

**Done when**
- The smoke unit tests pass, and `deploy.sh --dry-run` prints the full plan without leaking any value.
- After the human's first run, the smoke table is recorded in the Log.

## Log
- 2026-11-28 05:35 card added by the coordinating agent of the second session, on the human's instruction to be proactive: the backend cards' deploy steps all wait on the same human setup, so one script and one smoke test replace them
- 2026-11-28 05:26 claimed by agent:claude-s2-ch-38
- 2026-11-28 05:26 works in worktree .worktrees/ch-38-backend-deploy on branch ch-38-backend-deploy-and-smoke
- 2026-11-28 05:39 carried over from the merged backend cards, all for step 4 once the project exists: CH-03 migration apply and append-only check; CH-30 live cache check (second call shows cache_read_input_tokens above 0); CH-34 pair, log, feed, duplicate smoke; CH-32 the 12-utterance quality check (at least 10 of 12); CH-33 five live agent-step calls on uber-confirm; CH-31 and CH-35 live checks when they merge
- 2026-11-28 05:39 WT baseline deno task test 75 passed, 0 failed (branch from main d08c4c8). Local CLI is Supabase 3.1.0: db push targets the local database unless --remote is given, functions deploy has --no-verify-jwt, --import-map and --use-api, secrets set has --env-file; only bash 3.2 on this Mac, so deploy.sh stays bash-3.2 compatible
- 2026-11-28 05:41 CH-31 risks to test in step 4: (1) ElevenLabs documents eleven_v4_turbo only on the Text to Dialogue WebSocket and says v4 has no speed control, so check that /tts works with it on the normal endpoint and that speed 0.85 is audible; if not, set ELEVENLABS_TTS_MODEL to a multilingual model that covers the reply languages (never Flash) or slow playback on the phone. (2) scribe_v3 is now ElevenLabs' recommended speech-to-text model; try ELEVENLABS_STT_MODEL=scribe_v3 on the Hindi and Tamil clips and keep the better one
- 2026-11-28 05:44 worktree .worktrees/ch-38-backend-deploy is IN USE by agent:claude-s2-ch-38 (uncommitted work). Its branch tip is an old main commit, so it looks merged: do not remove it or force-delete the branch; the coordinator removes it after merging
- 2026-11-28 05:59 steps 1-2 done: _smoke/smoke_test.ts 15 tests failed on the stubs, then 15/15 pass; full deno task test 90 passed, 0 failed (75 + 15). The fake backend checks request schemas and auth headers and chains real hashes; the CLI also passed 12/12 end to end against a localhost copy of it (--wav, --with-push)
- 2026-11-28 06:02 step 3 done with bash 3.2: bash -n ok; dry run with a throwaway env and no link gives a FIX per missing value plus the link FIX (exit 1); dry run with placeholders and a fake project-ref prints link-free db push --remote, secrets set, one functions deploy --use-api --no-verify-jwt --import-map supabase/functions/deno.json call, the smoke command and the manual steps, with no value printed and nothing run (checked with a recording fake CLI, then with SUPABASE_BIN at ROOT/.tools/bin/supabase). shellcheck is not installed, so skipped. Extra: the non-dry path against the fake CLI sends a 0600 temp env file that the CLI's own dotenv reader decodes to exactly the intended values, and the trap deletes it, also on failure
- 2026-11-28 06:02 CLI adaptations from the card: db push --remote (3.1.0 targets the local stack by default); functions deploy runs once for all existing functions instead of once per name, because 3.1.0 asks for confirmation per hosted change; --use-api added so no Docker is needed. Merge check: main (603e48b) now has all ten functions; in a scratch snapshot of main plus _smoke/, deno task test is 303 passed, 0 failed, and the smoke checks pass 12/12 against main's real handlers with MemoryRepo and fake providers
- 2026-11-28 06:03 status -> in_review: branch ch-38-backend-deploy-and-smoke, staged (supabase/deploy.sh 100755, supabase/functions/_smoke/{checks,smoke,smoke_test}.ts); tests: _smoke 15 passed 0 failed, full deno task test 90 passed 0 failed, deno lint and check clean; dry runs (bash 3.2): missing values and no link give one FIX each (exit 1), placeholders with a fake project-ref print every command with no value printed and nothing run (recording fake CLI), 26/26 scripted deploy checks pass; merge check on main 603e48b: 303 passed, smoke 12/12 against the real handlers; step 4 waits for the human's Supabase project
- 2026-11-28 06:04 status -> blocked: code merged: commit dbf0e83, merge 8b4cc5e (smoke 12/12 against the merged handlers in memory). Step 4 waits for the human: create the Supabase project, fill supabase/.env from .env.example, then run supabase/deploy.sh and the smoke command it prints. The CLI asks before each hosted change; SUPABASE_YES=1 skips the prompts
- 2026-11-28 06:04 worktree and branch removed after the merge
- 2026-11-28 13:43 handoff to lead agent:claude-lead-2 from the closing s2 session: deploy.sh links with SUPABASE_PROJECT_REF, takes SUPABASE_DB_PASSWORD or prompts, SUPABASE_YES=1 skips prompts, --dry-run first. Two live risks to check at deploy: (1) ElevenLabs may document eleven_v4_turbo only on the dialogue WebSocket and say v4 ignores speed, so if /tts fails or is not slower, set ELEVENLABS_TTS_MODEL to a multilingual non-Flash model; (2) scribe_v3 may now be the recommended STT model, so try it on the Hindi and Tamil clips. The CH-30 live cache check script was copied to the lead's scratchpad
- 2026-11-28 13:44 ElevenLabs docs checked by lead agent:claude-lead-2 (elevenlabs.io/docs/models and the TTS/STT API pages): eleven_v4 is documented on the Text to Dialogue API and eleven_v4_turbo on the dialogue WebSocket; neither is documented for REST POST /v1/text-to-speech. eleven_v3 is documented for the TTS API and covers all 10 Indic reply languages (multilingual_v2 covers only hi and ta). Speed support per model is not documented. scribe_v3 is the documented successor to scribe_v2 and auto-detects language when language_code is omitted. Deploy plan: check GET /v1/models can_do_text_to_speech with the real key; if eleven_v4_turbo cannot do REST TTS, set ELEVENLABS_TTS_MODEL=eleven_v3 (no code change; it is not Flash, and language_code is then omitted). Try ELEVENLABS_STT_MODEL=scribe_v3 on Hindi and Tamil clips
- 2026-11-29 23:33 Local backend preflight and fixture tests pass with synthetic configuration. The workspace environment still needs a Supabase project ref, credentials for the chosen model and speech providers, and Firebase credentials for live pushes. Hosted deploy and smoke remain open.
