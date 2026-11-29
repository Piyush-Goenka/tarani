---
id: CH-10
title: Screen serializer
status: done
priority: P0
lane: android-a11y
suggested_owner: teammate-a
owner: agent:claude-ch-10
estimate: M
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/a11y/screen/, android/app/src/test/java/com/cohelper/a11y/screen/, android/app/src/test/java/com/cohelper/testing/]
---

# CH-10: Screen serializer

**Goal:** Turn the accessibility tree, live or from a uiautomator XML dump, into the contract `ScreenSnapshot`. Also give every other Android card a fixture phone to test against.

**Read first:** plan › Contracts v1 › Screen snapshot and agent actions; plan › Android ports. Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create: `a11y/screen/NodeView.kt`, `a11y/screen/XmlNodeView.kt`, `a11y/screen/AccessibilityNodeView.kt`, `a11y/screen/ScreenSerializer.kt`
- Create (test utilities shared with other cards): `testing/Fixtures.kt`, `testing/FixturePhone.kt`
- Test: `a11y/screen/XmlNodeViewTest.kt`, `a11y/screen/ScreenSerializerTest.kt`, `testing/FixturePhoneTest.kt`

**Interfaces**
- Consumes: `ScreenSnapshot`, `ScreenNode`, `AgentAction`, `ScreenReader`, `ActionExecutor`, `ActionOutcome`, and `textBelow` from `core/screen` (all CH-02).
- Produces:
  - `NodeView`:
```kotlin
interface NodeView {
  val text: String?; val desc: String?; val resId: String?; val cls: String?; val packageName: String?
  val bounds: List<Int>; val clickable: Boolean; val editable: Boolean; val scrollable: Boolean
  val checked: Boolean?; val selected: Boolean; val enabled: Boolean
  val password: Boolean; val dataSensitive: Boolean; val visible: Boolean
  val children: List<NodeView>
}
```
  - `object XmlNodeView { fun parse(xml: String): NodeView }`:
    - `checked` is null when `checkable="false"`.
    - `editable` means the class ends with `EditText`.
    - `visible` means the bounds are non-empty.
    - `dataSensitive` is always false.
  - `class AccessibilityNodeView(info: AccessibilityNodeInfo) : NodeView`:
    - `editable = info.isEditable`, `password = info.isPassword`, `visible = info.isVisibleToUser`.
    - `dataSensitive = info.isAccessibilityDataSensitive` on API 34 and later, false before that.
  - `object ScreenSerializer`:
```kotlin
object ScreenSerializer {
  const val MAX_TEXT = 120
  fun serialize(root: NodeView, packageName: String, width: Int, height: Int,
                capturedAt: String, maxNodes: Int = 200): ScreenSnapshot
}
```
    The rules:
    - Walk the tree depth-first, pre-order.
    - Keep a node when it is visible and has non-blank text or desc, or is clickable, editable or scrollable.
    - Ids run 0 to n-1 in walk order. `parent` is the nearest kept ancestor.
    - Text longer than 120 characters becomes the first 117 characters plus `...`.
    - `sensitive = password || dataSensitive`, and a sensitive node's text is always `""`, so a PIN can never leave the phone.
    - Over `maxNodes`: keep the interactive nodes first, in walk order, then text nodes up to the cap, and renumber ids and parents.
  - `object Fixtures`:
```kotlin
object Fixtures {
  fun xml(path: String): String                    // under contracts/fixtures/screens/, e.g. "synthetic/uber-ride-select"
  fun snapshot(path: String): ScreenSnapshot       // XmlNodeView + ScreenSerializer
  fun preferReal(name: String): ScreenSnapshot     // real/<name>.xml if present, else synthetic/<name>.xml
}
```
  - `FixturePhone`:
```kotlin
data class Transition(val from: String, val on: (AgentAction, ScreenSnapshot) -> Boolean, val to: String)
class FixturePhone(screens: Map<String, ScreenSnapshot>, start: String, transitions: List<Transition>)
  : ScreenReader, ActionExecutor {
  val performed: MutableList<AgentAction>
  var current: String
}
fun tapText(regex: String): (AgentAction, ScreenSnapshot) -> Boolean   // tap on a node whose text, desc or textBelow matches
fun openUrlStarting(prefix: String): (AgentAction, ScreenSnapshot) -> Boolean
fun typeInto(regex: String): (AgentAction, ScreenSnapshot) -> Boolean
fun isBack(): (AgentAction, ScreenSnapshot) -> Boolean
```
    Every action is recorded in `performed`. An action with no matching transition returns `ActionOutcome.Failed("no_transition")`, except `wait`, which returns `Ok`.

**Steps**
- [x] 1. Write the failing `XmlNodeViewTest` (the `walk()` test helper flattens the tree):
```kotlin
@Test fun parsesBoundsAndFlags() {
  val confirm = XmlNodeView.parse(Fixtures.xml("synthetic/uber-ride-select")).walk().first { it.text == "Confirm Uber Go" }
  assertTrue(confirm.clickable); assertEquals(4, confirm.bounds.size)
}
@Test fun readsPasswordFlag() = assertTrue(XmlNodeView.parse(Fixtures.xml("synthetic/upi-pin")).walk().any { it.password })
```
- [x] 2. Write the failing `ScreenSerializerTest`:
```kotlin
@Test fun keepsInteractiveAndTextNodes() {
  val s = Fixtures.snapshot("synthetic/uber-ride-select")
  listOf("Uber Go", "Auto", "Cash", "Confirm Uber Go", "₹240").forEach { t -> assertTrue(s.nodes.any { it.text == t }, t) }
  assertTrue(s.nodes.all { it.text.isNotBlank() || it.desc.isNotBlank() || it.clickable || it.editable || it.scrollable })
}
@Test fun parentIsNearestKeptAncestor() {
  val s = Fixtures.snapshot("synthetic/uber-ride-select")
  val price = s.nodes.first { it.text == "₹240" }; val name = s.nodes.first { it.text == "Uber Go" }
  assertEquals(name.parent, price.parent); assertTrue(s.nodes.first { it.id == price.parent }.clickable)
}
@Test fun passwordNodesAreSensitiveAndBlank() {
  val pin = Fixtures.snapshot("synthetic/upi-pin").nodes.first { it.editable }
  assertTrue(pin.sensitive); assertEquals("", pin.text)
}
@Test fun truncatesLongText() {
  val longest = Fixtures.snapshot("synthetic/uber-ride-select").nodes.maxBy { it.text.length }
  assertEquals(120, longest.text.length); assertTrue(longest.text.endsWith("..."))
}
@Test fun capsPreferringInteractive() {
  val s = ScreenSerializer.serialize(XmlNodeView.parse(Fixtures.xml("synthetic/uber-ride-select")), "com.ubercab", 1080, 2400,
    "2026-11-28T10:00:00+05:30", maxNodes = 3)
  assertEquals(3, s.nodes.size); assertTrue(s.nodes.all { it.clickable || it.editable || it.scrollable })
  assertEquals(listOf(0, 1, 2), s.nodes.map { it.id })
}
```
- [x] 3. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.a11y.screen.*'`. Expected: FAIL (unresolved references).
- [x] 4. Implement `NodeView`, `XmlNodeView` (with `javax.xml.parsers.DocumentBuilderFactory`; bounds come from `[l,t][r,b]`), `AccessibilityNodeView`, `ScreenSerializer` and `Fixtures`. The fixture root is `../../contracts/fixtures/screens/` relative to `android/app`. Run the tests again. Expected: PASS.
- [x] 5. Write the failing `FixturePhoneTest`:
```kotlin
@Test fun tapMovesToTheNextScreen() = runTest {
  val phone = FixturePhone(mapOf("select" to Fixtures.snapshot("synthetic/uber-ride-select"),
                                 "req" to Fixtures.snapshot("synthetic/uber-requesting")),
                           start = "select", transitions = listOf(Transition("select", tapText("Confirm Uber Go"), "req")))
  val s = phone.snapshot()!!; val confirm = s.nodes.first { it.text == "Confirm Uber Go" }
  assertEquals(ActionOutcome.Ok, phone.execute(AgentAction.Tap(confirm.id), s))
  assertEquals("req", phone.current); assertTrue(phone.snapshot()!!.nodes.any { it.text == "Finding your ride" })
}
@Test fun unknownTransitionFailsButIsRecorded() = runTest { /* tap "Auto" with no transition -> Failed("no_transition"), performed.size == 1 */ }
```
- [x] 6. Implement `FixturePhone` and run `./gradlew :app:testDebugUnitTest --tests 'com.cohelper.testing.*'`. Expected: PASS.
- [x] 7. Ask the human to approve the commit `feat(a11y): screen serializer and fixture phone`.

**Done when**
- Both test filters pass.
- `Fixtures.preferReal` falls back to synthetic screens when `real/` is empty.

## Log
- 2026-11-28 05:01 note from CH-01: the synthetic dumps are indented, one node per line, while adb's uiautomator dump writes one line, so XmlNodeView must iterate element children only and skip whitespace text nodes. The kept-node table for uber-ride-select (25 nodes, Confirm Uber Go is id 24) is in the CH-01 report; upi-pin's field holds masked text with password=true, so blanking is exercised
- 2026-11-28 05:44 claimed by agent:claude-ch-10
- 2026-11-28 05:44 worktree .worktrees/ch-10-screen-serializer on branch ch-10-screen-serializer (from main efe6107); lead agent:claude-lead merges and then deletes the branch and worktree
- 2026-11-28 06:08 agent done: XmlNodeViewTest 12, ScreenSerializerTest 17, FixturePhoneTest 15, FixturesTest 4 (48 new); the full suite 94/94 and lint clean on the branch; Fixtures.snapshot(synthetic/uber-ride-select) equals the agent-step uber-confirm snapshot node for node (25 nodes, Confirm Uber Go id 24). The agent staged but did not commit (CLAUDE.md rule); the lead committed 6438c42 under the human's direct authorization
- 2026-11-28 06:08 status -> done: merged to main as 3066786; lead re-ran the full unit suite on main after the merge: 94 passed, 0 failed; branch and worktree deleted
