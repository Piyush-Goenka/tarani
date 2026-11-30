// Contract tests for contracts/schemas and contracts/fixtures (plan > Contracts v1).
//
// - Every golden fixture validates against its schema: <schema>.<kind>.<case>.json is checked against
//   https://cohelper.example/schemas/<schema>.schema.json#/$defs/<kind>. Fixtures are discovered from
//   the directory, so a new fixture is picked up without editing this file.
// - Negative tests pin the limits the plan sets (the first five are the card's, verbatim).
// - Drift tests keep types.ts, the schemas and the fixtures in step.
//
// Run from contracts/: deno test --allow-read ts/schemas_test.ts

import { assert, assertEquals, fail } from "@std/assert";
import { Ajv2020, type ValidateFunction } from "ajv";
// ajv-formats is CommonJS: at runtime the default import is the plugin function, but Deno types it
// as the module namespace, so cast it once here.
import addFormatsImport, { type FormatsPlugin } from "ajv-formats";
import {
  AGENT_ACTION_TYPES,
  type AgentAction,
  type AgentStepRequest,
  type AgentStepResponse,
  CATEGORIES,
  type Category,
  ERROR_CODES,
  EVENT_KINDS,
  type EventKind,
  type FamilyJoinResponse,
  GROCERY_APPS,
  type Intent,
  INTENTS,
  JOIN_LINK_PREFIX,
  type Lang,
  LANGS,
  LIMITS,
  type LogEvent,
  PAIR_CODE_ALPHABET,
  type PairResponse,
  RIDE_TYPES,
  type Risk,
  RISKS,
  ROUTE_MODES,
  SCAM_VERDICTS,
  type ScreenSnapshot,
  SCROLL_DIRECTIONS,
  type SlotsByIntent,
  SPEECH_PROVIDERS,
  STEP_OUTCOMES,
  UNDERSTAND_MODES,
  type UnderstandRequest,
  type UnderstandResponse,
} from "./types.ts";

const addFormats = addFormatsImport as unknown as FormatsPlugin;

const SCHEMA_DIR = new URL("../schemas/", import.meta.url);
const FIXTURE_DIR = new URL("../fixtures/", import.meta.url);
const TS_DIR = new URL("./", import.meta.url);
const ID_BASE = "https://cohelper.example/schemas/";
const DRAFT_2020_12 = "https://json-schema.org/draft/2020-12/schema";
const EM_DASH = String.fromCharCode(0x2014);

const SCHEMA_NAMES = [
  "common",
  "screen-snapshot",
  "agent-action",
  "stt",
  "tts",
  "understand",
  "agent-step",
  "log-event",
  "pair",
  "family-feed",
  "family-join",
  "family-token",
  "daily-digest",
  "error",
] as const;
type SchemaName = (typeof SCHEMA_NAMES)[number];

/** The kinds each schema must define in $defs (CH-03's readJson looks up <$id>#/$defs/<kind>). */
const KINDS: Record<SchemaName, string[]> = {
  common: [],
  "screen-snapshot": ["snapshot", "node"],
  "agent-action": ["action"],
  stt: ["request", "response"],
  tts: ["request", "response"],
  understand: ["request", "response"],
  "agent-step": ["request", "response"],
  "log-event": ["request", "response"],
  pair: ["request", "response"],
  "family-feed": ["response"],
  "family-join": ["request", "response"],
  "family-token": ["request", "response"],
  "daily-digest": ["request", "response"],
  error: ["response"],
};

/** Every request and response in plan > Contracts v1 > Endpoints, plus the agent actions, needs a fixture. */
const COVERED: [SchemaName, string][] = [
  ["stt", "request"],
  ["stt", "response"],
  ["tts", "request"],
  ["tts", "response"],
  ["understand", "request"],
  ["understand", "response"],
  ["agent-step", "request"],
  ["agent-step", "response"],
  ["log-event", "request"],
  ["log-event", "response"],
  ["pair", "request"],
  ["pair", "response"],
  ["family-feed", "response"],
  ["family-join", "request"],
  ["family-join", "response"],
  ["family-token", "request"],
  ["family-token", "response"],
  ["daily-digest", "request"],
  ["daily-digest", "response"],
  ["error", "response"],
  ["agent-action", "action"],
];

/** Files in contracts/fixtures that are not <schema>.<kind>.<case> contract fixtures. */
const NOT_CONTRACT_FIXTURES = new Set(["hash-vectors.json"]);

type JsonObject = Record<string, unknown>;

function isObject(v: unknown): v is JsonObject {
  return typeof v === "object" && v !== null && !Array.isArray(v);
}

// ---------------------------------------------------------------------------------------------
// Loading: every schema goes into ONE Ajv instance, so relative cross-file $refs resolve.

interface Loaded {
  ajv: Ajv2020;
  schemas: Map<SchemaName, JsonObject>;
}
let cache: Loaded | undefined;

function loaded(): Loaded {
  if (cache) return cache;
  const ajv = new Ajv2020({ strict: true, allErrors: true });
  addFormats(ajv);
  const schemas = new Map<SchemaName, JsonObject>();
  for (const name of SCHEMA_NAMES) {
    const url = new URL(`${name}.schema.json`, SCHEMA_DIR);
    let schema: JsonObject;
    try {
      schema = JSON.parse(Deno.readTextFileSync(url));
    } catch (e) {
      throw new Error(`cannot load ${url.pathname}: ${(e as Error).message}`);
    }
    ajv.addSchema(schema);
    schemas.set(name, schema);
  }
  cache = { ajv, schemas };
  return cache;
}

function schemaId(name: string): string {
  return `${ID_BASE}${name}.schema.json`;
}

function validator(schema: string, kind: string): ValidateFunction {
  const ref = `${schemaId(schema)}#/$defs/${kind}`;
  const v = loaded().ajv.getSchema(ref);
  if (!v) fail(`no schema at ${ref}`);
  return v;
}

/** Ajv's errors as one line each: "<instancePath> <message> <params>". Empty when valid. */
function errorsOf(schema: string, kind: string, data: unknown): string[] {
  const v = validator(schema, kind);
  if (v(data)) return [];
  return (v.errors ?? []).map((e) =>
    `${e.instancePath || "(root)"} ${e.message ?? ""} ${JSON.stringify(e.params)}`
  );
}

function assertValid(schema: string, kind: string, data: unknown, label: string): void {
  const errors = errorsOf(schema, kind, data);
  if (errors.length) {
    fail(`${label} does not match ${schema}#/$defs/${kind}:\n  ${errors.join("\n  ")}`);
  }
}

/** Ajv's error lines for data that must be rejected; fails when the data is accepted. */
function rejectionErrors(schema: string, kind: string, data: unknown): string[] {
  const errors = errorsOf(schema, kind, data);
  if (!errors.length) {
    fail(`expected ${schema}#/$defs/${kind} to reject ${JSON.stringify(data).slice(0, 300)}`);
  }
  return errors;
}

function assertInvalid(schema: string, kind: string, data: unknown): void {
  rejectionErrors(schema, kind, data);
}

/** Rejected, with an error at `path` or below it (an Ajv instancePath such as "/speed").
 * The root path "" matches only errors on the top-level object itself. */
function assertRejectedAt(schema: string, kind: string, data: unknown, path: string): void {
  const errors = rejectionErrors(schema, kind, data);
  const hit = (e: string) => path === "" ? e.startsWith("(root) ") : e.startsWith(`${path} `) || e.startsWith(`${path}/`);
  assert(errors.some(hit), `expected an error at "${path || "(root)"}", got:\n  ${errors.join("\n  ")}`);
}

function fixtureText(name: string): string {
  return Deno.readTextFileSync(new URL(`${name}.json`, FIXTURE_DIR));
}

// deno-lint-ignore no-explicit-any
function fixture(name: string): any {
  return JSON.parse(fixtureText(name));
}

/** Resolves a JSON pointer (such as "/$defs/Lang/enum") inside a loaded schema. */
function at(schema: SchemaName, pointer: string): unknown {
  let node: unknown = loaded().schemas.get(schema);
  for (const raw of pointer.split("/").slice(1)) {
    const key = raw.replaceAll("~1", "/").replaceAll("~0", "~");
    if (!isObject(node) && !Array.isArray(node)) fail(`${schema}#${pointer}: nothing at "${key}"`);
    node = (node as JsonObject)[key];
  }
  if (node === undefined) fail(`${schema}#${pointer} does not exist`);
  return node;
}

// ---------------------------------------------------------------------------------------------
// Fixture discovery

interface FixtureFile {
  file: string;
  name: string; // file name without .json
  schema: string;
  kind: string;
  caseName: string;
}

const FIXTURE_NAME = /^([a-z0-9]+(?:-[a-z0-9]+)*)\.([a-z]+)\.([a-z0-9]+(?:-[a-z0-9]+)*)\.json$/;

const fixtureFiles: string[] = [...Deno.readDirSync(FIXTURE_DIR)]
  .filter((e) => e.isFile && e.name.endsWith(".json") && !NOT_CONTRACT_FIXTURES.has(e.name))
  .map((e) => e.name)
  .sort();

const fixtures: FixtureFile[] = [];
for (const file of fixtureFiles) {
  const m = FIXTURE_NAME.exec(file);
  if (!m) {
    Deno.test(`fixture ${file} is named <schema>.<kind>.<case>.json`, () => {
      fail(`${file}: expected <schema>.<kind>.<case>.json, lowercase words joined by hyphens`);
    });
    continue;
  }
  fixtures.push({ file, name: file.slice(0, -".json".length), schema: m[1], kind: m[2], caseName: m[3] });
}

function fixturesOf(schema: string, kind: string): FixtureFile[] {
  return fixtures.filter((f) => f.schema === schema && f.kind === kind);
}

// ---------------------------------------------------------------------------------------------
// The schema files themselves

Deno.test("schemas/ holds exactly the fourteen contract schemas", () => {
  const found = [...Deno.readDirSync(SCHEMA_DIR)]
    .filter((e) => e.isFile && e.name.endsWith(".json"))
    .map((e) => e.name)
    .sort();
  assertEquals(found, SCHEMA_NAMES.map((n) => `${n}.schema.json`).sort());
});

Deno.test("every schema declares draft 2020-12 and its conventional $id", () => {
  for (const name of SCHEMA_NAMES) {
    const s = loaded().schemas.get(name)!;
    assertEquals(s.$schema, DRAFT_2020_12, `${name}.$schema`);
    assertEquals(s.$id, schemaId(name), `${name}.$id`);
    assert(isObject(s.$defs), `${name} has $defs`);
  }
});

Deno.test("every schema defines its request, response, action or snapshot kinds in $defs", () => {
  for (const name of SCHEMA_NAMES) {
    for (const kind of KINDS[name]) {
      assert(isObject(at(name, `/$defs/${kind}`)), `${name}#/$defs/${kind}`);
    }
  }
});

Deno.test("every $defs entry compiles in Ajv strict mode", () => {
  for (const name of SCHEMA_NAMES) {
    for (const def of Object.keys(loaded().schemas.get(name)!.$defs as JsonObject)) {
      validator(name, def);
    }
  }
});

// ---------------------------------------------------------------------------------------------
// Every fixture validates

for (const f of fixtures) {
  Deno.test(`fixture ${f.file} matches ${f.schema}#/$defs/${f.kind}`, () => {
    assert(
      (SCHEMA_NAMES as readonly string[]).includes(f.schema),
      `${f.file}: unknown schema "${f.schema}"`,
    );
    assert(
      isObject((loaded().schemas.get(f.schema as SchemaName)!.$defs as JsonObject)[f.kind]),
      `${f.file}: ${f.schema} has no $defs.${f.kind}`,
    );
    assertValid(f.schema, f.kind, fixture(f.name), f.file);
  });
}

for (const [schema, kind] of COVERED) {
  Deno.test(`coverage: ${schema}.${kind} has at least one fixture`, () => {
    assert(
      fixturesOf(schema, kind).length > 0,
      `no fixture named ${schema}.${kind}.<case>.json in contracts/fixtures`,
    );
  });
}

Deno.test("coverage: every AgentAction type has agent-action.action.<type>.json", () => {
  for (const type of AGENT_ACTION_TYPES) {
    const name = `agent-action.action.${type.replaceAll("_", "-")}`;
    assert(fixtureFiles.includes(`${name}.json`), `missing ${name}.json`);
    assertEquals((fixture(name) as AgentAction).type, type, `${name}.json has type "${type}"`);
  }
});

// ---------------------------------------------------------------------------------------------
// The card's negative tests (names verbatim)

Deno.test("tap without node is rejected", () => assertInvalid("agent-action", "action", { type: "tap" }));
Deno.test("unknown reply language is rejected", () =>
  assertInvalid("understand", "response", { ...fixture("understand.response.ride-hi"), reply_language: "xx" }));
Deno.test("tts speed above 1.2 is rejected", () =>
  assertInvalid("tts", "request", { text: "namaste", language: "hi", speed: 2 }));
Deno.test("ride slots must have the ride shape", () =>
  assertInvalid("understand", "response", { ...fixture("understand.response.ride-hi"), slots: { items: [] } }));
Deno.test("risk must be none, low or high", () =>
  assertInvalid("log-event", "request", { ...fixture("log-event.request.task-done"), risk: "medium" }));

// ---------------------------------------------------------------------------------------------
// More limits from plan > Contracts v1

const repeat = (n: number) => "a".repeat(n);

Deno.test("explicit nulls: a nullable field must still be present", () => {
  const { hint_language: _drop, ...noHint } = fixture("stt.request.hindi");
  assertRejectedAt("stt", "request", noHint, "");
  const { clarifying_question: _gone, ...noQuestion } = fixture("understand.response.ride-hi");
  assertRejectedAt("understand", "response", noQuestion, "");
  const { task_id: _none, ...noTask } = fixture("log-event.request.task-done");
  assertRejectedAt("log-event", "request", noTask, "");
  const { fcm_token: _token, ...noFcm } = fixture("family-join.request.default");
  assertRejectedAt("family-join", "request", noFcm, "");
});

Deno.test("unknown properties are rejected everywhere except slots and payload", () => {
  const extra = { surprise: true };
  const withExtra: [SchemaName, string, string][] = [
    ["stt", "request", "stt.request.hindi"],
    ["stt", "response", "stt.response.hindi"],
    ["tts", "request", "tts.request.tamil"],
    ["tts", "response", "tts.response.tamil"],
    ["understand", "request", "understand.request.ride-hi"],
    ["understand", "response", "understand.response.ride-hi"],
    ["agent-step", "request", "agent-step.request.uber-confirm"],
    ["agent-step", "response", "agent-step.response.uber-confirm"],
    ["log-event", "request", "log-event.request.task-done"],
    ["log-event", "response", "log-event.response.first"],
    ["pair", "request", "pair.request.default"],
    ["pair", "response", "pair.response.default"],
    ["family-join", "request", "family-join.request.default"],
    ["family-join", "response", "family-join.response.default"],
    ["family-token", "request", "family-token.request.default"],
    ["family-token", "response", "family-token.response.ok"],
    ["daily-digest", "request", "daily-digest.request.default"],
    ["daily-digest", "response", "daily-digest.response.default"],
    ["error", "response", "error.response.unauthorized"],
  ];
  for (const [schema, kind, name] of withExtra) {
    assertRejectedAt(schema, kind, { ...fixture(name), ...extra }, "");
  }
  const req = fixture("understand.request.ride-hi");
  assertRejectedAt("understand", "request", { ...req, context: { ...req.context, ...extra } }, "/context");
  assertRejectedAt("error", "response", { error: { code: "internal", message: "x", ...extra } }, "/error");
  const joined = fixture("family-join.response.default");
  assertRejectedAt("family-join", "response", { ...joined, family: { ...joined.family, ...extra } }, "/family");
  assertInvalid("agent-action", "action", { type: "back", ...extra });
  // slots and payload stay open
  const ride = fixture("understand.response.ride-hi");
  assertValid("understand", "response", { ...ride, slots: { ...ride.slots, pickup_note: "gate 2" } }, "extra slot");
  const done = fixture("log-event.request.task-done");
  assertValid("log-event", "request", { ...done, payload: { ...done.payload, rehearsal: true } }, "extra payload");
});

Deno.test("agent actions keep to their own fields and limits", () => {
  assertInvalid("agent-action", "action", { type: "tap", node: 3, text: "hello" });
  assertInvalid("agent-action", "action", { type: "tap", node: -1 });
  assertInvalid("agent-action", "action", { type: "tap", node: 1.5 });
  assertInvalid("agent-action", "action", { type: "tap_xy", x: -1, y: 10 });
  assertInvalid("agent-action", "action", { type: "tap_xy", x: 10.5, y: 10 });
  assertInvalid("agent-action", "action", { type: "scroll", direction: "sideways", node: null });
  assertInvalid("agent-action", "action", { type: "scroll", direction: "down" });
  assertInvalid("agent-action", "action", { type: "wait", ms: 99 });
  assertInvalid("agent-action", "action", { type: "wait", ms: 5001 });
  assertInvalid("agent-action", "action", { type: "confirm_consequential", category: "payment", summary: "x", amount_inr: 1 });
  assertInvalid("agent-action", "action", { type: "confirm_consequential", category: "order", summary: "x", amount_inr: 240.5 });
  assertInvalid("agent-action", "action", { type: "swipe" });
  for (const ok of [{ type: "wait", ms: 100 }, { type: "wait", ms: 5000 }, { type: "scroll", direction: "up", node: 0 }]) {
    assertValid("agent-action", "action", ok, JSON.stringify(ok));
  }
});

Deno.test("tts text is 1 to 600 characters and speed 0.7 to 1.2", () => {
  const req = fixture("tts.request.tamil");
  assertRejectedAt("tts", "request", { ...req, text: "" }, "/text");
  assertRejectedAt("tts", "request", { ...req, text: repeat(601) }, "/text");
  assertRejectedAt("tts", "request", { ...req, speed: 0.69 }, "/speed");
  assertRejectedAt("tts", "request", { ...req, speed: 1.21 }, "/speed");
  assertValid("tts", "request", { ...req, text: repeat(600), speed: 0.7 }, "600 chars at 0.7");
  assertValid("tts", "request", { ...req, text: "न", speed: 1.2 }, "1 char at 1.2");
});

Deno.test("stt audio is capped at 2,000,000 base64 characters and confidence is 0 to 1", () => {
  const req = fixture("stt.request.hindi");
  assertRejectedAt("stt", "request", { ...req, audio_b64: "A".repeat(2_000_004) }, "/audio_b64");
  assertRejectedAt("stt", "request", { ...req, mime: "audio/mpeg" }, "/mime");
  const res = fixture("stt.response.hindi");
  assertRejectedAt("stt", "response", { ...res, confidence: 1.01 }, "/confidence");
  assertRejectedAt("stt", "response", { ...res, confidence: -0.01 }, "/confidence");
  assertRejectedAt("stt", "response", { ...res, provider: "google" }, "/provider");
  assertValid("stt", "response", { ...res, language: null, raw_language: "urd" }, "unsupported language");
});

Deno.test("agent-step narration is at most 80 characters and thought at most 200", () => {
  const res = fixture("agent-step.response.uber-confirm");
  assertRejectedAt("agent-step", "response", { ...res, narration: repeat(81) }, "/narration");
  assertRejectedAt("agent-step", "response", { ...res, thought: repeat(201) }, "/thought");
  assertValid("agent-step", "response", { ...res, narration: repeat(80), thought: repeat(200) }, "at the limits");
  assertValid("agent-step", "response", { ...res, narration: "" }, "CH-33's fallback has an empty narration");
});

Deno.test("agent-step requests carry a full snapshot and distinct granted categories", () => {
  const req = fixture("agent-step.request.uber-confirm");
  assertRejectedAt("agent-step", "request", { ...req, confirmations_granted: ["ride_request", "ride_request"] }, "/confirmations_granted");
  assertRejectedAt("agent-step", "request", { ...req, step_index: -1 }, "/step_index");
  const node = req.snapshot.nodes[0];
  const badBounds = { ...req, snapshot: { ...req.snapshot, nodes: [{ ...node, bounds: [0, 0, 10] }] } };
  assertRejectedAt("agent-step", "request", badBounds, "/snapshot/nodes/0/bounds");
  const noChecked = { ...node };
  delete noChecked.checked;
  assertRejectedAt("agent-step", "request", { ...req, snapshot: { ...req.snapshot, nodes: [noChecked] } }, "/snapshot/nodes/0");
  const badHistory = { ...req, history: [{ action: { type: "back" }, outcome: "skipped", note: null }] };
  assertRejectedAt("agent-step", "request", badHistory, "/history/0/outcome");
});

Deno.test("log events: summary_en at most 200 characters, event_id a UUID, client_ts RFC 3339", () => {
  const e = fixture("log-event.request.task-done");
  assertRejectedAt("log-event", "request", { ...e, summary_en: repeat(201) }, "/summary_en");
  assertValid("log-event", "request", { ...e, summary_en: repeat(200) }, "200 chars");
  assertRejectedAt("log-event", "request", { ...e, event_id: "e1" }, "/event_id");
  assertRejectedAt("log-event", "request", { ...e, kind: "task_paused" }, "/kind");
  assertRejectedAt("log-event", "request", { ...e, parent_language: "ur" }, "/parent_language");
  // Seconds and an offset are required: Kotlin's OffsetDateTime.toString() drops ":00" seconds,
  // so the phone must format with DateTimeFormatter.ISO_OFFSET_DATE_TIME.
  assertRejectedAt("log-event", "request", { ...e, client_ts: "2026-11-28T10:00+05:30" }, "/client_ts");
  assertRejectedAt("log-event", "request", { ...e, client_ts: "2026-11-28T10:00:00" }, "/client_ts");
  assertValid("log-event", "request", { ...e, client_ts: "2026-11-28T04:30:00.000Z" }, "UTC with millis");
});

Deno.test("hashes are 64 lowercase hex characters and seq starts at 1", () => {
  const r = fixture("log-event.response.first");
  assertRejectedAt("log-event", "response", { ...r, hash: r.hash.toUpperCase() }, "/hash");
  assertRejectedAt("log-event", "response", { ...r, hash: r.hash.slice(1) }, "/hash");
  assertRejectedAt("log-event", "response", { ...r, seq: 0 }, "/seq");
});

Deno.test("pair responses carry a canonical pair code and a cohelper://join link", () => {
  const r = fixture("pair.response.default");
  for (const bad of ["K7M4Q", "K7M4QXZ", "K7M4QO", "K7M4Q1", "k7m4qx", "K7M4QI", "K7M4QL", "K7M4Q0", "K7M-4QX"]) {
    assertRejectedAt("pair", "response", { ...r, pair_code: bad }, "/pair_code");
  }
  assertRejectedAt("pair", "response", { ...r, join_link: "https://t.me/example_cohelper_bot?start=K7M4QX" }, "/join_link");
  assertRejectedAt("pair", "response", { ...r, join_link: "cohelper://join?code=k7m4qx" }, "/join_link");
  const { join_link, ...rest } = r;
  assertRejectedAt("pair", "response", { ...rest, telegram_link: join_link }, "");
  assertRejectedAt("pair", "request", { ...fixture("pair.request.default"), parent_name: "" }, "/parent_name");
});

Deno.test("family-join accepts a typed pair code that the server normalizes (CH-35)", () => {
  const req = fixture("family-join.request.default");
  for (const typed of ["abc-234", "ABC234", " abc 234 ", "a-b-c-2-3-4"]) {
    assertValid("family-join", "request", { ...req, pair_code: typed }, typed);
  }
  for (const bad of ["", "abc23", "ABC-2345", "abci23", "ABCO23", "ABC 23\t4"]) {
    assertRejectedAt("family-join", "request", { ...req, pair_code: bad }, "/pair_code");
  }
  assertValid("family-join", "request", { ...req, fcm_token: null }, "no Firebase token yet");
  assertRejectedAt("family-join", "request", { ...req, fcm_token: "" }, "/fcm_token");
  assertRejectedAt("family-join", "request", { ...req, display_name: "" }, "/display_name");
  const res = fixture("family-join.response.default");
  assertRejectedAt("family-join", "response", { ...res, member_token: "" }, "/member_token");
  assertRejectedAt("family-join", "response", { ...res, family: { ...res.family, home_language: "xx" } }, "/family/home_language");
});

Deno.test("family-token takes a non-empty FCM token and answers { ok: true }", () => {
  assertRejectedAt("family-token", "request", { fcm_token: "" }, "/fcm_token");
  assertRejectedAt("family-token", "request", { fcm_token: null }, "/fcm_token");
  assertRejectedAt("family-token", "response", { ok: false }, "/ok");
  assertRejectedAt("family-token", "response", {}, "");
});

Deno.test("daily-digest takes an empty object and answers a non-negative sent count", () => {
  assertRejectedAt("daily-digest", "request", { family_id: "fam-1" }, "");
  assertValid("daily-digest", "response", { sent: 0 }, "nothing sent");
  assertRejectedAt("daily-digest", "response", { sent: -1 }, "/sent");
  assertRejectedAt("daily-digest", "response", { sent: 1.5 }, "/sent");
});

Deno.test("each intent's slots follow its row of the slot table", () => {
  const res = fixture("understand.response.ride-hi");
  const ok = (intent: string, slots: unknown) =>
    assertValid("understand", "response", { ...res, intent, slots }, `${intent} ${JSON.stringify(slots)}`);
  const bad = (intent: string, slots: unknown) =>
    assertRejectedAt("understand", "response", { ...res, intent, slots }, "/slots");
  ok("ride", { place_label: null, destination_query: "Rajiv Chowk", ride_type: "any" });
  bad("ride", { place_label: null, destination_query: "Rajiv Chowk", ride_type: "bike" });
  ok("grocery", { items: [{ name: "Onion", qty: 1.5, unit: "kg" }, { name: "Bread", qty: 1, unit: null }], app: "zepto" });
  bad("grocery", { items: [{ name: "Onion", qty: 1.5 }], app: "zepto" });
  bad("grocery", { items: [{ name: "Onion", qty: 0, unit: "kg" }], app: "zepto" });
  bad("grocery", { items: [], app: "amazon" });
  ok("route", { from_query: null, to_query: "Rajiv Chowk", mode: "transit" });
  bad("route", { from_query: null, to_query: "Rajiv Chowk", mode: "flying" });
  ok("form", { url: null });
  bad("form", {});
  ok("scam_check", { verdict: "looks_safe", reasons: [] });
  bad("scam_check", { verdict: "safe", reasons: [] });
  bad("scam_check", { verdict: "suspicious" });
  ok("reminder_ack", { taken: true });
  bad("reminder_ack", { taken: "yes" });
  for (const intent of ["stop", "smalltalk", "refuse_payment", "unknown"]) {
    ok(intent, {});
    bad(intent, { reason: "x" });
  }
});

Deno.test("ActionRow is every LogEvent field plus seq, server_ts, prev_hash and hash, without family_id", () => {
  const e = fixture("log-event.request.task-done");
  const row = { ...e, seq: 1, server_ts: "2026-11-28T04:32:05.000Z", prev_hash: "0".repeat(64), hash: "a".repeat(64) };
  const feed = (events: unknown[]) => ({
    family: { id: "fam-1", parent_name: "Asha", home_language: "hi" },
    events,
    last_seen: null,
  });
  assertValid("family-feed", "response", feed([row]), "one row");
  assertRejectedAt("family-feed", "response", feed([{ ...row, family_id: "fam-1" }]), "/events/0");
  const { prev_hash: _p, ...noPrev } = row;
  assertRejectedAt("family-feed", "response", feed([noPrev]), "/events/0");
  const { summary_en: _s, ...noSummary } = row;
  assertRejectedAt("family-feed", "response", feed([noSummary]), "/events/0");
  assertRejectedAt("family-feed", "response", feed([{ ...row, risk: "medium" }]), "/events/0/risk");
  const many = Array.from({ length: 200 }, (_, i) => ({ ...row, seq: i + 1 }));
  assertValid("family-feed", "response", feed(many), "200 events");
  assertRejectedAt("family-feed", "response", feed([...many, { ...row, seq: 201 }]), "/events");
  assertRejectedAt("family-feed", "response", { ...feed([]), last_seen: "yesterday" }, "/last_seen");
});

Deno.test("error bodies use the six error codes", () => {
  for (const code of ERROR_CODES) assertValid("error", "response", { error: { code, message: "m" } }, code);
  assertRejectedAt("error", "response", { error: { code: "forbidden", message: "m" } }, "/error/code");
});

// ---------------------------------------------------------------------------------------------
// Schema conventions (so later edits keep them)

type Walked = [pointer: string, node: JsonObject];

/** Every subschema of a schema document, with its JSON pointer. */
function* walk(node: unknown, pointer = ""): Generator<Walked> {
  if (!isObject(node)) return;
  yield [pointer, node];
  for (const key of ["$defs", "properties"]) {
    const map = node[key];
    if (isObject(map)) for (const [k, v] of Object.entries(map)) yield* walk(v, `${pointer}/${key}/${k}`);
  }
  for (const key of ["items", "additionalProperties", "unevaluatedProperties", "if", "then", "else", "not"]) {
    yield* walk(node[key], `${pointer}/${key}`);
  }
  for (const key of ["allOf", "anyOf", "oneOf", "prefixItems"]) {
    const list = node[key];
    if (Array.isArray(list)) for (const [i, v] of list.entries()) yield* walk(v, `${pointer}/${key}/${i}`);
  }
}

/** Objects that are deliberately open: the slot shapes (slots is open by contract) and the shared
 * LogEvent property set, which log-event#/$defs/request and ActionRow close with unevaluatedProperties. */
const OPEN_OBJECTS = new Set([
  "understand#/$defs/RideSlots",
  "understand#/$defs/GrocerySlots",
  "understand#/$defs/GroceryItem",
  "understand#/$defs/RouteSlots",
  "understand#/$defs/FormSlots",
  "understand#/$defs/ScamSlots",
  "understand#/$defs/ReminderAckSlots",
  "log-event#/$defs/LogEventFields",
]);

/** if/then blocks only match or refine properties declared next to them. */
const inConditional = (pointer: string) => /\/(if|then|else)(\/|$)/.test(pointer);

/** A free-form object: slots and payload. */
const isOpenObject = (node: unknown) =>
  isObject(node) && node.type === "object" &&
  !("properties" in node) && !("additionalProperties" in node) && !("unevaluatedProperties" in node);

Deno.test("every object schema requires all of its properties, nullable ones included", () => {
  for (const name of SCHEMA_NAMES) {
    for (const [pointer, node] of walk(loaded().schemas.get(name))) {
      if (!isObject(node.properties) || inConditional(pointer)) continue;
      assertEquals(
        [...((node.required as string[]) ?? [])].sort(),
        Object.keys(node.properties).sort(),
        `${name}#${pointer}: required must list every property`,
      );
    }
  }
});

Deno.test("every object schema is closed, except slots, payload and the slot shapes", () => {
  for (const name of SCHEMA_NAMES) {
    for (const [pointer, node] of walk(loaded().schemas.get(name))) {
      if (!isObject(node.properties) || inConditional(pointer)) continue;
      const closed = node.additionalProperties === false || node.unevaluatedProperties === false;
      assert(closed || OPEN_OBJECTS.has(`${name}#${pointer}`), `${name}#${pointer} must be closed`);
    }
  }
  assert(isOpenObject(at("understand", "/$defs/response/properties/slots")), "understand.response slots is open");
  assert(isOpenObject(at("agent-step", "/$defs/request/properties/slots")), "agent-step.request slots is open");
  assert(isOpenObject(at("log-event", "/$defs/LogEventFields/properties/payload")), "payload is open");
});

Deno.test("understand.response has one slot branch per row of the slot table, covering every intent", () => {
  const branches = at("understand", "/$defs/response/allOf") as JsonObject[];
  const intents = branches.flatMap((b) => {
    const match = ((b.if as JsonObject).properties as JsonObject).intent as JsonObject;
    return (match.const !== undefined ? [match.const] : match.enum) as string[];
  });
  assertEquals(branches.length, 7);
  assertEquals([...intents].sort(), [...INTENTS].sort());
});

// ---------------------------------------------------------------------------------------------
// types.ts and the schemas agree

type Equal<A, B> = (<T>() => T extends A ? 1 : 2) extends (<T>() => T extends B ? 1 : 2) ? true : false;
function typeCheck<_T extends true>(): void {}

Deno.test("types.ts unions are exactly the plan's", () => {
  // These lines fail type-checking (and so the whole test run) if types.ts drifts from the plan.
  typeCheck<Equal<Lang, "hi" | "en" | "bn" | "ta" | "te" | "mr" | "gu" | "kn" | "ml" | "pa" | "or">>();
  typeCheck<Equal<Category, "ride_request" | "order" | "booking" | "form_submit" | "message_send" | "call">>();
  typeCheck<
    Equal<
      Intent,
      "ride" | "grocery" | "route" | "form" | "scam_check" | "reminder_ack" | "stop" | "smalltalk" | "refuse_payment" | "unknown"
    >
  >();
  typeCheck<
    Equal<
      EventKind,
      | "task_started"
      | "task_step"
      | "confirmation_asked"
      | "confirmation_given"
      | "confirmation_denied"
      | "action_blocked"
      | "task_done"
      | "task_failed"
      | "task_stopped"
      | "reminder_fired"
      | "reminder_taken"
      | "reminder_missed"
      | "scam_flagged"
      | "setup_changed"
    >
  >();
  typeCheck<Equal<Risk, "none" | "low" | "high">>();
  typeCheck<Equal<(typeof AGENT_ACTION_TYPES)[number], AgentAction["type"]>>();
  typeCheck<Equal<keyof SlotsByIntent, Intent>>();
});

const ENUM_DRIFT: [string, readonly string[], SchemaName, string][] = [
  ["LANGS", LANGS, "common", "/$defs/Lang/enum"],
  ["CATEGORIES", CATEGORIES, "common", "/$defs/Category/enum"],
  ["INTENTS", INTENTS, "common", "/$defs/Intent/enum"],
  ["EVENT_KINDS", EVENT_KINDS, "common", "/$defs/EventKind/enum"],
  ["RISKS", RISKS, "common", "/$defs/Risk/enum"],
  ["SPEECH_PROVIDERS", SPEECH_PROVIDERS, "common", "/$defs/SpeechProvider/enum"],
  ["SCROLL_DIRECTIONS", SCROLL_DIRECTIONS, "agent-action", "/$defs/scroll/properties/direction/enum"],
  ["STEP_OUTCOMES", STEP_OUTCOMES, "agent-step", "/$defs/StepHistoryItem/properties/outcome/enum"],
  ["UNDERSTAND_MODES", UNDERSTAND_MODES, "understand", "/$defs/UnderstandContext/properties/mode/enum"],
  ["RIDE_TYPES", RIDE_TYPES, "understand", "/$defs/RideSlots/properties/ride_type/enum"],
  ["GROCERY_APPS", GROCERY_APPS, "understand", "/$defs/GrocerySlots/properties/app/enum"],
  ["ROUTE_MODES", ROUTE_MODES, "understand", "/$defs/RouteSlots/properties/mode/enum"],
  ["SCAM_VERDICTS", SCAM_VERDICTS, "understand", "/$defs/ScamSlots/properties/verdict/enum"],
  ["ERROR_CODES", ERROR_CODES, "error", "/$defs/response/properties/error/properties/code/enum"],
];

for (const [label, values, schema, pointer] of ENUM_DRIFT) {
  Deno.test(`${label} in types.ts matches ${schema}#${pointer}`, () => {
    assertEquals([...values], at(schema, pointer));
  });
}

Deno.test("AGENT_ACTION_TYPES matches the oneOf variants of agent-action#/$defs/action", () => {
  const variants = at("agent-action", "/$defs/action/oneOf") as { $ref: string }[];
  const types = variants.map((v) => at("agent-action", `${v.$ref.slice(1)}/properties/type/const`));
  assertEquals(types, [...AGENT_ACTION_TYPES]);
});

const LIMIT_DRIFT: [keyof typeof LIMITS, SchemaName, string][] = [
  ["sttAudioB64MaxChars", "stt", "/$defs/request/properties/audio_b64/maxLength"],
  ["ttsTextMinChars", "tts", "/$defs/request/properties/text/minLength"],
  ["ttsTextMaxChars", "tts", "/$defs/request/properties/text/maxLength"],
  ["ttsSpeedMin", "tts", "/$defs/request/properties/speed/minimum"],
  ["ttsSpeedMax", "tts", "/$defs/request/properties/speed/maximum"],
  ["waitMsMin", "agent-action", "/$defs/wait/properties/ms/minimum"],
  ["waitMsMax", "agent-action", "/$defs/wait/properties/ms/maximum"],
  ["narrationMaxChars", "agent-step", "/$defs/response/properties/narration/maxLength"],
  ["thoughtMaxChars", "agent-step", "/$defs/response/properties/thought/maxLength"],
  ["summaryEnMaxChars", "log-event", "/$defs/LogEventFields/properties/summary_en/maxLength"],
  ["feedMaxEvents", "family-feed", "/$defs/response/properties/events/maxItems"],
];

Deno.test("LIMITS, PAIR_CODE_ALPHABET and JOIN_LINK_PREFIX in types.ts match the schemas", () => {
  for (const [key, schema, pointer] of LIMIT_DRIFT) {
    assertEquals(LIMITS[key], at(schema, pointer), `LIMITS.${key} vs ${schema}#${pointer}`);
  }
  assertEquals(LIMITS.sttAudioB64MaxChars, (LIMITS.sttAudioMaxBytes / 3) * 4, "base64 of 1.5 MB");
  const code = `[${PAIR_CODE_ALPHABET}]{6}`;
  assertEquals(at("pair", "/$defs/response/properties/pair_code/pattern"), `^${code}$`);
  const escapedPrefix = JOIN_LINK_PREFIX.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  assertEquals(at("pair", "/$defs/response/properties/join_link/pattern"), `^${escapedPrefix}${code}$`);
  const typed = PAIR_CODE_ALPHABET + PAIR_CODE_ALPHABET.replace(/[0-9]/g, "").toLowerCase();
  assertEquals(at("family-join", "/$defs/request/properties/pair_code/pattern"), `^[ -]*(?:[${typed}][ -]*){6}$`);
});

// ---------------------------------------------------------------------------------------------
// What the consumers of specific fixtures rely on

const words = (s: string) => s.trim().split(/\s+/).filter(Boolean).length;
const DEVANAGARI = /[ऀ-ॿ]/;

Deno.test("ride-hi request and response agree (CH-15 happy path, CH-32 pass-through)", () => {
  const req = fixture("understand.request.ride-hi") as UnderstandRequest;
  const res = fixture("understand.response.ride-hi") as UnderstandResponse;
  assertEquals(req.reply_language, "hi");
  assertEquals(res.reply_language, req.reply_language);
  assertEquals(req.context.mode, "normal");
  assertEquals(req.context.pending_question, null);
  assert(req.transcript.trim().length > 0, "a blank transcript would skip the LLM in CH-32's precheck");
  assertEquals(res.intent, "ride");
  assertEquals(res.needs_confirmation, true);
  assertEquals(res.clarifying_question, null);
  assert(words(res.say) <= 25, "say is at most 25 words");
  assert(DEVANAGARI.test(res.say), "say is Hindi in Devanagari");
  assert(res.say.trim().endsWith("?"), "the read-back ends with a yes/no question");
  const labels = req.context.saved_places.map((p) => p.label);
  assert(labels.includes(res.slots.place_label as string), "place_label is one of the saved place labels");
});

Deno.test("clarify-hi asks one question and needs no confirmation; scam-hi carries a verdict", () => {
  const clarify = fixture("understand.response.clarify-hi") as UnderstandResponse;
  assert(typeof clarify.clarifying_question === "string" && clarify.clarifying_question.length > 0);
  assertEquals(clarify.needs_confirmation, false);
  assertEquals(clarify.reply_language, "hi");
  const scam = fixture("understand.response.scam-hi") as UnderstandResponse;
  assertEquals(scam.intent, "scam_check");
  assert((SCAM_VERDICTS as readonly unknown[]).includes(scam.slots.verdict));
  assert(Array.isArray(scam.slots.reasons) && scam.slots.reasons.length > 0);
  const grocery = fixture("understand.response.grocery-bn") as UnderstandResponse;
  assertEquals([grocery.intent, grocery.reply_language, grocery.needs_confirmation], ["grocery", "bn", true]);
  assert(/[ঀ-৿]/.test(grocery.say), "say is Bengali in Bengali script");
});

function assertSnapshotTree(s: ScreenSnapshot, label: string): void {
  s.nodes.forEach((n, i) => {
    assertEquals(n.id, i, `${label}: ids run 0 to n-1`);
    if (n.parent !== null) assert(n.parent >= 0 && n.parent < n.id, `${label}: node ${n.id} parent comes first`);
  });
}

Deno.test("every snapshot in a fixture numbers its nodes 0 to n-1 with earlier parents", () => {
  for (const f of fixturesOf("agent-step", "request")) {
    assertSnapshotTree((fixture(f.name) as AgentStepRequest).snapshot, f.file);
  }
});

Deno.test("uber-confirm request: Uber ride-select screen, GoalWriter goal, ride slots (CH-17, CH-33)", () => {
  const req = fixture("agent-step.request.uber-confirm") as AgentStepRequest;
  const s = req.snapshot;
  assertEquals([s.package, s.width, s.height, s.screenshot_b64], ["com.ubercab", 1080, 2400, null]);
  assertEquals(
    req.goal,
    "Book a ride with ride type car to Hanuman Mandir (28.6315, 77.2167) in Uber, Ola or Rapido, paying by cash. Use cash only. Never pay online.",
  );
  assertEquals([req.intent, req.reply_language], ["ride", "hi"]);
  assertEquals(req.slots, { place_label: "Hanuman Mandir", destination_query: "Hanuman Mandir", ride_type: "car" });
  assertEquals(req.confirmations_granted, []);
  assert(req.history.length > 0 && req.step_index === req.history.length, "step_index counts the history");
  const byText = (t: string) => {
    const n = s.nodes.find((n) => n.text === t);
    if (!n) fail(`no node with text "${t}"`);
    return n;
  };
  byText("Choose a ride");
  for (const [name, fare, eta] of [["Uber Go", "₹240", "5 min away"], ["Auto", "₹120", "3 min away"]]) {
    const row = byText(name).parent;
    assert(row !== null && s.nodes[row].clickable, `${name} sits in a clickable row`);
    assertEquals(byText(fare).parent, row, `${fare} is in the ${name} row`);
    assertEquals(byText(eta).parent, row, `${eta} is in the ${name} row`);
  }
  const cash = byText("Cash");
  assert(cash.clickable || (cash.parent !== null && s.nodes[cash.parent].clickable), "Cash payment row is clickable");
  const confirm = byText("Confirm Uber Go");
  // CH-33's compact line must read: [id] Button "Confirm Uber Go" (clickable) @x,y
  assertEquals(
    [confirm.clickable, confirm.desc, confirm.editable, confirm.scrollable, confirm.selected, confirm.enabled, confirm.sensitive],
    [true, "", false, false, false, true, false],
  );
  assert(s.nodes.length < 999, "CH-33 expects a tap on node 999 to be unknown");
  for (const n of s.nodes) {
    const [l, t, r, b] = n.bounds;
    assert(0 <= l && l < r && r <= s.width && 0 <= t && t < b && b <= s.height, `node ${n.id} is on screen`);
    if (n.parent !== null) {
      const [pl, pt, pr, pb] = s.nodes[n.parent].bounds;
      assert(pl <= l && pt <= t && r <= pr && b <= pb, `node ${n.id} lies inside its parent`);
    }
  }
});

Deno.test("uber-confirm response asks consent for a ₹240 ride (CH-02)", () => {
  const res = fixture("agent-step.response.uber-confirm") as AgentStepResponse;
  assertEquals(res.action.type, "confirm_consequential");
  if (res.action.type !== "confirm_consequential") return;
  assertEquals([res.action.category, res.action.amount_inr], ["ride_request", 240]);
  assert(DEVANAGARI.test(res.action.summary) && DEVANAGARI.test(res.narration), "summary and narration are Hindi");
  assert(!DEVANAGARI.test(res.thought), "thought is English");
});

Deno.test("log-event task-done follows the payload convention and the risk table", () => {
  const e = fixture("log-event.request.task-done") as LogEvent;
  assertEquals([e.kind, e.risk], ["task_done", "low"]);
  assertEquals(Object.keys(e.payload).sort(), ["intent", "result"]);
  assertEquals(e.payload.intent, "ride");
});

Deno.test("pair and family-join fixtures agree with each other (CH-23, CH-26, CH-34)", () => {
  const pair = fixture("pair.response.default") as PairResponse;
  assertEquals(pair.join_link, `${JOIN_LINK_PREFIX}${pair.pair_code}`);
  const joined = fixture("family-join.response.default") as FamilyJoinResponse;
  assertEquals(joined.family.id, pair.family_id);
  assertEquals(joined.family.parent_name, fixture("pair.request.default").parent_name);
  assertEquals(joined.dashboard_url, pair.dashboard_url);
  assertEquals(fixture("family-join.request.default").pair_code, pair.pair_code);
});

// ---------------------------------------------------------------------------------------------
// Kotlin round-trip safety (CH-02 decodes each fixture and compares the re-encoded JSON tree)

/** The raw text of every number literal in a JSON document, skipping strings. */
function numberLiterals(text: string): string[] {
  const out: string[] = [];
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (c === '"') {
      for (i++; i < text.length && text[i] !== '"'; i++) if (text[i] === "\\") i++;
    } else if (c === "-" || (c >= "0" && c <= "9")) {
      let j = i;
      while (j < text.length && /[0-9eE+.\-]/.test(text[j])) j++;
      out.push(text.slice(i, j));
      i = j - 1;
    }
  }
  return out;
}

Deno.test("fixture numbers are written the way Kotlin re-encodes them", () => {
  // Integers have no decimal point; doubles have no exponent and no trailing zeros.
  const canonical = /^-?(0|[1-9][0-9]*)(\.[0-9]*[1-9])?$/;
  for (const f of fixtures) {
    for (const lit of numberLiterals(fixtureText(f.name))) {
      assert(canonical.test(lit), `${f.file}: number ${lit} does not survive a Kotlin round trip`);
    }
  }
});

Deno.test("Double fields (confidence, speed, lat, lng, qty) are written with a fractional part", () => {
  const doubleKinds = new Set(["stt.response", "tts.request", "understand.request", "understand.response"]);
  const field = /"(confidence|speed|lat|lng|qty)"\s*:\s*(-?[0-9][0-9eE+.\-]*)/g;
  for (const f of fixtures.filter((f) => doubleKinds.has(`${f.schema}.${f.kind}`))) {
    for (const [, key, lit] of fixtureText(f.name).matchAll(field)) {
      assert(lit.includes("."), `${f.file}: ${key} ${lit} must be written like 0.85, never as a whole number`);
    }
  }
});

// ---------------------------------------------------------------------------------------------
// Writing rules

Deno.test("no em dash in the schemas, the fixtures or the TypeScript contracts", () => {
  const files: URL[] = [
    ...[...Deno.readDirSync(SCHEMA_DIR)].map((e) => new URL(e.name, SCHEMA_DIR)),
    ...fixtureFiles.map((f) => new URL(f, FIXTURE_DIR)),
    new URL("types.ts", TS_DIR),
    new URL("schemas_test.ts", TS_DIR),
  ];
  for (const url of files) {
    assert(!Deno.readTextFileSync(url).includes(EM_DASH), `${url.pathname} contains an em dash`);
  }
});
