---
id: CH-12
title: Overlay: mic, banner, highlight, choices, stop
status: done
priority: P0
lane: android-a11y
suggested_owner: teammate-a
owner: agent:claude-ch-12
estimate: M
depends_on: [CH-11]
owns_paths: [android/app/src/main/java/com/cohelper/a11y/overlay/, android/app/src/main/java/com/cohelper/a11y/A11yModule.kt, android/app/src/test/java/com/cohelper/a11y/overlay/]
---

# CH-12: Overlay: mic, banner, highlight, choices, stop

**Goal:** Draw Co-helper on top of any app: a big mic, a stop button, a banner showing the current step, a highlight around the next tap, and large Yes / No / Misheard buttons. Taps on these are reported as `OverlayEvent`s.

**Read first:** plan › Global Constraints (Elder UI), Android ports (`OverlayUi`). Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create: `a11y/overlay/AccessibilityOverlay.kt`, `a11y/overlay/OverlayViews.kt` (plain Android Views, no Compose inside the overlay), `a11y/overlay/OverlayLayout.kt` (pure layout math)
- Modify: `a11y/A11yModule.kt` (expose `overlay: OverlayUi`, add the debug action "Overlay demo")
- Test: `a11y/overlay/OverlayLayoutTest.kt`

**Interfaces**
- Consumes: `ServiceBridge` (CH-11); `OverlayUi`, `OverlayEvent`, `MicState`, `YesNo`, `Phrases` and `PhraseKey` (CH-02).
- Produces:
  - `class AccessibilityOverlay(service: () -> CoHelperAccessibilityService?, phrases: Phrases, main: CoroutineDispatcher = Dispatchers.Main) : OverlayUi`. Every window it creates uses `WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY`.
  - `OverlayLayout`:
```kotlin
object OverlayLayout {
  fun clampRect(bounds: List<Int>, width: Int, height: Int, inset: Int = 6): List<Int>   // [] when the result is empty
  fun choicesHeightPx(count: Int, density: Float, buttonDp: Int = 72, gapDp: Int = 12): Int
}
```
- Layout:
  - **Mic:** a 96 dp circle at the bottom right, with a 24 dp margin. Its label shows TAP_TO_SPEAK, LISTENING or THINKING by state, and its colour changes by state. `HIDDEN` removes it.
  - **Stop:** a 72 dp tall pill above the mic, labelled with STOP_LABEL. It shows whenever the state is not IDLE or HIDDEN.
  - **Banner:** at the top, full width, 24 sp, at most 2 lines, ellipsized at the end. `null` hides it.
  - **Highlight:** a 6 dp high-contrast yellow stroke at the clamped bounds. It never takes touches.
  - **Choices:** a bottom panel with the prompt (24 sp) and one 72 dp button per choice, labelled YES_LABEL, NO_LABEL, MISHEARD_LABEL or STOP_LABEL.
  - **Touches:** only the mic, stop and choice buttons take touches. The banner and highlight use `FLAG_NOT_TOUCHABLE`, and every window uses `FLAG_NOT_FOCUSABLE`, so the app underneath keeps working.
- Events go on a `MutableSharedFlow<OverlayEvent>(extraBufferCapacity = 8)`: mic → `MicPressed`, stop → `StopPressed`, choice → `ChoiceTapped(choice)`.

**Steps**
- [x] 1. Write the failing `OverlayLayoutTest`:
```kotlin
@Test fun clampKeepsRectOnScreen() = assertEquals(listOf(6, 50, 1074, 300), OverlayLayout.clampRect(listOf(-10, 50, 1200, 300), 1080, 2400))
@Test fun degenerateRectIsEmpty() = assertEquals(emptyList<Int>(), OverlayLayout.clampRect(listOf(1200, 50, 1300, 300), 1080, 2400))
@Test fun choicesHeightForThreeButtons() = assertEquals(480, OverlayLayout.choicesHeightPx(3, density = 2f))
```
- [x] 2. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.a11y.overlay.*'`. Expected: FAIL. Implement `OverlayLayout`, then run again. Expected: PASS.
- [x] 3. Implement `AccessibilityOverlay` and `OverlayViews`. All `WindowManager` calls run on the main thread, and every show and hide call is idempotent.
- [x] 4. Add the debug action "Overlay demo". It:
  - Shows the mic as LISTENING in Hindi.
  - Sets the banner to "Uber खुल रहा है".
  - Highlights `[100, 800, 980, 1000]`.
  - Shows the choices YES, NO and MISHEARD for 10 s.
  - Returns the events it received.
- [ ] 5. Device check, run over Uber, with the result recorded in the Log:
  1. The overlay is visible.
  2. Uber still scrolls and taps normally outside the overlay.
  3. Tapping "हाँ" reports `ChoiceTapped(YES)` in the debug result.
  4. The stop button reports `StopPressed`.
- [x] 6. Ask the human to approve the commit `feat(a11y): overlay mic, banner, highlight and choices`.

**Done when**
- `OverlayLayoutTest` passes.
- The device check passes on at least one phone.

## Log
- 2026-11-28 06:38 from CH-11 (merged d0befed): collect ServiceBridge.service to add and remove the overlay windows, using the service as their context. In A11yModule.kt replace only the overlay line (still NoopOverlayUi) and append to debugActions; CH-12 and CH-50 both own that file
- 2026-11-28 06:40 claimed by agent:claude-ch-12
- 2026-11-28 06:40 worktree .worktrees/ch-12-overlay on branch ch-12-overlay (from main 3273bb9); the agent stages, and lead agent:claude-lead commits, merges, then deletes the branch and worktree
- 2026-11-28 12:21 agent done: OverlayLayoutTest 12 (the card's 3), OverlayCoordinatorTest 9 (main-thread drawing, latest state wins, idempotent, windows go on disconnect and return on reconnect, no event replay, a failing window does not stop later drawing), OverlayStateTest 8, OverlayDemoTest 4 (33); full suite 568/568, lint 0 errors on the branch. AccessibilityOverlay takes ServiceBridge.service (a Flow) so it sees connects and disconnects; the mic label is a 24sp pill beside the 96 dp circle; SPEAKING reuses THINKING. The agent staged; the lead committed 32d5613 and merged 9bb68d3. Step 5 (device check over Uber with 'a11y: Overlay demo') moves to CH-50
- 2026-11-28 12:27 status -> done: merged to main as 9bb68d3; lead verified in a worktree pinned at 9bb68d3: full unit suite and assembleDebug, tests 723 passed, 0 failed; branch and worktree deleted. Step 5 (device check over Uber) moves to CH-50
