// The backend smoke test (CH-38), run against a fake backend. fakeBackend's fetchFn routes by
// path and answers with the contract response fixtures (contracts/fixtures/). It keeps just enough
// state for log-action and family-feed to chain real hashes, and it checks every request against
// its contract schema and auth header the way the deployed functions do. No test touches the network.
import { assert, assertEquals, assertStringIncludes, assertThrows } from "@std/assert";
import { chainHash, GENESIS_HASH } from "../_shared/contracts/hash.ts";
import type { ActionRow, LogEvent } from "../_shared/contracts/types.ts";
import { contractErrors } from "../_shared/http.ts";
import {
  type CheckResult,
  exitCode,
  formatEnvFile,
  loadFixtures,
  parseEnvFile,
  runSmoke,
  secretEntries,
  type SmokeOptions,
} from "./checks.ts";
import { main, type SmokeIo } from "./smoke.ts";

const FIXTURES = new URL("../../../contracts/fixtures/", import.meta.url);
const ENV_EXAMPLE = new URL("../../.env.example", import.meta.url);
const BASE = "https://abcdefghijklmnopqrst.supabase.co/functions/v1";
const APP_KEY = "app-key-for-smoke-tests-0123456789";

// deno-lint-ignore no-explicit-any
function fixture(name: string): any {
  return JSON.parse(Deno.readTextFileSync(new URL(`${name}.json`, FIXTURES)));
}

const PAIR = fixture("pair.response.default");
const JOIN = fixture("family-join.response.default");
const VIEW_KEY: string = new URL(PAIR.dashboard_url).searchParams.get("key")!;

// ---------------------------------------------------------------------------------------------
// The fake backend

/** The contract schema each function validates its request body against. */
const REQUEST_SCHEMA: Record<string, string> = {
  pair: "pair",
  "log-action": "log-event",
  understand: "understand",
  "agent-step": "agent-step",
  tts: "tts",
  stt: "stt",
  "family-join": "family-join",
  "family-token": "family-token",
};

const FUNCTIONS = [...Object.keys(REQUEST_SCHEMA), "family-feed"];

interface FakeOptions {
  /** Functions the gateway does not know: it answers 404 with its own body, not an ErrorBody. */
  missing?: string[];
  /** A function whose every 200 reply loses this required field. */
  broken?: { fn: string; field: string };
  /** Whether a high-risk event reaches a family phone, so log-action says alerted: true. */
  pushDelivered?: boolean;
}

function reply(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
}

function errorReply(status: number, code: string, message: string): Response {
  return reply(status, { error: { code, message } });
}

/** A backend that answers like the deployed functions, from the contract fixtures. */
function fakeBackend(o: FakeOptions = {}) {
  const rows: ActionRow[] = [];

  async function route(fn: string, req: Request, body: unknown): Promise<Response> {
    const header = (name: string) => req.headers.get(name) ?? "";
    if (fn in REQUEST_SCHEMA) {
      const problems = contractErrors(REQUEST_SCHEMA[fn], "request", body);
      if (problems.length > 0) return errorReply(400, "bad_request", problems.join("; "));
    }
    const fromDevice = header("x-device-token") === PAIR.device_token;
    const withAppKey = header("x-app-key") === APP_KEY;
    switch (fn) {
      case "pair":
        return withAppKey ? reply(200, PAIR) : errorReply(401, "unauthorized", "missing or wrong x-app-key header");
      case "log-action": {
        if (!fromDevice) return errorReply(401, "unauthorized", "unknown device token");
        const event = body as LogEvent;
        const stored = rows.find((r) => r.event_id === event.event_id);
        if (stored) return reply(200, { seq: stored.seq, hash: stored.hash, alerted: false, duplicate: true });
        const seq = rows.length + 1;
        const prev_hash = rows.at(-1)?.hash ?? GENESIS_HASH;
        const server_ts = new Date(Date.UTC(2026, 10, 28, 5, 0, seq)).toISOString();
        const hash = await chainHash(prev_hash, { ...event, family_id: PAIR.family_id, seq, server_ts });
        rows.push({ ...event, seq, server_ts, prev_hash, hash });
        const alerted = event.risk === "high" && o.pushDelivered === true;
        return reply(200, { seq, hash, alerted, duplicate: false });
      }
      case "family-feed": {
        const query = new URL(req.url).searchParams;
        if (query.get("key") !== VIEW_KEY) return errorReply(404, "not_found", "unknown view key");
        const after = Number(query.get("after_seq") ?? "0");
        return reply(200, { family: JOIN.family, events: rows.filter((r) => r.seq > after), last_seen: null });
      }
      case "understand": {
        if (!fromDevice) return errorReply(401, "unauthorized", "unknown device token");
        const ride = fixture("understand.response.ride-hi");
        if ((body as { transcript: string }).transcript.trim() !== "ruko") return reply(200, ride);
        return reply(200, { ...ride, intent: "stop", slots: {}, needs_confirmation: false, clarifying_question: null });
      }
      case "agent-step":
      case "tts":
      case "stt": {
        if (!fromDevice) return errorReply(401, "unauthorized", "unknown device token");
        const name = { "agent-step": "agent-step.response.uber-confirm", tts: "tts.response.tamil", stt: "stt.response.hindi" }[fn];
        return reply(200, fixture(name));
      }
      case "family-join": {
        if (!withAppKey) return errorReply(401, "unauthorized", "missing or wrong x-app-key header");
        const code = (body as { pair_code: string }).pair_code.toUpperCase().replace(/[\s-]/g, "");
        return code === PAIR.pair_code ? reply(200, JOIN) : errorReply(404, "not_found", "unknown pair code");
      }
      default: // family-token
        return header("x-member-token") === JOIN.member_token
          ? reply(200, fixture("family-token.response.ok"))
          : errorReply(401, "unauthorized", "unknown member token");
    }
  }

  const fetchFn: typeof fetch = async (input, init) => {
    const req = new Request(input, init);
    const fn = req.url.startsWith(`${BASE}/`) ? new URL(req.url).pathname.split("/").pop() ?? "" : "";
    const body = req.method === "POST" ? await req.json() : undefined;
    if (!FUNCTIONS.includes(fn) || o.missing?.includes(fn)) {
      return reply(404, { code: "NOT_FOUND", message: "Requested function was not found" });
    }
    const res = await route(fn, req, body);
    if (o.broken?.fn !== fn || res.status !== 200) return res;
    const data = await res.json();
    delete data[o.broken.field];
    return reply(200, data);
  };

  return { fetchFn, rows };
}

function options(backend = fakeBackend(), over: Partial<SmokeOptions> = {}): SmokeOptions {
  let n = 0;
  return {
    base: BASE,
    appKey: APP_KEY,
    fixtures: loadFixtures(fixture),
    fetchFn: backend.fetchFn,
    uuid: () => `5f0c2b1e-8a3d-4c6f-9b2e-${(++n).toString(16).padStart(12, "0")}`,
    now: () => new Date("2026-11-28T05:00:00.000Z"),
    ...over,
  };
}

function statuses(results: CheckResult[]): [string, string][] {
  return results.map((r) => [r.name, r.status]);
}

/** SmokeIo for main(): APP_KEY in the environment, no supabase/.env, output collected in lines. */
function fakeIo(args: string[], over: Partial<SmokeIo> = {}) {
  const lines: string[] = [];
  const io: SmokeIo = {
    args,
    env: (name) => (name === "APP_KEY" ? APP_KEY : undefined),
    envFile: () => null,
    fixture,
    readFile: () => {
      throw new Deno.errors.NotFound("no such file");
    },
    fetchFn: fakeBackend().fetchFn,
    print: (line) => void lines.push(line),
    prompt: () => null,
    ...over,
  };
  return { io, output: () => lines.join("\n") };
}

// ---------------------------------------------------------------------------------------------
// Env files

/**
 * The reader the Supabase CLI 3.1.0 uses for `secrets set --env-file`: dotenv's parse, copied from
 * the CLI bundle. Tests use it to prove that deploy.sh's rules agree with the CLI.
 */
function cliEnvReader(src: string): Record<string, string> {
  const LINE =
    /(?:^|^)\s*(?:export\s+)?([\w.-]+)(?:\s*=\s*?|:\s+?)(\s*'(?:\\'|[^'])*'|\s*"(?:\\"|[^"])*"|\s*`(?:\\`|[^`])*`|[^#\r\n]+)?\s*(?:#.*)?(?:$|$)/mg;
  const values: Record<string, string> = {};
  const lines = src.replace(/\r\n?/mg, "\n");
  let match;
  while ((match = LINE.exec(lines)) != null) {
    let value = (match[2] || "").trim();
    const quote = value[0];
    value = value.replace(/^(['"`])([\s\S]*)\1$/mg, "$2");
    if (quote === '"') value = value.replace(/\\n/g, "\n").replace(/\\r/g, "\r");
    values[match[1]] = value;
  }
  return values;
}

/** A service-account key's shape, placeholders only: the JSON escapes stay as \n in the text. */
const SERVICE_ACCOUNT =
  '{"type":"service_account","project_id":"example-project","client_email":"push@example.com","private_key":"placeholder\\nnot-a-key\\n"}';

/** A filled-in supabase/.env with placeholder values, in every form deploy.sh accepts. */
const SAMPLE_ENV = [
  "# Database",
  "SUPABASE_URL=https://abcdefghijklmnopqrst.supabase.co",
  "SUPABASE_SERVICE_ROLE_KEY=service-role-placeholder",
  "",
  "ANTHROPIC_API_KEY=sk-ant-placeholder",
  "CLAUDE_MODEL=",
  "GEMINI_API_KEY=   ",
  "export APP_KEY = 'app key placeholder'",
  "DASHBOARD_BASE_URL=https://example.com/dashboard # where the dashboard lives",
  `FCM_SERVICE_ACCOUNT_JSON='${SERVICE_ACCOUNT}'`,
  'ELEVENLABS_VOICE_ID="voice-placeholder"',
  "CRON_SECRET=''",
  "SUPABASE_PROJECT_REF=abcdefghijklmnopqrst",
].join("\n");

// ---------------------------------------------------------------------------------------------
// The card's tests (CH-38 step 1).

Deno.test("allPassAgainstFixtures", async () => {
  const results = await runSmoke(options());
  assertEquals(statuses(results), [
    ["pair", "PASS"],
    ["log-action", "PASS"],
    ["log-action duplicate", "PASS"],
    ["family-feed", "PASS"],
    ["understand ride", "PASS"],
    ["understand stop", "PASS"],
    ["agent-step", "PASS"],
    ["tts", "PASS"],
    ["stt", "SKIP"],
    ["family-join", "PASS"],
    ["family-token", "PASS"],
  ]);
  assertEquals(exitCode(results), 0);
});

Deno.test("brokenReplyFails", async () => {
  const results = await runSmoke(options(fakeBackend({ broken: { fn: "understand", field: "say" } })));
  const failed = results.filter((r) => r.status === "FAIL");
  assertEquals(failed.map((r) => r.name), ["understand ride", "understand stop"]);
  assertStringIncludes(failed[0].detail, "say");
  assertEquals(exitCode(results), 1);
});

Deno.test("missingFunctionSkips", async () => {
  const results = await runSmoke(options(fakeBackend({ missing: ["agent-step"] })));
  const agentStep = results.find((r) => r.name === "agent-step");
  assertEquals(agentStep?.status, "SKIP");
  assertStringIncludes(agentStep?.detail ?? "", "not deployed");
  assertEquals(results.filter((r) => r.status === "FAIL"), []);
  assertEquals(exitCode(results), 0);
});

Deno.test("tokensRedacted", async () => {
  const { io, output } = fakeIo(["--base", BASE]);
  assertEquals(await main(io), 0);
  const out = output();
  for (const token of [APP_KEY, PAIR.device_token, PAIR.pair_code, VIEW_KEY, JOIN.member_token]) {
    assert(!out.includes(token), `a full token is in the output (it starts ${token.slice(0, 4)})`);
  }
  assertStringIncludes(out, `device_token ${PAIR.device_token.slice(0, 4)}...`);
  assertStringIncludes(out, `member_token ${JOIN.member_token.slice(0, 4)}...`);
});

Deno.test("envFileFiltering", () => {
  const { values, problems } = parseEnvFile(SAMPLE_ENV);
  assertEquals(problems, []);
  const { keep, platform, empty } = secretEntries(values);
  assertEquals(keep, [
    ["ANTHROPIC_API_KEY", "sk-ant-placeholder"],
    ["APP_KEY", "app key placeholder"],
    ["DASHBOARD_BASE_URL", "https://example.com/dashboard"],
    ["FCM_SERVICE_ACCOUNT_JSON", SERVICE_ACCOUNT],
    ["ELEVENLABS_VOICE_ID", "voice-placeholder"],
  ]);
  assertEquals(platform, ["SUPABASE_URL", "SUPABASE_SERVICE_ROLE_KEY", "SUPABASE_PROJECT_REF"]);
  assertEquals(empty, ["CLAUDE_MODEL", "GEMINI_API_KEY", "CRON_SECRET"]);
});

// ---------------------------------------------------------------------------------------------
// Env files, further.

Deno.test("parseEnvFile reads a filled-in .env the way the Supabase CLI does", () => {
  const { values } = parseEnvFile(SAMPLE_ENV);
  assertEquals(Object.fromEntries(values), cliEnvReader(SAMPLE_ENV));
  assertEquals(JSON.parse(values.get("FCM_SERVICE_ACCOUNT_JSON")!).private_key, "placeholder\nnot-a-key\n");
});

Deno.test("parseEnvFile names each bad line without its value", () => {
  const { values, problems } = parseEnvFile([
    "APP_KEY=fine",
    "this line has no equals sign secret-value-1",
    `FCM_SERVICE_ACCOUNT_JSON='{"type":`,
    `"service_account"}'`,
    "ANTHROPIC_API_KEY='secret-value-2' trailing",
  ].join("\n"));
  assertEquals([...values.keys()], ["APP_KEY"]);
  assertEquals(problems.length, 4);
  assertStringIncludes(problems[0], "line 2 is not NAME=value");
  assertStringIncludes(problems[1], "line 3: FCM_SERVICE_ACCOUNT_JSON");
  assertStringIncludes(problems[2], "line 4 is not NAME=value");
  assertStringIncludes(problems[3], "line 5: ANTHROPIC_API_KEY");
  for (const p of problems) assert(!p.includes("secret-value") && !p.includes("service_account"), p);
});

Deno.test("the example env parses and contains only the public speech model setting", () => {
  const { values, problems } = parseEnvFile(Deno.readTextFileSync(ENV_EXAMPLE));
  assertEquals(problems, []);
  assert(values.has("APP_KEY") && values.has("FCM_SERVICE_ACCOUNT_JSON"));
  assertEquals(secretEntries(values).keep, [["ELEVENLABS_TTS_MODEL", "eleven_v3"]]);
});

Deno.test("formatEnvFile writes values the CLI reads back unchanged", () => {
  const entries: [string, string][] = [
    ["FCM_SERVICE_ACCOUNT_JSON", SERVICE_ACCOUNT],
    ["NOTE", "it's # not a comment"],
    ["SPACED", "  padded value "],
    ["WINDOWS_PATH", "C:\\keys\\app"],
  ];
  const text = formatEnvFile(entries);
  assertEquals(text.split("\n")[1], "NOTE=`it's # not a comment`");
  assertEquals(cliEnvReader(text), Object.fromEntries(entries));
  assertEquals([...parseEnvFile(text).values], entries);
});

Deno.test("formatEnvFile refuses a value an env file line cannot carry", () => {
  assertThrows(() => formatEnvFile([["BOTH_QUOTES", "it's a `quote`"]]), Error, "BOTH_QUOTES");
  assertThrows(() => formatEnvFile([["TWO_LINES", "one\ntwo"]]), Error, "TWO_LINES");
  // The CLI's reader can take a final \' as an escaped quote and swallow the next line.
  assertThrows(() => formatEnvFile([["ENDS_IN_BACKSLASH", "abc\\"]]), Error, "ENDS_IN_BACKSLASH");
  assertEquals(cliEnvReader("A='abc\\'\nB=`x'  # y`\n"), { A: "abc\\'\nB=`x" });
});

// ---------------------------------------------------------------------------------------------
// The checks, further.

Deno.test("stt runs with --wav and reports the detected language", async () => {
  const wav = Uint8Array.from(atob(fixture("stt.request.hindi").audio_b64), (c) => c.charCodeAt(0));
  const results = await runSmoke(options(fakeBackend(), { wav }));
  const stt = results.find((r) => r.name === "stt");
  assertEquals(stt?.status, "PASS");
  assertStringIncludes(stt?.detail ?? "", "language hi");
});

Deno.test("without pair every check is skipped", async () => {
  const results = await runSmoke(options(fakeBackend({ missing: ["pair"] })));
  assertEquals(results.filter((r) => r.status !== "SKIP"), []);
  assertStringIncludes(results[1].detail, "needs pair");
  assertEquals(exitCode(results), 0);
});

Deno.test("withPush waits for a family phone, then logs one high-risk event", async () => {
  const backend = fakeBackend({ pushDelivered: true });
  const codes: string[] = [];
  const results = await runSmoke(options(backend, { withPush: true, beforePush: (code) => void codes.push(code) }));
  assertEquals(statuses(results).at(-1), ["push alert", "PASS"]);
  assertEquals(codes, [PAIR.pair_code]);
  assertEquals(backend.rows.at(-1)?.risk, "high");
});

Deno.test("withPush fails when no push went out", async () => {
  const results = await runSmoke(options(fakeBackend({ pushDelivered: false }), { withPush: true }));
  assertEquals(statuses(results).at(-1), ["push alert", "FAIL"]);
  assertEquals(exitCode(results), 1);
});

Deno.test("main says what is missing, and reads APP_KEY from supabase/.env", async () => {
  let run = fakeIo([]);
  assertEquals(await main(run.io), 2);
  assertStringIncludes(run.output(), "--base");

  run = fakeIo(["--base", BASE], { env: () => undefined });
  assertEquals(await main(run.io), 2);
  assertStringIncludes(run.output(), "APP_KEY");

  run = fakeIo(["--base", BASE], { env: () => undefined, envFile: () => `APP_KEY='${APP_KEY}'\n` });
  assertEquals(await main(run.io), 0);
  assertStringIncludes(run.output(), "10 passed, 0 failed, 1 skipped");
});
