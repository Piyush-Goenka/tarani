# Co-helper Build Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. The tasks live as cards in `docs/board/tasks/`. Claim one card at a time as described in `docs/board/README.md`, and read this file's Global Constraints, Contracts v1, and Android ports or Backend shapes before you start a card.

**Goal:** A sideloaded Android co-helper that lets an elderly parent speak in their own language, completes rides, Cash on Delivery grocery orders and medicine reminders inside the parent's own apps with a spoken double confirmation, and reports every step to an adult child through a hash-chained log, a live web dashboard and push notifications in the family's own copy of the app.

**Architecture:** The Kotlin app combines an AccessibilityService (reads the screen, acts, draws the overlay), a push-to-talk voice loop, a rules engine that enforces the consent and money rules in code, and one executor per task: scripted flows for the demo tasks and an LLM agent loop for everything else. Every model, speech and storage call goes through Supabase Edge Functions. They hold all API keys and append to a hash-chained `actions` table, which a static dashboard reads. High-risk events go out as push notifications (Firebase Cloud Messaging) to family members running the same app in family mode. The JSON contracts in `contracts/` are frozen first, so each lane builds and tests against fakes in parallel.

**Tech Stack:**
- Android (minSdk 29): Kotlin 2.x, Jetpack Compose, kotlinx.serialization, coroutines, OkHttp, DataStore, WorkManager, AlarmManager, ZXing core, Firebase Cloud Messaging, AndroidX Browser (Custom Tabs).
- Backend: Supabase Postgres and Edge Functions (Deno, TypeScript, Ajv, the official `@anthropic-ai/sdk`, and `jose` for the FCM service-account token).
- Models: Claude Sonnet 5.5 (`claude-sonnet-5-5`) by default, with Gemini 3.8 Flash as a switch.
- Speech: ElevenLabs Scribe and `eleven_v4_turbo` by default, with Sarvam as a switch.
- Family alerts: Firebase Cloud Messaging (HTTP v1) to the same Android app running in family mode.
- Dashboard: Vite, React, TypeScript and Vitest.
- Landing page: a static Vite, React and TypeScript site, designed with the frontend-design skill (CH-41).
- Board tool: Python 3 standard library.

**Spec:** `docs/research/Elderly voice agent landscape and tools.md`, plus the decisions listed under "Decisions this plan locks in". Executors read both.

## Global Constraints

- Platform: Android only, minSdk 29 (Android 10, so the team's POCO F1 on MIUI 12 runs it), Kotlin and Jetpack Compose. Every API 30+ call sits behind a `Build.VERSION.SDK_INT` check with a fallback: accessibility `takeScreenshot` (no screenshot below API 30), `ACTION_IME_ENTER` (tap the keyboard's search key or the first suggestion instead), and permission checks that only exist on newer versions (exact alarms, notifications, restricted settings). The APK is installed over ADB on the team's own phones: no Play Store build, no iOS, never ask a judge to sideload.
- Never set `isAccessibilityTool=true`, and never describe the app as a disability tool.
- The agent acts only inside the apps and URLs listed in `contracts/allowlist.json`. It never opens or operates WhatsApp, UPI, banking or payment screens.
- Money: Cash for rides and Cash on Delivery for orders, nothing else. A screen asking for a UPI PIN, OTP, CVV or card number stops the step. The spending cap defaults to ₹1,500, and the family can change it.
- Consent: every consequential step (ride request, order, booking, form submit, message send, call) needs two "yes" answers, spoken or tapped. The rules engine enforces this in code, outside the model.
- "Ruko" and the stop button stop any task at once. Rehearsal mode (on by default) stops one tap before any irreversible action.
- Language: detect the language on every request and reply in it, and keep it locked for the rest of the task after the first full request.
  - The home language breaks ties between languages that share a script (Hindi and Marathi).
  - The agent's reasoning and the target apps' screens stay in English.
- Reply languages: `hi`, `en`, `bn`, `ta`, `te`, `mr`, `gu`, `kn`, `ml`, `pa`, `or`. Any other language falls back to the home language, and the app says so.
- Speech defaults:
  - Speech-to-text: ElevenLabs Scribe with the language left unset, so it auto-detects.
  - Voice: `eleven_v4_turbo` at speed 0.85, never ElevenLabs Flash v2.5.
  - Sarvam is a server-side switch. Android `SpeechRecognizer` and `TextToSpeech` are the offline fallback.
- Models:
  - Claude Sonnet 5.5 (`claude-sonnet-5-5`) is the default for `/understand` and `/agent-step`. Call it through the official `@anthropic-ai/sdk`, with structured outputs (`output_config.format`), adaptive thinking (the default, so send no `thinking` field), prompt caching on the system prompt, and server-side refusal fallbacks.
  - Never send `temperature`, `top_p`, `top_k`, `thinking: {type: "disabled"}` or a forced `tool_choice` to Sonnet 5.5: each returns a 400.
  - Gemini 3.8 Flash stays as a switch (`LLM_PROVIDER=gemini`). Pin its exact model name if it is used.
  - No API key ever ships inside the APK.
- Family layer: an append-only, hash-chained `actions` table, which the parent can see too. Push notifications to family phones go out only for `risk: "high"`. Everything else goes to the dashboard and the daily digest.
- Reminders: `setAlarmClock`, repeat after 10 minutes, `reminder_missed` (risk high) after 20 minutes, re-register after reboot. A setting switches to demo timings of 30 s and 60 s.
- Elder UI:
  - Primary text is at least 24sp and buttons are at least 64dp tall.
  - Every button carries a text label.
  - Every prompt is both spoken and shown.
- Wispr Flow: a plain text field accepts Flow dictation, and nothing depends on the Flow API. Keep evidence of Flow usage (CH-60).
- Secrets and personal data:
  - Keys live only in Supabase secrets or untracked env files.
  - Tracked files never contain real names, emails, phone numbers or addresses; use placeholders.
- Git:
  - No `git commit` or `git push` without the human's explicit approval each time.
  - Never rewrite history, and never set or override the author identity.
- Writing: no em dash character in any file, code comment, commit message or UI string.

## Review Focus

1. **Language flips mid-task.** A short reply such as "haan" or "ok" is misdetected as another language partway through a task. Expected: the reply language stays locked until the task ends. Tests: CH-14 `lockedLanguageWinsOverConfidentDetection`, CH-15 `confirmationKeepsLockedLanguage`.
2. **The screen changes between the snapshot and the tap** (Uber's rate-your-trip sheet, a Blinkit location prompt, an ad). Expected: the executor finds the node again by its fingerprint and refuses to tap when it is gone. Test: CH-11 `staleNodeIsRefusedNotTapped`.
3. **The network drops mid-task.** Expected:
   - Within 20 s the parent hears the network phrase in their language, and the task ends as failed.
   - Log events queue on the phone and flush later, in order and without duplicates.

   Tests: CH-15 `backendFailureSpeaksNetworkPhrase`, CH-24 `queueSurvivesRestartAndFlushesInOrder`, CH-34 `duplicateEventIdReturnsExistingRow`.
4. **The accessibility service is off** (an OEM battery killer, an app update, restricted settings). Expected:
   - Pressing the mic speaks the service-off phrase, and setup shows the fix.
   - `setup_changed` is logged with risk high, so the child is told.

   Tests: CH-15 `serviceOffSpeaksFixAndLogs`, CH-23 `checklistReportsAccessibilityOff`.
5. **Indian price formats and several prices on one screen** (₹1,24,000; Rs. 240.50; a struck-out MRP next to the selling price). Expected: the cap check and the read-back use the payable total, not the MRP or simply the largest number. Tests: CH-16 `payableTotalPreferredOverMrp`, `lakhFormatParses`.

Each test above is written into its card.

---

## Decisions this plan locks in

These go beyond the research report or settle questions it left open.

1. **Names.** The working name is "Co-helper": Android namespace `com.cohelper`, applicationId `com.cohelper.app`, board card prefix `CH`.
2. **Speech providers.** ElevenLabs is the default for both speech-to-text and voice, because the team already holds a key. Sarvam is a server switch (CH-37).
3. **Two levels of task execution.** Level 1 scripted flows carry the demo tasks (Uber, grocery, Maps, scam check). The Level 0 agent loop handles everything else and is the fallback.
4. **Backend.** Supabase Edge Functions, with every key held server-side. The dashboard polls `family-feed` every 2 s, so no Supabase Realtime.
5. **Hash chain.** The server computes the hash in TypeScript using `contracts/ts/hash.ts`, and the dashboard verifies it with the same file.
6. **Microphone while other apps are on screen.** `VoiceSessionService`, a foreground service of type `microphone`, starts while the app is visible and runs for the session. The overlay mic records through it. CH-13 confirms this works on the team's phones.
7. **Reminders.** The family creates reminders on the parent's phone during setup. There is no reminder editing from the dashboard yet.
8. **Alerts.** Family members install the same APK and choose family mode. High-risk events reach them as push notifications through Firebase Cloud Messaging, and so does the daily digest. Telegram, WhatsApp alerts and SMS are out of scope. This replaces the report's Telegram suggestion.
   - The family app shows the full log itself (human decision, 2026-11-28). Family mode reads `/family-feed` with the view key from `dashboard_url` and checks the hash chain on the phone (CH-26), so family members never need the web dashboard. The web dashboard (CH-40) stays for laptops and the judges, and runs locally unless the team chooses to host it.
9. **Risk levels.**

   | Event | Risk |
   |---|---|
   | `action_blocked` with reason PAYMENT_SCREEN, BLOCKED_APP, BLOCKED_URL or OVER_CAP | high |
   | `action_blocked` with reason CASH_NOT_SELECTED or SENSITIVE_FIELD | low |
   | `action_blocked` with reason REHEARSAL_STOP, STOPPED or STEP_LIMIT | none |
   | `reminder_missed` | high |
   | `scam_flagged`: likely_scam / suspicious / looks_safe | high / low / none |
   | `setup_changed` reporting a lost permission or the accessibility service off | high |
   | A payment request (`action_blocked` with payload reason `payment_request`) | high |
   | `task_done` for a ride or an order | low |
   | Everything else | none |

10. **Spending cap and rehearsal mode.** The cap defaults to ₹1,500, and rehearsal mode defaults to on.
11. **Default model.** Claude Sonnet 5.5 for both model calls, as the team decided. This replaces the report's Gemini-first suggestion. `/understand` runs at effort `low` and `/agent-step` at `medium`, each adjustable by environment variable. Server-side fallbacks (`fallbacks: "default"`) are on, so a request Sonnet 5.5 declines is retried on a fallback model in the same call.

## Architecture

```
 Parent's phone (sideloaded APK)                       Supabase
 +------------------------------------------+          +------------------------------------+
 | MainActivity: big mic, text box, log     |  HTTPS   | Edge Functions:                    |
 | ConversationController (state machine)   |  JSON    |   stt, tts, understand, agent-step |--> ElevenLabs / Sarvam
 | VoiceSessionService (microphone FGS)     | -------> |   pair, log-action, family-feed    |--> Claude Sonnet 5.5 (Gemini switch)
 | CoHelperAccessibilityService             |          |   family-join, family-token,       |--> Firebase Cloud Messaging
 |   ScreenSerializer, ActionExecutor,      |          |   daily-digest                     |
 |   AccessibilityOverlay (mic, banner,     |          | Postgres: families, devices,       |
 |   Yes/No buttons, stop)                  |          |   members, actions (append-only,   |
 | RulesEngine + ConsentGate (code, not AI) |          |   hash chain)                      |
 | Flows: Uber, grocery, Maps, scam check   |          +------------------------------------+
 | AgentLoop fallback                       |                     ^              |
 | Reminders: AlarmManager + WorkManager    |  GET family-feed    |              | push alerts (FCM)
 | QueuedEventLog (offline queue)           |  every 2 s          |              v
 +------------------------------------------+          +------------------+  +-----------------------+
                                                       | Family dashboard |  | Family phone: same    |
                                                       | (web)            |  | app in family mode,   |
                                                       +------------------+  | notifications + log   |
                                                                             +-----------------------+
```

**One request, end to end:**
1. The parent taps the mic, and `CloudSpeechInput` records 16 kHz WAV and calls `/stt`.
2. `LanguagePolicy` picks the reply language, and `/understand` returns the intent, the slots and a read-back sentence in that language.
3. `VoiceConfirmationUi` speaks the read-back and waits for "haan", "nahi" or a button.
4. `TaskRouter` picks a flow, or the agent loop when no flow fits. Every action passes through `GuardedExecutor`, which applies `RulesEngine` and asks `ConsentGate` for the double confirmation before consequential taps.
5. Each step is logged through `QueuedEventLog` to `/log-action`. That function chains the hash and sends a push notification to the family phones on high-risk events, and the dashboard shows the steps as they arrive.

## Repository layout

```
<repo root>/
  README.md                         CH-01 creates, CH-63 rewrites
  .gitignore                        CH-01
  docs/                             every document (this plan, board, research, pitch)
    README.md
    trascript.md                    the planning call
    research/                       report, notes, device-spike.md (CH-04), integration notes
    plans/2026-11-28-co-helper-build-plan.md
    board/                          README.md, BOARD.md (generated), render_board.py, tasks/
    pitch/                          CH-60 to CH-63
  contracts/                        CH-01: the frozen interface between lanes
    README.md
    allowlist.json
    schemas/*.schema.json
    fixtures/*.json                 one golden example per request/response, hash-vectors.json
    fixtures/screens/synthetic/     hand-written uiautomator XML (CH-01)
    fixtures/screens/real/          real dumps from the team's phones (CH-04)
    ts/types.ts, ts/hash.ts, ts/*_test.ts, deno.json
  android/                          CH-02 scaffold; packages below are owned per card
    app/src/main/java/com/cohelper/
      CoHelperApp.kt, AppGraph.kt                         CH-02 (wiring edits: CH-50)
      core/model, core/ports, core/json, core/i18n,
        core/settings, core/allowlist, core/screen,
        core/noop                                         CH-02 (core/i18n values: CH-53)
      a11y/screen/                                        CH-10
      a11y/service/, a11y/exec/, a11y/A11yModule.kt       CH-11
      a11y/overlay/                                       CH-12
      voice/capture/, voice/session/,
        voice/VoiceCaptureModule.kt                       CH-13
      voice/output/, voice/lang/,
        voice/VoiceOutputModule.kt                        CH-14
      conversation/, ui/home/                             CH-15
      rules/                                              CH-16
      agent/                                              CH-17
      flows/FlowsModule.kt                                CH-02 (aggregates the flow modules)
      flows/uber/                                         CH-18
      flows/grocery/                                      CH-19
      flows/transit/                                      CH-20
      flows/scam/                                         CH-21
      reminders/                                          CH-22
      setup/                                              CH-23
      log/                                                CH-24
      net/                                                CH-25
      family/                                             CH-26 (family mode: join, push, family view)
      ui/MainActivity.kt, ui/DebugScreen.kt, ui/theme/    CH-02
    app/src/test/java/com/cohelper/
      fakes/                                              CH-02 (shared test doubles)
      testing/                                            CH-10 (fixture loaders, FixturePhone)
      <package>/...Test.kt                                owned with the matching main package
  supabase/                         CH-03 scaffold
    config.toml, migrations/, .env.example, sync-contracts.sh
    functions/deno.json
    functions/_shared/              CH-03 (http, auth, lang, phrases, repo, alerter, contracts copy)
    functions/_shared/llm*.ts       CH-30
    functions/_shared/stt*.ts, tts*.ts, functions/stt/, functions/tts/   CH-31
    functions/understand/           CH-32
    functions/agent-step/           CH-33
    functions/pair/, log-action/, family-feed/                           CH-34
    functions/family-join/, family-token/, _shared/fcm.ts, alerter_push.ts  CH-35
    functions/daily-digest/         CH-36
  dashboard/                        CH-40
  website/                          CH-41 (landing page)
```

## Contracts v1

CH-01 turns this section into JSON Schemas under `contracts/schemas/` (draft 2020-12) and TypeScript types under `contracts/ts/types.ts`. Once CH-01 is done, `contracts/` is the source of truth. To change a contract, block your card and ask the human, because every lane builds on these shapes.

**Shared types**

```ts
type Lang = "hi" | "en" | "bn" | "ta" | "te" | "mr" | "gu" | "kn" | "ml" | "pa" | "or";
type Category = "ride_request" | "order" | "booking" | "form_submit" | "message_send" | "call";
type Intent = "ride" | "grocery" | "route" | "form" | "scam_check" | "reminder_ack"
            | "stop" | "smalltalk" | "refuse_payment" | "unknown";
type EventKind = "task_started" | "task_step" | "confirmation_asked" | "confirmation_given"
               | "confirmation_denied" | "action_blocked" | "task_done" | "task_failed"
               | "task_stopped" | "reminder_fired" | "reminder_taken" | "reminder_missed"
               | "scam_flagged" | "setup_changed";
type Risk = "none" | "low" | "high";
interface SavedPlace { label: string; address: string; lat: number; lng: number; }
```

**Screen snapshot and agent actions**

```ts
interface ScreenNode {
  id: number;                 // index within this snapshot only
  parent: number | null;      // id of the nearest kept ancestor
  text: string; desc: string; res_id: string; cls: string;   // "" when absent
  bounds: [number, number, number, number];                  // left, top, right, bottom in px
  clickable: boolean; editable: boolean; scrollable: boolean;
  checked: boolean | null; selected: boolean; enabled: boolean;
  sensitive: boolean;         // password field or accessibility-data-sensitive view
}
interface ScreenSnapshot {
  package: string; captured_at: string /* ISO 8601 */; width: number; height: number;
  nodes: ScreenNode[]; screenshot_b64: string | null;
}
type AgentAction =
  | { type: "tap"; node: number }
  | { type: "tap_xy"; x: number; y: number }
  | { type: "type"; node: number; text: string; submit: boolean }
  | { type: "scroll"; direction: "up" | "down" | "left" | "right"; node: number | null }
  | { type: "back" }
  | { type: "home" }
  | { type: "open_app"; package: string }
  | { type: "open_url"; url: string }
  | { type: "wait"; ms: number }                                   // 100 to 5000
  | { type: "ask_user"; question: string }                         // in the reply language
  | { type: "confirm_consequential"; category: Category; summary: string; amount_inr: number | null }
  | { type: "done"; success: boolean; result: string };
```

**Endpoints** (all are Supabase Edge Functions under `<SUPABASE_URL>/functions/v1/`, JSON in and out)

| Endpoint | Method | Auth header | Request | Response |
|---|---|---|---|---|
| `/stt` | POST | `x-device-token` | `SttRequest` | `SttResponse` |
| `/tts` | POST | `x-device-token` | `TtsRequest` | `TtsResponse` |
| `/understand` | POST | `x-device-token` | `UnderstandRequest` | `UnderstandResponse` |
| `/agent-step` | POST | `x-device-token` | `AgentStepRequest` | `AgentStepResponse` |
| `/log-action` | POST | `x-device-token` | `LogEvent` | `LogActionResponse` |
| `/pair` | POST | `x-app-key` | `PairRequest` | `PairResponse` |
| `/family-feed` | GET | `?key=<view_key>&after_seq=<int>` | none | `FamilyFeedResponse` |
| `/family-join` | POST | `x-app-key` | `FamilyJoinRequest` | `FamilyJoinResponse` |
| `/family-token` | POST | `x-member-token` | `FamilyTokenRequest` | `{ "ok": true }` |
| `/daily-digest` | POST | `x-cron-secret` | `{}` | `{ "sent": number }` |

```ts
interface SttRequest  { audio_b64: string; mime: "audio/wav"; hint_language: Lang | null; }   // audio <= 1.5 MB decoded
interface SttResponse { text: string; language: Lang | null; raw_language: string | null;
                        confidence: number /* 0..1 */; provider: "elevenlabs" | "sarvam"; }

interface TtsRequest  { text: string /* 1..600 chars */; language: Lang; speed: number /* 0.7..1.2 */; }
interface TtsResponse { audio_b64: string; mime: "audio/mpeg" | "audio/wav"; provider: "elevenlabs" | "sarvam"; }

interface UnderstandRequest {
  transcript: string;
  reply_language: Lang;                       // decided on the phone by LanguagePolicy
  context: {
    installed_apps: string[];                 // package names from the allowlist that are installed
    saved_places: SavedPlace[];
    now: string;                              // ISO 8601 with offset, e.g. 2026-11-28T10:00:00+05:30
    pending_question: string | null;          // the clarifying question this transcript answers
    mode: "normal" | "scam_check";
  };
}
interface UnderstandResponse {
  intent: Intent;
  slots: Record<string, unknown>;             // shape depends on intent, see below
  reply_language: Lang;                       // always equals the request's reply_language
  say: string;                                // what to speak now, in reply_language, <= 25 words
  needs_confirmation: boolean;                // true when `say` is a read-back that needs yes/no
  clarifying_question: string | null;         // at most one; when set, `say` is ignored
}

interface StepHistoryItem { action: AgentAction; outcome: "ok" | "failed" | "blocked" | "denied"; note: string | null; }
interface AgentStepRequest {
  task_id: string; goal: string; intent: Intent; slots: Record<string, unknown>;
  reply_language: Lang; step_index: number; snapshot: ScreenSnapshot;
  history: StepHistoryItem[]; confirmations_granted: Category[];
}
interface AgentStepResponse { action: AgentAction; narration: string /* reply_language, <= 80 chars */; thought: string /* English, <= 200 chars */; }

interface LogEvent {
  event_id: string;                           // UUID made on the phone; retries reuse it
  task_id: string | null; kind: EventKind; risk: Risk;
  summary_en: string;                         // <= 200 chars
  summary_parent: string | null;              // same event in the parent's language
  parent_language: Lang;
  payload: Record<string, unknown>;
  client_ts: string;                          // ISO 8601
}
interface LogActionResponse { seq: number; hash: string; alerted: boolean; duplicate: boolean; }

interface PairRequest  { parent_name: string; home_language: Lang; device_name: string; }
interface PairResponse { family_id: string; device_id: string; device_token: string;
                         pair_code: string /* 6 chars */; join_link: string /* cohelper://join?code=<pair_code> */;
                         dashboard_url: string; }

interface FamilyJoinRequest  { pair_code: string; display_name: string; fcm_token: string | null; }
interface FamilyJoinResponse { member_id: string; member_token: string;
                               family: { id: string; parent_name: string; home_language: Lang }; dashboard_url: string; }
interface FamilyTokenRequest { fcm_token: string; }      // called when Firebase rotates the token

interface ActionRow extends LogEvent { seq: number; server_ts: string; prev_hash: string; hash: string; }
interface FamilyFeedResponse {
  family: { id: string; parent_name: string; home_language: Lang };
  events: ActionRow[];                        // seq > after_seq, ascending, at most 200
  last_seen: string | null;                   // last request from the parent's phone
}

interface ErrorBody { error: { code: "bad_request" | "unauthorized" | "not_found" | "provider_error"
                                    | "rate_limited" | "internal"; message: string } }
```

**Slot shapes by intent** (the `understand.response` schema enforces them with `if`/`then` on `intent`)

| Intent | `slots` |
|---|---|
| `ride` | `{ place_label: string \| null; destination_query: string; ride_type: "auto" \| "car" \| "any" }` |
| `grocery` | `{ items: { name: string; qty: number; unit: string \| null }[]; app: "blinkit" \| "zepto" \| "any" }` |
| `route` | `{ from_query: string \| null; to_query: string; mode: "transit" \| "driving" \| "walking" }` |
| `form` | `{ url: string \| null }` |
| `scam_check` | `{ verdict: "likely_scam" \| "suspicious" \| "looks_safe"; reasons: string[] }` |
| `reminder_ack` | `{ taken: boolean }` |
| `stop`, `smalltalk`, `refuse_payment`, `unknown` | `{}` |

In this table, `\|` is the markdown escape for the union bar `|`. Write it as a plain `|` in code.

**Log payload conventions** (documented, not enforced by the schema)
- `task_started`: `{ intent, slots }`
- `confirmation_asked`: `{ category, summary, amount_inr }`
- `action_blocked`: `{ reason, action_type, package }`
- `task_done`: `{ intent, result }`
- `reminder_*`: `{ reminder_id, label, fired_at }`
- `scam_flagged`: `{ verdict, excerpt }`
- `setup_changed`: `{ item, ok }`

**Language code normalization** (`normalizeLanguage` on the server, `Lang.fromProviderCode` on Android)

| Ours | Accepted provider codes |
|---|---|
| hi | hi, hin, hi-IN |
| en | en, eng, en-IN, en-US, en-GB |
| bn | bn, ben, bn-IN, bn-BD |
| ta | ta, tam, ta-IN |
| te | te, tel, te-IN |
| mr | mr, mar, mr-IN |
| gu | gu, guj, gu-IN |
| kn | kn, kan, kn-IN |
| ml | ml, mal, ml-IN |
| pa | pa, pan, pa-IN, pa-Guru |
| or | or, ori, ory, od, od-IN, or-IN |

Any other code maps to `null`, and the caller falls back to the home language.

**Hash chain** (`contracts/ts/hash.ts`, used by `log-action` and the dashboard)

```
GENESIS_HASH = "0" repeated 64 times
stableStringify(v) = JSON text with object keys sorted at every depth, no whitespace
canonicalRow(row)  = JSON.stringify([row.family_id, row.seq, row.event_id, row.task_id ?? "", row.kind,
                                     row.risk, row.summary_en, row.summary_parent ?? "", row.parent_language,
                                     stableStringify(row.payload), row.client_ts, row.server_ts])
chainHash(prev, row) = lowercase hex SHA-256 of UTF-8 bytes of (prev + "|" + canonicalRow(row))
```

The human added `task_id` and `client_ts` to the hash on 2026-11-28, so moving an event to another task or changing its phone time also breaks the chain.

**Allowlist** (`contracts/allowlist.json`; CH-04 corrects the package names after checking a real phone)

```json
{
  "packages": ["com.ubercab", "com.olacabs.customer", "com.rapido.passenger",
               "com.grofers.customerapp", "com.zeptoconsumerapp", "in.swiggy.android",
               "com.google.android.apps.maps", "com.android.chrome", "com.practo.fabric",
               "com.cohelper.app"],
  "url_prefixes": ["uber://", "https://m.uber.com/", "https://www.google.com/maps/",
                   "https://maps.google.com/", "https://docs.google.com/forms/",
                   "https://forms.gle/", "tel:1930", "tel:14567"]
}
```

## Android ports

CH-02 creates these in `com.cohelper.core` (models in `core/model`, interfaces in `core/ports`). All other Android cards code against these names, and tests use the fakes in `app/src/test/java/com/cohelper/fakes/`.

```kotlin
// core/model: one Kotlin type per contract type above, @Serializable, snake_case via @SerialName.
// AgentAction is a sealed interface; subclasses use @SerialName("tap") etc. with classDiscriminator = "type".
enum class Lang(val code: String) { HI("hi"), EN("en"), BN("bn"), TA("ta"), TE("te"), MR("mr"),
                                    GU("gu"), KN("kn"), ML("ml"), PA("pa"), OR("or");
  companion object { fun fromCode(code: String): Lang?; fun fromProviderCode(raw: String?): Lang? } }

// core/model/Slots.kt: typed views of `slots` (fields exactly as in Contracts v1 › Slot shapes)
@Serializable data class RideSlots(val place_label: String?, val destination_query: String, val ride_type: String)
@Serializable data class GroceryItem(val name: String, val qty: Double, val unit: String?)
@Serializable data class GrocerySlots(val items: List<GroceryItem>, val app: String)
@Serializable data class RouteSlots(val from_query: String?, val to_query: String, val mode: String)
@Serializable data class FormSlots(val url: String?)
@Serializable data class ScamSlots(val verdict: String, val reasons: List<String>)
@Serializable data class ReminderAckSlots(val taken: Boolean)
inline fun <reified T> JsonObject.decodeSlots(): T = ContractJson.decodeFromJsonElement(this)

// core/json/ContractJson.kt
val ContractJson: Json   // classDiscriminator = "type", ignoreUnknownKeys = true, encodeDefaults = true, explicitNulls = true

// core/ports
interface ScreenReader { suspend fun snapshot(includeScreenshot: Boolean = false): ScreenSnapshot? }
sealed interface ActionOutcome { data object Ok : ActionOutcome; data class Failed(val reason: String) : ActionOutcome }
interface ActionExecutor { suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot): ActionOutcome }

enum class MicState { HIDDEN, IDLE, LISTENING, THINKING, SPEAKING }
enum class YesNo { YES, NO, MISHEARD, STOP, TIMEOUT }
sealed interface OverlayEvent {
  data object MicPressed : OverlayEvent
  data object StopPressed : OverlayEvent
  data class ChoiceTapped(val choice: YesNo) : OverlayEvent
}
interface OverlayUi {
  val events: SharedFlow<OverlayEvent>
  fun showMic(state: MicState, lang: Lang)
  fun showBanner(text: String?)                 // null hides the banner
  fun highlight(bounds: List<Int>?)             // [left, top, right, bottom] or null
  fun showChoices(prompt: String, choices: List<YesNo>, lang: Lang)
  fun hideChoices()
  fun hideAll()
}

data class Heard(val text: String, val language: Lang?, val confidence: Float, val rawLanguage: String? = null)   // rawLanguage: the provider's code, kept so an unsupported language can be announced
interface SpeechInput { suspend fun listen(maxMs: Long = 30_000): Heard? }   // null = nothing said; throws BackendError
interface SpeechOutput { suspend fun speak(text: String, lang: Lang); fun stop() }
interface ConfirmationUi { suspend fun askYesNo(prompt: String, lang: Lang): YesNo }
interface Consent { suspend fun obtain(task: TaskContext, category: Category, summary: String, amountInr: Int?): Boolean }
interface EventLog { fun append(event: LogEvent) }                          // never blocks, never throws

interface BackendClient {
  suspend fun stt(req: SttRequest): Result<SttResponse>
  suspend fun tts(req: TtsRequest): Result<TtsResponse>
  suspend fun understand(req: UnderstandRequest): Result<UnderstandResponse>
  suspend fun agentStep(req: AgentStepRequest): Result<AgentStepResponse>
  suspend fun log(event: LogEvent): Result<LogActionResponse>
  suspend fun pair(req: PairRequest): Result<PairResponse>
  suspend fun familyJoin(req: FamilyJoinRequest): Result<FamilyJoinResponse>   // header x-app-key
  suspend fun familyToken(req: FamilyTokenRequest): Result<Unit>                // header x-member-token
}
class BackendError(val code: String, message: String) : Exception(message)   // code "network" for I/O failures

data class TaskContext(
  val taskId: String, val intent: Intent, val slots: JsonObject, val lang: Lang,
  val confirmationsGranted: Set<Category> = emptySet(), val stepCount: Int = 0,
  val rehearsal: Boolean, val spendingCapInr: Int, val stopRequested: Boolean = false)
enum class BlockReason { BLOCKED_APP, BLOCKED_URL, PAYMENT_SCREEN, SENSITIVE_FIELD, CASH_NOT_SELECTED,
                         OVER_CAP, STEP_LIMIT, REHEARSAL_STOP, STOPPED }
sealed interface RuleDecision {
  data object Allow : RuleDecision
  data class NeedsConfirmation(val category: Category, val summary: String, val amountInr: Int?) : RuleDecision
  data class Block(val reason: BlockReason) : RuleDecision
}
interface RulesEngine { fun evaluate(action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): RuleDecision }
enum class StepOutcome { OK, FAILED, BLOCKED, DENIED, REHEARSAL_STOP, STOPPED }
data class StepResult(val outcome: StepOutcome, val task: TaskContext,
                      val blockReason: BlockReason? = null, val note: String? = null)
interface GuardedExecutor { suspend fun perform(action: AgentAction, snapshot: ScreenSnapshot, task: TaskContext): StepResult }

sealed interface TaskOutcome {
  data class Done(val sayParent: String, val summaryEn: String) : TaskOutcome
  data class Failed(val reason: String, val sayParent: String) : TaskOutcome
  data object Stopped : TaskOutcome
  data class RehearsalComplete(val sayParent: String) : TaskOutcome
}
interface TaskExecutor { suspend fun run(task: TaskContext): TaskOutcome }
interface TaskRouter { fun executorFor(intent: Intent): TaskExecutor? }

interface Clock { fun nowMillis(): Long; fun nowIso(): String }   // ISO 8601 with +05:30 offset
fun interface IdSource { fun next(): String }                     // random UUID

// core/log/EventFactory.kt: the one place LogEvents are built (ids and timestamps)
class EventFactory(clock: Clock, ids: IdSource) {
  fun event(taskId: String?, kind: EventKind, risk: Risk, summaryEn: String, summaryParent: String?,
            lang: Lang, payload: JsonObject = JsonObject(emptyMap())): LogEvent
}

data class Reminder(val id: String, val label: String, val times: List<String> /* "HH:mm" */, val enabled: Boolean = true)
enum class Role { UNSET, PARENT, FAMILY }      // chosen on first launch; the same APK serves both
data class AppSettings(
  val role: Role = Role.UNSET,
  val parentName: String = "", val homeLanguage: Lang = Lang.HI,
  val deviceToken: String? = null, val dashboardUrl: String? = null, val familyJoinLink: String? = null,
  val memberToken: String? = null, val familyParentName: String? = null,      // family mode only
  val savedPlaces: List<SavedPlace> = emptyList(), val reminders: List<Reminder> = emptyList(),
  val rehearsalMode: Boolean = true, val spendingCapInr: Int = 1500, val demoTimings: Boolean = false,
  val useAgentForRides: Boolean = false)
interface SettingsStore { val settings: StateFlow<AppSettings>; suspend fun update(transform: (AppSettings) -> AppSettings) }

// SECOND_CONFIRM takes no arguments ("Are you sure? Say yes and I will go ahead.").
// CONFIRM_GENERIC takes {0} = the button text and amount ("Shall I press '{0}'?").
// Hindi values avoid gendered first-person verbs (prefer "रोक दिया है" over "रुक गया").
enum class PhraseKey { TAP_TO_SPEAK, LISTENING, THINKING, TYPE_OR_FLOW_HINT, YES_LABEL, NO_LABEL,
  MISHEARD_LABEL, STOP_LABEL, SECOND_CONFIRM, CONFIRM_GENERIC, STOPPED, TRY_AGAIN, CANCELLED_OK, NETWORK_PROBLEM,
  SERVICE_OFF, NOT_ALLOWED_PAYMENT, CASH_UNAVAILABLE, OVER_CAP, REHEARSAL_DONE, PLACE_UNKNOWN,
  RIDE_SUMMARY, RIDE_BOOKED, CART_SUMMARY, ORDER_PLACED, ROUTE_OPENED, REMINDER_PROMPT,
  REMINDER_REPEAT, REMINDER_TAKEN_LABEL, OFFER_1930, SCAM_FALLBACK_ADVICE, LANGUAGE_FALLBACK, DONE_GENERIC,
  TODAY_LOG_LABEL, ELDERLINE_LABEL }
interface Phrases { fun get(key: PhraseKey, lang: Lang, vararg args: String): String }   // {0}, {1} placeholders; missing language -> EN

object Allowlist { val packages: Set<String>; fun packageAllowed(pkg: String): Boolean; fun urlAllowed(url: String): Boolean }
data class DebugAction(val label: String, val run: suspend () -> String)   // result text shown on DebugScreen

// core/screen: shared helpers used by flows and the agent loop
suspend fun ScreenReader.waitFor(timeoutMs: Long, pollMs: Long = 400, predicate: (ScreenSnapshot) -> Boolean): ScreenSnapshot?
fun ScreenSnapshot.findText(regex: Regex): ScreenNode?            // first node whose text or desc matches
fun ScreenSnapshot.findAllText(regex: Regex): List<ScreenNode>
fun ScreenSnapshot.clickableSelfOrAncestor(node: ScreenNode): ScreenNode?
fun ScreenSnapshot.textBelow(node: ScreenNode): List<String>      // texts of nodes whose parent chain includes node
```

**Consent pattern.** Scripted flows ask `Consent.obtain(...)` themselves, with a summary in the parent's language, before tapping a final button. That puts the category in `confirmationsGranted`, so the rules engine allows the tap. When an unconfirmed consequential tap reaches `GuardedExecutor` anyway, it asks too, using `CONFIRM_GENERIC` with the button text. The agent loop gets its summary from the model's `confirm_consequential` action.

**Module pattern (avoids shared-file conflicts).** `AppGraph(context)` builds one module object per lane:
- `A11yModule`, `VoiceCaptureModule`, `VoiceOutputModule`, `ConversationModule`, `RulesModule`, `AgentModule`, `FlowsModule`, `RemindersModule`, `SetupModule`, `LogModule`, `NetModule`, `FamilyModule`.
- `FlowsModule` aggregates `UberModule`, `GroceryModule`, `TransitModule` and `ScamModule`.

Each module takes `graph: AppGraph` and exposes lazily built implementations plus `val debugActions: List<DebugAction>`. CH-02 creates every module as a stub that returns fakes or no-ops. A card edits only its own module file. CH-50 replaces fakes with real wiring.

**Navigation.** `MainActivity` hosts five routes, each implemented by its own card. The start route follows `settings.role`: UNSET opens "setup" (whose first question picks the role), PARENT opens "home", and FAMILY opens "family".
- `"home"`: `HomeRoute()` in `ui/home/HomeRoute.kt`, CH-15.
- `"log"`: `LogRoute()` in `log/LogRoute.kt`, CH-24.
- `"setup"`: `SetupRoute()` in `setup/SetupRoute.kt`, CH-23.
- `"family"`: `FamilyRoute()` in `family/FamilyRoute.kt`, CH-26.
- `"debug"`: `DebugScreen()`, CH-02.

CH-02 creates each route as a stub composable.

## Android manifest and shared files (all declared once by CH-02)

- **Permissions:**
  - INTERNET, ACCESS_NETWORK_STATE, RECORD_AUDIO, POST_NOTIFICATIONS
  - FOREGROUND_SERVICE, FOREGROUND_SERVICE_MICROPHONE, FOREGROUND_SERVICE_MEDIA_PLAYBACK
  - RECEIVE_BOOT_COMPLETED, USE_EXACT_ALARM, SCHEDULE_EXACT_ALARM (`android:maxSdkVersion="32"`)
  - REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, USE_FULL_SCREEN_INTENT, VIBRATE
- **`<queries>`:** every package in the allowlist, plus VIEW intents for the `uber`, `https` and `tel` schemes.
- **Components:**
  - `.CoHelperApp`
  - `.ui.MainActivity` (launcher, plus a VIEW/BROWSABLE intent filter for `cohelper://join`)
  - `.flows.scam.ShareReceiverActivity` (SEND `text/plain`)
  - `.reminders.ReminderActivity` (`showWhenLocked`, `turnScreenOn`)
  - `.a11y.service.CoHelperAccessibilityService` (permission `BIND_ACCESSIBILITY_SERVICE`, meta-data `@xml/accessibility_service_config`)
  - `.voice.session.VoiceSessionService` (`foregroundServiceType="microphone"`)
  - `.reminders.ReminderSpeakService` (`foregroundServiceType="mediaPlayback"`)
  - `.reminders.ReminderReceiver`
  - `.reminders.BootReceiver` (BOOT_COMPLETED, MY_PACKAGE_REPLACED)
  - `.family.FamilyMessagingService` (exported false, intent filter `com.google.firebase.MESSAGING_EVENT`)
- **`res/xml/accessibility_service_config.xml`:**
  - Event types: `typeWindowStateChanged|typeWindowContentChanged`.
  - `canRetrieveWindowContent="true"`, `canPerformGestures="true"`, `canTakeScreenshot="true"`.
  - Flags: `flagReportViewIds|flagRetrieveInteractiveWindows|flagIncludeNotImportantViews`.
  - `notificationTimeout="100"`, and a description string.
  - No `isAccessibilityTool` attribute.
- **Secrets:** `android/secrets.properties` (untracked; `secrets.properties.example` is tracked) supplies the `BACKEND_BASE_URL` and `APP_KEY` BuildConfig fields. `APP_KEY` only guards `/pair` and `/family-join` against casual abuse, and is not a real secret.
- **Firebase:** `android/app/google-services.json` (untracked) comes from the team's Firebase project. The Gradle build applies the `com.google.gms.google-services` plugin only when that file exists, so every agent can build without it; family mode then shows "notifications not set up".

## Backend shapes

CH-03 creates these in `supabase/functions/_shared/`. Handlers are pure functions of `(Request, Deps)`, so tests never need Docker.

```ts
// handler convention, e.g. functions/stt/handler.ts and functions/stt/index.ts
export async function handle(req: Request, deps: Deps): Promise<Response>;
Deno.serve((req) => handle(req, depsFromEnv()));          // index.ts only

export interface Deps {
  repo: Repo; llm: Llm; stt: Stt; tts: Tts; alerter: Alerter;
  now: () => Date; fetchFn: typeof fetch; env: (name: string) => string | undefined;
}
export interface Family { id: string; parent_name: string; home_language: Lang; pair_code: string;
                          view_key: string; spending_cap_inr: number; }
export interface Repo {
  createFamily(i: { parent_name: string; home_language: Lang; pair_code: string; view_key: string }): Promise<{ id: string }>;
  createDevice(i: { family_id: string; token_hash: string; name: string }): Promise<{ id: string }>;
  deviceByTokenHash(hash: string): Promise<{ id: string; family_id: string } | null>;
  touchDevice(id: string, atIso: string): Promise<void>;
  lastSeen(family_id: string): Promise<string | null>;
  familyById(id: string): Promise<Family | null>;
  familyByViewKey(key: string): Promise<Family | null>;
  familyByPairCode(code: string): Promise<Family | null>;
  allFamilies(): Promise<Family[]>;
  lastAction(family_id: string): Promise<{ seq: number; hash: string } | null>;
  actionByEventId(family_id: string, event_id: string): Promise<ActionRow | null>;
  insertAction(row: ActionRow & { family_id: string; device_id: string | null }): Promise<"ok" | "conflict">;
  listActions(family_id: string, after_seq: number, limit: number): Promise<ActionRow[]>;
  actionsSince(family_id: string, sinceIso: string): Promise<ActionRow[]>;
  createMember(i: { family_id: string; display_name: string; member_token_hash: string; fcm_token: string | null }): Promise<{ id: string }>;
  memberByTokenHash(hash: string): Promise<{ id: string; family_id: string } | null>;
  updateMemberFcmToken(id: string, fcm_token: string | null): Promise<void>;
  membersOf(family_id: string): Promise<{ id: string; display_name: string; fcm_token: string | null }[]>;
}
export interface PushMessage { title: string; body: string; channel: "alerts" | "digest"; data: Record<string, string>; }
export interface PushSender { send(fcmToken: string, msg: PushMessage): Promise<"ok" | "unregistered" | "error">; }
export interface Llm { json<T>(r: { system: string; user: string; schema: Record<string, unknown>;
                                    effort?: "low" | "medium" | "high"; maxOutputTokens?: number;
                                    images?: { mime: string; b64: string }[] }): Promise<T>; }
// `schema` must follow the structured-output rules: every object closed with additionalProperties: false,
// every property listed in `required` (use anyOf with {type: "null"} for optional values), and no oneOf,
// if/then, minimum/maximum or minLength/maxLength. Endpoints validate the result against the full contract
// with Ajv afterwards. Never pass sampling parameters (temperature, top_p, top_k) to Claude: Sonnet 5.5 rejects them.
export interface Stt { transcribe(audio: Uint8Array, mime: string, hint: Lang | null):
                         Promise<{ text: string; raw_language: string | null; confidence: number }>; }
export interface Tts { synthesize(text: string, lang: Lang, speed: number):
                         Promise<{ audio: Uint8Array; mime: "audio/mpeg" | "audio/wav" }>; }
export interface Alerter { alert(family: Family, row: ActionRow): Promise<boolean>; }   // NoopAlerter until CH-35
export class HttpError extends Error { constructor(public status: number, public code: string, message: string); }
export class ProviderError extends Error { constructor(public provider: string, public status: number, message: string); }
```

`MemoryRepo` implements `Repo` in memory for tests. `SupabaseRepo` uses `@supabase/supabase-js` with the service role key. `supabase/sync-contracts.sh` copies `contracts/ts/*.ts`, `contracts/schemas/*.json` and `contracts/allowlist.json` into `functions/_shared/contracts/`, and a test fails if the copies drift.

## Database (CH-03 migration `20261128000001_init.sql`)

- **`families`:**
  - `id uuid pk default gen_random_uuid()`, `parent_name text not null`
  - `home_language text not null check (in the 11 codes)`
  - `pair_code text unique not null`, `view_key text unique not null`
  - `spending_cap_inr int not null default 1500`, `created_at timestamptz default now()`
- **`devices`:** `id uuid pk`, `family_id uuid not null references families on delete cascade`, `token_hash text unique not null`, `name text not null`, `last_seen_at timestamptz`, `created_at`.
- **`members`:** `id uuid pk`, `family_id uuid not null references families on delete cascade`, `display_name text not null`, `member_token_hash text unique not null`, `fcm_token text`, `created_at`, `updated_at`.
- **`actions`:**
  - `id bigserial pk`, `family_id uuid not null`, `device_id uuid`, `seq int not null`
  - `event_id text not null`, `task_id text`
  - `kind text not null check (EventKind)`, `risk text not null check (Risk)`
  - `summary_en text not null`, `summary_parent text`, `parent_language text not null`
  - `payload jsonb not null default '{}'`, `client_ts text`, `server_ts text not null`
  - `prev_hash text not null`, `hash text not null`, `created_at timestamptz default now()`
  - Constraints: `unique (family_id, seq)`, `unique (family_id, event_id)`
- **Access rules:**
  - Row level security is on for every table, with no policies. Only the service role, used by the functions, can read or write.
  - Trigger `actions_append_only` raises `actions is append-only` on any UPDATE or DELETE.

## Waves, lanes and the critical path

- **Wave 0 (start now, in parallel):**
  - CH-01 contracts and repo.
  - CH-04 device spike: needs a phone and a human.
  - CH-60 Wispr Flow evidence and CH-61 demo script: either teammate, any time.
  - CH-41 landing page: no dependencies, so it can start at once.
- **Wave 1 (after CH-01):**
  - CH-02 Android scaffold and CH-03 Supabase scaffold start together, alongside CH-40 dashboard.
  - After CH-02, eleven Android cards are ready at once: CH-10, CH-13, CH-14, CH-15, CH-16, CH-21, CH-22, CH-23, CH-24, CH-25, CH-26.
  - After CH-03: CH-30, CH-31 and CH-34.
- **Wave 2 (integration on real phones):** CH-50 first, then CH-51 to CH-58, then CH-62.
- **Critical path:** CH-01 -> CH-02 -> CH-10 -> CH-11 -> CH-12 -> CH-50 -> CH-51 / CH-52 / CH-53 -> CH-58 -> CH-62.
- **Suggested split:**
  - Teammate A owns the agent side: CH-04, a11y, rules, agent, Uber and grocery flows, CH-33, CH-50, CH-51, CH-54.
  - Teammate B owns everything around it: backend, voice, setup, reminders, log, dashboard, landing page, family mode and push, CH-52, CH-53, pitch.
  - Agents do the coding. The suggested teammate reviews and approves commits.

## Task index

| ID | Title | Lane | P | Est | Depends on |
|---|---|---|---|---|---|
| CH-01 | Repo skeleton and contracts v1 | contracts | P0 | M | none |
| CH-02 | Android scaffold: core models, ports, pre-declared components | android-core | P0 | L | CH-01 |
| CH-03 | Supabase scaffold: schema, shared utilities, test harness | backend | P0 | M | CH-01 |
| CH-04 | Device spike: real screen dumps and feasibility facts | device | P0 | M | none |
| CH-10 | Screen serializer | android-a11y | P0 | M | CH-02 |
| CH-11 | Accessibility service and action executor | android-a11y | P0 | L | CH-10 |
| CH-12 | Overlay: mic, banner, highlight, choices, stop | android-a11y | P0 | M | CH-11 |
| CH-13 | Voice capture and microphone session service | android-voice | P0 | M | CH-02 |
| CH-14 | Speech output, language policy, yes/no parser | android-voice | P0 | M | CH-02 |
| CH-15 | Conversation controller and parent home screen | android-conversation | P0 | L | CH-02 |
| CH-16 | Rules engine, consent gate, guarded executor | android-rules | P0 | M | CH-02 |
| CH-17 | Agent loop (Level 0) | android-agent | P0 | M | CH-02, CH-10 |
| CH-18 | Uber ride flow (Level 1) | android-flows | P0 | M | CH-02, CH-04, CH-10 |
| CH-19 | Grocery flow with Cash on Delivery | android-flows | P0 | L | CH-02, CH-04, CH-10 |
| CH-20 | Transit route flow (Google Maps) | android-flows | P1 | S | CH-02, CH-10 |
| CH-21 | Scam check from shared text | android-flows | P1 | M | CH-02 |
| CH-22 | Medicine reminders with escalation | android-reminders | P0 | M | CH-02 |
| CH-23 | Setup wizard and pairing | android-setup | P0 | L | CH-02 |
| CH-24 | Event logger and parent log screen | android-log | P0 | M | CH-02 |
| CH-25 | HTTP backend client | android-net | P0 | M | CH-02 |
| CH-26 | Family mode: join, push notifications, family view | android-family | P0 | M | CH-02 |
| CH-30 | LLM adapters (Claude Sonnet 5.5 default, Gemini switch) | backend | P0 | M | CH-03 |
| CH-31 | Speech endpoints with ElevenLabs | backend | P0 | M | CH-03 |
| CH-32 | understand endpoint | backend | P0 | L | CH-30 |
| CH-33 | agent-step endpoint | backend | P0 | M | CH-30 |
| CH-34 | Family data plane: pair, log-action, family-feed | backend | P0 | M | CH-03 |
| CH-35 | Family push: join, tokens and FCM alerts | backend | P0 | M | CH-34 |
| CH-36 | Daily digest | backend | P1 | S | CH-35 |
| CH-37 | Sarvam speech switch | backend | P2 | S | CH-31 |
| CH-40 | Family dashboard | dashboard | P0 | M | CH-01 |
| CH-41 | Landing page website | website | P0 | L | none |
| CH-50 | Wire the app and run the Uber flow on a phone | integration | P0 | L | CH-11, CH-12, CH-13, CH-14, CH-15, CH-16, CH-18, CH-23, CH-24, CH-25, CH-31, CH-32, CH-34 |
| CH-51 | Grocery flow on a phone | integration | P0 | M | CH-50, CH-19 |
| CH-52 | Reminder escalation end to end | integration | P0 | M | CH-50, CH-22, CH-26, CH-35, CH-40 |
| CH-53 | Multilingual end to end and phrase tables | integration | P0 | M | CH-50 |
| CH-54 | Agent loop on a phone and Level 0/1 switch | integration | P1 | M | CH-50, CH-17, CH-33 |
| CH-55 | Scam check end to end | integration | P1 | S | CH-50, CH-21, CH-26, CH-35 |
| CH-56 | Google Form through the agent loop | integration | P2 | M | CH-54 |
| CH-58 | Demo rehearsal and phone preparation | integration | P0 | M | CH-51, CH-52, CH-53 |
| CH-60 | Wispr Flow evidence pack | pitch | P0 | S | none |
| CH-61 | Demo script and judge Q&A sheet | pitch | P0 | S | none |
| CH-62 | Demo video | pitch | P0 | M | CH-58 |
| CH-63 | Submission write-up and root README | pitch | P1 | S | CH-01, CH-61 |

Estimates are in agent-hours: S is under 1, M is 1 to 3, and L is 3 to 6. Cards on real phones also need a human.

## Running several agents at once

1. **One card per agent, one git worktree per card.** Branch `ch-XX-<slug>`, created with the superpowers:using-git-worktrees skill. Agents never share a working directory.
2. **The board is shared through the main checkout.** Every agent reads and updates cards through `python3 <main checkout>/docs/board/render_board.py`, never in its worktree's copy. A claim made there is visible to every agent at once.
3. **Stay inside your card's `owns_paths`.** The render script warns when two in-progress cards overlap. The manifest, Gradle files, module stubs and route stubs are pre-declared by CH-02, so lane cards should not need to touch them. If you must, keep the change additive and note it in the card's Log.
4. **Contracts are frozen.** If a card needs a contract change, set it to `blocked` with the reason. The human decides, and CH-01's owner applies the change to `contracts/` and both copies.
5. **Merge order follows the waves.** Integration cards start only when the render script lists them under "Ready now".
6. **Commits need approval.** An agent finishes by setting its card to `in_review` and asking the human to approve the commit. Nothing is committed or pushed without that approval.

A starting prompt for an agent:

> You are working on the Co-helper repo at `<main checkout>`. Read `docs/plans/2026-11-28-co-helper-build-plan.md` (Global Constraints, Contracts v1, and Android ports or Backend shapes) and `docs/board/README.md`. Claim card CH-XX with `python3 <main checkout>/docs/board/render_board.py claim CH-XX agent:<your-name>`. Work in a new worktree on branch `ch-XX-<slug>`, follow the card's steps exactly, and keep inside its `owns_paths`. When the card's checks pass, run `render_board.py set CH-XX in_review --note "<what you verified>"`. Ask me before any git commit.
