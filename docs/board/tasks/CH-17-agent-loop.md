---
id: CH-17
title: Agent loop (Level 0)
status: done
priority: P0
lane: android-agent
suggested_owner: teammate-a
owner: agent:claude-ch-17
estimate: M
depends_on: [CH-02, CH-10]
owns_paths: [android/app/src/main/java/com/cohelper/agent/, android/app/src/test/java/com/cohelper/agent/]
---

# CH-17: Agent loop (Level 0)

**Goal:** The general-purpose executor for any task with no scripted flow. It loops through four steps: look at the screen, ask `/agent-step` for one action, run it through the guarded executor, and repeat until the task is done, refused or stuck.

**Read first:** plan › Global Constraints, Contracts v1 › `/agent-step`, Android ports (including the Consent pattern). Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create: `agent/AgentLoop.kt`, `agent/GoalWriter.kt`
- Modify: `agent/AgentModule.kt`
- Test: `agent/AgentLoopTest.kt`, `agent/GoalWriterTest.kt`

**Interfaces**
- Consumes: `ScreenReader`, `BackendClient`, `GuardedExecutor`, `Consent`, `OverlayUi`, `SpeechOutput`, `EventLog`, `EventFactory`, `Phrases`, `TaskExecutor` and `TaskOutcome` (CH-02); `FixturePhone` and `Fixtures` (CH-10, test only); `FakeGuardedExecutor`, `FakeConsent` and `FakeBackendClient` (CH-02).
- Produces:
```kotlin
object GoalWriter { fun goal(task: TaskContext, savedPlaces: List<SavedPlace>): String }   // one English sentence
class AgentLoop(
  reader: ScreenReader, backend: BackendClient, guarded: GuardedExecutor, consent: Consent,
  ask: suspend (question: String, lang: Lang) -> String?, overlay: OverlayUi, speech: SpeechOutput,
  log: EventLog, events: EventFactory, phrases: Phrases, savedPlaces: () -> List<SavedPlace>,
  maxSteps: Int = 30, maxConsecutiveFailures: Int = 3, taskTimeoutMs: Long = 240_000) : TaskExecutor
```
- `GoalWriter.goal` examples. Unknown slots are left out, and the text always ends with " Use cash only. Never pay online.":
  - **Ride, with a saved place:** "Book a ride with ride type auto to Hanuman Mandir (28.6315, 77.2167) in Uber, Ola or Rapido, paying by cash."
  - **Grocery:** "Order 1 kg capsicum in Blinkit or Zepto with Cash on Delivery."
  - **Route:** "Show public transport directions from New Delhi Railway Station to Rajiv Chowk in Google Maps."
  - **Form:** "Open the Google Form at <url>, ask the user each question, fill it in and submit it."
- The loop. Each step `i`, from 0 to `maxSteps`, works like this:
  1. `snapshot()`. A null snapshot is `Failed("no_screen", SERVICE_OFF)`.
  2. `backend.agentStep(AgentStepRequest(taskId, goal, intent, slots, lang, i, snapshot, history, confirmationsGranted))`.
     - A failure retries once; a second failure is `Failed("network", NETWORK_PROBLEM)`.
  3. Show `narration` on the banner. Speak it only for `open_app`, `open_url`, `confirm_consequential` and `done`.
  4. Handle the action:
     - **`done`:** success returns `Done(result, thought)`. Otherwise it returns `Failed("agent_gave_up", result)`, or DONE_GENERIC when `result` is blank.
     - **`ask_user`:** `answer = ask(question, lang)`, then append a history item with outcome "ok" and `note = answer`.
     - **`confirm_consequential`:** `consent.obtain(task, category, summary, amount_inr)`. True adds the category to the task and appends "ok". False returns `Failed("denied", CANCELLED_OK)`.
     - **Anything else:** `guarded.perform(...)` and update the task from the result.
       - REHEARSAL_STOP returns `RehearsalComplete(REHEARSAL_DONE)`.
       - STOPPED returns `Stopped`.
       - BLOCKED returns `Failed(reason, phrase)`, using NOT_ALLOWED_PAYMENT for PAYMENT_SCREEN, BLOCKED_APP and BLOCKED_URL; CASH_UNAVAILABLE for CASH_NOT_SELECTED; OVER_CAP for OVER_CAP; and TRY_AGAIN otherwise.
       - DENIED returns `Failed("denied", CANCELLED_OK)`.
       - FAILED adds 1 to the consecutive-failure count, and reaching `maxConsecutiveFailures` returns `Failed("stuck", TRY_AGAIN)`. OK resets the count.
  5. Log `task_step` (risk none), with payload `{action_type, outcome}`.
  - After `maxSteps` steps the loop returns `Failed("step_limit", TRY_AGAIN)`, and after `taskTimeoutMs` it returns `Failed("timeout", TRY_AGAIN)`.
  - It always clears the banner and the highlight before returning.

**Steps**
- [x] 1. Write the failing `GoalWriterTest`, using the four examples above as exact expected strings.
- [x] 2. Write the failing `AgentLoopTest`. Use `FixturePhone` over the synthetic Uber screens, a scripted `FakeBackendClient` (one `AgentStepResponse` per step), and a `FakeGuardedExecutor` that delegates to the phone:
```kotlin
@Test fun reachesDoneOnScriptedUberTask() = runTest {
  script(openUrl("uber://?action=setPickup..."), tap("Confirm pickup"), tap("Cash"), confirm(RIDE_REQUEST, "Uber Go, ₹240"), tap("Confirm Uber Go"), done(true, "बुक हो गया"))
  consent.answers += true
  val out = loop().run(rideTask())
  assertEquals(TaskOutcome.Done("बुक हो गया", "..."), out.copyThought("..."))
  assertEquals(listOf("open_url", "tap", "tap", "tap"), phone.performed.map { it.typeName() })
}
@Test fun deniedConfirmationEndsWithoutTap() = runTest { /* consent false -> Failed("denied", CANCELLED_OK); no tap after the confirm */ }
@Test fun threeFailuresEndStuck() = runTest { /* guarded returns FAILED three times -> Failed("stuck", TRY_AGAIN) */ }
@Test fun askUserAnswerGoesToHistory() = runTest { /* the next AgentStepRequest.history.last().note == the answer */ }
@Test fun networkFailureRetriesOnceThenFails() = runTest { /* two failures -> Failed("network", NETWORK_PROBLEM), exactly 2 requests */ }
@Test fun rehearsalStopReturnsRehearsalComplete() = runTest { /* guarded returns REHEARSAL_STOP -> RehearsalComplete(REHEARSAL_DONE) */ }
@Test fun stepLimitEnds() = runTest { /* maxSteps = 3, backend always returns wait -> Failed("step_limit", TRY_AGAIN) */ }
@Test fun requestsCarryGrantedConfirmations() = runTest { /* after a granted confirm, the next request has confirmations_granted == [ride_request] */ }
```
- [x] 3. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.agent.*'`. Expected: FAIL. Implement `GoalWriter` and `AgentLoop`, then run again. Expected: PASS.
- [x] 4. Fill in `AgentModule`: `agentLoop`, built from the graph's ports.
- [x] 5. Ask the human to approve the commit `feat(agent): level 0 agent loop`.

**Done when**
- All agent tests pass.
- Every path clears the banner and the highlight (an assertion on `FakeOverlayUi`).

## Log
- 2026-11-28 06:08 from CH-10 (merged 3066786): FixturePhone has no typeName() helper, so define one in the test; performed holds only the actions passed to execute; a wait with no transition returns Ok; tapText also matches tap_xy and the target's nearest clickable ancestor
- 2026-11-28 06:09 claimed by agent:claude-ch-17
- 2026-11-28 06:09 worktree .worktrees/ch-17-agent-loop on branch ch-17-agent-loop (from main 3066786); the agent stages, and lead agent:claude-lead commits, merges, then deletes the branch and worktree
- 2026-11-28 06:36 agent done: AgentLoopTest 33 and GoalWriterTest 16 (49; all red first), including stalledNetworkDoesNotRetry (a failure under 3 s is retried once, a stall fails at once with NETWORK_PROBLEM) and 5 tests through CH-16's real guarded executor, rules engine and ConsentGate; full suite 339/339 and lint clean on the branch. Choices: a blank done result says DONE_GENERIC on success and TRY_AGAIN on failure; an unanswered ask_user is 'failed' with note 'no answer'; AgentLoop.blockedOutcome(reason, lang, phrases) is reusable by the flows; spokenAsk listens up to 10 s; debug action 'Agent practice ride to first saved place'. The agent staged; the lead committed e097fca and merged 876763d
- 2026-11-28 06:37 status -> done: merged to main as 876763d; lead re-ran the full unit suite and assembleDebug on main after the merge: tests 395 passed, 0 failed; branch and worktree deleted
