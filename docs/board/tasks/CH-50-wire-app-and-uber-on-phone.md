---
id: CH-50
title: Wire the app and run the Uber flow on a phone
status: todo
priority: P0
lane: integration
suggested_owner: teammate-a
owner: none
estimate: L
depends_on: [CH-11, CH-12, CH-13, CH-14, CH-15, CH-16, CH-18, CH-23, CH-24, CH-25, CH-31, CH-32, CH-34]
owns_paths: [android/app/src/main/java/com/cohelper/AppGraph.kt, android/app/src/main/java/com/cohelper/a11y/A11yModule.kt, android/app/src/main/java/com/cohelper/voice/VoiceCaptureModule.kt, android/app/src/main/java/com/cohelper/voice/VoiceOutputModule.kt, android/app/src/main/java/com/cohelper/conversation/ConversationModule.kt, android/app/src/main/java/com/cohelper/rules/RulesModule.kt, android/app/src/main/java/com/cohelper/rules/ConsequentialMatcher.kt, android/app/src/main/java/com/cohelper/flows/FlowsModule.kt, android/app/src/main/java/com/cohelper/log/LogModule.kt, android/app/src/main/java/com/cohelper/net/NetModule.kt, android/app/src/main/java/com/cohelper/core/allowlist/Allowlist.kt, contracts/allowlist.json, docs/research/integration/CH-50.md]
---

# CH-50: Wire the app and run the Uber flow on a phone

**Goal:** Replace every stub with the real parts, deploy the backend, and run demo flow 1 end to end on the team's phone, in Hindi and in rehearsal mode:

> "Mandir ke liye auto bula do" -> read-back -> "haan" -> Uber opens with the drop filled in -> Cash checked -> two "haan" answers -> stop one tap before the request -> the child's dashboard shows every step.

**Read first:** plan › Global Constraints, Decisions, Architecture (one request, end to end), Android ports (module pattern); `docs/research/device-spike.md`; the Log of every card listed in `depends_on`.

**Files**
- Modify (wiring only, constructor calls): `AppGraph.kt` and the module files listed in `owns_paths`
- Modify: `contracts/allowlist.json` and `core/allowlist/Allowlist.kt` (apply CH-04's "Allowlist corrections", then run `supabase/sync-contracts.sh`)
- Modify: `rules/ConsequentialMatcher.kt` (`PACKAGE_FINAL_BUTTONS`, aligned with the real dumps)
- Create: `docs/research/integration/CH-50.md` (timings, issues, fixes)

**Wiring**
- **Speech in and the overlay:**
  - `VoiceCaptureModule.speechInput` takes the stop signals from `a11y.overlay.events`, filtered to `MicPressed` and `StopPressed`.
  - Overlay `MicPressed` calls `controller.onMicPressed()`, and `StopPressed` calls `controller.onStop()`.
  - `HomeViewModel.onScreenVisible` calls `VoiceSessionService.start(context)`.
- **Consent:**
  - `RulesModule.consent` is `ConsentGate(VoiceConfirmationUi(overlay, speechInput, speechOutput, yesNoParser), log, events, phrases)`.
  - `guardedExecutor` wraps `a11y.executor`.
- **The flow registry:** add `val executors: Map<Intent, TaskExecutor>` to `FlowsModule`, built from the flow modules that have an executor. Later integration cards register their flows there, not in `ConversationModule`.
- **The router:** `ConversationModule.controller` uses `MapTaskRouter(graph.flows.executors + reminder entries, fallback)`, with `fallback = agentLoop` when CH-17 is merged, otherwise null:
  - RIDE → Uber
  - GROCERY → grocery, when CH-19 is merged
  - ROUTE → transit, when CH-20 is merged
  - SCAM_CHECK → scam, when CH-21 is merged
  - REMINDER_ACK → `reminders.ackExecutor`, when CH-22 is merged
- **The rest:** `serviceReady = a11y.serviceReady`, and every module uses `log.eventLog`.

**Steps**
- [ ] 1. Apply the allowlist corrections, then run all three test suites. Expected: all green.
  - `cd contracts && deno test --allow-read`
  - `cd supabase/functions && deno task test`
  - `cd android && ./gradlew :app:testDebugUnitTest`
- [ ] 2. Do the wiring above. Then run `cd android && ./gradlew :app:assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] 3. Check that the backend is deployed:
  - The functions: stt, tts, understand, agent-step, pair, log-action and family-feed.
  - The secrets: model ids pinned, the ElevenLabs voice set.
  - `android/secrets.properties` holds `BACKEND_BASE_URL` and `APP_KEY`, and is untracked.
- [ ] 4. Install the APK with `adb install -r` on phone 1. Run the setup wizard:
  - Pair, and, if CH-26 is merged, join one family phone with the pair code.
  - Add the saved place "Hanuman Mandir", or a real temple near the demo spot, with its latitude and longitude.
  - Keep rehearsal on and the cap at ₹1,500.
  - Every checklist row is green.
- [ ] 5. Run demo flow 1 three times in a row, in Hindi. Each run must show:
  - The read-back is spoken in Hindi.
  - Uber opens with the drop filled in, and the banner shows each step.
  - Cash is checked, and two confirmations are asked.
  - It stops before the request, and the rehearsal phrase is spoken.
  - The dashboard (CH-40 local or deployed) shows `task_started`, `confirmation_asked`, `confirmation_given` and `task_done` with rehearsal true, and the chain is intact.
- [ ] 6. Record in `docs/research/integration/CH-50.md`:
  - Mic release to read-back latency.
  - The total task time.
  - Every failure and its fix.

  A bug inside another card's code goes back to that card: set it back to `in_progress` with a note, or log it here when it is a one-line wiring fix.
- [ ] 7. Ask the human to approve the commit `feat: wire co-helper end to end (uber rehearsal)`.

**Done when**
- Three consecutive rehearsal runs succeed on phone 1, with no tap on the request button.
- The dashboard chain is intact.

## Log
