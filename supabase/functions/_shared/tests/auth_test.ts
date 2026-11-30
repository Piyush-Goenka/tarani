// Request authentication (x-device-token, x-app-key), the env reader it depends on, and the
// token, hash and pair-code helpers.
import { assertEquals, assertMatch, assertNotEquals, assertRejects, assertThrows } from "@std/assert";
import { requireAppKey, requireDevice } from "../auth.ts";
import { PAIR_CODE_ALPHABET } from "../contracts/types.ts";
import { env, envFrom } from "../env.ts";
import { HttpError } from "../http.ts";
import { newPairCode, newToken, sha256Hex } from "../ids.ts";
import { MemoryRepo } from "../repo_memory.ts";

function withHeader(name: string, value: string): Request {
  return new Request("http://localhost/functions/v1/stt", { method: "POST", headers: { [name]: value } });
}

function bare(): Request {
  return new Request("http://localhost/functions/v1/stt", { method: "POST" });
}

/** A MemoryRepo holding one family and one device whose token is `token`. */
async function repoWithDevice(token: string) {
  const repo = new MemoryRepo();
  const family = await repo.createFamily({
    parent_name: "Asha",
    home_language: "hi",
    pair_code: "ABC234",
    view_key: "view-key-for-tests",
  });
  const device = await repo.createDevice({
    family_id: family.id,
    token_hash: await sha256Hex(token),
    name: "Test phone",
  });
  return Object.assign(repo, { familyIdForTest: family.id, deviceIdForTest: device.id });
}

async function assertUnauthorized(p: Promise<unknown>): Promise<void> {
  const err = await assertRejects(() => p, HttpError);
  assertEquals([err.status, err.code], [401, "unauthorized"]);
}

// The card's tests (CH-03 step 4).

Deno.test("requireDevice accepts a known token", async () => {
  const repo = await repoWithDevice("tok123");
  assertEquals((await requireDevice(withHeader("x-device-token", "tok123"), repo)).familyId, repo.familyIdForTest);
});

Deno.test("requireDevice rejects a missing token with 401", async () => {
  const repo = await repoWithDevice("tok123");
  await assertUnauthorized(requireDevice(bare(), repo));
  await assertUnauthorized(requireDevice(withHeader("x-device-token", "  "), repo));
});

Deno.test("requireDevice rejects a wrong token with 401", async () => {
  const repo = await repoWithDevice("tok123");
  await assertUnauthorized(requireDevice(withHeader("x-device-token", "tok124"), repo));
});

// Further.

Deno.test("requireDevice returns the device id as well", async () => {
  const repo = await repoWithDevice("tok123");
  assertEquals(await requireDevice(withHeader("x-device-token", "tok123"), repo), {
    deviceId: repo.deviceIdForTest,
    familyId: repo.familyIdForTest,
  });
});

Deno.test("requireAppKey accepts the configured key", () => {
  requireAppKey(withHeader("x-app-key", "app-key-for-tests"), envFrom({ APP_KEY: "app-key-for-tests" }));
});

Deno.test("requireAppKey rejects a missing or wrong key with 401", () => {
  const appEnv = envFrom({ APP_KEY: "app-key-for-tests" });
  for (const req of [bare(), withHeader("x-app-key", "wrong"), withHeader("x-app-key", "app-key-for-tests2")]) {
    const err = assertThrows(() => requireAppKey(req, appEnv), HttpError);
    assertEquals([err.status, err.code], [401, "unauthorized"]);
  }
});

Deno.test("requireAppKey fails closed when APP_KEY is not set", () => {
  for (const appEnv of [envFrom({}), envFrom({ APP_KEY: "" })]) {
    const err = assertThrows(() => requireAppKey(withHeader("x-app-key", ""), appEnv), HttpError);
    assertEquals([err.status, err.code], [500, "internal"]);
  }
});

Deno.test("env treats an empty value as unset and trims the rest", () => {
  Deno.env.set("CH03_TEST_BLANK", "   ");
  Deno.env.set("CH03_TEST_PADDED", " value\n");
  try {
    assertEquals(env("CH03_TEST_BLANK"), undefined);
    assertEquals(env("CH03_TEST_PADDED"), "value");
    assertEquals(env("CH03_TEST_NEVER_SET"), undefined);
  } finally {
    Deno.env.delete("CH03_TEST_BLANK");
    Deno.env.delete("CH03_TEST_PADDED");
  }
});

Deno.test("sha256Hex matches the standard test vector", async () =>
  assertEquals(await sha256Hex("abc"), "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));

Deno.test("newToken is unpadded base64url of 32 random bytes by default", () => {
  const token = newToken();
  assertMatch(token, /^[A-Za-z0-9_-]{43}$/);
  assertNotEquals(newToken(), token);
  assertMatch(newToken(16), /^[A-Za-z0-9_-]{22}$/);
});

Deno.test("newPairCode draws six characters from the pair-code alphabet", () => {
  assertEquals(PAIR_CODE_ALPHABET, "ABCDEFGHJKMNPQRSTUVWXYZ23456789");
  const seen = new Set<string>();
  for (let i = 0; i < 2000; i++) {
    const code = newPairCode();
    assertMatch(code, /^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}$/);
    for (const c of code) seen.add(c);
  }
  assertEquals(seen.size, PAIR_CODE_ALPHABET.length);
});
