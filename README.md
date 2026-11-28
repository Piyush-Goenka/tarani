# Co-helper

Co-helper is a voice-first Android app for older parents in India and for the adult children who look out for them from another city.
The parent taps one big mic button and asks in their own language (about ten Indian languages plus English), and Co-helper answers in that language while it does the errand inside the apps already on the phone: an Uber ride paid in cash, a Cash on Delivery grocery order, a metro route, a medicine reminder.
It asks twice before anything is booked, never touches payment screens, and writes every step to a tamper-evident log that the parent and the family both see, with push alerts to family phones only for risks.

> **Screenshot (pending):** `<screenshot: the parent's home screen beside the family view>`. The app's screens are still being built. Until then, the dashboard's demo mode ([Run it](#run-it), step 1) shows what the family sees.

Built for India Runs on Voice, the Scaler and Wispr Flow hackathon. The written submission is in [`docs/pitch/submission.md`](docs/pitch/submission.md), and the demo script is in [`docs/pitch/demo-script.md`](docs/pitch/demo-script.md).

## Architecture

```text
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

**One request, end to end**

1. The parent taps the mic. The app records 16 kHz audio and calls `/stt`.
2. The phone picks the reply language, and `/understand` returns the intent, its details and a read-back sentence in that language.
3. The app speaks the read-back and waits for "haan", "nahi" or a button.
4. A scripted flow does the task (Uber, grocery, Maps, scam check), or the agent loop when no flow fits. Every action passes through the rules engine, which asks for the double confirmation before consequential taps.
5. Each step goes through an offline queue to `/log-action`, which chains the hash and sends a push notification to family phones for high-risk events. The dashboard and the family app show the steps as they arrive.

**How it fits together**

- On the phone, Android's AccessibilityService reads the screen, acts on it and draws the overlay: the mic, a banner naming each step, the Yes and No buttons and a stop button. Scripted flows carry the demo tasks, and an LLM agent loop handles everything else and is the fallback.
- Every model, speech and storage call goes through Supabase Edge Functions, which hold all the API keys. No key ships in the APK.
- Family members install the same APK and choose family mode. High-risk events, and the daily digest, reach them as push notifications through Firebase Cloud Messaging, and the family app shows the full log and checks the hash chain on the phone. The web dashboard is for laptops and for judges.
- The JSON contracts in [`contracts/`](contracts/) were frozen first, so the app, the backend and the dashboard each build and test against the same fixtures in parallel.

| Layer | Choice |
|---|---|
| Android app | Kotlin and Jetpack Compose, minSdk 29 (Android 10) |
| Backend | Supabase Postgres and Edge Functions (Deno, TypeScript) |
| Models | Claude Sonnet 5.5 by default, Gemini 3.8 Flash as a switch |
| Speech | ElevenLabs Scribe and `eleven_v4_turbo`. A Sarvam switch is planned but not built |
| Family alerts | Firebase Cloud Messaging to the same app in family mode |
| Dashboard | Vite, React and TypeScript |

## Run it

> **Build status (update before submitting):** the dashboard demo (step 1) and the tests (step 5) run on a clean checkout today. All ten Edge Functions are in the repo, but none has been deployed to a real Supabase project yet. The Android app builds and installs over ADB, while its features (the setup wizard, the voice loop, the flows and family mode) and the one-shot `supabase/deploy.sh` are still being merged card by card ([board](docs/board/BOARD.md)). Steps 3.4 to 3.6 therefore describe screens that are still being built.

**What you need**

| For | You need |
|---|---|
| The dashboard | Node.js 22.12 or later, with npm |
| The backend | A Supabase project, the Supabase CLI (the team uses 3.1.0), an Anthropic API key, and an ElevenLabs API key and voice ID. Optional: a Firebase project for family push, and a Gemini key for the model switch |
| The Android app | JDK 21 and the Android SDK with platform 36 (Android Studio provides both), `adb`, and phones on Android 10 or later with USB debugging on |
| The tests | Deno 2 (the team uses 2.9.8), plus Node.js for the dashboard |

The team keeps project-local copies of Deno and the Supabase CLI in `.tools/bin/`. That folder is gitignored, so a fresh clone needs its own copies, there or on the PATH. The commands below call the CLI `supabase`.

### 1. Quick look: the family dashboard in demo mode

This needs no phone, backend or keys.

```bash
cd dashboard
npm ci
npm run dev
```

Open http://localhost:5173/?key=demo. It shows a sample day for a demo family (medicine reminders, one taken and one missed, a grocery order in rehearsal mode and an auto ride paid in cash) under a "Log intact" badge. Add `&tamper=2` to the address to watch the badge catch an edited entry ("Log changed at #2"). The edit happens only in your browser.

### 2. Backend: Supabase

1. Copy the environment file and fill it in. It is gitignored, so it never reaches the repo.

   ```bash
   cp supabase/.env.example supabase/.env
   ```

   | Variable | What it is for |
   |---|---|
   | `ANTHROPIC_API_KEY` | The default model, Claude Sonnet 5.5 |
   | `ELEVENLABS_API_KEY`, `ELEVENLABS_VOICE_ID` | Speech in and out |
   | `APP_KEY` | Any long random string, such as the output of `openssl rand -hex 16`. The APK carries the same value. It only guards pairing and joining against casual abuse, so it is not a real secret |
   | `DASHBOARD_BASE_URL` | Where the dashboard runs, without a trailing slash, for example `http://localhost:5173`. Pairing builds each family's private dashboard link from it |
   | `FCM_PROJECT_ID`, `FCM_SERVICE_ACCOUNT_JSON` | Optional: family push. The service-account JSON goes on one line, and the key file itself stays out of the repo |
   | `CRON_SECRET` | Optional: the daily digest |
   | `LLM_PROVIDER` | Optional: `gemini` swaps the model for Gemini, which needs `GEMINI_API_KEY` and an exact `GEMINI_MODEL`. Leave `STT_PROVIDER` and `TTS_PROVIDER` empty: only ElevenLabs is built so far |

   The file explains every variable it holds.

2. Deploy. The one-shot script is being written (card CH-38):

   ```bash
   supabase login
   supabase/deploy.sh --dry-run    # checks supabase/.env, then prints every command without running it
   supabase/deploy.sh              # links the project, applies the migrations, sets the secrets, deploys every function
   ```

   The script looks for the CLI at `$SUPABASE_BIN`, then `.tools/bin/supabase`, then `supabase` on the PATH. If the project is not linked yet, it links with `SUPABASE_PROJECT_REF` when that is set. It ends by printing the functions base URL, `https://<project-ref>.supabase.co/functions/v1`, and the smoke-test command that calls every deployed endpoint with the contract fixtures.

   The same steps by hand, which need nothing beyond the CLI (no one has run them against a real project yet, so check each command's output):

   ```bash
   supabase login
   supabase link --project-ref <project-ref>
   supabase db push --remote                       # CLI 3.x pushes to the local database unless you pass --remote
   supabase secrets set --env-file supabase/.env   # the CLI skips SUPABASE_* names: hosted functions get those automatically
   supabase functions deploy                       # every folder in supabase/functions/; the shared _ folders are skipped
   ```

   `deploy.sh` also drops empty values before it sets the secrets. Add `--use-api` to `functions deploy` to bundle on Supabase's servers instead of in Docker. Every function keeps `verify_jwt = false` from `supabase/config.toml`, because each one checks its own header or key (device token, app key, member token, view key or cron secret).

3. Two things stay manual either way. For the daily digest, add two Vault secrets in the Supabase dashboard: `digest_url`, set to `https://<project-ref>.supabase.co/functions/v1/daily-digest`, and `cron_secret`, set to the same value as `CRON_SECRET`. And choose the ElevenLabs voice.

Free Supabase projects pause after a week without activity ([Supabase pricing](https://supabase.com/pricing), cited in the research report), so keep the project active before a live demo.

### 3. Android app: the parent's phone and family phones

1. Point the app at the backend:

   ```bash
   cp android/secrets.properties.example android/secrets.properties
   ```

   Set `BACKEND_BASE_URL=https://<project-ref>.supabase.co/functions/v1` (no trailing slash) and `APP_KEY` to the same value as in `supabase/.env`. The file is gitignored. Without it the app still builds, but it keeps a do-nothing backend client and cannot pair.

2. For family push notifications, add an Android app with the package name `com.cohelper.app` to a Firebase project, and put its `google-services.json` in `android/app/` (gitignored). Without it the app still builds, and family mode says that notifications are not set up.

3. Build, and install over ADB:

   ```bash
   cd android
   export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"   # macOS: Android Studio's JDK 21
   ./gradlew :app:assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

   Gradle finds the Android SDK through `ANDROID_HOME`, or through `android/local.properties`, which Android Studio writes when it opens the project.

   Install over ADB on set-up phones only, never from a download link: India's Play Protect pilot blocks apps that request Accessibility when they are installed from browsers, messaging apps or file managers ([Google India blog](https://blog.google/intl/en-in/products/launching-enhanced-fraud-protection-pilot-in-india/), cited in the research report). Judges are never asked to sideload: the demo runs on the team's own phones.

4. On the parent's phone, open Co-helper and choose "This phone is for my parent". The setup wizard (being built) asks for the parent's name and home language, then pairs with the backend and shows a 6-character family code, a QR code for family phones and the dashboard link. After that it walks through the permission checklist (microphone, notifications, accessibility, exact alarms, battery), saved places, reminders and the Safety screen (rehearsal mode on, spending cap ₹1,500).

5. Turn on the accessibility service in Settings > Accessibility > Co-helper. On Android 13 and later, Android can block this for a sideloaded app, and no one has checked whether an ADB install is exempt ([Esper](https://www.esper.io/blog/android-13-sideloading-restriction-harder-malware-abuse-accessibility-apis), cited in the research report). If it is blocked, open Settings > Apps > Co-helper > three-dot menu > Allow restricted settings, which appears only after a first blocked attempt, and turn the service on again. Android 10 has no restricted settings: on the team's POCO F1 (MIUI 12), turn on Autostart and set the battery saver to "No restrictions" instead.

6. On a family member's phone, install the same APK the same way, choose "I am family", enter the 6-character code and allow notifications (family mode is being built). High-risk events then arrive as push notifications, even with the app closed, and "Full log" shows every step with a check that nothing was changed.

### 4. Family dashboard with live data

```bash
cd dashboard
cp .env.example .env    # then set VITE_BACKEND_BASE_URL=https://<project-ref>.supabase.co/functions/v1
npm run dev
```

Open the dashboard link from the parent's pairing screen, `<DASHBOARD_BASE_URL>/?key=<view_key>`. The page polls the backend every 2 seconds and re-checks the whole hash chain itself. `npm run build` writes a static site to `dashboard/dist/` that any static host can serve. Where to host it is not decided yet.

### 5. Tests

From the repo root:

```bash
(cd contracts && deno task test)                   # schemas, fixtures, the hash chain and synthetic screens
(cd supabase/functions && deno task test)          # every Edge Function handler, against in-memory fakes; no Docker
(cd dashboard && npm ci && npm test)               # Vitest
(cd android && ./gradlew :app:testDebugUnitTest)   # JVM unit tests, against the same contract fixtures
```

## Safety rules

These come from the build plan's Global Constraints. They are enforced in code, outside the model, so no prompt can talk the app past them: on the phone by the rules engine (still being built), and on the server by the Edge Functions and the database.

- **Two yeses before anything consequential.** A ride request, order, booking, form submission, message or call needs two "yes" answers, spoken or tapped.
- **Cash only, and no money screens.** Rides are paid in cash and orders by Cash on Delivery, nothing else. A screen that asks for a UPI PIN, OTP, CVV or card number stops the step. A spending cap, ₹1,500 by default and changeable by the family, blocks anything above it.
- **A fixed list of apps.** The agent acts only inside the apps and links in [`contracts/allowlist.json`](contracts/allowlist.json): ride, grocery and maps apps, Chrome, Practo, Google Forms, and the 1930 (cyber fraud) and 14567 (Elderline) helplines. It never opens or operates WhatsApp, UPI, banking or payment screens.
- **One word stops it.** "Ruko" or the stop button ends any task at once.
- **Rehearsal mode** is on by default and stops one tap before any irreversible action, so a practice run never sends a real driver.
- **Screen text is data.** The agent loop masks sensitive fields before the model sees a screen, treats on-screen text as data and never as instructions, and checks every proposed action against the screen and the allowlist.
- **No keys on the phone.** All API keys stay in Supabase secrets, never in the APK.
- **A log nobody can quietly edit.** Every step is appended to a hash-chained `actions` table, a database trigger rejects any update or delete, and both the dashboard and the family app re-check the chain. The parent sees the same log on their own phone.
- **Alerts only for risks.** Family phones get a push notification only for high-risk events: a payment screen, a blocked app or link, a request over the cap, a missed medicine, a likely scam, or a lost permission such as the accessibility service turned off. Everything else waits in the log and the daily digest.
- **Installed, not downloaded.** The APK goes onto set-up phones over ADB, and the service never sets `isAccessibilityTool`: Play reserves that flag for apps whose core purpose is disability support, and Co-helper is a family co-helper.

## Languages

Co-helper detects the language of every request and replies in it. In practice that means about ten Indian languages plus English, capped by what the voices cover ([Sarvam Bulbul](https://docs.sarvam.ai/api/getting-started/models/bulbul) and [ElevenLabs models](https://elevenlabs.io/docs/overview/models), cited in the research report):

| Code | Language | Code | Language |
|---|---|---|---|
| `hi` | Hindi | `gu` | Gujarati |
| `en` | English | `kn` | Kannada |
| `bn` | Bengali | `ml` | Malayalam |
| `ta` | Tamil | `pa` | Punjabi |
| `te` | Telugu | `or` | Odia |
| `mr` | Marathi | | |

- The language locks for the rest of a task after the first full request, so a one-word "haan" or "ok" cannot flip it.
- The home language, set during setup, breaks ties between languages that share a script, such as Hindi and Marathi.
- Any other language gets a reply in the home language, and the app says so.
- The agent's own reasoning and the target apps' screens stay in English. Only the talking layer changes language.
- Speech in is ElevenLabs Scribe with the language left unset, so it auto-detects. Speech out is the `eleven_v4_turbo` voice at 0.85 speed, never Flash v2.5, which covers only Hindi and Tamil among Indian languages. Android's own speech recognizer and text-to-speech are the offline fallback. A server-side switch to Sarvam is planned but not built yet.
- Recognition is not equally good in every language: ElevenLabs Scribe v2 has a word error rate of 7.7 in Hindi but 20.4 in Tamil ([Voice of India benchmark, arXiv 2604.19151](https://arxiv.org/html/2604.19151v4), cited in the research report). That is one reason every request is read back before anything happens, with a Misheard button and large Yes and No buttons beside it.
- The home screen also has a plain text field. A request can be typed there, or dictated with Wispr Flow on Android 13 or later, and it takes the same path as a spoken one.

## How we used Wispr Flow

> **Pending (CH-60):** the values in backticks come from the Wispr Flow evidence log once the team fills it in. The first two lines stand only as far as that log backs them, and the third waits for the Android bubble check in CH-53 step 7 (drop the clip if it does not exist).

- We built Co-helper by voice: we dictated prompts, specs and board card notes to our coding agents through Wispr Flow, `<N words>` over `<N days>` on `<N laptops>`.
- `<N cards>` out of `<M>` on our build board were driven mainly by voice. The card list, a screenshot of Flow's insights for each build day and a screen recording of a dictated prompt turning into agent work (`<N seconds>`) are in [`docs/pitch/wispr-flow-evidence.md`](docs/pitch/wispr-flow-evidence.md).
- Flow works inside Co-helper too: the parent's home screen has a plain text field where a request can be typed or dictated with Flow, and that text goes through the same path as a spoken request (clip: `docs/pitch/flow-evidence/android-bubble-demo.mp4`).
- On Android, Flow is a floating bubble, not a keyboard: it types into standard text fields through its own accessibility service, so Co-helper's text field needs no Flow-specific code. The bubble needs Android 13 or later.
- Nothing in Co-helper depends on the Flow API. The big mic button runs Co-helper's own speech pipeline, which detects the parent's language on every request and replies in it.

## Repository map

| Path | What it holds |
|---|---|
| [`contracts/`](contracts/) | The frozen interface between the parts: JSON Schemas, fixtures, TypeScript types, the hash chain and the app allowlist |
| [`supabase/`](supabase/) | The Postgres migrations and the ten Edge Functions (Deno) |
| [`dashboard/`](dashboard/) | The family web dashboard (Vite, React) |
| [`android/`](android/) | The app (Kotlin, Compose) |
| [`docs/`](docs/) | The research report, the build plan, the task board and the pitch |

Start with the [build plan](docs/plans/2026-11-28-co-helper-build-plan.md) and the [research report](docs/research/Elderly%20voice%20agent%20landscape%20and%20tools.md). The [task board](docs/board/BOARD.md) shows who is building what, and [`docs/pitch/`](docs/pitch/) holds the demo script, the judge Q&A sheet and the Wispr Flow evidence.

## Credits

- Team: `<team name>` (`team@example.com`).
- Built for India Runs on Voice, the Scaler and Wispr Flow hackathon.
- Models and services: Claude Sonnet 5.5 from Anthropic (the default model) and Gemini 3.8 Flash (a switch); ElevenLabs Scribe and `eleven_v4_turbo` for speech; Supabase for Postgres and Edge Functions; Firebase Cloud Messaging for family push.
- Open-source building blocks: Kotlin, Jetpack Compose, kotlinx.serialization, coroutines, OkHttp and ZXing in the app; Deno, Ajv, jose, supabase-js and the Anthropic TypeScript SDK in the backend; Vite, React and Vitest in the dashboard.
- Research: [`docs/research/Elderly voice agent landscape and tools.md`](docs/research/Elderly%20voice%20agent%20landscape%20and%20tools.md) and the sources it cites.
