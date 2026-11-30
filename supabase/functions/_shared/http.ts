// HTTP helpers every Edge Function shares: JSON responses, the error envelope (ErrorBody), and
// request validation against the contract schemas synced into ./contracts/.
import { Ajv2020, type AnySchema, type ErrorObject, type ValidateFunction } from "ajv";
// ajv-formats is CommonJS: Deno types its default import as the module namespace, so cast it once.
import addFormatsImport, { type FormatsPlugin } from "ajv-formats";
import type {
  AgentAction,
  AgentStepRequest,
  AgentStepResponse,
  DailyDigestRequest,
  DailyDigestResponse,
  ErrorBody,
  FamilyFeedResponse,
  FamilyJoinRequest,
  FamilyJoinResponse,
  FamilyTokenRequest,
  FamilyTokenResponse,
  LogActionResponse,
  LogEvent,
  PairRequest,
  PairResponse,
  ScreenNode,
  ScreenSnapshot,
  SttRequest,
  SttResponse,
  TtsRequest,
  TtsResponse,
  UnderstandRequest,
  UnderstandResponse,
} from "./contracts/types.ts";
// Static JSON imports, so `supabase functions deploy` bundles the schemas with each function.
import agentAction from "./contracts/agent-action.schema.json" with { type: "json" };
import agentStep from "./contracts/agent-step.schema.json" with { type: "json" };
import common from "./contracts/common.schema.json" with { type: "json" };
import dailyDigest from "./contracts/daily-digest.schema.json" with { type: "json" };
import error from "./contracts/error.schema.json" with { type: "json" };
import familyFeed from "./contracts/family-feed.schema.json" with { type: "json" };
import familyJoin from "./contracts/family-join.schema.json" with { type: "json" };
import familyToken from "./contracts/family-token.schema.json" with { type: "json" };
import logEvent from "./contracts/log-event.schema.json" with { type: "json" };
import pair from "./contracts/pair.schema.json" with { type: "json" };
import screenSnapshot from "./contracts/screen-snapshot.schema.json" with { type: "json" };
import stt from "./contracts/stt.schema.json" with { type: "json" };
import tts from "./contracts/tts.schema.json" with { type: "json" };
import understand from "./contracts/understand.schema.json" with { type: "json" };

const addFormats = addFormatsImport as unknown as FormatsPlugin;

// ---------------------------------------------------------------------------------------------
// Errors

/** An error with an HTTP status and an ErrorBody code; errorResponse sends it as is. */
export class HttpError extends Error {
  constructor(public status: number, public code: string, message: string) {
    super(message);
    this.name = "HttpError";
  }
}

/** A failed call to a model or speech provider. errorResponse turns it into 502 (or 429). */
export class ProviderError extends Error {
  constructor(public provider: string, public status: number, message: string) {
    super(message);
    this.name = "ProviderError";
  }
}

// ---------------------------------------------------------------------------------------------
// Responses

/** A JSON response. `headers` are added to the JSON content type. */
export function json(status: number, body: unknown, headers?: HeadersInit): Response {
  const all = new Headers(headers);
  all.set("content-type", "application/json; charset=utf-8");
  return new Response(JSON.stringify(body), { status, headers: all });
}

function errorBody(status: number, code: ErrorBody["error"]["code"], message: string): Response {
  return json(status, { error: { code, message: clip(message, 500) } } satisfies ErrorBody);
}

/**
 * The ErrorBody response for anything a handler throws: an HttpError keeps its status and code,
 * a ProviderError becomes 502 provider_error (429 rate_limited when the provider said 429), and
 * anything else becomes 500 internal with a generic message; the details go to the function log.
 */
export function errorResponse(err: unknown): Response {
  if (err instanceof HttpError) {
    return json(err.status, { error: { code: err.code, message: clip(err.message, 500) } });
  }
  if (err instanceof ProviderError) {
    console.error(`provider error: ${err.provider} ${err.status}: ${err.message}`);
    const message = `${err.provider}: ${err.message}`;
    return err.status === 429 ? errorBody(429, "rate_limited", message) : errorBody(502, "provider_error", message);
  }
  console.error("internal error:", err);
  return errorBody(500, "internal", "internal error");
}

// ---------------------------------------------------------------------------------------------
// Contract validation

/** The $id of contracts/schemas/<name>.schema.json is SCHEMA_BASE + "<name>.schema.json". */
export const SCHEMA_BASE = "https://cohelper.example/schemas/";

/**
 * Every synced schema, by name. All of them go into one Ajv instance, so the relative cross-file
 * $refs (such as "common.schema.json#/$defs/Lang") resolve. When contracts/schemas/ gains or
 * loses a schema, add or remove it here too: http_test.ts fails until this matches the copies.
 */
export const CONTRACT_SCHEMAS: Readonly<Record<string, AnySchema>> = {
  "agent-action": agentAction,
  "agent-step": agentStep,
  common,
  "daily-digest": dailyDigest,
  error,
  "family-feed": familyFeed,
  "family-join": familyJoin,
  "family-token": familyToken,
  "log-event": logEvent,
  pair,
  "screen-snapshot": screenSnapshot,
  stt,
  tts,
  understand,
};

/** The contract type for each schema's request, response, action or snapshot definition. */
export interface ContractTypes {
  stt: { request: SttRequest; response: SttResponse };
  tts: { request: TtsRequest; response: TtsResponse };
  understand: { request: UnderstandRequest; response: UnderstandResponse };
  "agent-step": { request: AgentStepRequest; response: AgentStepResponse };
  "agent-action": { action: AgentAction };
  "screen-snapshot": { snapshot: ScreenSnapshot; node: ScreenNode };
  "log-event": { request: LogEvent; response: LogActionResponse };
  pair: { request: PairRequest; response: PairResponse };
  "family-feed": { response: FamilyFeedResponse };
  "family-join": { request: FamilyJoinRequest; response: FamilyJoinResponse };
  "family-token": { request: FamilyTokenRequest; response: FamilyTokenResponse };
  "daily-digest": { request: DailyDigestRequest; response: DailyDigestResponse };
  error: { response: ErrorBody };
}

let ajv: Ajv2020 | undefined;

/** One Ajv for every schema (strict, allErrors, with formats), built on first use. */
function contractAjv(): Ajv2020 {
  if (!ajv) {
    const instance = new Ajv2020({ strict: true, allErrors: true });
    addFormats(instance);
    for (const schema of Object.values(CONTRACT_SCHEMAS)) instance.addSchema(schema);
    ajv = instance;
  }
  return ajv;
}

/** One line per Ajv error, such as `/speed must be <= 1.2`. */
function describe(e: ErrorObject): string {
  const at = e.instancePath || "(root)";
  const params = e.params as Record<string, unknown>;
  switch (e.keyword) {
    case "additionalProperties":
      return `${at} must not have the property "${params.additionalProperty}"`;
    case "enum":
      return `${at} must be one of ${(params.allowedValues as unknown[]).map((v) => JSON.stringify(v)).join(", ")}`;
    case "const":
      return `${at} must be ${JSON.stringify(params.allowedValue)}`;
    default:
      return `${at} ${e.message ?? "is invalid"}`;
  }
}

/**
 * Validates `value` against $defs/<def> of <schema>.schema.json. Returns one line per problem,
 * or [] when the value is valid. Endpoints use it to check model output against the full
 * contract. Throws a plain Error (a server bug, so a 500) when the schema or def does not exist.
 */
export function contractErrors(schema: string, def: string, value: unknown): string[] {
  const ref = `${SCHEMA_BASE}${schema}.schema.json#/$defs/${def}`;
  let validate: ValidateFunction | undefined;
  try {
    validate = contractAjv().getSchema(ref);
  } catch (e) {
    throw new Error(`cannot compile contract schema ${ref}: ${(e as Error).message}`);
  }
  if (!validate) throw new Error(`no contract schema at ${ref}`);
  if (validate(value)) return [];
  return [...new Set((validate.errors ?? []).map(describe))];
}

/**
 * Reads the request body as JSON and validates it against $defs/<def> of <schema>.schema.json.
 * Throws HttpError(400, "bad_request", <the problems>) when the body is not JSON or breaks the
 * schema. With a known schema and def the result is typed, e.g. readJson(req, "stt", "request")
 * is an SttRequest; readJson<T>(req, schema, def) also works.
 */
export function readJson<S extends keyof ContractTypes, D extends keyof ContractTypes[S]>(
  req: Request,
  schema: S,
  def: D,
): Promise<ContractTypes[S][D]>;
export function readJson<T>(req: Request, schema: string, def: string): Promise<T>;
export async function readJson(req: Request, schema: string, def: string): Promise<unknown> {
  let body: unknown;
  try {
    body = await req.json();
  } catch {
    throw new HttpError(400, "bad_request", "the request body is not valid JSON");
  }
  const problems = contractErrors(schema, def, body);
  if (problems.length > 0) throw new HttpError(400, "bad_request", clip(problems.join("; "), 1000));
  return body;
}

function clip(s: string, max: number): string {
  return s.length <= max ? s : `${s.slice(0, max - 3)}...`;
}
