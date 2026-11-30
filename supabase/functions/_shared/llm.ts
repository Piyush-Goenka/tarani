// The model behind /understand and /agent-step (plan > Backend shapes, Decisions 11): Claude
// Sonnet 5.5 by default (llm_claude.ts), Gemini with LLM_PROVIDER=gemini (llm_gemini.ts).
// Endpoint tests run checkStructuredOutputSchema on their schemas, and both adapters run it again
// before every call.
import { type Env, env as defaultEnv } from "./env.ts";
import { ProviderError } from "./http.ts";
import { claudeLlmFromEnv } from "./llm_claude.ts";
import { geminiLlmFromEnv } from "./llm_gemini.ts";

export type Effort = "low" | "medium" | "high";

/**
 * One structured-output call. `schema` must follow the structured-output rules: every object
 * closed with additionalProperties: false, every property listed in `required` (use anyOf with
 * {type: "null"} for optional values), and no oneOf, if/then, minimum/maximum or
 * minLength/maxLength. Endpoints validate the result against the full contract afterwards
 * (contractErrors in http.ts). Never pass sampling parameters (temperature, top_p, top_k):
 * Sonnet 5.5 rejects them.
 */
export interface LlmJsonRequest {
  system: string;
  user: string;
  schema: Record<string, unknown>;
  effort?: Effort;
  maxOutputTokens?: number;
  /** Sent before the text, e.g. the screenshot as { mime: "image/jpeg", b64 }. */
  images?: { mime: string; b64: string }[];
}

export interface Llm {
  json<T>(r: LlmJsonRequest): Promise<T>;
}

/** The placeholder from before CH-30: every call fails with ProviderError("unwired", 501). */
export class UnwiredLlm implements Llm {
  json<T>(_r: LlmJsonRequest): Promise<T> {
    return Promise.reject(new ProviderError("unwired", 501, "the LLM adapter is not wired yet (CH-30)"));
  }
}

/**
 * The configured model. LLM_PROVIDER "claude" (the default) is Claude Sonnet 5.5, with
 * ANTHROPIC_API_KEY (required) and CLAUDE_MODEL; "gemini" is Gemini, with GEMINI_API_KEY and
 * GEMINI_MODEL (both required). Throws when the provider is unknown or its settings are missing;
 * deps.ts calls this on first use, inside a handler, so the request still gets a JSON error.
 */
export function llmFromEnv(env: Env = defaultEnv): Llm {
  const provider = env("LLM_PROVIDER")?.toLowerCase() ?? "claude";
  switch (provider) {
    case "claude":
      return claudeLlmFromEnv(env);
    case "gemini":
      return geminiLlmFromEnv(env);
    default:
      throw new Error(`LLM_PROVIDER must be "claude" or "gemini", not "${provider}"`);
  }
}

// ---------------------------------------------------------------------------------------------
// The structured-output schema guard

/** Keywords a structured-output schema must not use (minItems is allowed up to 1). */
const BANNED_KEYWORDS = [
  "oneOf",
  "if",
  "then",
  "else",
  "not",
  "pattern",
  "minimum",
  "maximum",
  "exclusiveMinimum",
  "exclusiveMaximum",
  "multipleOf",
  "minLength",
  "maxLength",
  "maxItems",
];

/**
 * Checks a structured-output schema against the rules on LlmJsonRequest. Returns one line per
 * problem, such as `#/properties/a: maxLength is not allowed`, or [] when the schema follows the
 * rules. It reports every object without additionalProperties: false, every property its
 * object's `required` leaves out, every banned keyword (BANNED_KEYWORDS) and minItems above 1,
 * looking inside properties, items, prefixItems, anyOf, allOf, $defs and definitions. Endpoint
 * tests run it on their schemas, and the adapters run it before every call.
 */
export function checkStructuredOutputSchema(schema: Record<string, unknown>): string[] {
  const problems: string[] = [];
  checkNode(schema, "#", problems);
  return problems;
}

function checkNode(node: unknown, at: string, problems: string[]): void {
  if (!isRecord(node)) return;
  for (const keyword of BANNED_KEYWORDS) {
    if (keyword in node) problems.push(`${at}: ${keyword} is not allowed`);
  }
  if (typeof node.minItems === "number" && node.minItems > 1) problems.push(`${at}: minItems above 1 is not allowed`);
  const type = node.type;
  const isObject = type === "object" || (Array.isArray(type) && type.includes("object")) ||
    "properties" in node || "additionalProperties" in node;
  if (isObject) {
    if (node.additionalProperties !== false) problems.push(`${at}: object without additionalProperties: false`);
    const required = Array.isArray(node.required) ? node.required : [];
    for (const name of Object.keys(isRecord(node.properties) ? node.properties : {})) {
      if (!required.includes(name)) problems.push(`${at}: required does not list "${name}"`);
    }
  }
  for (const key of ["properties", "$defs", "definitions"]) {
    const children = node[key];
    if (!isRecord(children)) continue;
    for (const [name, child] of Object.entries(children)) {
      checkNode(child, `${at}/${key}/${pointerToken(name)}`, problems);
    }
  }
  for (const key of ["items", "prefixItems", "anyOf", "allOf"]) {
    const children = node[key];
    if (Array.isArray(children)) children.forEach((child, i) => checkNode(child, `${at}/${key}/${i}`, problems));
    else checkNode(children, `${at}/${key}`, problems);
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

/** A property name as one JSON Pointer segment (RFC 6901: "~" is "~0", "/" is "~1"). */
function pointerToken(name: string): string {
  return name.replaceAll("~", "~0").replaceAll("/", "~1");
}
