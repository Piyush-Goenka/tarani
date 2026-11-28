// POST /family-join (CH-35): a family phone joins with the pair code from the parent's setup
// screen. The handler runs against MemoryRepo; nothing here touches the network.
import { assertEquals, assertMatch, assertNotEquals } from "@std/assert";
import type { FamilyJoinResponse } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { envFrom } from "../_shared/env.ts";
import { contractErrors } from "../_shared/http.ts";
import { sha256Hex } from "../_shared/ids.ts";
import { MemoryRepo } from "../_shared/repo_memory.ts";
import { handle } from "./handler.ts";

const appKey = "app-key-for-tests";

/** A dependency family-join must never use: touching it throws. */
function unused<T>(name: string): T {
  return new Proxy({}, {
    get(_target, prop) {
      throw new Error(`family-join must not use deps.${name}.${String(prop)}`);
    },
  }) as T;
}

function testDeps(repo: MemoryRepo, values: Record<string, string> = {}): Deps {
  return {
    repo,
    llm: unused<Deps["llm"]>("llm"),
    stt: unused<Deps["stt"]>("stt"),
    tts: unused<Deps["tts"]>("tts"),
    alerter: unused<Deps["alerter"]>("alerter"),
    now: () => new Date("2026-11-28T04:30:00.000Z"),
    fetchFn: () => Promise.reject(new Error("family-join must not touch the network")),
    env: envFrom({ APP_KEY: appKey, DASHBOARD_BASE_URL: "https://dash.example.com", ...values }),
  };
}

function post(body: unknown, key: string | null): Request {
  const headers = new Headers({ "content-type": "application/json" });
  if (key !== null) headers.set("x-app-key", key);
  return new Request("http://localhost/functions/v1/family-join", {
    method: "POST",
    headers,
    body: typeof body === "string" ? body : JSON.stringify(body),
  });
}

/** Asha's family (pair code ABC234) in a fresh MemoryRepo, and helpers that call the handler. */
async function setup(values?: Record<string, string>) {
  const repo = new MemoryRepo();
  const { id: fam } = await repo.createFamily({
    parent_name: "Asha",
    home_language: "hi",
    pair_code: "ABC234",
    view_key: "view-key-for-tests",
  });
  const deps = testDeps(repo, values);
  /** POSTs body with `key` as x-app-key (no header when null) and returns the response. */
  const joinRaw = (body: unknown, key: string | null = appKey) => handle(post(body, key), deps);
  /** joinRaw, expecting 200: returns the parsed FamilyJoinResponse. */
  const joinCall = async (body: unknown, key: string | null = appKey): Promise<FamilyJoinResponse> => {
    const res = await joinRaw(body, key);
    assertEquals(res.status, 200, await res.clone().text());
    return await res.json();
  };
  return { repo, fam, joinRaw, joinCall };
}

async function assertError(res: Response, status: number, code: string): Promise<void> {
  assertEquals(res.status, status);
  const body = await res.json();
  assertEquals(body.error.code, code);
  assertEquals(contractErrors("error", "response", body), []);
}

// The card's tests (CH-35 step 1).

Deno.test("join links a member with a valid code", async () => {
  const { repo, fam, joinCall } = await setup();
  const r = await joinCall({ pair_code: "abc-234", display_name: "Rohan", fcm_token: "f1" }, appKey);
  assertEquals((await repo.membersOf(fam)).map((m) => m.fcm_token), ["f1"]);
  assertEquals(r.family.parent_name, "Asha");
});

Deno.test("join with an unknown code is 404", async () => {
  const { repo, joinRaw } = await setup();
  await assertError(await joinRaw({ pair_code: "ZZZ999", display_name: "Rohan", fcm_token: "f1" }), 404, "not_found");
  assertEquals(repo.members, []);
});

Deno.test("join requires the app key", async () => {
  const { repo, joinRaw } = await setup();
  const body = { pair_code: "ABC234", display_name: "Rohan", fcm_token: "f1" };
  await assertError(await joinRaw(body, null), 401, "unauthorized");
  await assertError(await joinRaw(body, "wrong-key"), 401, "unauthorized");
  assertEquals(repo.members, []);
});

// Further.

Deno.test("the join response matches the contract", async () => {
  const { repo, fam, joinCall } = await setup();
  const r = await joinCall({ pair_code: "ABC234", display_name: "Rohan", fcm_token: "f1" });
  assertEquals(contractErrors("family-join", "response", r), []);
  assertEquals(r.member_id, repo.members[0].id);
  assertEquals(r.family, { id: fam, parent_name: "Asha", home_language: "hi" });
  assertEquals(r.dashboard_url, "https://dash.example.com/?key=view-key-for-tests");
});

Deno.test("join stores only a hash of the member token", async () => {
  const { repo, joinCall } = await setup();
  const r = await joinCall({ pair_code: "ABC234", display_name: "Rohan", fcm_token: "f1" });
  assertMatch(r.member_token, /^[A-Za-z0-9_-]{43}$/);
  assertEquals(repo.members[0].member_token_hash, await sha256Hex(r.member_token));
  assertEquals((await repo.memberByTokenHash(await sha256Hex(r.member_token)))?.id, r.member_id);
  assertEquals(JSON.stringify(repo.members).includes(r.member_token), false);
});

Deno.test("join accepts the code in any case, with spaces and dashes", async () => {
  const { repo, fam, joinCall } = await setup();
  for (const pair_code of ["ABC234", "abc234", " abc 234 ", "a-b-c-2-3-4", "AbC-234"]) {
    const r = await joinCall({ pair_code, display_name: "Rohan", fcm_token: null });
    assertEquals(r.family.id, fam, pair_code);
  }
  assertEquals(repo.members.length, 5);
});

Deno.test("join without Firebase stores a null token", async () => {
  const { repo, fam, joinCall } = await setup();
  await joinCall({ pair_code: "ABC234", display_name: "Rohan", fcm_token: null });
  assertEquals(await repo.membersOf(fam), [{ id: repo.members[0].id, display_name: "Rohan", fcm_token: null }]);
});

Deno.test("each join gets its own member and token", async () => {
  const { joinCall } = await setup();
  const body = { pair_code: "ABC234", display_name: "Rohan", fcm_token: "f1" };
  const a = await joinCall(body);
  const b = await joinCall(body);
  assertNotEquals(a.member_id, b.member_id);
  assertNotEquals(a.member_token, b.member_token);
});

Deno.test("join trims the display name and rejects a blank one", async () => {
  const { repo, fam, joinCall, joinRaw } = await setup();
  await joinCall({ pair_code: "ABC234", display_name: "  Rohan\n", fcm_token: null });
  assertEquals((await repo.membersOf(fam)).map((m) => m.display_name), ["Rohan"]);
  await assertError(await joinRaw({ pair_code: "ABC234", display_name: "   ", fcm_token: null }), 400, "bad_request");
  assertEquals(repo.members.length, 1);
});

Deno.test("join rejects a body that breaks the contract", async () => {
  const { repo, joinRaw } = await setup();
  const bodies: unknown[] = [
    "{not json",
    {},
    { pair_code: "ABC23", display_name: "Rohan", fcm_token: null }, // five characters
    { pair_code: "ABCI23", display_name: "Rohan", fcm_token: null }, // I is not in the alphabet
    { pair_code: "ABC234", display_name: "", fcm_token: null },
    { pair_code: "ABC234", display_name: "Rohan" }, // fcm_token must be present, even as null
    { pair_code: "ABC234", display_name: "Rohan", fcm_token: null, extra: 1 },
  ];
  for (const body of bodies) await assertError(await joinRaw(body), 400, "bad_request");
  assertEquals(repo.members, []);
});

Deno.test("the dashboard link is the same when the base ends with a slash", async () => {
  const { joinCall } = await setup({ DASHBOARD_BASE_URL: "https://dash.example.com/" });
  const r = await joinCall({ pair_code: "ABC234", display_name: "Rohan", fcm_token: null });
  assertEquals(r.dashboard_url, "https://dash.example.com/?key=view-key-for-tests");
});
