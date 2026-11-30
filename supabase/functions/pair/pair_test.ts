// /pair (CH-34): during setup the parent's phone creates its family and its own device, and gets
// back the device token, the pair code with its join link, and the dashboard link.
import { assert, assertEquals, assertMatch, assertStringIncludes } from "@std/assert";
import type { PairResponse } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { envFrom } from "../_shared/env.ts";
import { contractErrors } from "../_shared/http.ts";
import { sha256Hex } from "../_shared/ids.ts";
import type { Family, Repo } from "../_shared/repo.ts";
import { MemoryRepo } from "../_shared/repo_memory.ts";
import { handle } from "./handler.ts";

const FIXTURES = new URL("../../../contracts/fixtures/", import.meta.url);
const APP_KEY = "app-key-for-tests";
const DASHBOARD = "https://dashboard.example.com";

// deno-lint-ignore no-explicit-any
function fixture(name: string): any {
  return JSON.parse(Deno.readTextFileSync(new URL(`${name}.json`, FIXTURES)));
}

/** Deps for /pair: the repo and the env. Touching anything else fails the test. */
function testDeps(repo: Repo, vars: Record<string, string> = { APP_KEY, DASHBOARD_BASE_URL: DASHBOARD }): Deps {
  return {
    repo,
    llm: unused("llm"),
    stt: unused("stt"),
    tts: unused("tts"),
    alerter: unused("alerter"),
    now: () => new Date("2026-11-28T04:30:00.000Z"),
    fetchFn: () => Promise.reject(new Error("pair must not use deps.fetchFn")),
    env: envFrom(vars),
  };
}

/** A dependency the endpoint must not use: reading any property of it throws. */
function unused<T extends object>(name: string): T {
  return new Proxy({} as T, {
    get: (_target, prop) => {
      throw new Error(`pair must not use deps.${name}.${String(prop)}`);
    },
  });
}

/** A /pair POST, with x-app-key set to `appKey` (none when null). */
function pairRequest(body: unknown, appKey: string | null = APP_KEY): Request {
  const headers = new Headers({ "content-type": "application/json" });
  if (appKey !== null) headers.set("x-app-key", appKey);
  return new Request("http://localhost/functions/v1/pair", { method: "POST", headers, body: JSON.stringify(body) });
}

/** Pairs through the handler and returns the PairResponse; any status but 200 fails the test. */
async function pairCall(repo: Repo, body: unknown, deps: Deps = testDeps(repo)): Promise<PairResponse> {
  const res = await handle(pairRequest(body), deps);
  assertEquals(res.status, 200, await res.clone().text());
  return await res.json();
}

async function assertError(res: Response, status: number, code: string): Promise<string> {
  const body = await res.json();
  assertEquals([res.status, body.error.code], [status, code], body.error.message);
  return body.error.message;
}

/** Runs fn with console.error silenced: errorResponse logs the errors it hides behind a 500. */
async function quietly<T>(fn: () => Promise<T>): Promise<T> {
  const original = console.error;
  console.error = () => {};
  try {
    return await fn();
  } finally {
    console.error = original;
  }
}

/** A MemoryRepo where the first `taken` pair codes looked up already belong to another family. */
class TakenCodesRepo extends MemoryRepo {
  readonly lookedUp: string[] = [];

  constructor(private readonly taken: number) {
    super();
  }

  override familyByPairCode(code: string): Promise<Family | null> {
    this.lookedUp.push(code);
    if (this.lookedUp.length > this.taken) return super.familyByPairCode(code);
    return Promise.resolve({
      id: "another-family",
      parent_name: "Another parent",
      home_language: "en",
      pair_code: code,
      view_key: `another-view-key-${code}`,
      spending_cap_inr: 1500,
    });
  }
}

// The card's tests (CH-34 step 1).

Deno.test("pair creates a family and a device", async () => {
  const repo = new MemoryRepo();
  const r = await pairCall(repo, fixture("pair.request.default"));
  assertEquals((await repo.deviceByTokenHash(await sha256Hex(r.device_token)))?.family_id, r.family_id);
  assertMatch(r.pair_code, /^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}$/);
  assertEquals(r.join_link, `cohelper://join?code=${r.pair_code}`);
});

Deno.test("pair requires the app key", async () => {
  const repo = new MemoryRepo();
  for (const appKey of [null, "wrong-app-key"]) {
    await assertError(await handle(pairRequest(fixture("pair.request.default"), appKey), testDeps(repo)), 401, "unauthorized");
  }
  assertEquals(repo.families.length, 0);
});

// Further.

Deno.test("pair stores the family and the device, and only the token's hash", async () => {
  const repo = new MemoryRepo();
  const r = await pairCall(repo, fixture("pair.request.default"));
  assertEquals(contractErrors("pair", "response", r), []);
  const family = await repo.familyById(r.family_id);
  assertEquals([family?.parent_name, family?.home_language, family?.pair_code], ["Asha", "hi", r.pair_code]);
  assertEquals(repo.devices.map((d) => [d.id, d.family_id, d.name]), [[r.device_id, r.family_id, "Pixel 7"]]);
  assertMatch(r.device_token, /^[A-Za-z0-9_-]{43}$/); // newToken(32)
  assert(!JSON.stringify(repo.devices).includes(r.device_token), "the raw device token must not be stored");
});

Deno.test("the dashboard url opens the family's log with its view key", async () => {
  for (const base of [DASHBOARD, `${DASHBOARD}/`]) {
    const repo = new MemoryRepo();
    const r = await pairCall(repo, fixture("pair.request.default"), testDeps(repo, { APP_KEY, DASHBOARD_BASE_URL: base }));
    const viewKey = r.dashboard_url.slice(`${DASHBOARD}/?key=`.length);
    assertEquals(r.dashboard_url, `${DASHBOARD}/?key=${viewKey}`);
    assertMatch(viewKey, /^[A-Za-z0-9_-]{22}$/); // newToken(16)
    assertEquals((await repo.familyByViewKey(viewKey))?.id, r.family_id);
  }
});

Deno.test("pair draws a new code while the code is taken", async () => {
  const repo = new TakenCodesRepo(2);
  const r = await pairCall(repo, fixture("pair.request.default"));
  assertEquals(repo.lookedUp.length, 3);
  assertEquals(r.pair_code, repo.lookedUp[2]);
  assertEquals(repo.families.map((f) => f.pair_code), [r.pair_code]);
});

Deno.test("pair gives up with 500 when every code it draws is taken", async () => {
  const repo = new TakenCodesRepo(Infinity);
  await assertError(await quietly(() => handle(pairRequest(fixture("pair.request.default")), testDeps(repo))), 500, "internal");
  assert(repo.lookedUp.length > 1, "it should draw more than one code");
  assertEquals(repo.families.length, 0);
});

Deno.test("pair rejects a body that breaks the contract", async () => {
  const repo = new MemoryRepo();
  const good = fixture("pair.request.default");
  for (const body of [{ ...good, home_language: "xx" }, { parent_name: "Asha", home_language: "hi" }, { ...good, parent_name: "" }]) {
    await assertError(await handle(pairRequest(body), testDeps(repo)), 400, "bad_request");
  }
  assertEquals(repo.families.length, 0);
});

Deno.test("pair fails closed when DASHBOARD_BASE_URL is not set", async () => {
  const repo = new MemoryRepo();
  const message = await assertError(
    await handle(pairRequest(fixture("pair.request.default")), testDeps(repo, { APP_KEY })),
    500,
    "internal",
  );
  assertStringIncludes(message, "DASHBOARD_BASE_URL");
  assertEquals(repo.families.length, 0);
});
