// /log-action (CH-34): appends each event to the family's hash-chained, append-only log, stores an
// event_id once however often the phone retries it, and alerts the family on risk "high".
import { assert, assertEquals, assertStringIncludes } from "@std/assert";
import type { Alerter } from "../_shared/alerter.ts";
import { chainHash, GENESIS_HASH, verifyChain } from "../_shared/contracts/hash.ts";
import type { ActionRow, LogActionResponse, LogEvent } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { envFrom } from "../_shared/env.ts";
import { contractErrors } from "../_shared/http.ts";
import { sha256Hex } from "../_shared/ids.ts";
import type { Family, Repo, StoredAction } from "../_shared/repo.ts";
import { MemoryRepo } from "../_shared/repo_memory.ts";
import { handle } from "./handler.ts";

const FIXTURES = new URL("../../../contracts/fixtures/", import.meta.url);
const NOW = "2026-11-28T04:30:00.000Z";
const TOKEN = "device-token-for-tests";

// deno-lint-ignore no-explicit-any
function fixture(name: string): any {
  return JSON.parse(Deno.readTextFileSync(new URL(`${name}.json`, FIXTURES)));
}

/** Deps for /log-action: the repo, the alerter and a fixed clock. Touching anything else fails the test. */
function testDeps(repo: Repo, alerter: Alerter): Deps {
  return {
    repo,
    llm: unused("llm"),
    stt: unused("stt"),
    tts: unused("tts"),
    alerter,
    now: () => new Date(NOW),
    fetchFn: () => Promise.reject(new Error("log-action must not use deps.fetchFn")),
    env: envFrom({}),
  };
}

/** A dependency the endpoint must not use: reading any property of it throws. */
function unused<T extends object>(name: string): T {
  return new Proxy({} as T, {
    get: (_target, prop) => {
      throw new Error(`log-action must not use deps.${name}.${String(prop)}`);
    },
  });
}

/** The alerter double: records every call, then answers `result` (or rejects with it). */
class RecordingAlerter implements Alerter {
  readonly calls: { family: Family; row: ActionRow }[] = [];

  constructor(public result: boolean | Error = true) {}

  alert(family: Family, row: ActionRow): Promise<boolean> {
    this.calls.push(structuredClone({ family, row }));
    return this.result instanceof Error ? Promise.reject(this.result) : Promise.resolve(this.result);
  }
}

/** A log-action POST from the phone holding `token` (no x-device-token header when null). */
function post(body: unknown, token: string | null = TOKEN): Request {
  const headers = new Headers({ "content-type": "application/json" });
  if (token !== null) headers.set("x-device-token", token);
  return new Request("http://localhost/functions/v1/log-action", { method: "POST", headers, body: JSON.stringify(body) });
}

/**
 * `repo` with one family and its paired phone (whose token is TOKEN), and logCall, which posts an
 * event from that phone and returns the 200 body (any other status fails the test).
 */
async function setup(repo: MemoryRepo = new MemoryRepo(), alerter: Alerter = new RecordingAlerter()) {
  const fam = (await repo.createFamily({
    parent_name: "Asha",
    home_language: "hi",
    pair_code: "ABC234",
    view_key: "view-key-for-tests",
  })).id;
  const device = (await repo.createDevice({ family_id: fam, token_hash: await sha256Hex(TOKEN), name: "Test phone" })).id;
  const deps = testDeps(repo, alerter);
  const logCall = async (body: unknown): Promise<LogActionResponse> => {
    const res = await handle(post(body), deps);
    assertEquals(res.status, 200, await res.clone().text());
    return await res.json();
  };
  return { repo, fam, device, deps, logCall };
}

const eventIds = new Map<string, string>();

/** A LogEvent called `name`. The same name always gets the same event_id, a real UUID. */
function event(name: string, over: Partial<LogEvent> = {}): LogEvent {
  let id = eventIds.get(name);
  if (!id) eventIds.set(name, (id = crypto.randomUUID()));
  return {
    event_id: id,
    task_id: "task-1",
    kind: "task_step",
    risk: "none",
    summary_en: `Step ${name}`,
    summary_parent: null,
    parent_language: "hi",
    payload: { step: name },
    client_ts: "2026-11-28T10:00:00+05:30",
    ...over,
  };
}

/** Feed rows carry no family_id, but every hash covers it, so the checker adds it back (as CH-40 does). */
async function withFamilyId(rows: Promise<ActionRow[]> | ActionRow[], familyId: string) {
  return (await rows).map((row) => ({ ...row, family_id: familyId }));
}

/** Runs fn with console.error captured, and returns its result with the lines it logged. */
async function quietly<T>(fn: () => Promise<T>): Promise<{ result: T; logged: string }> {
  const original = console.error;
  const lines: string[] = [];
  console.error = (...args: unknown[]) => {
    lines.push(args.map(String).join(" "));
  };
  try {
    return { result: await fn(), logged: lines.join("\n") };
  } finally {
    console.error = original;
  }
}

/**
 * A MemoryRepo where another request wins one race: just before the first insertAction, it stores
 * rival(row) itself, so that insert conflicts the way the unique constraints make it on Postgres.
 */
class RaceRepo extends MemoryRepo {
  constructor(private rival: ((row: StoredAction) => Promise<StoredAction>) | null) {
    super();
  }

  override async insertAction(row: StoredAction): Promise<"ok" | "conflict"> {
    const rival = this.rival;
    this.rival = null;
    if (rival) assertEquals(await super.insertAction(await rival(row)), "ok");
    return super.insertAction(row);
  }
}

/** A MemoryRepo whose touchDevice always fails, like a database that drops one write. */
class FailingTouchRepo extends MemoryRepo {
  override touchDevice(): Promise<void> {
    return Promise.reject(new Error("touchDevice: connection reset"));
  }
}

// The card's tests (CH-34 step 1).

Deno.test("first event uses the genesis hash", async () => {
  const { repo, fam, logCall } = await setup();
  const r = await logCall(event("e1"));
  assertEquals(r.seq, 1);
  assertEquals((await repo.listActions(fam, 0, 10))[0].prev_hash, "0".repeat(64));
});

Deno.test("the chain continues", async () => {
  const { repo, fam, logCall } = await setup();
  const a = await logCall(event("e1"));
  const b = await logCall(event("e2"));
  const rows = await repo.listActions(fam, 0, 10);
  assertEquals([b.seq, rows[1].seq], [2, 2]);
  assertEquals(rows[1].prev_hash, a.hash);
  assertEquals(rows[1].prev_hash, rows[0].hash);
});

Deno.test("duplicateEventIdReturnsExistingRow", async () => {
  const { repo, fam, logCall } = await setup();
  const a = await logCall(event("e1"));
  const b = await logCall(event("e1"));
  assertEquals([b.seq, b.hash, b.duplicate], [a.seq, a.hash, true]);
  assertEquals((await repo.listActions(fam, 0, 10)).length, 1);
});

Deno.test("a conflict is retried", async () => {
  const { repo, fam, logCall } = await setup();
  await logCall(event("e1"));
  repo.forceConflicts = 1;
  const r = await logCall(event("e2"));
  assertEquals(repo.forceConflicts, 0, "the forced conflict should have been used up");
  assertEquals([r.seq, r.duplicate], [2, false]);
  assertEquals((await repo.listActions(fam, 0, 10)).map((row) => row.event_id), [event("e1").event_id, event("e2").event_id]);
});

Deno.test("high risk calls the alerter", async () => {
  const alerter = new RecordingAlerter(true);
  const { repo, fam, logCall } = await setup(new MemoryRepo(), alerter);
  const r = await logCall(fixture("log-event.request.reminder-missed"));
  assertEquals(r.alerted, true);
  assertEquals(alerter.calls.length, 1);
  assertEquals(alerter.calls[0].row, (await repo.listActions(fam, 0, 10))[0]);
  assertEquals(alerter.calls[0].family, await repo.familyById(fam));
  // alerted reports what the alerter did: false when no push went out.
  alerter.result = false;
  const quiet = await logCall(event("e2", { kind: "scam_flagged", risk: "high" }));
  assertEquals([quiet.alerted, alerter.calls.length], [false, 2]);
});

Deno.test("low risk does not alert", async () => {
  const alerter = new RecordingAlerter(true);
  const { logCall } = await setup(new MemoryRepo(), alerter);
  const low = await logCall(fixture("log-event.request.task-done"));
  const none = await logCall(event("e1", { risk: "none" }));
  assertEquals([low.alerted, none.alerted, alerter.calls.length], [false, false, 0]);
});

Deno.test("an alerter error does not fail logging", async () => {
  const alerter = new RecordingAlerter(new Error("FCM is down"));
  const { repo, fam, deps } = await setup(new MemoryRepo(), alerter);
  const { result: res, logged } = await quietly(() => handle(post(fixture("log-event.request.reminder-missed")), deps));
  assertEquals(res.status, 200);
  const r: LogActionResponse = await res.json();
  assertEquals([r.seq, r.alerted, r.duplicate], [1, false, false]);
  assertEquals(alerter.calls.length, 1);
  assertEquals((await repo.listActions(fam, 0, 10)).length, 1);
  assertStringIncludes(logged, "FCM is down");
});

Deno.test("stored rows verify with contracts hash.ts", async () => {
  const { repo, fam, logCall } = await setup();
  await logCall(fixture("log-event.request.task-done"));
  await logCall(fixture("log-event.request.reminder-missed"));
  await logCall(event("e3", { task_id: null, payload: { z: [1, "two", { b: null, a: true }], a: "ok" } }));
  assertEquals((await verifyChain(await withFamilyId(repo.listActions(fam, 0, 10), fam))).ok, true);
  // The hashes cover family_id: the same rows do not verify as another family's log.
  assertEquals((await verifyChain(await withFamilyId(repo.listActions(fam, 0, 10), crypto.randomUUID()))).ok, false);
});

// Further.

Deno.test("the stored row is the event plus seq, server_ts and the chain, and the phone is seen", async () => {
  const { repo, fam, device, logCall } = await setup();
  assertEquals(await repo.lastSeen(fam), null);
  const r = await logCall(event("e1"));
  assertEquals(contractErrors("log-event", "response", r), []);
  assertEquals(r, { seq: 1, hash: r.hash, alerted: false, duplicate: false });
  const [row] = await repo.listActions(fam, 0, 10);
  assertEquals(row, { ...event("e1"), seq: 1, server_ts: NOW, prev_hash: GENESIS_HASH, hash: r.hash });
  assertEquals(r.hash, await chainHash(GENESIS_HASH, { ...row, family_id: fam }));
  assertEquals(repo.actions[0].device_id, device);
  assertEquals(await repo.lastSeen(fam), NOW);
});

Deno.test("a retried event is answered from the stored row, even after later events, and never alerts twice", async () => {
  const alerter = new RecordingAlerter(true);
  const { repo, fam, logCall } = await setup(new MemoryRepo(), alerter);
  const missed = fixture("log-event.request.reminder-missed");
  const first = await logCall(missed);
  await logCall(event("e2"));
  const again = await logCall(missed);
  assertEquals(again, { seq: first.seq, hash: first.hash, alerted: false, duplicate: true });
  assertEquals(alerter.calls.length, 1);
  assertEquals((await repo.listActions(fam, 0, 10)).length, 2);
});

Deno.test("when another event takes the seq first, this one moves to the next seq", async () => {
  const repo = new RaceRepo(async (row) => {
    const rival = { ...row, ...event("rival") };
    return { ...rival, hash: await chainHash(rival.prev_hash, rival) };
  });
  const { fam, logCall } = await setup(repo);
  const r = await logCall(event("e1"));
  const rows = await repo.listActions(fam, 0, 10);
  assertEquals(rows.map((row) => [row.seq, row.event_id]), [[1, event("rival").event_id], [2, event("e1").event_id]]);
  assertEquals([r.seq, r.hash, r.duplicate], [2, rows[1].hash, false]);
  assertEquals(rows[1].prev_hash, rows[0].hash);
  assertEquals((await verifyChain(await withFamilyId(rows, fam))).ok, true);
});

Deno.test("a retry that races its first attempt is answered as a duplicate", async () => {
  const repo = new RaceRepo((row) => Promise.resolve(structuredClone(row)));
  const { fam, logCall } = await setup(repo);
  const r = await logCall(event("e1"));
  const rows = await repo.listActions(fam, 0, 10);
  assertEquals(rows.length, 1);
  assertEquals([r.seq, r.hash, r.duplicate], [1, rows[0].hash, true]);
});

Deno.test("the insert is tried three times, then the request fails with 500", async () => {
  const { repo, fam, deps, logCall } = await setup();
  repo.forceConflicts = 3;
  const { result: res } = await quietly(() => handle(post(event("e1")), deps));
  assertEquals([res.status, (await res.json()).error.code], [500, "internal"]);
  assertEquals(repo.forceConflicts, 0, "three inserts should have been tried");
  assertEquals(await repo.listActions(fam, 0, 10), []);
  // Two conflicts are still within the three tries.
  repo.forceConflicts = 2;
  assertEquals((await logCall(event("e1"))).seq, 1);
});

Deno.test("log-action requires a known device token", async () => {
  const { repo, fam, deps } = await setup();
  for (const token of [null, "unknown-device-token"]) {
    const res = await handle(post(event("e1"), token), deps);
    assertEquals([res.status, (await res.json()).error.code], [401, "unauthorized"]);
  }
  assertEquals(await repo.listActions(fam, 0, 10), []);
});

Deno.test("an event that breaks the contract is a 400, such as an event_id that is not a UUID", async () => {
  const { repo, fam, deps } = await setup();
  for (const body of [{ ...event("e1"), event_id: "e1" }, { ...event("e1"), risk: "urgent" }, { ...event("e1"), extra: 1 }]) {
    const res = await handle(post(body), deps);
    assertEquals([res.status, (await res.json()).error.code], [400, "bad_request"]);
  }
  assertEquals(await repo.listActions(fam, 0, 10), []);
});

Deno.test("a failed touchDevice does not fail logging or skip the alert", async () => {
  const alerter = new RecordingAlerter(true);
  const repo = new FailingTouchRepo();
  const { fam, deps } = await setup(repo, alerter);
  const { result: res, logged } = await quietly(() => handle(post(fixture("log-event.request.reminder-missed")), deps));
  assertEquals(res.status, 200);
  assertEquals((await res.json()).alerted, true);
  assertEquals((await repo.listActions(fam, 0, 10)).length, 1);
  assert(logged.includes("connection reset"), "the touchDevice failure should be logged");
});
