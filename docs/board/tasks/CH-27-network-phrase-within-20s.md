---
id: CH-27
title: Network phrase within 20 s (Review Focus 3 fix)
status: done
priority: P0
lane: android-voice
suggested_owner: teammate-b
owner: agent:claude-ch-27
estimate: S
depends_on: [CH-14, CH-25]
owns_paths: [android/app/src/main/java/com/cohelper/core/net/, android/app/src/test/java/com/cohelper/core/net/, android/app/src/main/java/com/cohelper/voice/output/CloudSpeechOutput.kt, android/app/src/test/java/com/cohelper/voice/output/CloudSpeechOutputTest.kt, android/app/src/main/java/com/cohelper/net/HttpBackendClient.kt, android/app/src/test/java/com/cohelper/net/HttpBackendClientTest.kt]
---

# CH-27: Network phrase within 20 s (Review Focus 3 fix)

**Goal:** When the network stalls in the middle of a task, the parent hears NETWORK_PROBLEM in their language within 20 s (plan › Review Focus 3). Today a stalled `/stt` waits its full 20 s, and then `CloudSpeechOutput` tries `/tts` for up to 6 s before the phone's own voice speaks: about 26 s. A stalled `/agent-step` waits 20 s as well.

Created by the lead on 2026-11-28 after CH-25 found the gap and CH-14 merged without a fix (see the CH-14, CH-25 and CH-50 Logs).

**Read first:** plan › Review Focus 3 and Global Constraints (speech defaults); the Logs of CH-14, CH-25 and CH-50. Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create: `core/net/BackendHealth.kt`, `core/net/BackendHealthTest.kt`
- Modify: `net/HttpBackendClient.kt`, `net/HttpBackendClientTest.kt`
- Modify: `voice/output/CloudSpeechOutput.kt`, `voice/output/CloudSpeechOutputTest.kt`

**Interfaces**
- `interface BackendHealth { fun recordNetworkFailure(atMillis: Long); fun recordSuccess(atMillis: Long); fun networkRecentlyFailed(nowMillis: Long): Boolean }`
  - `class WindowedBackendHealth(windowMs: Long = 60_000) : BackendHealth`: thread-safe; a failure counts for `windowMs`, and a later success clears it at once.
  - `object NetworkHealth : BackendHealth by WindowedBackendHealth()`: the process-wide default, so `NetModule` and `VoiceOutputModule` share one signal without editing `AppGraph`.
- `HttpBackendClient` gains `health: BackendHealth = NetworkHealth` and `clock: () -> Long = System::currentTimeMillis` as trailing constructor parameters. A call that ends in `BackendError("network")` records a failure; any 2xx records a success.
- `CloudSpeechOutput` gains the same two parameters.
  - While `networkRecentlyFailed`, it skips `/tts` and speaks the whole text with `fallback` at once, with `lastFallbackReason = "network_recent"`.
  - A `/tts` call that fails with code `network`, or times out, records a failure.
- `HttpBackendClient.Timeouts` defaults: `sttMs = 13_000` and `agentStepMs = 18_000`. `understandMs` stays 15 000. A stall plus the local voice then stays under 20 s.

**Steps**
- [x] 1. Write the failing tests:
  - `BackendHealthTest`: `failureCountsWithinWindow`, `windowExpires`, `successClearsFailure`.
  - `HttpBackendClientTest`: `networkFailureIsRecorded` (a server that never answers, with a fake health), `successRecordsSuccess`, `defaultTimeoutsFitTheTwentySecondBudget` (`sttMs <= 13_000`, `agentStepMs <= 18_000`).
  - `CloudSpeechOutputTest`: `networkPhraseSpokenLocallyAfterNetworkFailure` (health says failed; a backend whose `tts` would hang is never called; the fallback speaks at once), `cloudVoiceResumesAfterWindow`, `ttsNetworkFailureIsRecorded`.
- [x] 2. Implement. Run `--tests 'com.cohelper.core.net.*'`, `'com.cohelper.net.*'` and `'com.cohelper.voice.output.*'` through gradle-slot.
- [x] 3. Run `:app:testDebugUnitTest :app:assembleDebug :app:lintDebug` once, through gradle-slot.
- [x] 4. Stage the files. The lead commits, merges and deletes the branch and worktree.

**Done when**
- The new tests pass and the full suite stays green.
- The existing CloudSpeechOutput and HttpBackendClient tests still pass unchanged, apart from the new constructor defaults.

## Log
- 2026-11-28 06:19 claimed by agent:claude-ch-27
- 2026-11-28 06:19 worktree .worktrees/ch-27-network-phrase on branch ch-27-network-phrase (from main f364906); the agent stages, and lead agent:claude-lead commits, merges, then deletes the branch and worktree
- 2026-11-28 06:41 agent done: 19 new tests (BackendHealthTest 7 incl. a 4-thread stress test, HttpBackendClientTest +5, CloudSpeechOutputTest +7) and the 36 existing ones in those classes; full suite 311/311 and lint clean on the branch; 4 planted bugs each caught. Worst case to the network phrase from the stalled call: stt about 13 s (was 26), understand about 15 s (was 21), agent-step about 18 s for one call (was 26); CH-17 already fails a stall at once without a retry. The agent staged; the lead committed e939c58 and merged e51103d
- 2026-11-28 06:42 status -> done: merged to main as e51103d; lead verified in a worktree pinned at e51103d (no live-tree races): full unit suite and assembleDebug, tests 554 passed, 0 failed; branch and worktree deleted
