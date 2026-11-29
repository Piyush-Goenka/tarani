---
id: CH-24
title: Event logger and parent log screen
status: done
priority: P0
lane: android-log
suggested_owner: teammate-b
owner: agent:claude-ch-24
estimate: M
depends_on: [CH-02]
owns_paths: [android/app/src/main/java/com/cohelper/log/, android/app/src/test/java/com/cohelper/log/]
---

# CH-24: Event logger and parent log screen

**Goal:** Every step reaches the family log, even on a flaky network. Events queue on the phone, are sent in order, are retried with backoff, survive app restarts and are never duplicated. The parent sees the same log on an "Aaj kya kiya" screen (Review Focus 3).

**Read first:** plan › Global Constraints (Family layer), Contracts v1 › `/log-action`, Android ports (`EventLog`, `EventFactory`). Paths below are relative to `android/app/src/{main,test}/java/com/cohelper/`.

**Files**
- Create in `log/`: `EventQueueStore.kt` (including `FileEventQueueStore`), `QueuedEventLog.kt`, `LocalHistory.kt`
- Modify (fill the CH-02 stub): `log/LogRoute.kt`
- Modify: `log/LogModule.kt`
- Test in `log/`: `QueuedEventLogTest.kt`, `FileEventQueueStoreTest.kt`, `LocalHistoryTest.kt`

**Interfaces**
- Consumes: `BackendClient`, `LogEvent`, `LogActionResponse`, `EventLog`, `Phrases` (CH-02).
- Produces:
```kotlin
interface EventQueueStore { suspend fun load(): List<LogEvent>; suspend fun save(events: List<LogEvent>) }
class FileEventQueueStore(file: File) : EventQueueStore                // JSON lines, written atomically (temp file + rename)
class LocalHistory(capacity: Int = 200) { val events: StateFlow<List<LogEvent>>; fun add(e: LogEvent) }
class QueuedEventLog(scope: CoroutineScope, backend: BackendClient, store: EventQueueStore, history: LocalHistory,
                     backoffMs: List<Long> = listOf(2_000, 4_000, 8_000, 16_000, 32_000, 60_000)) : EventLog {
  suspend fun start()             // loads the persisted queue and starts flushing
  val pending: StateFlow<Int>
}
```
- `append` never blocks and never throws. It adds the event to history and to the queue, persists the queue, and wakes the flusher.
- The flusher sends one event at a time, oldest first, and keeps going until the queue is empty:
  - A success or a duplicate removes the event and persists the queue.
  - A failure waits `backoffMs[min(attempt, last)]`, then retries the same event. Events are never dropped and never reordered.
- `LogRoute` shows today's events, newest first:
  - `summary_parent`, or `summary_en` when that is missing, in 24 sp type.
  - The time as "HH:mm" in IST, and an icon per kind.
  - High-risk rows in red with a text label (never colour alone).
  - The title is TODAY_LOG_LABEL.

**Steps**
- [x] 1. Write the failing `QueuedEventLogTest` (`runTest` with virtual time; `FakeBackendClient` scripts `log` results):
```kotlin
@Test fun flushesInOrder() = runTest { log.append(e1); log.append(e2); advanceUntilIdle(); assertEquals(listOf(e1, e2), backend.loggedEvents) }
@Test fun retriesWithBackoffOnFailure() = runTest {
  backend.logReplies += listOf(failure(), failure(), success(seq = 1))
  log.append(e1); advanceTimeBy(1_999); assertEquals(1, backend.logCalls)
  advanceTimeBy(1); assertEquals(2, backend.logCalls); advanceTimeBy(4_000); assertEquals(3, backend.logCalls); assertEquals(0, log.pending.value) }
@Test fun queueSurvivesRestartAndFlushesInOrder() = runTest {
  val store = MemoryStore(); first(store).apply { backendDown(); append(e1); append(e2) }
  val second = QueuedEventLog(this, upBackend, store, LocalHistory()); second.start(); advanceUntilIdle()
  assertEquals(listOf(e1.event_id, e2.event_id), upBackend.loggedEvents.map { it.event_id }) }
@Test fun duplicateResponseCountsAsDelivered() = runTest { /* the backend replies duplicate = true -> removed from the queue, no retry */ }
@Test fun appendNeverThrowsWhenStoreFails() = runTest { /* the store's save throws -> append returns normally, the event stays in memory */ }
```
- [x] 2. Write the failing `FileEventQueueStoreTest`: a save-then-load round trip keeps order and fields, and a missing file loads as an empty list. Write the failing `LocalHistoryTest`: the capacity limit drops the oldest events first.
- [x] 3. Run `cd android && ./gradlew :app:testDebugUnitTest --tests 'com.cohelper.log.*'`. Expected: FAIL. Implement the classes, then run again. Expected: PASS.
- [x] 4. Implement `LogRoute`, and fill in `LogModule`:
  - `eventLog` (a `QueuedEventLog` over `filesDir/event-queue.jsonl`) and `history`.
  - `start()` from `CoHelperApp.onCreate`, through the module's init block.
  - The debug action "Show queue size".
- [x] 5. Ask the human to approve the commit `feat(log): queued event log and parent log screen`.

**Done when**
- The log tests pass, including `queueSurvivesRestartAndFlushesInOrder`.

## Log
- 2026-11-28 05:05 from CH-01: event_id must be a UUID (UUID.randomUUID()), timestamps must keep seconds (DateTimeFormatter.ISO_OFFSET_DATE_TIME, not OffsetDateTime.toString()), and summary_en must be cut to 200 characters before queueing, or log-action returns a permanent 400
- 2026-11-28 05:42 from CH-02: LogRoute() takes no parameters; EventFactory already cuts summary_en to 200 code points and uses IstClock (ISO_OFFSET_DATE_TIME, +05:30) and UuidIdSource
- 2026-11-28 05:44 claimed by agent:claude-ch-24
- 2026-11-28 05:44 worktree .worktrees/ch-24-event-logger on branch ch-24-event-logger (from main efe6107); lead agent:claude-lead merges and then deletes the branch and worktree
- 2026-11-28 06:10 agent done: 26 log tests (QueuedEventLog 12 incl. queueSurvivesRestartAndFlushesInOrder, FileEventQueueStore 4, LocalHistory 3, LogRows 4, LogText 3); full suite 72/72 and lint 0 issues on the branch. 400 policy: bad_request is permanent, so the event is parked in filesDir/event-parked.jsonl (newest 100), logged, and removed from the queue; everything else retries with backoff 2, 4, 8, 16, 32, then 60 s. A network callback flushes when the phone is back online. The agent staged; the lead committed 6f11ffa and merged e41b3fd
- 2026-11-28 06:11 status -> done: merged to main as e41b3fd; lead re-ran the full unit suite and assembleDebug on main after the merge: 120 passed, 0 failed; branch and worktree deleted. The device check (airplane mode, kill, reconnect, in order with no duplicates) moves to CH-50
