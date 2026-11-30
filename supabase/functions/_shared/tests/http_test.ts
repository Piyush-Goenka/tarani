// The HTTP harness every endpoint shares: readJson's contract validation, the JSON and error
// responses, and the production deps.
import { assert, assertEquals, assertRejects, assertStrictEquals, assertStringIncludes } from "@std/assert";
import { depsFromEnv } from "../deps.ts";
import { CONTRACT_SCHEMAS, contractErrors, errorResponse, HttpError, json, ProviderError, readJson } from "../http.ts";

const FIXTURES = new URL("../../../../contracts/fixtures/", import.meta.url);
const SYNCED = new URL("../contracts/", import.meta.url);

// deno-lint-ignore no-explicit-any
function fixture(name: string): any {
  return JSON.parse(Deno.readTextFileSync(new URL(`${name}.json`, FIXTURES)));
}

function post(body: unknown): Request {
  return new Request("http://localhost/functions/v1/stt", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: typeof body === "string" ? body : JSON.stringify(body),
  });
}

/** Runs fn with console.error silenced: errorResponse logs the errors it hides. */
async function quietly<T>(fn: () => T | Promise<T>): Promise<T> {
  const original = console.error;
  console.error = () => {};
  try {
    return await fn();
  } finally {
    console.error = original;
  }
}

// The card's tests (CH-03 step 4).

Deno.test("readJson rejects a body that breaks the schema", async () => {
  const err = await assertRejects(() => readJson(post({ mime: "audio/wav" }), "stt", "request"), HttpError);
  assertEquals([err.status, err.code], [400, "bad_request"]);
});

Deno.test("readJson accepts the golden fixture", async () =>
  assertEquals((await readJson(post(fixture("stt.request.hindi")), "stt", "request")).mime, "audio/wav"));

// readJson, further.

Deno.test("readJson rejects a body that is not JSON", async () => {
  const err = await assertRejects(() => readJson(post("{not json"), "stt", "request"), HttpError);
  assertEquals([err.status, err.code], [400, "bad_request"]);
});

Deno.test("readJson names each problem in the error message", async () => {
  const body = { ...fixture("stt.request.hindi"), hint_language: "xx", extra: 1 };
  const err = await assertRejects(() => readJson(post(body), "stt", "request"), HttpError);
  assertStringIncludes(err.message, "/hint_language");
  assertStringIncludes(err.message, '"extra"');
});

Deno.test("readJson takes an explicit type argument too", async () => {
  const req = await readJson<{ audio_b64: string }>(post(fixture("stt.request.hindi")), "stt", "request");
  assert(req.audio_b64.length > 0);
});

Deno.test("an unknown schema is a server bug: 500, not 400", async () => {
  const err = await assertRejects(() => readJson(post({}), "no-such-schema", "request"));
  assert(!(err instanceof HttpError));
  assertEquals((await quietly(() => errorResponse(err))).status, 500);
});

Deno.test("contractErrors returns [] for valid data and the errors otherwise", () => {
  assertEquals(contractErrors("stt", "response", fixture("stt.response.hindi")), []);
  const errors = contractErrors("tts", "request", { text: "namaste", language: "hi", speed: 2 });
  assertEquals(errors.length, 1);
  assertStringIncludes(errors[0], "/speed");
});

Deno.test("readJson knows exactly the synced schemas", () => {
  const synced = [...Deno.readDirSync(SYNCED)]
    .filter((e) => e.isFile && e.name.endsWith(".schema.json"))
    .map((e) => e.name.slice(0, -".schema.json".length))
    .sort();
  assertEquals(Object.keys(CONTRACT_SCHEMAS).sort(), synced);
});

Deno.test("every $defs entry of every synced schema compiles in strict mode", () => {
  for (const [name, schema] of Object.entries(CONTRACT_SCHEMAS)) {
    const defs = (schema as { $defs?: Record<string, unknown> }).$defs ?? {};
    for (const def of Object.keys(defs)) contractErrors(name, def, null);
  }
});

// json and errorResponse.

Deno.test("json sets the status, a JSON content type and extra headers", async () => {
  const res = json(201, { ok: true }, { "cache-control": "no-store" });
  assertEquals(res.status, 201);
  assertEquals(res.headers.get("content-type"), "application/json; charset=utf-8");
  assertEquals(res.headers.get("cache-control"), "no-store");
  assertEquals(await res.json(), { ok: true });
});

Deno.test("errorResponse keeps an HttpError's status, code and message", async () => {
  const res = errorResponse(new HttpError(401, "unauthorized", "missing x-device-token header"));
  assertEquals(res.status, 401);
  assertEquals(await res.json(), { error: { code: "unauthorized", message: "missing x-device-token header" } });
});

Deno.test("errorResponse maps a ProviderError to 502 provider_error", async () => {
  for (const status of [500, 501, 503, 422]) {
    const res = await quietly(() => errorResponse(new ProviderError("unwired", status, "not wired yet")));
    assertEquals(res.status, 502);
    assertEquals((await res.json()).error.code, "provider_error");
  }
});

Deno.test("errorResponse maps a provider's 429 to 429 rate_limited", async () => {
  const res = await quietly(() => errorResponse(new ProviderError("claude", 429, "slow down")));
  assertEquals(res.status, 429);
  assertEquals((await res.json()).error.code, "rate_limited");
});

Deno.test("errorResponse hides any other error behind 500 internal", async () => {
  const res = await quietly(() => errorResponse(new Error("connection string with a password")));
  assertEquals(res.status, 500);
  const body = await res.json();
  assertEquals(body.error.code, "internal");
  assert(!body.error.message.includes("password"));
});

Deno.test("every errorResponse body matches the error contract", async () => {
  const errors = [
    new HttpError(404, "not_found", "unknown key"),
    new ProviderError("elevenlabs", 503, "down"),
    new ProviderError("claude", 429, "slow down"),
    new TypeError("boom"),
    "a thrown string",
  ];
  for (const err of errors) {
    const body = await (await quietly(() => errorResponse(err))).json();
    assertEquals(contractErrors("error", "response", body), [], String(err));
  }
});

// The production deps.

Deno.test("depsFromEnv builds one set of deps per isolate without touching the network", () => {
  const deps = depsFromEnv();
  assertStrictEquals(depsFromEnv(), deps);
  assertStrictEquals(deps.repo, deps.repo);
  assert(deps.now() instanceof Date);
  assertEquals(deps.env("CH03_SURELY_UNSET_VARIABLE"), undefined);
});
