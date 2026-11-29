---
id: CH-50
title: Wire the app and run the Uber flow on a phone
status: in_progress
priority: P0
lane: integration
suggested_owner: teammate-a
owner: agent:claude-ch-50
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
- 2026-11-28 06:10 from CH-24: LogModule already builds QueuedEventLog over filesDir/event-queue.jsonl and graph.net.backend and starts itself on appScope; just pass graph.log.eventLog to every module that logs. Device check pending: in airplane mode, log events, kill the app, reconnect and reopen; events must reach the dashboard in order with no duplicates
- 2026-11-28 06:14 from CH-23 (2026-11-28): during step 4, also record what MIUI 12 does for each red checklist row's Fix button (mic dialog, notification page, where Co-helper sits under Accessibility, battery dialog or fallback, Autostart screen, Battery saver > No restrictions path); Places accepts a Maps link or 'lat, lng' before the Geocoder; pairing needs android/secrets.properties, CH-25 merged and /pair deployed
- 2026-11-28 06:14 Review Focus 3 timing (from CH-25): to keep 'network phrase within 20 s' when the network stalls, construct HttpBackendClient with Timeouts of about 15 s for stt and agent-step, and make sure NETWORK_PROBLEM is spoken by the local TTS after a network error (see the CH-14 Log). Also: the debug action 'Ping understand' needs a paired phone (CH-23) first. Known small risk: OkHttp's connection recovery can resend a POST after a mid-request drop; log-action dedups by event_id, but pair or family-join could create a duplicate row
- 2026-11-28 06:16 from CH-16: RulesModule.consent uses NoopConfirmationUi for now (every question times out, so nothing is confirmed): swap in CH-14's VoiceConfirmationUi. guardedExecutor(executor) builds a DefaultGuardedExecutor from graph.log.eventLog, graph.events, graph.a11y.overlay and graph.phrases. Align PACKAGE_FINAL_BUTTONS with CH-04's real dumps, and check whether Uber's 'Confirm pickup' really sends the request (it stays non-final until then). Any 'ask once more on MISHEARD' must live in VoiceConfirmationUi
- 2026-11-28 06:17 from CH-13 (2026-11-28): include the Decision 6 mic check: Debug > Start mic session, Test record 5 s with Co-helper in front, then from the Co-helper notification with Uber in front; expect not silent; if SILENT, allow Autostart and battery saver No restrictions and retry, and if still SILENT, block CH-13
- 2026-11-28 06:19 Review Focus 3 timing is being fixed in CH-27 (shared BackendHealth signal, local voice right after a network failure, stt 13 s and agent-step 18 s defaults); CH-50 only needs to keep the defaults
- 2026-11-28 06:20 correction from the lead: VoiceConfirmationUi comes from CH-15 (conversation/VoiceConfirmationUi.kt, exposed as graph.conversation.confirmationUi), not CH-14; pass it to RulesModule's ConsentGate instead of NoopConfirmationUi
- 2026-11-28 06:20 from CH-15: ConversationModule already routes overlay MicPressed to onMicPressed() and StopPressed to onStop(), and builds router = MapTaskRouter(flows.executors + reminders.ackExecutor, agent.agentLoop); do not wire these again. Still to wire: A11yModule.overlay and serviceReady (no-ops on main); RulesModule.consent should use graph.conversation.confirmationUi; ConversationModule.onHomeVisible should start VoiceSessionService; VoiceCaptureModule stop signals from overlay MicPressed and StopPressed; call overlay.showMic(IDLE, home language) when the accessibility service connects. Device checks pending: home screen renders, the Elderline button dials 14567, Wispr Flow can type into the text box (Flow needs Android 13+, so not on the POCO F1)
- 2026-11-28 06:36 from CH-17: AgentModule needs no change. Until RulesModule.consent uses the real ConversationModule.confirmationUi, every confirm_consequential is refused (Failed denied); until CH-11 and CH-12 land, the loop ends at once with Failed(no_screen, SERVICE_OFF). Pass the overlay's mic and stop presses to voiceCapture's stop signals so a mic press ends an answer
- 2026-11-28 06:38 from CH-11: a11y.executor applies no safety rules, so wrap it with rules.guardedExecutor(...); pass a11y.serviceReady to the conversation controller and a11y.screenReader to the flows. MIUI's 'Display pop-up windows while running in the background' may block open_app from the background on the POCO F1: check it. Device check from CH-11 step 7 moves here: switch on the service, record MIUI autostart and battery steps, run 'Dump screen' (opens Uber within 20 s) and 'Tap Where to?', and note the keyboard's key labels (non-English labels make submit return submit_unsupported)
- 2026-11-28 06:49 from CH-18: RIDE reaches UberRideFlow through graph.flows.executors once merged (done). Hand ConversationModule.confirmationUi to RulesModule's ConsentGate, or every ride ends 'denied' at the read-back. Align ConsequentialMatcher's Uber final buttons with the real dumps, including whether 'Confirm pickup' sends the request (if it does, make it final and move that tap after consent). useAgentForRides is decided by the router (CH-54). The 'Uber rehearsal to first saved place' debug action needs a saved place
- 2026-11-28 06:58 FLAG from CH-19: CH-16's grocery final-button pattern counts any label starting with 'pay', so a real 'PAY USING' payment row makes the UPI to Cash on Delivery switch impossible (the parent hears CASH_UNAVAILABLE and nothing is ordered; safe but blocking). Narrow the pattern with the real Blinkit/Zepto labels (keep 'Pay', 'Pay ₹45', 'Pay now' final; make 'Pay using ...', 'Payment method', 'Pay on delivery' non-final), and check Zepto's final button ('Click to Pay' matches neither PLACE_ORDER nor the pattern). Apply CH-04's package corrections
- 2026-11-28 12:21 from CH-12: call a11y.overlay.showMic(MicState.IDLE, homeLanguage) when ServiceBridge.service becomes non-null, PARENT role only (the overlay redraws its last state after each reconnect); pass a11y.overlay.events.filter { it is MicPressed || it is StopPressed }.map { } as VoiceCaptureModule's stop signals (no replay); do not re-wire MicPressed/StopPressed to the controller. Watch on the phone: the mic, stop and choice windows take touches, so a gesture tap (executor tapAt fallback or tap_xy) under them hits the overlay, consider hiding the overlay during gesture taps; a permanent IDLE mic can cover other apps' bottom-right buttons (decide on a smaller IDLE form or hiding outside allowlisted apps); the highlight may flash too briefly to see
- 2026-11-28 12:28 claimed by agent:claude-ch-50
- 2026-11-28 12:28 part 1 (code wiring, steps 1-2 without the allowlist corrections, which wait for CH-04) runs in worktree .worktrees/ch-50-wire-app on branch ch-50-wire-app (from main 9bb68d3); steps 3-6 (deployed backend, phone install, three Hindi rehearsal runs, findings) wait for the human; lead agent:claude-lead commits and merges
- 2026-11-28 13:27 part 1 done: consent asks through graph.conversation.confirmationUi (looked up at the first question, no init cycle); IDLE overlay mic on service connect for PARENT only (re-shown on reconnect and home-language change; A11yModule exposes serviceConnected); overlay MicPressed/StopPressed feed voice capture's stop signals; onHomeVisible starts VoiceSessionService; gesture taps no longer hit the overlay (GestureClearingNodeActions hides mic, stop and choices around each gesture, about 0.45 s blink; a CH-12 passTouchesThrough(on) API would remove the blink). 25 new tests; contracts 185, supabase 305, android 748, assembleDebug and lint clean on the branch. The lead also wired flows/scam/ScamModule.kt to the real confirmation UI (the one-liner for CH-55). Committed 3dd91e6, merged 55ec4db. Steps 3-6 wait for the human: see docs/research/integration/CH-50.md 'Ready for the human'
- 2026-11-28 13:28 part 1 verified on main 55ec4db in the lead's pinned worktree: contracts 185/185, supabase 305/305, android 748 passed (2 skipped by design), assembleDebug OK; part 1 branch and worktree deleted. The card stays in progress for steps 3-6 with the human
- 2026-11-29 23:37 Latest debug APK builds. Android JVM suite: 792 passed, two skipped. Lint: zero errors, four existing family UI warnings. Uber checkout fixture checks now require the approved ride and fare to match at the Cash checkout. Real phone runs await a configured backend and logged-in test phones.
- 2026-11-29 23:41 Clean Android 14 emulator install reached parent setup, reopened interrupted setup, skipped unconfigured pairing, opened Hindi Home and the local log, reopened Settings, then returned to Home on relaunch. This covers local navigation; the device rehearsal checks above remain open.
