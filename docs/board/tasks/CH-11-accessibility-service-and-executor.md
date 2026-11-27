---
id: CH-11
title: Accessibility service and action executor
status: todo
priority: P0
lane: android-a11y
suggested_owner: teammate-a
owner: none
estimate: L
depends_on: [CH-10]
owns_paths: [android/app/src/main/java/com/cohelper/a11y/service/, android/app/src/main/java/com/cohelper/a11y/exec/, android/app/src/main/java/com/cohelper/a11y/A11yModule.kt, android/app/src/test/java/com/cohelper/a11y/exec/]
---

# CH-11: Accessibility service and action executor

**Goal:** Bring the accessibility service to life. It reads the real screen into a `ScreenSnapshot` and performs `AgentAction`s, and it refuses to tap when the target has disappeared (Review Focus 2).

**Read first:** plan › Global Constraints, Android ports, Android manifest and shared files. Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Modify (fill the CH-02 stub): `a11y/service/CoHelperAccessibilityService.kt`
- Create in `a11y/service/`: `ServiceBridge.kt`, `A11yScreenReader.kt`
- Create in `a11y/exec/`: `NodeFingerprint.kt`, `NodeMatcher.kt`, `NodeActions.kt`, `AndroidNodeActions.kt`, `AppLauncher.kt`, `A11yActionExecutor.kt`
- Modify: `a11y/A11yModule.kt`
- Test: `a11y/exec/NodeMatcherTest.kt`, `a11y/exec/A11yActionExecutorTest.kt`

**Interfaces**
- Consumes: `NodeView`, `AccessibilityNodeView`, `XmlNodeView`, `ScreenSerializer`, `Fixtures` (CH-10); the ports and `Allowlist` (CH-02).
- Produces:
  - **Service access:**
    - `object ServiceBridge { val service: StateFlow<CoHelperAccessibilityService?>; fun isConnected(): Boolean }`
    - `class A11yScreenReader(service: () -> CoHelperAccessibilityService?, clock: Clock) : ScreenReader`. It returns null when the service is not connected or there is no active window. With `includeScreenshot`, it captures through `takeScreenshot`, saves a JPEG at quality 60 scaled to 720 px wide, and base64-encodes it.
  - **Finding nodes again:**
    - `data class NodeFingerprint(val resId: String, val text: String, val desc: String, val cls: String, val bounds: List<Int>)`, plus `fun ScreenNode.fingerprint(): NodeFingerprint`.
    - `object NodeMatcher { fun find(fp: NodeFingerprint, live: List<NodeView>): NodeView? }`. Matching, in order:
      1. The same non-blank resId, plus the same text or desc and the same class.
      2. Otherwise, the same non-blank text (or desc) and class, with the bounds centre within 48 px.
      3. Otherwise, null. Ties go to the node closest to the original centre.
  - **Device actions:**
```kotlin
interface NodeActions {
  fun liveNodes(): List<NodeView>
  fun click(node: NodeView): Boolean; fun setText(node: NodeView, text: String): Boolean
  fun pressEnter(node: NodeView): Boolean; fun scroll(node: NodeView?, direction: String): Boolean
  fun tapAt(x: Int, y: Int): Boolean; fun back(): Boolean; fun home(): Boolean
}
interface AppLauncher { fun openApp(pkg: String): Boolean; fun openUrl(url: String): Boolean }
```
    `AndroidAppLauncher` also refuses anything `Allowlist` rejects, as defense in depth; the rules engine is the main guard.
  - **The executor:** `class A11yActionExecutor(actions: NodeActions, launcher: AppLauncher, settleMs: Long = 600, sleeper: suspend (Long) -> Unit = { delay(it) }) : ActionExecutor`.
    - `tap`, `type` and `scroll` with a node id: look the node up in the given snapshot, then `NodeMatcher.find` it in `actions.liveNodes()`. If it is not found, return `Failed("stale_node")` without acting.
    - Tapping a node that is not clickable clicks its nearest clickable live ancestor. If there is none, it calls `tapAt` on the bounds centre.
    - `type` with `submit = true` calls `pressEnter` after `setText`.
    - `wait` sleeps for `ms`.
    - `open_app` and `open_url` go through the launcher. A refusal returns `Failed("launcher_refused")`.
    - `ask_user`, `confirm_consequential` and `done` return `Failed("not_an_ui_action")`.
    - After every UI action, it sleeps `settleMs`.
  - **`A11yModule` exposes:** `screenReader: ScreenReader`, `executor: ActionExecutor`, `serviceReady: () -> Boolean`, and the debug actions "Dump screen" and "Tap 'Where to?' (Uber home)".

**Steps**
- [ ] 1. Write the failing `NodeMatcherTest`, building live trees from fixtures with `XmlNodeView`:
```kotlin
@Test fun findsByResIdAndText() = assertEquals("Confirm Uber Go", NodeMatcher.find(fp("Confirm Uber Go"), live("synthetic/uber-ride-select"))?.text)
@Test fun fallsBackToTextAndNearbyBounds() = assertNotNull(NodeMatcher.find(fp("Confirm Uber Go").copy(resId = ""), shifted(live("synthetic/uber-ride-select"), dy = 30)))
@Test fun farAwaySameTextIsNotAMatch() = assertNull(NodeMatcher.find(fp("Confirm Uber Go").copy(resId = ""), shifted(live("synthetic/uber-ride-select"), dy = 300)))
```
- [ ] 2. Write the failing `A11yActionExecutorTest` with a `RecordingNodeActions(live: NodeView)` fake and a `FakeLauncher` that wraps `Allowlist`:
```kotlin
@Test fun staleNodeIsRefusedNotTapped() = runTest {
  val before = Fixtures.snapshot("synthetic/uber-ride-select")
  val actions = RecordingNodeActions(live = XmlNodeView.parse(Fixtures.xml("synthetic/uber-requesting")))
  val exec = A11yActionExecutor(actions, FakeLauncher(), sleeper = {})
  val confirm = before.nodes.first { it.text == "Confirm Uber Go" }
  assertEquals(ActionOutcome.Failed("stale_node"), exec.execute(AgentAction.Tap(confirm.id), before))
  assertTrue(actions.calls.isEmpty())
}
@Test fun tapOnPriceClicksTheRow() = runTest { /* tap the "₹240" node -> actions.calls == ["click:Uber Go row"] */ }
@Test fun typeWithSubmitPressesEnter() = runTest { /* on blinkit-search-results: Type(node, "capsicum", submit = true) -> setText then pressEnter */ }
@Test fun openUrlOutsideAllowlistIsRefused() = runTest {
  assertEquals(ActionOutcome.Failed("launcher_refused"), exec().execute(AgentAction.OpenUrl("https://paytm.com/pay"), anySnapshot)) }
@Test fun nonUiActionsAreRejected() = runTest {
  assertEquals(ActionOutcome.Failed("not_an_ui_action"), exec().execute(AgentAction.Done(true, "ok"), anySnapshot)) }
```
- [ ] 3. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.a11y.exec.*'`. Expected: FAIL.
- [ ] 4. Implement `NodeFingerprint`, `NodeMatcher` and `A11yActionExecutor` against the `NodeActions` and `AppLauncher` interfaces. Run the tests. Expected: PASS.
- [ ] 5. Implement the Android side:
  - **`CoHelperAccessibilityService`:** `onServiceConnected` sets `ServiceBridge`; `onUnbind` and `onDestroy` clear it; `onAccessibilityEvent` does nothing.
  - **`AndroidNodeActions`:**
    - `ACTION_CLICK`; `ACTION_SET_TEXT` with `ARGUMENT_SET_TEXT_CHARSEQUENCE`; `ACTION_IME_ENTER` for submit.
    - `ACTION_SCROLL_FORWARD`, or `ACTION_SCROLL_BACKWARD` for up and left.
    - `dispatchGesture` with a 50 ms stroke for `tapAt`.
    - `performGlobalAction` with `GLOBAL_ACTION_BACK` or `GLOBAL_ACTION_HOME`.
  - **`AndroidAppLauncher`:** `getLaunchIntentForPackage` plus `FLAG_ACTIVITY_NEW_TASK`, and `ACTION_VIEW` for URLs.
  - **`A11yScreenReader`:** `rootInActiveWindow`, then `AccessibilityNodeView`, then `ScreenSerializer`, with the display size from `WindowManager`.
- [ ] 6. Fill in `A11yModule`: the properties and debug actions listed above. "Dump screen" returns the package, the node count and the first 10 texts.
- [ ] 7. Device check:
  1. Install over ADB and enable Co-helper under Accessibility. Record in the Log whether "Allow restricted settings" was needed, and the exact taps on this phone.
  2. Open Uber and run "Dump screen". Expected: Uber texts appear.
  3. Run "Tap 'Where to?'". Expected: the destination search opens.
- [ ] 8. Ask the human to approve the commit `feat(a11y): accessibility service, screen reader, guarded node executor`.

**Done when**
- The executor unit tests pass, including `staleNodeIsRefusedNotTapped`.
- The device check is recorded in the Log.

## Log
- 2026-11-28 04:57 minSdk is now 29 (plan Global Constraints). takeScreenshot is API 30+: below 30, screenshot_b64 stays null. ACTION_IME_ENTER is API 30+: guard it; below 30, tap the keyboard's Search or Enter key found in the input-method window (interactive windows are on), and if there is none return Failed("submit_unsupported") so the flow taps the first suggestion. 'Allow restricted settings' does not exist on Android 10; record MIUI's autostart and battery steps instead
