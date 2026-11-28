// POST /family-token (CH-35): a joined family phone sends its new Firebase token. The handler runs
// against MemoryRepo; nothing here touches the network.
import { assertEquals } from "@std/assert";
import type { Deps } from "../_shared/deps.ts";
import { envFrom } from "../_shared/env.ts";
import { contractErrors } from "../_shared/http.ts";
import { sha256Hex } from "../_shared/ids.ts";
import { MemoryRepo } from "../_shared/repo_memory.ts";
import { handle } from "./handler.ts";

const MEMBER_TOKEN = "member-token-for-tests";

/** A dependency family-token must never use: touching it throws. */
function unused<T>(name: string): T {
  return new Proxy({}, {
    get(_target, prop) {
      throw new Error(`family-token must not use deps.${name}.${String(prop)}`);
    },
  }) as T;
}

function testDeps(repo: MemoryRepo): Deps {
  return {
    repo,
    llm: unused<Deps["llm"]>("llm"),
    stt: unused<Deps["stt"]>("stt"),
    tts: unused<Deps["tts"]>("tts"),
    alerter: unused<Deps["alerter"]>("alerter"),
    now: () => new Date("2026-11-28T04:30:00.000Z"),
    fetchFn: () => Promise.reject(new Error("family-token must not touch the network")),
    env: envFrom({}),
  };
}

function post(body: unknown, memberToken: string | null): Request {
  const headers = new Headers({ "content-type": "application/json" });
  if (memberToken !== null) headers.set("x-member-token", memberToken);
  return new Request("http://localhost/functions/v1/family-token", {
    method: "POST",
    headers,
    body: typeof body === "string" ? body : JSON.stringify(body),
  });
}

/**
 * Asha's family with two joined members: Rohan, whose member token is MEMBER_TOKEN and whose FCM
 * token is f1, and Meera (m1). `tokenCall` POSTs to the handler.
 */
async function setup() {
  const repo = new MemoryRepo();
  const { id: fam } = await repo.createFamily({
    parent_name: "Asha",
    home_language: "hi",
    pair_code: "ABC234",
    view_key: "view-key-for-tests",
  });
  for (const [display_name, token, fcm_token] of [["Rohan", MEMBER_TOKEN, "f1"], ["Meera", "another-member-token", "m1"]]) {
    await repo.createMember({ family_id: fam, display_name, member_token_hash: await sha256Hex(token), fcm_token });
  }
  const deps = testDeps(repo);
  /** POSTs body with `memberToken` as x-member-token (no header when null). */
  const tokenCall = (body: unknown, memberToken: string | null = MEMBER_TOKEN) => handle(post(body, memberToken), deps);
  const fcmTokens = async () => (await repo.membersOf(fam)).map((m) => m.fcm_token);
  return { repo, tokenCall, fcmTokens };
}

async function assertError(res: Response, status: number, code: string): Promise<void> {
  assertEquals(res.status, status);
  const body = await res.json();
  assertEquals(body.error.code, code);
  assertEquals(contractErrors("error", "response", body), []);
}

// The card's tests (CH-35 step 1).

Deno.test("token update needs a member token", async () => {
  const { tokenCall, fcmTokens } = await setup();
  await assertError(await tokenCall({ fcm_token: "f2" }, null), 401, "unauthorized");
  await assertError(await tokenCall({ fcm_token: "f2" }, "   "), 401, "unauthorized");
  assertEquals(await fcmTokens(), ["f1", "m1"]);
});

Deno.test("token update stores the new token", async () => {
  const { tokenCall, fcmTokens } = await setup();
  const res = await tokenCall({ fcm_token: "f2" });
  assertEquals(res.status, 200);
  assertEquals(await res.json(), { ok: true });
  assertEquals(await fcmTokens(), ["f2", "m1"]);
});

// Further.

Deno.test("token update with an unknown member token is 401", async () => {
  const { tokenCall, fcmTokens } = await setup();
  await assertError(await tokenCall({ fcm_token: "f2" }, "not-a-member-token"), 401, "unauthorized");
  assertEquals(await fcmTokens(), ["f1", "m1"]);
});

Deno.test("the token update response matches the contract", async () => {
  const { tokenCall } = await setup();
  assertEquals(contractErrors("family-token", "response", await (await tokenCall({ fcm_token: "f2" })).json()), []);
});

Deno.test("token update rejects a body that breaks the contract", async () => {
  const { tokenCall, fcmTokens } = await setup();
  for (const body of ["{not json", {}, { fcm_token: "" }, { fcm_token: null }, { fcm_token: "f2", extra: 1 }]) {
    await assertError(await tokenCall(body), 400, "bad_request");
  }
  assertEquals(await fcmTokens(), ["f1", "m1"]);
});

Deno.test("the member token is checked before the body", async () => {
  const { tokenCall } = await setup();
  await assertError(await tokenCall("{not json", null), 401, "unauthorized");
});
