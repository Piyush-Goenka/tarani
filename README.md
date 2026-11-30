# Sahay

Sahay is a voice-first Android app for older parents in India. They speak in their own language, and Sahay does the errand inside the apps already on their phone, while their children see every step from another city.

<table>
  <tr>
    <td><img src="docs/images/app-home.png" width="200" alt="Sahay home screen with the big mic button"></td>
    <td><img src="docs/images/app-confirm-hindi.png" width="200" alt="Sahay asking in Hindi before ordering, with yes, no and misheard buttons"></td>
    <td><img src="docs/images/app-blinkit.png" width="200" alt="Sahay searching capsicum inside Blinkit, with its mic overlay on top"></td>
    <td><img src="docs/images/landing-mobile.png" width="200" alt="Sahay landing page on a phone"></td>
  </tr>
  <tr>
    <td>One big mic button</td>
    <td>Asks back in Hindi before ordering</td>
    <td>Does the errand inside Blinkit</td>
    <td>The landing page, <a href="https://tarani.io">tarani.io</a></td>
  </tr>
</table>

The three app screens are from a real recording of the prototype on a OnePlus Nord 4 (30 Nov 2026).

Live site: [tarani.io](https://tarani.io) · Video: [YouTube](https://youtu.be/P8UlQSbObZ8) · Idea deck: [submission/sahay-idea-deck.pdf](submission/sahay-idea-deck.pdf) · Submission checklist: [submission/README.md](submission/README.md)

Built for **India Runs on Voice / Build for Bharat** (Scaler × Wispr Flow). A request can also be typed or dictated with Wispr Flow, and we used Wispr Flow ourselves while building it.

> **About the names.** The repo is called `tarani` and the Android package is still `com.cohelper.app`. Renaming the package would break installs, so we left it. In Android Settings and the accessibility list, look for the name the installed app shows.

## What it does

- The parent taps one big mic button and asks in Hindi, Tamil, Bengali or about ten Indian languages plus English.
- Sahay answers in that language and does the task inside real apps: an Uber ride paid in cash, a Cash on Delivery grocery order, a metro route, a medicine reminder.
- It reads the request back and needs two "yes" answers before anything is booked. It never touches payment or OTP screens.
- Every step goes to a tamper-evident log. The parent and the family both see it, and family phones get a push alert only for risks.

## Why this matters

- India had **149 million** people aged 60 or more in 2022. By 2050 that grows to about **347 million**, roughly 1 in 5 Indians. [UNFPA India Ageing Report 2023](https://india.unfpa.org/sites/default/files/pub-pdf/iar_2023_rgb_web.pdf)
- About **1 in 5** older Indians live alone or only with their spouse. Their children are often in another city. [UNFPA India Ageing Report 2023](https://india.unfpa.org/sites/default/files/pub-pdf/iar_2023_rgb_web.pdf)
- **18.7%** of older Indians have no income of their own, so a paid full-time helper is out of reach for many families. [UNFPA India Ageing Report 2023](https://india.unfpa.org/sites/default/files/pub-pdf/iar_2023_rgb_web.pdf)
- Only about **2 in 5** Indians over 60 use the internet at all. [ThePrint](https://theprint.in/opinion/from-aadhaar-to-upi-how-indias-digital-rails-can-include-not-exclude-older-adults/3053392/)
- Indians lost **₹1,935 crore** to "digital arrest" scams in 2024, across 1.23 lakh cases. [The Wire](https://m.thewire.in/article/tech/indians-lost-nearly-rs-2000-crore-to-digital-arrest-scams-in-2024-report)
- In Hyderabad alone, senior citizens lost **₹102 crore** to cybercrime in 19 months. [Telangana Today](https://telanganatoday.com/hyderabad-cybercrime-senior-citizens-lose-rs-102-crore-in-19-months)

Voice is the one interface they already know. Today the fallback is a phone call to a busy son or daughter.

## Try it in a minute

**With Docker** (no `.env`, no API keys):

```bash
docker compose up --build
```

Open [localhost:3000](http://localhost:3000) for the landing page (ride, grocery and reminder walkthroughs with voice, plus real recordings from the phone), and [localhost:3000/dashboard/?key=demo](http://localhost:3000/dashboard/?key=demo) for the sample family dashboard. Set `TARANI_PORT` to use a different port.

**Without Docker** (Node.js 22.12+):

```bash
cd website && npm ci && npm run dev      # landing page
cd dashboard && npm ci && npm run dev    # in a second terminal: family dashboard
```

Open the dashboard URL Vite prints with `/?key=demo` on the end. Add `&tamper=2` to watch the "Log intact" badge catch an edited entry ("Log changed at #2"). The edit only happens in your browser.

The voice app itself needs an Android phone and a Supabase backend. See [Run it](#run-it).

## Dashboard on a phone

<table>
  <tr>
    <td><img src="docs/images/dashboard-mobile-feed.png" width="260" alt="Dashboard feed with log intact badge"></td>
    <td><img src="docs/images/dashboard-mobile-tamper.png" width="260" alt="Dashboard catching an edited log entry"></td>
    <td><img src="docs/images/dashboard-mobile-full.png" width="260" alt="Full dashboard page"></td>
  </tr>
  <tr>
    <td>Sample day: reminders, a grocery order in rehearsal mode, a cash auto ride</td>
    <td>With <code>&amp;tamper=2</code>: the chain check flags entry #2</td>
    <td>The full page</td>
  </tr>
</table>

## Architecture

```mermaid
flowchart LR
    P["Parent's phone: Sahay app"] -->|"HTTPS JSON"| E["Supabase Edge Functions"]
    E --> S["Speech: ElevenLabs / Sarvam"]
    E --> L["Model: Claude / Gemini"]
    E <--> DB[("Postgres: hash-chained log")]
    E -->|"risk alerts"| F["Firebase Cloud Messaging"]
    F --> FP["Family phone: same app, family mode"]
    E -->|"family-feed"| D["Family web dashboard"]
    E -->|"family-feed"| FP
```

On the phone: `MainActivity` (big mic, text box, log), `ConversationController` (state machine), `VoiceSessionService` (microphone foreground service), `CoHelperAccessibilityService` (screen reader, action executor, overlay with Yes/No and stop), the rules engine and consent gate, scripted flows (Uber, grocery, Maps, scam check), the agent loop fallback, reminders (AlarmManager + WorkManager) and an offline event queue.

On Supabase: ten Edge Functions (`stt`, `tts`, `understand`, `agent-step`, `pair`, `log-action`, `family-feed`, `family-join`, `family-token`, `daily-digest`) and Postgres tables for families, devices, members and actions.

### One request, end to end

```mermaid
sequenceDiagram
    actor Parent
    participant App as Sahay app
    participant Fn as Edge Functions
    participant Fam as Family
    Parent->>App: taps mic and speaks
    App->>Fn: /stt with 16 kHz audio
    Fn-->>App: transcript
    App->>Fn: /understand
    Fn-->>App: intent and read-back
    App->>Parent: speaks the read-back
    Parent->>App: "haan"
    loop each step
        App->>App: flow or agent loop picks an action
        App->>App: rules engine checks it
        App->>Parent: second yes before a consequential tap
        App->>Fn: /log-action
        Fn->>Fn: chains the hash
    end
    Fn-->>Fam: push for high-risk events
    Fam->>Fn: dashboard polls family-feed
```

1. The parent taps the mic. The app records 16 kHz audio and calls `/stt`.
2. The phone picks the reply language, and `/understand` returns the intent, its details and a read-back sentence in that language.
3. The app speaks the read-back and waits for "haan", "nahi" or a button.
4. A scripted flow does the task (Uber, grocery, Maps, scam check), or the agent loop when no flow fits. Every action passes through the rules engine, which asks for the double confirmation before consequential taps.
5. Each step goes through an offline queue to `/log-action`, which chains the hash and sends a push to family phones for high-risk events. The dashboard and the family app show the steps as they arrive.

### How it fits together

- Android's AccessibilityService reads the screen, acts on it and draws the overlay: the mic, a banner naming each step, Yes and No buttons and a stop button. Scripted flows carry the demo tasks. An LLM agent loop handles everything else.
- Every model, speech and storage call goes through Supabase Edge Functions, which hold all the API keys. No key ships in the APK.
- Family members install the same APK and choose family mode. High-risk events and the daily digest reach them through Firebase Cloud Messaging. The family app shows the full log and checks the hash chain on the phone. The web dashboard is for laptops and for judges.
- The JSON contracts in [`contracts/`](contracts/) were frozen first, so the app, the backend and the dashboard could be built and tested in parallel against the same fixtures.

| Layer | Choice |
|---|---|
| Android app | Kotlin and Jetpack Compose, minSdk 29 (Android 10) |
| Backend | Supabase Postgres and Edge Functions (Deno, TypeScript) |
| Models | Claude Sonnet 5.5 by default, Gemini 3.8 Flash as a switch |
| Speech | ElevenLabs Scribe and TTS, with Sarvam Saaras and Bulbul as alternatives |
| Family alerts | Firebase Cloud Messaging to the same app in family mode |
| Dashboard | Vite, React and TypeScript |

## Safety rules

These are enforced in code, outside the model, so no prompt can talk the app past them. On the phone that is the rules engine ([`DefaultRulesEngine.kt`](android/app/src/main/java/com/cohelper/rules/DefaultRulesEngine.kt) and the consent gate). On the server it is the Edge Functions and the database.

- **Two yeses before anything consequential.** A ride request, order, booking, form submission, message or call needs two "yes" answers, spoken or tapped.
- **Cash only, and no money screens.** Rides are paid in cash and orders by Cash on Delivery. A screen that asks for a UPI PIN, OTP, CVV or card number stops the step. A spending cap, ₹1,500 by default and changeable by the family, blocks anything above it.
- **A fixed list of apps.** The agent acts only inside the apps and links in [`contracts/allowlist.json`](contracts/allowlist.json): ride, grocery and maps apps, Chrome, Practo, Google Forms, and the 1930 (cyber fraud) and 14567 (Elderline) helplines. It never opens WhatsApp, UPI, banking or payment screens.
- **One word stops it.** "Ruko" or the stop button ends any task at once.
- **Rehearsal mode** is on by default. It stops one tap before any irreversible action, so a practice run never sends a real driver.
- **Screen text is data.** The agent loop masks sensitive fields before the model sees a screen, treats on-screen text as data and never as instructions, and checks every proposed action against the screen and the allowlist.
- **No keys on the phone.** All API keys stay in Supabase secrets.
- **A log nobody can quietly edit.** Every step is appended to a hash-chained `actions` table. A database trigger rejects any update or delete, and both the dashboard and the family app re-check the chain. The parent sees the same log on their own phone.
- **Alerts only for risks.** Family phones get a push only for high-risk events: a payment screen, a blocked app or link, a request over the cap, a missed medicine, a likely scam, or a lost permission such as the accessibility service turned off. Everything else waits in the log and the daily digest.
- **Installed, not downloaded.** The APK goes onto set-up phones over ADB. The service never sets `isAccessibilityTool`: Play reserves that flag for apps whose core purpose is disability support, and Sahay is a family helper.

## Languages

Sahay detects the language of every request and replies in up to eleven languages, depending on the speech provider. [Sarvam Bulbul](https://docs.sarvam.ai/api/getting-started/models/bulbul) · [ElevenLabs models](https://elevenlabs.io/docs/overview/models)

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
- ElevenLabs Scribe auto-detects the input language. The example config uses `eleven_v3` for synthesis through the REST endpoint. Sarvam Bulbul supports adjustable pace. Android speech recognition and text-to-speech are the offline fallback.
- Speech recognition accuracy varies by language. Sahay reads back each request and shows Misheard, Yes and No buttons so the parent can fix it before anything happens.
- The home screen also has a plain text field. A request can be typed there, or dictated with Wispr Flow on Android 13 or later, and it takes the same path as a spoken one.

## Run it

The Android app, all ten Edge Functions, the landing page and the dashboard are in this repo. Live voice, pairing and log sync need a Supabase deployment. Family push and the daily digest also need Firebase and a cron job. Before a live demo, check voice, the checkout safeguards and notifications on the actual phones, in rehearsal mode.

**What you need**

| For | You need |
|---|---|
| Website and dashboard | Node.js 22.12 or later, with npm (or just Docker) |
| Backend | A Supabase project and CLI, an Anthropic or Gemini API key, and credentials for the speech provider. Firebase for family push |
| Android app | JDK 17 or later (the project targets Java 17), the Android SDK with platform 36 (Android Studio has both), `adb`, and phones on Android 10+ with USB debugging on |
| Tests | Deno 2 (we use 2.9.8), plus Node.js for the dashboard and website |

We keep local copies of Deno and the Supabase CLI in `.tools/bin/`. That folder is gitignored, so a fresh clone needs its own copies there or on the PATH. The commands below call the CLI `supabase`.

### 0. Docker: landing page and sample dashboard

```bash
docker compose up --build
```

Serves the landing page at [localhost:3000](http://localhost:3000) and the sample dashboard at [/dashboard/?key=demo](http://localhost:3000/dashboard/?key=demo). No phone, backend or keys.

### 1. Landing page and dashboard without Docker

```bash
cd website
npm ci
npm run dev
```

Open the URL Vite prints to try the ride, grocery and reminder walkthroughs. `npm run build` writes the static site to `website/dist/`.

In a second terminal, from the repo root:

```bash
cd dashboard
npm ci
npm run dev
```

Open the printed URL with `/?key=demo` on the end. It shows a sample day for a demo family (two medicine reminders, one taken and one missed, a grocery order in rehearsal mode and an auto ride paid in cash) under a "Log intact" badge. Add `&tamper=2` to see the badge catch an edited entry ("Log changed at #2").

### 2. Backend: Supabase

1. Copy the env file and fill it in. It is gitignored.

   ```bash
   cp supabase/.env.example supabase/.env
   ```

   | Variable | What it is for |
   |---|---|
   | `ANTHROPIC_API_KEY` | The default model, Claude Sonnet 5.5 |
   | `ELEVENLABS_API_KEY`, `ELEVENLABS_VOICE_ID`, `ELEVENLABS_TTS_MODEL` | Speech in and out. The example selects `eleven_v3` for the REST endpoint |
   | `STT_PROVIDER`, `TTS_PROVIDER`, `SARVAM_API_KEY` | Set either provider to `sarvam` to use Sarvam. Both default to `elevenlabs` |
   | `APP_KEY` | Any long random string, such as `openssl rand -hex 16`. The APK carries the same value. It only guards pairing and joining against casual abuse, so it is not a real secret |
   | `DASHBOARD_BASE_URL` | Where the dashboard runs, no trailing slash, for example `http://localhost:5173`. Pairing builds each family's private dashboard link from it |
   | `FCM_PROJECT_ID`, `FCM_SERVICE_ACCOUNT_JSON` | Optional: family push. The service-account JSON goes on one line, and the key file stays out of the repo |
   | `CRON_SECRET` | Optional: the daily digest |
   | `LLM_PROVIDER` | Optional: `gemini` swaps the model for Gemini, which needs `GEMINI_API_KEY` and an exact `GEMINI_MODEL` |

   The file explains every variable.

2. Deploy with the script:

   ```bash
   supabase login
   supabase/deploy.sh --dry-run    # checks supabase/.env, then prints every command without running it
   supabase/deploy.sh              # links the project, applies migrations, sets secrets, deploys every function
   ```

   The script looks for the CLI at `$SUPABASE_BIN`, then `.tools/bin/supabase`, then `supabase` on the PATH. If the project is not linked yet, it links with `SUPABASE_PROJECT_REF` when that is set. It ends by printing the functions base URL, `https://<project-ref>.supabase.co/functions/v1`, and a smoke-test command that calls every deployed endpoint with the contract fixtures.

   The same steps by hand:

   ```bash
   supabase login
   supabase link --project-ref <project-ref>
   supabase db push --remote                       # CLI 3.x pushes to the local database unless you pass --remote
   supabase secrets set --env-file supabase/.env   # the CLI skips SUPABASE_* names: hosted functions get those automatically
   supabase functions deploy                       # every folder in supabase/functions/; the shared _ folders are skipped
   ```

   `deploy.sh` also drops empty values before setting secrets. Add `--use-api` to `functions deploy` to bundle on Supabase's servers instead of in Docker. Every function keeps `verify_jwt = false` in `supabase/config.toml`, because each one checks its own header or key (device token, app key, member token, view key or cron secret).

3. For the daily digest, add `digest_url` and `cron_secret` in Supabase Vault. The URL is `https://<project-ref>.supabase.co/functions/v1/daily-digest`, and the secret must match `CRON_SECRET`.

4. Run the smoke command printed by `deploy.sh`. Pass a short 16 kHz WAV clip with `--wav` to also check speech recognition.

Free Supabase projects pause after a week without activity, so wake the project up before a live demo. [Supabase pricing](https://supabase.com/pricing)

### 3. Android app: the parent's phone and family phones

1. Point the app at the backend:

   ```bash
   cp android/secrets.properties.example android/secrets.properties
   ```

   Set `BACKEND_BASE_URL=https://<project-ref>.supabase.co/functions/v1` (no trailing slash) and `APP_KEY` to the same value as in `supabase/.env`. The file is gitignored. Without it the app still builds, but it uses a do-nothing backend client and cannot pair.

2. For family push, add an Android app with the package name `com.cohelper.app` to a Firebase project, and put its `google-services.json` in `android/app/` (gitignored). Without it the app still builds, and family mode says notifications are not set up.

3. Build and install over ADB:

   ```bash
   cd android
   export JAVA_HOME=$(/usr/libexec/java_home -v 17)   # macOS; any JDK 17+ works, Android Studio's bundled JDK too
   ./gradlew :app:assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

   Gradle finds the Android SDK through `ANDROID_HOME`, or through `android/local.properties`, which Android Studio writes when it opens the project. If Gradle downloads time out (we saw this on an IPv6 network), add `export JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true` and run it again.

   Install the debug APK over ADB. India's enhanced Play Protect pilot can block installs from browsers, messaging apps and file managers for apps that request Accessibility. [Google India](https://blog.google/intl/en-in/products/launching-enhanced-fraud-protection-pilot-in-india/)

4. On the parent's phone, open the app and choose "This phone is for my parent". The setup wizard asks for the parent's name and home language, pairs with the backend, and shows a 6-character family code, a QR code for family phones and the dashboard link. Then it walks through permissions (microphone, notifications, accessibility, exact alarms, battery), saved places, reminders and the Safety screen (rehearsal mode on, spending cap ₹1,500).

5. Turn on the accessibility service in Settings > Accessibility. On Android 13 and later, Android can block this for a sideloaded app ([Esper](https://www.esper.io/blog/android-13-sideloading-restriction-harder-malware-abuse-accessibility-apis)). If Android blocks it, open Settings > Apps > the app > three-dot menu > Allow restricted settings (it only appears after one blocked attempt), then turn the service on again. Android 10 has no restricted settings: on our POCO F1 (MIUI 12), turn on Autostart and set battery saver to "No restrictions" instead.

6. On a family member's phone, install the same APK, choose "I am family", enter the 6-character code and allow notifications. With Firebase set up, high-risk events arrive as push notifications. "Full log" shows the recorded steps and verifies the hash chain.

### 4. Family dashboard with live data

```bash
cd dashboard
cp .env.example .env    # then set VITE_BACKEND_BASE_URL=https://<project-ref>.supabase.co/functions/v1
npm run dev
```

Open the dashboard link from the parent's pairing screen, `<DASHBOARD_BASE_URL>/?key=<view_key>`. The page polls the backend every 2 seconds and re-checks the whole hash chain itself. `npm run build` writes a static site to `dashboard/dist/` that any static host can serve.

### 5. Tests

From the repo root:

```bash
(cd contracts && deno task test)                   # schemas, fixtures, the hash chain and synthetic screens
(cd supabase/functions && deno task test)          # every Edge Function handler, against in-memory fakes; no Docker
(cd dashboard && npm ci && npm test)               # Vitest
(cd website && npm ci && npm test && npm run build) # landing page tests and production build
(cd android && ./gradlew :app:testDebugUnitTest)   # JVM unit tests, against the same contract fixtures
```

## Repository map

| Path | What it holds |
|---|---|
| [`contracts/`](contracts/) | The frozen interface between the parts: JSON Schemas, fixtures, TypeScript types, the hash chain and the app allowlist |
| [`supabase/`](supabase/) | Postgres migrations and the ten Edge Functions (Deno) |
| [`dashboard/`](dashboard/) | The family web dashboard (Vite, React) |
| [`website/`](website/) | The landing page and interactive walkthroughs |
| [`android/`](android/) | The app (Kotlin, Compose) |
| [`submission/`](submission/) | Round 2 checklist and idea deck |

## Team

Team WeWin:

- Vansh Chitransh
- Piyush Goenka

## Credits

- Sahay uses Claude or Gemini for language, ElevenLabs or Sarvam for speech, Supabase for the backend, and Firebase Cloud Messaging for family push.
- The landing page uses Tiro Devanagari Hindi, Yatra One, Mukta and Anek, all under the SIL Open Font License ([licenses](website/public/fonts/)). The demo voices are made with ElevenLabs by [`website/scripts/make-voices.mjs`](website/scripts/make-voices.mjs).
