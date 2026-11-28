// The backend smoke test's logic (CH-38). runSmoke calls every deployed Edge Function with the
// contract fixtures, validates each reply against its contract schema, checks the hash chain, and
// returns one PASS, FAIL or SKIP result per check with its latency. smoke.ts is the command line
// around it. The fetch function and the base URL come in as parameters, so smoke_test.ts runs every
// check against a fake backend without the network.
//
// The env-file helpers at the end hold the rules deploy.sh follows when it turns supabase/.env into
// Edge Function secrets (parseEnvFile, secretEntries, formatEnvFile); smoke.ts reads APP_KEY with them.
//
// Replies are checked with contractErrors from _shared/http.ts, the same Ajv setup the endpoint tests
// use, over the schemas synced from contracts/schemas/. The hash chain is checked with verifyChain from
// _shared/contracts/hash.ts, the byte-identical copy of contracts/ts/hash.ts.
import { verifyChain } from "../_shared/contracts/hash.ts";
import {
  type AgentStepRequest,
  type AgentStepResponse,
  type ErrorBody,
  type FamilyFeedResponse,
  type FamilyJoinRequest,
  type FamilyJoinResponse,
  type FamilyTokenRequest,
  type FamilyTokenResponse,
  JOIN_LINK_PREFIX,
  type LogActionResponse,
  type LogEvent,
  type PairRequest,
  type PairResponse,
  type SttRequest,
  type SttResponse,
  type TtsRequest,
  type TtsResponse,
  type UnderstandRequest,
  type UnderstandResponse,
} from "../_shared/contracts/types.ts";
import { contractErrors } from "../_shared/http.ts";

export type Status = "PASS" | "FAIL" | "SKIP";

/** One line of the report. ms is the time spent waiting for replies, or null when nothing was sent. */
export interface CheckResult {
  name: string;
  status: Status;
  ms: number | null;
  detail: string;
}

/** The request bodies, one contract fixture each (FIXTURE_NAMES). */
export interface SmokeFixtures {
  pair: PairRequest;
  logLow: LogEvent;
  logHigh: LogEvent;
  understand: UnderstandRequest;
  agentStep: AgentStepRequest;
  tts: TtsRequest;
  stt: SttRequest;
  familyJoin: FamilyJoinRequest;
  familyToken: FamilyTokenRequest;
}

/** The fixture behind each request body: contracts/fixtures/<name>.json. */
export const FIXTURE_NAMES: Readonly<Record<keyof SmokeFixtures, string>> = {
  pair: "pair.request.default",
  logLow: "log-event.request.task-done",
  logHigh: "log-event.request.reminder-missed",
  understand: "understand.request.ride-hi",
  agentStep: "agent-step.request.uber-confirm",
  tts: "tts.request.tamil",
  stt: "stt.request.hindi",
  familyJoin: "family-join.request.default",
  familyToken: "family-token.request.default",
};

/** Builds SmokeFixtures from a reader that returns the parsed JSON of one fixture by name. */
export function loadFixtures(read: (name: string) => unknown): SmokeFixtures {
  const entries = Object.entries(FIXTURE_NAMES).map(([key, name]) => [key, read(name)]);
  return Object.fromEntries(entries) as SmokeFixtures;
}

export interface SmokeOptions {
  /** The deployed functions, such as https://<ref>.supabase.co/functions/v1. */
  base: string;
  /** Sent as x-app-key to pair and family-join. */
  appKey: string;
  fixtures: SmokeFixtures;
  fetchFn: typeof fetch;
  /** A 16 kHz WAV clip for the stt check; without it, stt is skipped. */
  wav?: Uint8Array | null;
  /** Adds the "push alert" check: one high-risk event, which must come back alerted: true. */
  withPush?: boolean;
  /** Called with the pair code before the push alert, so a family phone can join first. */
  beforePush?: (pairCode: string) => void | Promise<void>;
  /** Event and task ids; defaults to crypto.randomUUID. */
  uuid?: () => string;
  /** The client_ts of each logged event; defaults to the current time. */
  now?: () => Date;
  /** Milliseconds for latency; defaults to performance.now. */
  clock?: () => number;
  /** How long one call may take before it fails. Default: 60 s (agent-step waits for the model). */
  timeoutMs?: number;
}

/** What the smoke run labels as its own, so it is easy to spot in the database. */
const SMOKE_DEVICE_NAME = "Co-helper smoke test";
const SMOKE_MEMBER_NAME = "Smoke test";

class Skip extends Error {}
class Fail extends Error {}

/** The latency of one check: every call it made adds its wait. */
interface Spent {
  ms: number;
  calls: number;
}

interface SendRequest {
  headers?: Record<string, string>;
  /** Sent as JSON with POST; without a body the call is a GET. */
  body?: unknown;
  query?: Record<string, string>;
}

interface Logged {
  event: LogEvent;
  reply: LogActionResponse;
}

/**
 * Runs the checks in order: pair, log-action (two events), log-action duplicate, family-feed,
 * understand ride, understand stop, agent-step, tts, stt (only with wav), family-join, family-token,
 * and push alert (only with withPush). A function that answers 404 from the gateway (a body that is
 * not an ErrorBody) is not deployed: its check is a SKIP, and so is every check that needs its
 * result. Every token the run sees is redacted in the details to its first 4 characters.
 */
export async function runSmoke(o: SmokeOptions): Promise<CheckResult[]> {
  const base = o.base.replace(/\/+$/, "");
  const uuid = o.uuid ?? (() => crypto.randomUUID());
  const now = o.now ?? (() => new Date());
  const clock = o.clock ?? (() => performance.now());
  const timeoutMs = o.timeoutMs ?? 60_000;
  const f = o.fixtures;
  const secrets = new Set<string>([o.appKey]);
  const results: CheckResult[] = [];
  let pair: PairResponse | undefined;
  let viewKey: string | null = null;
  let low: Logged | undefined;
  let none: Logged | undefined;
  let member: FamilyJoinResponse | undefined;

  async function send<T>(spent: Spent, fn: string, schema: string, req: SendRequest): Promise<T> {
    const url = new URL(`${base}/${fn}`);
    for (const [name, value] of Object.entries(req.query ?? {})) url.searchParams.set(name, value);
    const headers = new Headers(req.headers);
    const hasBody = req.body !== undefined;
    if (hasBody) headers.set("content-type", "application/json");
    const abort = new AbortController();
    const timer = setTimeout(() => abort.abort(), timeoutMs);
    const started = clock();
    let status: number;
    let text: string;
    spent.calls++;
    try {
      const res = await o.fetchFn(url, {
        method: hasBody ? "POST" : "GET",
        headers,
        body: hasBody ? JSON.stringify(req.body) : undefined,
        signal: abort.signal,
      });
      status = res.status;
      text = await res.text();
    } catch (e) {
      if (abort.signal.aborted) throw new Fail(`no reply within ${Math.round(timeoutMs / 1000)} s`);
      // fetch says only "fetch failed"; the cause names the DNS, TLS or connection problem.
      const cause = e instanceof Error && e.cause !== undefined ? `: ${messageOf(e.cause)}` : "";
      throw new Fail(`no reply: ${messageOf(e)}${cause}`);
    } finally {
      clearTimeout(timer);
      spent.ms += clock() - started;
    }
    const body = parseJson(text);
    const isErrorBody = body !== undefined && contractErrors("error", "response", body).length === 0;
    if (status === 404 && !isErrorBody) throw new Skip(`${fn} is not deployed (the gateway answered 404)`);
    if (status < 200 || status > 299) {
      if (isErrorBody) {
        const { code, message } = (body as ErrorBody).error;
        throw new Fail(`HTTP ${status} ${code}: ${message}`);
      }
      const hint = status === 401 ? " (the gateway wants a JWT: deploy with --no-verify-jwt, as deploy.sh does)" : "";
      throw new Fail(`HTTP ${status}: ${clip(text.trim() || "(empty body)", 160)}${hint}`);
    }
    if (body === undefined) throw new Fail(`HTTP ${status}, but the reply is not JSON`);
    const problems = contractErrors(schema, "response", body);
    if (problems.length > 0) {
      throw new Fail(`the reply breaks the ${schema} contract: ${problems.slice(0, 3).join("; ")}`);
    }
    return body as T;
  }

  async function check(name: string, run: (spent: Spent) => Promise<string>): Promise<void> {
    const spent: Spent = { ms: 0, calls: 0 };
    let status: Status = "PASS";
    let detail: string;
    try {
      detail = await run(spent);
    } catch (e) {
      status = e instanceof Skip ? "SKIP" : "FAIL";
      detail = e instanceof Skip || e instanceof Fail ? e.message : `the check crashed: ${messageOf(e)}`;
    }
    results.push({ name, status, ms: spent.calls > 0 ? spent.ms : null, detail });
  }

  function need<T>(value: T | undefined, check: string): T {
    if (value === undefined) throw new Skip(`needs ${check}`);
    return value;
  }

  function failIf(problems: string[]): void {
    if (problems.length > 0) throw new Fail(problems.join("; "));
  }

  const fromDevice = (p: PairResponse) => ({ "x-device-token": p.device_token });

  await check("pair", async (spent) => {
    const reply = await send<PairResponse>(spent, "pair", "pair", {
      headers: { "x-app-key": o.appKey },
      body: { ...f.pair, device_name: SMOKE_DEVICE_NAME },
    });
    secrets.add(reply.device_token);
    secrets.add(reply.pair_code);
    viewKey = keyOf(reply.dashboard_url);
    if (viewKey) secrets.add(viewKey);
    pair = reply;
    failIf([
      ...(viewKey ? [] : ["dashboard_url has no key= parameter, so family-feed cannot be read"]),
      ...(reply.join_link === `${JOIN_LINK_PREFIX}${reply.pair_code}` ? [] : ["join_link does not carry pair_code"]),
    ]);
    return `family ${reply.family_id}, device_token ${reply.device_token}, pair_code ${reply.pair_code}, view_key ${viewKey}`;
  });

  await check("log-action", async (spent) => {
    const p = need(pair, "pair");
    const taskId = uuid();
    const lowEvent: LogEvent = {
      ...f.logLow,
      event_id: uuid(),
      task_id: taskId,
      risk: "low",
      summary_en: "Smoke test: a low-risk event",
      summary_parent: null,
      client_ts: now().toISOString(),
    };
    const noneEvent: LogEvent = { ...lowEvent, event_id: uuid(), kind: "task_step", risk: "none", summary_en: "Smoke test: a no-risk event" };
    const a = await send<LogActionResponse>(spent, "log-action", "log-event", { headers: fromDevice(p), body: lowEvent });
    low = { event: lowEvent, reply: a };
    const b = await send<LogActionResponse>(spent, "log-action", "log-event", { headers: fromDevice(p), body: noneEvent });
    none = { event: noneEvent, reply: b };
    failIf([
      ...(a.duplicate || b.duplicate ? ["a new event came back as a duplicate"] : []),
      ...(b.seq === a.seq + 1 ? [] : [`seq ${a.seq} then ${b.seq}, which are not consecutive`]),
      ...(a.alerted || b.alerted ? ["a low or no-risk event was pushed to the family"] : []),
    ]);
    return `seq ${a.seq} then ${b.seq}, neither pushed`;
  });

  await check("log-action duplicate", async (spent) => {
    const p = need(pair, "pair");
    const first = need(low, "log-action");
    const r = await send<LogActionResponse>(spent, "log-action", "log-event", { headers: fromDevice(p), body: first.event });
    if (!r.duplicate || r.seq !== first.reply.seq || r.hash !== first.reply.hash) {
      const hash = r.hash === first.reply.hash ? "the same hash" : "another hash";
      throw new Fail(
        `the resent event_id gave duplicate: ${r.duplicate}, seq ${r.seq} and ${hash}; expected duplicate: true, seq ${first.reply.seq} and the same hash`,
      );
    }
    return `duplicate: true, seq ${r.seq} and the same hash`;
  });

  await check("family-feed", async (spent) => {
    const p = need(pair, "pair");
    if (viewKey === null) throw new Skip("needs the view key from pair's dashboard_url");
    const key: string = viewKey;
    const events = [need(low, "log-action"), need(none, "log-action")];
    const feed = await send<FamilyFeedResponse>(spent, "family-feed", "family-feed", { query: { key, after_seq: "0" } });
    const problems: string[] = [];
    if (feed.family.id !== p.family_id) problems.push(`the feed is for family ${feed.family.id}, not the paired one`);
    for (const { event, reply } of events) {
      const rows = feed.events.filter((e) => e.event_id === event.event_id);
      if (rows.length !== 1) problems.push(`the event with seq ${reply.seq} appears ${rows.length} times`);
      else if (rows[0].seq !== reply.seq || rows[0].hash !== reply.hash) {
        problems.push(`the event with seq ${reply.seq} has another seq or hash in the feed`);
      }
    }
    const chain = await verifyChain(feed.events.map((e) => ({ ...e, family_id: feed.family.id })));
    if (!chain.ok) problems.push(`the hash chain breaks at seq ${chain.brokenAtSeq}`);
    failIf(problems);
    return `${feed.events.length} events, both logged events found, hash chain ok`;
  });

  for (const [name, transcript, intent] of [["understand ride", null, "ride"], ["understand stop", "ruko", "stop"]] as const) {
    await check(name, async (spent) => {
      const p = need(pair, "pair");
      const body: UnderstandRequest = transcript === null ? f.understand : { ...f.understand, transcript };
      const r = await send<UnderstandResponse>(spent, "understand", "understand", { headers: fromDevice(p), body });
      failIf([
        ...(r.intent === intent ? [] : [`intent ${r.intent}, expected ${intent}`]),
        ...(r.reply_language === body.reply_language ? [] : [`reply_language ${r.reply_language}, expected ${body.reply_language}`]),
      ]);
      return `intent ${r.intent}`;
    });
  }

  await check("agent-step", async (spent) => {
    const p = need(pair, "pair");
    const r = await send<AgentStepResponse>(spent, "agent-step", "agent-step", { headers: fromDevice(p), body: f.agentStep });
    return `action ${r.action.type}`;
  });

  await check("tts", async (spent) => {
    const p = need(pair, "pair");
    const r = await send<TtsResponse>(spent, "tts", "tts", { headers: fromDevice(p), body: f.tts });
    const audio = fromBase64(r.audio_b64);
    if (audio === null) throw new Fail("audio_b64 is not valid base64");
    const problem = audioProblem(audio, r.mime);
    if (problem) throw new Fail(problem);
    return `${r.mime}, ${audio.length} bytes from ${r.provider}`;
  });

  await check("stt", async (spent) => {
    if (!o.wav) throw new Skip("pass --wav <16 kHz WAV clip> to check stt");
    const p = need(pair, "pair");
    const body: SttRequest = { ...f.stt, audio_b64: toBase64(o.wav) };
    const r = await send<SttResponse>(spent, "stt", "stt", { headers: fromDevice(p), body });
    return `language ${r.language ?? "none"} (provider code ${r.raw_language ?? "none"}), confidence ${r.confidence}, from ${r.provider}`;
  });

  await check("family-join", async (spent) => {
    const p = need(pair, "pair");
    const r = await send<FamilyJoinResponse>(spent, "family-join", "family-join", {
      headers: { "x-app-key": o.appKey },
      body: { ...f.familyJoin, pair_code: p.pair_code, display_name: SMOKE_MEMBER_NAME },
    });
    secrets.add(r.member_token);
    member = r;
    failIf(r.family.id === p.family_id ? [] : [`joined family ${r.family.id}, not the paired one`]);
    return `member ${r.member_id}, member_token ${r.member_token}`;
  });

  await check("family-token", async (spent) => {
    const m = need(member, "family-join");
    const r = await send<FamilyTokenResponse>(spent, "family-token", "family-token", {
      headers: { "x-member-token": m.member_token },
      body: f.familyToken,
    });
    return `ok: ${r.ok}`;
  });

  if (o.withPush) {
    await check("push alert", async (spent) => {
      const p = need(pair, "pair");
      need(low, "log-action");
      await o.beforePush?.(p.pair_code);
      const event: LogEvent = {
        ...f.logHigh,
        event_id: uuid(),
        task_id: null,
        summary_en: "Smoke test: a high-risk event to check push alerts",
        summary_parent: null,
        client_ts: now().toISOString(),
      };
      const r = await send<LogActionResponse>(spent, "log-action", "log-event", { headers: fromDevice(p), body: event });
      if (r.duplicate) throw new Fail("a new event came back as a duplicate");
      if (!r.alerted) {
        throw new Fail(
          "alerted: false, so no push went out: set FCM_PROJECT_ID and FCM_SERVICE_ACCOUNT_JSON, redeploy log-action, and join a family phone with the pair code before the event is logged",
        );
      }
      return `alerted: true for seq ${r.seq}`;
    });
  }

  return results.map((r) => ({ ...r, detail: redact(r.detail, secrets) }));
}

/** 1 when any check failed, else 0. Skips do not fail the run. */
export function exitCode(results: CheckResult[]): 0 | 1 {
  return results.some((r) => r.status === "FAIL") ? 1 : 0;
}

/** One report line: status, name, latency and detail. */
export function formatResult(r: CheckResult): string {
  const ms = r.ms === null ? "        " : `${String(Math.round(r.ms)).padStart(5)} ms`;
  return `${r.status}  ${r.name.padEnd(20)} ${ms}  ${r.detail}`;
}

/** Every result line, then the counts. */
export function formatReport(results: CheckResult[]): string {
  const count = (status: Status) => results.filter((r) => r.status === status).length;
  const summary = `${count("PASS")} passed, ${count("FAIL")} failed, ${count("SKIP")} skipped`;
  return [...results.map(formatResult), summary].join("\n");
}

/** text with every secret cut to its first 4 characters and "...". */
export function redact(text: string, secrets: Iterable<string>): string {
  let out = text;
  for (const secret of [...secrets].filter((s) => s.length > 0).sort((a, b) => b.length - a.length)) {
    out = out.replaceAll(secret, secret.length > 4 ? `${secret.slice(0, 4)}...` : "****");
  }
  return out;
}

/** Why an audio file is not what its mime type says, or null when it looks right. */
export function audioProblem(audio: Uint8Array, mime: string): string | null {
  if (audio.length === 0) return "the audio is empty";
  if (mime === "audio/wav") return isWav(audio) ? null : "audio/wav without a RIFF/WAVE header";
  const id3 = audio[0] === 0x49 && audio[1] === 0x44 && audio[2] === 0x33;
  const mp3Frame = audio[0] === 0xff && (audio[1] & 0xe0) === 0xe0;
  return id3 || mp3Frame ? null : "audio/mpeg that starts with neither an ID3 header nor an MP3 frame";
}

/** Whether bytes start with a RIFF/WAVE header. */
export function isWav(bytes: Uint8Array): boolean {
  const ascii = (from: number, to: number) => String.fromCharCode(...bytes.subarray(from, to));
  return bytes.length >= 12 && ascii(0, 4) === "RIFF" && ascii(8, 12) === "WAVE";
}

function keyOf(dashboardUrl: string): string | null {
  try {
    return new URL(dashboardUrl).searchParams.get("key") || null;
  } catch {
    return null;
  }
}

function parseJson(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return undefined;
  }
}

function toBase64(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i += 0x8000) binary += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  return btoa(binary);
}

function fromBase64(text: string): Uint8Array | null {
  try {
    return Uint8Array.from(atob(text), (c) => c.charCodeAt(0));
  } catch {
    return null;
  }
}

function messageOf(e: unknown): string {
  return e instanceof Error ? e.message : String(e);
}

function clip(s: string, max: number): string {
  return s.length <= max ? s : `${s.slice(0, max - 3)}...`;
}

// ---------------------------------------------------------------------------------------------
// Env files: the rules deploy.sh follows for supabase/.env, here so they can be tested.

export interface EnvFile {
  /** Each name's value, in file order. The last line for a name wins. */
  values: Map<string, string>;
  /** One line per bad line, naming its number and variable, never its value. */
  problems: string[];
}

const ASSIGNMENT = /^(?:export\s+)?([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$/;

/**
 * Reads a dotenv file the way deploy.sh does, which matches the dotenv reader the Supabase CLI uses
 * for one-line values. Lines are NAME=value, with an optional "export " prefix; blank lines and #
 * comments are skipped. A value in matching quotes ('...', "..." or `...`) runs to the closing quote,
 * and only a # comment may follow it; inside "..." the sequences \n and \r become a line break and a
 * carriage return, as dotenv does. An unquoted value ends at the first # and is trimmed. Every value
 * stays on its own line: a quote that does not close on the same line is a problem.
 */
export function parseEnvFile(text: string): EnvFile {
  const values = new Map<string, string>();
  const problems: string[] = [];
  text.replace(/\r\n?/g, "\n").split("\n").forEach((raw, index) => {
    const line = raw.trim();
    if (line === "" || line.startsWith("#")) return;
    const match = ASSIGNMENT.exec(line);
    if (!match) {
      problems.push(`line ${index + 1} is not NAME=value (a value must stay on one line)`);
      return;
    }
    const [, name, rest] = match;
    const value = envValue(rest.trim());
    if (typeof value === "string") values.set(name, value);
    else problems.push(`line ${index + 1}: ${name} ${value.problem}`);
  });
  return { values, problems };
}

function envValue(v: string): string | { problem: string } {
  const quote = v[0];
  if (quote !== "'" && quote !== '"' && quote !== "`") {
    const hash = v.indexOf("#");
    return (hash === -1 ? v : v.slice(0, hash)).trim();
  }
  const end = v.indexOf(quote, 1);
  if (end === -1) return { problem: "opens a quote that does not close on the same line (keep the value on one line)" };
  const after = v.slice(end + 1).trim();
  if (after !== "" && !after.startsWith("#")) return { problem: "has text after its closing quote" };
  const inner = v.slice(1, end);
  return quote === '"' ? inner.replaceAll("\\n", "\n").replaceAll("\\r", "\r") : inner;
}

export interface SecretEntries {
  /** Sent to `supabase secrets set`, in file order. */
  keep: [string, string][];
  /** SUPABASE_* names: the platform sets those and refuses them as secrets. */
  platform: string[];
  /** Empty (or blank) values, which the functions treat as unset anyway. */
  empty: string[];
}

/**
 * What deploy.sh sends as Edge Function secrets: every entry of supabase/.env except SUPABASE_*
 * names and empty values. A blank value counts as empty, as it does for the functions (env.ts).
 */
export function secretEntries(values: Map<string, string>): SecretEntries {
  const result: SecretEntries = { keep: [], platform: [], empty: [] };
  for (const [name, value] of values) {
    if (name.startsWith("SUPABASE_")) result.platform.push(name);
    else if (value.trim() === "") result.empty.push(name);
    else result.keep.push([name, value]);
  }
  return result;
}

/**
 * The temporary env file deploy.sh hands to `supabase secrets set --env-file`: NAME='value' per
 * line, or NAME=`value` when the value holds a single quote, so the CLI's dotenv reader gives back
 * each value unchanged. Throws, naming the variable, for a value it cannot carry: one with a line
 * break, one that ends in a backslash (the reader can take \' for an escaped quote and swallow the
 * next line), or one with both kinds of quote.
 */
export function formatEnvFile(entries: [string, string][]): string {
  return entries.map(([name, value]) => {
    if (/[\r\n]/.test(value)) throw new Error(`${name} has a line break in its value`);
    if (value.endsWith("\\")) throw new Error(`${name} ends in a backslash`);
    if (!value.includes("'")) return `${name}='${value}'\n`;
    if (!value.includes("`")) return `${name}=\`${value}\`\n`;
    throw new Error(`${name} holds both ' and \` quotes`);
  }).join("");
}
