---
id: CH-21
title: Scam check from shared text
status: todo
priority: P1
lane: android-flows
suggested_owner: teammate-b
owner: none
estimate: M
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/flows/scam/, android/app/src/test/java/com/cohelper/flows/scam/]
---

# CH-21: Scam check from shared text

**Goal:** Answer "Is this message real?". The parent shares a suspicious SMS or WhatsApp text to Co-helper, or reads it aloud, and hears a verdict and advice in their language. When it looks like a scam, Co-helper alerts the child and offers to dial 1930. It never touches the payment or the link.

**Read first:**
- Plan: Global Constraints, Decisions 9 (risk levels), Contracts v1 › `/understand` (`mode: "scam_check"`, the `scam_check` slots).
- Spec: the scam guard row in "The research keeps the core and changes three things".

Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Modify (fill the CH-02 stub): `flows/scam/ShareReceiverActivity.kt`
- Create in `flows/scam/`: `ScamCheckFlow.kt`, `ScamShareHandler.kt`
- Modify: `flows/scam/ScamModule.kt`
- Test in `flows/scam/`: `ScamCheckFlowTest.kt`, `ScamShareHandlerTest.kt`

**Interfaces**
- Consumes (CH-02): `BackendClient`, `SpeechOutput`, `ConfirmationUi`, `EventLog`, `EventFactory`, `Phrases`, `SettingsStore`, `Clock`, `ScamSlots`, `TaskExecutor`.
- Produces:
  - `class ScamCheckFlow(log: EventLog, events: EventFactory, phrases: Phrases, confirm: ConfirmationUi, dialer: (String) -> Unit) : TaskExecutor`. It runs after `say` has been spoken, and works from `ScamSlots`:
    - `likely_scam`: log `scam_flagged` with risk high and payload `{verdict, reasons}`. Then ask OFFER_1930. Only YES calls `dialer("tel:1930")`, which opens the dialer (ACTION_DIAL) for the parent to press call.
    - `suspicious`: log with risk low, and make no offer.
    - `looks_safe`: log with risk none.
    - It returns `Done("", "Scam check: <verdict>")`. The blank `sayParent` is not spoken again (CH-15).
  - `class ScamShareHandler(backend: BackendClient, speech: SpeechOutput, decideLanguage: (Heard, Lang?, Lang) -> Lang, settings: SettingsStore, flow: ScamCheckFlow, clock: Clock, ids: IdSource) { suspend fun handle(sharedText: String) }`. It:
    1. Decides the language from the text, with no STT.
    2. Calls `understand` with `mode = "scam_check"` and `transcript = sharedText` (cut to 2,000 characters).
    3. Speaks `say`, then runs the flow with a `TaskContext` built from the response.
    4. On a network failure, speaks NETWORK_PROBLEM followed by SCAM_FALLBACK_ADVICE ("do not share OTP, do not click links, call 1930 if money was taken").
  - `ShareReceiverActivity` accepts `ACTION_SEND` with `text/plain`. It shows "checking..." in large text, calls `ScamShareHandler.handle` through the graph, and closes when done.

**Steps**
- [ ] 1. Write the failing `ScamCheckFlowTest`:
```kotlin
@Test fun likelyScamLogsHighAndOffers1930() = runTest {
  confirm.answers += YesNo.YES
  flow.run(scamTask(verdict = "likely_scam")); assertEquals(Risk.HIGH, log.events.single().risk); assertEquals(listOf("tel:1930"), dialed)
}
@Test fun dialOnlyAfterYes() = runTest { confirm.answers += YesNo.NO; flow.run(scamTask("likely_scam")); assertTrue(dialed.isEmpty()) }
@Test fun suspiciousLogsLowWithoutOffer() = runTest { flow.run(scamTask("suspicious")); assertEquals(Risk.LOW, log.events.single().risk); assertTrue(confirm.prompts.isEmpty()) }
@Test fun looksSafeLogsNone() = runTest { flow.run(scamTask("looks_safe")); assertEquals(Risk.NONE, log.events.single().risk) }
```
- [ ] 2. Write the failing `ScamShareHandlerTest`:
  - `usesScamMode`: the understand request has `context.mode == "scam_check"` and the shared text as transcript.
  - `speaksSayThenRunsFlow`.
  - `networkFailureSpeaksFallbackAdvice`: NETWORK_PROBLEM, then SCAM_FALLBACK_ADVICE.
  - `longTextIsCut`: a 5,000-character text becomes a 2,000-character transcript.
- [ ] 3. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.flows.scam.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [ ] 4. Implement `ShareReceiverActivity` and fill in `ScamModule`: `executor` (for the SCAM_CHECK intent) and `shareHandler`.
- [ ] 5. Ask the human to approve the commit `feat(flows): scam check from shared text`.

**Done when**
- The scam tests pass.
- Sharing a text from the phone's Messages app opens Co-helper. Full end to end is CH-55.

## Log
