---
id: CH-15
title: Conversation controller and parent home screen
status: done
priority: P0
lane: android-conversation
suggested_owner: teammate-a
owner: agent:claude-ch-15
estimate: L
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/conversation/, android/app/src/main/java/com/cohelper/ui/home/, android/app/src/test/java/com/cohelper/conversation/]
---

# CH-15: Conversation controller and parent home screen

**Goal:** Build the brain of each conversation. It runs from the mic press to the read-back, the confirmation, the task and the result, all in the parent's language. It handles stop, clarification, network failure and the service being off. This card also builds the parent's home screen.

**Read first:**
- Plan: Global Constraints, Review Focus 1, 3 and 4, Contracts v1 › `/understand` and slot shapes, Android ports, Decisions 9 (risk levels).
- Spec: "The product is a consent-first co-helper..."

Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create in `conversation/`: `ConvState.kt`, `ConversationController.kt`, `VoiceConfirmationUi.kt`, `MapTaskRouter.kt`
- Modify: `conversation/ConversationModule.kt`
- Modify (fill the CH-02 stub): `ui/home/HomeRoute.kt`
- Create: `ui/home/HomeScreen.kt`, `ui/home/HomeViewModel.kt`
- Test: `conversation/ConversationControllerTest.kt`, `conversation/VoiceConfirmationUiTest.kt`, `conversation/MapTaskRouterTest.kt`

**Interfaces**
- Consumes (CH-02):
  - Ports: `SpeechInput`, `SpeechOutput`, `ConfirmationUi`, `BackendClient`, `SettingsStore`, `EventLog`, `Phrases`, `OverlayUi`, `TaskRouter`, `TaskExecutor`, `Clock`, `IdSource`.
  - `EventFactory`, and every fake.
- Produces:
```kotlin
sealed interface ConvState {
  data object Idle : ConvState; data object Listening : ConvState; data object Understanding : ConvState
  data class Clarifying(val question: String) : ConvState; data class ReadBack(val say: String) : ConvState
  data class Executing(val intent: Intent) : ConvState
}
class ConversationController(
  scope: CoroutineScope, speechIn: SpeechInput, speechOut: SpeechOutput, confirm: ConfirmationUi,
  backend: BackendClient, settings: SettingsStore, log: EventLog, events: EventFactory, phrases: Phrases,
  router: TaskRouter, overlay: OverlayUi, serviceReady: () -> Boolean, installedApps: () -> List<String>,
  decideLanguage: (Heard, Lang?, Lang) -> Lang, clock: Clock, ids: IdSource) {
  val state: StateFlow<ConvState>; val lastSaid: StateFlow<String>
  fun onMicPressed(); fun onTextSubmitted(text: String); fun onStop()
}
class VoiceConfirmationUi(overlay: OverlayUi, speechIn: SpeechInput, speechOut: SpeechOutput,
                          parse: (String, Lang) -> YesNo?, listenMs: Long = 7_000) : ConfirmationUi
class MapTaskRouter(executors: Map<Intent, TaskExecutor>, fallback: TaskExecutor?) : TaskRouter   // fallback only for RIDE, GROCERY, ROUTE, FORM
```

**Behaviour** (the tests below pin it)
1. `onMicPressed` moves to Listening and calls `speechIn.listen()`.
   - A null result returns to Idle silently.
   - A `BackendError` speaks NETWORK_PROBLEM in the home language, then returns to Idle.
2. `lang = decideLanguage(heard, null, home)`, locked for the rest of this task. When `heard.language` is null but `heard.rawLanguage` is set (speech in a language outside the 11), speak LANGUAGE_FALLBACK in `lang` once, then continue.
3. Understanding calls `backend.understand` with: transcript; `reply_language = lang`; and a context of installed apps, saved places, `now`, `pending_question = null` and `mode = "normal"`.
   - On failure: speak NETWORK_PROBLEM(lang), log `task_failed` (risk none), return to Idle.
4. When `clarifying_question` is set: move to Clarifying, speak it and listen again.
   - The language decider is called with `locked = lang`.
   - The next `understand` request sets `pending_question` to that question.
   - After two clarifications, speak TRY_AGAIN and return to Idle.
5. `stop`, `smalltalk` and `unknown`: speak `say`, then return to Idle.
   - `refuse_payment` also logs `action_blocked`, with risk high and payload `{reason: "payment_request"}`.
6. For ride, grocery, route and form, when `serviceReady()` is false: speak SERVICE_OFF(lang) and log `setup_changed`, with risk high and payload `{item: "accessibility", ok: false}`. Then return to Idle without running anything.
7. When `needs_confirmation` is true: move to ReadBack, then `confirm.askYesNo(say, lang)`.
   - YES: run the task (step 9).
   - NO or TIMEOUT: speak TRY_AGAIN and log `confirmation_denied`.
   - MISHEARD: go back to step 1, keeping the locked language.
   - STOP: speak STOPPED.
8. When no confirmation is needed but an executor exists (`scam_check`, `reminder_ack`): speak `say`, then run the task.
9. To run a task:
   - `router.executorFor(intent)` returning null means speak TRY_AGAIN.
   - Log `task_started`, call `overlay.showMic(THINKING, lang)`, then `run(TaskContext(...))`. The context uses `rehearsal = settings.rehearsalMode` and `spendingCapInr = settings.spendingCapInr`.
   - A blank `sayParent` is never spoken. Scam and reminder executors return blank, because `say` was already spoken.
   - **Done:** speak `sayParent` and log `task_done` (risk low for ride and grocery, otherwise none).
   - **Failed:** speak `sayParent` and log `task_failed`.
   - **RehearsalComplete:** speak `sayParent` and log `task_done` with payload `{rehearsal: true}`.
10. `onStop` can come at any time:
    - It cancels the running job, calls `speechOut.stop()` and `overlay.hideAll()`, and speaks STOPPED.
    - If a task was running, it also logs `task_stopped`.
11. `onTextSubmitted(text)` follows step 2 onward, with `Heard(text, null, 0f)`.
12. Every exit unlocks the language, calls `overlay.showMic(IDLE, home)` and returns to Idle.

**Steps**
- [x] 1. Write the failing `ConversationControllerTest` (`runTest` throughout; fakes from CH-02; `fixture<T>(name)` decodes from `contracts/fixtures`):
```kotlin
@Test fun happyPathRide() = runTest {
  speechIn.queue(Heard("mandir ke liye auto bula do", Lang.HI, 0.92f))
  backend.understandReplies += Result.success(fixture<UnderstandResponse>("understand.response.ride-hi"))
  confirm.answers += YesNo.YES
  val exec = RecordingExecutor(TaskOutcome.RehearsalComplete("अभ्यास पूरा हुआ।"))
  val c = controller(router = MapTaskRouter(mapOf(Intent.RIDE to exec), null)); c.onMicPressed(); advanceUntilIdle()
  assertEquals(Lang.HI, exec.runs.single().lang); assertEquals(listOf("task_started", "task_done"), log.kinds())
  assertEquals(ConvState.Idle, c.state.value)
}
@Test fun confirmationKeepsLockedLanguage() = runTest {
  // Heard HI -> clarifying question -> second Heard("near CP", EN, 0.95f) -> read-back confirmation
  // expect: second understand request has reply_language "hi" and pending_question set; confirm.prompts.last().lang == Lang.HI
}
@Test fun noMeansNoTask() = runTest { /* NO -> TRY_AGAIN(HI) spoken, no executor run, log has confirmation_denied */ }
@Test fun misheardListensAgainInSameLanguage() = runTest { /* MISHEARD -> listen called twice, decideLanguage second call has locked = HI */ }
@Test fun stopDuringExecutionCancels() = runTest { /* executor suspends forever; onStop() -> job cancelled, STOPPED spoken, task_stopped logged */ }
@Test fun backendFailureSpeaksNetworkPhrase() = runTest { /* understand fails -> NETWORK_PROBLEM(HI) spoken, task_failed (risk none), Idle */ }
@Test fun serviceOffSpeaksFixAndLogs() = runTest { /* serviceReady=false, ride -> SERVICE_OFF spoken, setup_changed risk high, no run */ }
@Test fun refusePaymentSpeaksAndLogsHighRisk() = runTest { /* intent refuse_payment -> say spoken, action_blocked risk high payload reason payment_request */ }
@Test fun typedTextUsesSamePath() = runTest { /* onTextSubmitted("mujhe dawai yaad dilao") -> understand transcript equals the text */ }
@Test fun twoClarificationsThenGiveUp() = runTest { /* three clarifying replies -> TRY_AGAIN after the second, only two re-listens */ }
@Test fun unsupportedLanguageAnnouncesFallback() = runTest { /* Heard(text, null, 0.8f, rawLanguage = "urd"), home HI -> LANGUAGE_FALLBACK(HI) spoken once before the read-back */ }
```
- [x] 2. Write the failing `VoiceConfirmationUiTest`:
  - `buttonTapWins`: the overlay emits `ChoiceTapped(YES)` while listening, so the result is YES.
  - `spokenAnswerParsed`: speech returns "haan", so the result is YES.
  - `unclearAsksOnceMore`: "hmm" then "nahi" gives NO, with the prompt spoken twice.
  - `silenceTimesOut`: two null listens give TIMEOUT.
  - `alwaysHidesChoices`: `hideChoices()` is called on every path.
- [x] 3. Write the failing `MapTaskRouterTest`: a registered intent returns its executor; RIDE with no flow returns the fallback; SMALLTALK never returns the fallback.
- [x] 4. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.conversation.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [x] 5. Build `HomeScreen` in Compose:
  - A mic button at least 200 dp across, labelled TAP_TO_SPEAK, LISTENING or THINKING by state.
  - The last thing said, in 24 sp text.
  - An `OutlinedTextField` with the TYPE_OR_FLOW_HINT placeholder and a send button. The Wispr Flow bubble can type into it.
  - A TODAY_LOG_LABEL button that opens the "log" route.
  - A help button labelled ELDERLINE_LABEL, which opens the dialer with `tel:14567` (ACTION_DIAL, so the parent presses call).
  - A long-press on the title opens "debug".
  - `HomeViewModel` takes an `onScreenVisible: () -> Unit` callback (CH-50 points it at `VoiceSessionService.start`), so this card has no dependency on CH-13.
- [x] 6. Fill in `ConversationModule`: it builds the controller from whatever the graph provides today. CH-50 swaps in the real parts.
- [x] 7. Ask the human to approve the commit `feat(conversation): controller, confirmation UI, home screen`.

**Done when**
- All conversation tests pass, including `confirmationKeepsLockedLanguage`, `backendFailureSpeaksNetworkPhrase` and `serviceOffSpeaksFixAndLogs`.
- The home screen renders, with the debug action "Home preview" or Android Studio's preview.

## Log
- 2026-11-28 05:42 from CH-02: ConversationModule.router is pre-declared, AppGraph.installedApps exists, HomeRoute() takes no parameters (read LocalAppGraph and LocalNavController). FakeBackendClient has typed request lists, loggedEvents, down and latencyMs
- 2026-11-28 05:44 claimed by agent:claude-ch-15
- 2026-11-28 05:44 worktree .worktrees/ch-15-conversation-controller on branch ch-15-conversation-controller (from main efe6107); lead agent:claude-lead merges and then deletes the branch and worktree
- 2026-11-28 06:15 from CH-13: SpeechInput.listen with maxMs at or below 10 s ends 1.2 s after a short answer (200 ms of speech is enough); longer listens keep 2.5 s
- 2026-11-28 06:20 agent done: ConversationControllerTest 26 (incl. confirmationKeepsLockedLanguage, backendFailureSpeaksNetworkPhrase with exactly one backend request, serviceOffSpeaksFixAndLogs), VoiceConfirmationUiTest 5, MapTaskRouterTest 4, HomeViewModelTest 4; all 39 red first; full suite and lint clean on the branch. Deviations: ride, grocery, route and form are always read back; the service-off check runs right after /understand; an 18 s timeout wraps /understand; Stopped speaks STOPPED and logs task_stopped; the home screen has a STOP button while busy. The agent staged; the lead committed fd164dd and merged 2a272d3
- 2026-11-28 06:20 status -> done: merged to main as 2a272d3; lead re-ran the full unit suite and assembleDebug on main after the merge: 331 passed, 0 failed; branch and worktree deleted. Device checks (home renders, Elderline dials 14567) move to CH-50
