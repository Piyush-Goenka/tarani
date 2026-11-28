// /family-feed (CH-34): the web dashboard (CH-40) and the family app (CH-26) read the family's log
// with its view key, polling every 2 s. The dashboard does it from another origin.
import { assertEquals, assertStringIncludes } from "@std/assert";
import { NoopAlerter } from "../_shared/alerter.ts";
import { verifyChain } from "../_shared/contracts/hash.ts";
import type { FamilyFeedResponse, LogActionResponse, LogEvent, PairResponse } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { envFrom } from "../_shared/env.ts";
import { contractErrors } from "../_shared/http.ts";
import { sha256Hex } from "../_shared/ids.ts";
import type { Repo } from "../_shared/repo.ts";
import { MemoryRepo } from "../_shared/repo_memory.ts";
import { handle as logAction } from "../log-action/handler.ts";
import { handle as pair } from "../pair/handler.ts";
import { handle } from "./handler.ts";

const FIXTURES = new URL("../../../contracts/fixtures/", import.meta.url);
const NOW = "2026-11-28T04:30:00.000Z";
const APP_KEY = "app-key-for-tests";
const DASHBOARD = "https://dashboard.example.com";
const VIEW_KEY = "view-key-for-tests";
const TOKEN = "device-token-for-tests";

// deno-lint-ignore no-explicit-any
function fixture(name: string): any {
  return JSON.parse(Deno.readTextFileSync(new URL(`${name}.json`, FIXTURES)));
}

/** Deps for the family endpoints, with the NoopAlerter production uses until CH-35. */
function testDeps(repo: Repo): Deps {
  return {
    repo,
    llm: unused("llm"),
    stt: unused("stt"),
    tts: unused("tts"),
    alerter: new NoopAlerter(),
    now: () => new Date(NOW),
    fetchFn: () => Promise.reject(new Error("the family endpoints must not use deps.fetchFn")),
    env: envFrom({ APP_KEY, DASHBOARD_BASE_URL: DASHBOARD }),
  };
}

/** A dependency the endpoints must not use: reading any property of it throws. */
function unused<T extends object>(name: string): T {
  return new Proxy({} as T, {
    get: (_target, prop) => {
      throw new Error(`the family endpoints must not use deps.${name}.${String(prop)}`);
    },
  });
}

/** A JSON POST to the function `fn` with `headers`. */
function post(fn: string, body: unknown, headers: Record<string, string>): Request {
  return new Request(`http://localhost/functions/v1/${fn}`, {
    method: "POST",
    headers: { "content-type": "application/json", ...headers },
    body: JSON.stringify(body),
  });
}

/** A family-feed request with `query` (no leading "?"). A plain GET is what the dashboard sends. */
function feedRequest(query: string, init: RequestInit = {}): Request {
  return new Request(`http://localhost/functions/v1/family-feed?${query}`, init);
}

/** Reads the feed and returns the 200 body; any other status fails the test. */
async function feed(deps: Deps, query: string): Promise<FamilyFeedResponse> {
  const res = await handle(feedRequest(query), deps);
  assertEquals(res.status, 200, await res.clone().text());
  return await res.json();
}

/** Event n of a task, with a fresh event_id. */
function step(n: number): LogEvent {
  return {
    event_id: crypto.randomUUID(),
    task_id: "task-1",
    kind: "task_step",
    risk: "none",
    summary_en: `Step ${n}`,
    summary_parent: null,
    parent_language: "hi",
    payload: { step: n },
    client_ts: "2026-11-28T10:00:00+05:30",
  };
}

/** A family (view key VIEW_KEY) and its phone (TOKEN) in a MemoryRepo, with `count` events logged through log-action. */
async function seed(count: number) {
  const repo = new MemoryRepo();
  const fam = (await repo.createFamily({
    parent_name: "Asha",
    home_language: "hi",
    pair_code: "ABC234",
    view_key: VIEW_KEY,
  })).id;
  await repo.createDevice({ family_id: fam, token_hash: await sha256Hex(TOKEN), name: "Test phone" });
  const deps = testDeps(repo);
  for (let n = 1; n <= count; n++) {
    const res = await logAction(post("log-action", step(n), { "x-device-token": TOKEN }), deps);
    assertEquals(res.status, 200, await res.clone().text());
    await res.body?.cancel();
  }
  return { repo, fam, deps };
}

async function assertError(res: Response, status: number, code: string): Promise<void> {
  const body = await res.json();
  assertEquals([res.status, body.error.code], [status, code], body.error.message);
}

/** What every family-feed answer carries, errors and preflights included. */
function assertFeedHeaders(res: Response): void {
  assertEquals(res.headers.get("access-control-allow-origin"), "*");
  assertEquals(res.headers.get("cache-control"), "no-store");
}

// The card's tests (CH-34 step 1).

Deno.test("feed returns events after after_seq", async () => {
  const { deps } = await seed(3);
  assertEquals((await feed(deps, `key=${VIEW_KEY}&after_seq=1`)).events.map((e) => e.seq), [2, 3]);
  assertEquals((await feed(deps, `key=${VIEW_KEY}&after_seq=3`)).events, []);
  // after_seq defaults to 0: the whole log.
  assertEquals((await feed(deps, `key=${VIEW_KEY}`)).events.map((e) => e.seq), [1, 2, 3]);
});

Deno.test("feed with an unknown key is 404", async () => {
  const { deps } = await seed(1);
  const res = await handle(feedRequest("key=not-a-view-key&after_seq=0"), deps);
  // The dashboard can read this status only because the error carries the CORS headers too.
  assertFeedHeaders(res);
  await assertError(res, 404, "not_found");
});

// Further.

Deno.test("the feed holds the family, the events and last_seen, as the contract says", async () => {
  const empty = await seed(0);
  assertEquals(await feed(empty.deps, `key=${VIEW_KEY}&after_seq=0`), {
    family: { id: empty.fam, parent_name: "Asha", home_language: "hi" },
    events: [],
    last_seen: null,
  });
  const { fam, deps } = await seed(2);
  const body = await feed(deps, `key=${VIEW_KEY}&after_seq=0`);
  assertEquals(contractErrors("family-feed", "response", body), []);
  // Only the contract's three family fields: never the view key or the pair code.
  assertEquals(body.family, { id: fam, parent_name: "Asha", home_language: "hi" });
  assertEquals(body.last_seen, NOW);
  assertEquals((await verifyChain(body.events.map((e) => ({ ...e, family_id: body.family.id })))).ok, true);
});

Deno.test("every answer is no-store and open to other origins, and preflights are answered", async () => {
  const { deps } = await seed(0);
  const ok = await handle(feedRequest(`key=${VIEW_KEY}`), deps);
  assertEquals(ok.status, 200);
  assertFeedHeaders(ok);
  await ok.body?.cancel();
  const preflight = await handle(
    feedRequest(`key=${VIEW_KEY}`, {
      method: "OPTIONS",
      headers: { origin: DASHBOARD, "access-control-request-method": "GET" },
    }),
    deps,
  );
  assertEquals(preflight.status, 204);
  assertFeedHeaders(preflight);
  assertStringIncludes(preflight.headers.get("access-control-allow-methods") ?? "", "GET");
});

Deno.test("a missing key or an after_seq that is not a whole number is a 400", async () => {
  const { deps } = await seed(1);
  const badSeqs = ["-1", "1.5", "abc", "2147483648"].map((seq) => `key=${VIEW_KEY}&after_seq=${seq}`);
  for (const query of ["after_seq=0", "key=&after_seq=0", ...badSeqs]) {
    const res = await handle(feedRequest(query), deps);
    assertFeedHeaders(res);
    await assertError(res, 400, "bad_request");
  }
});

Deno.test("a feed page holds at most 200 events, and the next page continues the chain", async () => {
  const { fam, deps } = await seed(201);
  const first = await feed(deps, `key=${VIEW_KEY}&after_seq=0`);
  assertEquals(first.events.length, 200);
  assertEquals(first.events[199].seq, 200);
  const rest = await feed(deps, `key=${VIEW_KEY}&after_seq=200`);
  assertEquals(rest.events.map((e) => e.seq), [201]);
  const rows = [...first.events, ...rest.events].map((e) => ({ ...e, family_id: fam }));
  assertEquals((await verifyChain(rows)).ok, true);
});

Deno.test("only GET reads the feed", async () => {
  const { deps } = await seed(1);
  const res = await handle(feedRequest(`key=${VIEW_KEY}`, { method: "POST", body: "{}" }), deps);
  assertFeedHeaders(res);
  await assertError(res, 405, "bad_request");
});

Deno.test("pair, log two events, read them chained from the feed, then retry one", async () => {
  // The card's deploy smoke test (step 3), rehearsed in memory through all three handlers.
  const repo = new MemoryRepo();
  const deps = testDeps(repo);
  const pairRes = await pair(post("pair", fixture("pair.request.default"), { "x-app-key": APP_KEY }), deps);
  assertEquals(pairRes.status, 200, await pairRes.clone().text());
  const paired: PairResponse = await pairRes.json();
  const viewKey = new URL(paired.dashboard_url).searchParams.get("key") ?? "";
  const send = async (event: LogEvent): Promise<LogActionResponse> => {
    const res = await logAction(post("log-action", event, { "x-device-token": paired.device_token }), deps);
    assertEquals(res.status, 200, await res.clone().text());
    return await res.json();
  };
  const ride = fixture("log-event.request.task-done");
  const a = await send(ride);
  const b = await send(fixture("log-event.request.reminder-missed"));
  const body = await feed(deps, `key=${encodeURIComponent(viewKey)}&after_seq=0`);
  assertEquals(body.family, { id: paired.family_id, parent_name: "Asha", home_language: "hi" });
  assertEquals(body.events.map((e) => [e.seq, e.hash]), [[1, a.hash], [2, b.hash]]);
  assertEquals(body.events[1].prev_hash, a.hash);
  assertEquals((await verifyChain(body.events.map((e) => ({ ...e, family_id: body.family.id })))).ok, true);
  assertEquals(await send(ride), { seq: 1, hash: a.hash, alerted: false, duplicate: true });
  assertEquals((await feed(deps, `key=${encodeURIComponent(viewKey)}&after_seq=0`)).events.length, 2);
});
