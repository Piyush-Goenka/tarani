// The LLM adapters (CH-30): the structured-output schema guard, the Claude request and reply,
// the Gemini switch and llmFromEnv. No test touches the network: Claude gets a fake client with
// the SDK's beta.messages.create shape, and Gemini gets a mocked fetchFn.
import Anthropic from "@anthropic-ai/sdk";
import { assert, assertEquals, assertInstanceOf, assertRejects, assertThrows } from "@std/assert";
import { envFrom } from "../env.ts";
import { ProviderError } from "../http.ts";
import { checkStructuredOutputSchema, llmFromEnv, type LlmJsonRequest } from "../llm.ts";
import { buildClaudeParams, type ClaudeClient, ClaudeLlm, parseClaudeMessage } from "../llm_claude.ts";
import { GeminiLlm } from "../llm_gemini.ts";

type BetaMessage = Anthropic.Beta.BetaMessage;
type ClaudeParams = Anthropic.Beta.MessageCreateParamsNonStreaming;

/** A tiny schema that follows the structured-output rules. */
const SMALL = {
  type: "object",
  additionalProperties: false,
  required: ["say"],
  properties: { say: { type: "string" } },
};

const REQUEST: LlmJsonRequest = { system: "S", user: "U", schema: SMALL, effort: "low" };

// ---------------------------------------------------------------------------------------------
// The schema guard

Deno.test("checkStructuredOutputSchema finds open objects and banned keywords", () =>
  assertEquals(
    checkStructuredOutputSchema({ type: "object", properties: { a: { type: "string", maxLength: 3 } } }).length,
    3,
  ));

Deno.test("checkStructuredOutputSchema names each problem and where it is", () =>
  assertEquals(checkStructuredOutputSchema({ type: "object", properties: { a: { type: "string", maxLength: 3 } } }), [
    "#: object without additionalProperties: false",
    '#: required does not list "a"',
    "#/properties/a: maxLength is not allowed",
  ]));

Deno.test("checkStructuredOutputSchema accepts a schema that follows the rules", () =>
  assertEquals(
    checkStructuredOutputSchema({
      type: "object",
      additionalProperties: false,
      required: ["say", "lang", "steps", "pick", "note"],
      properties: {
        say: { type: "string", description: "one short sentence" },
        lang: { type: "string", enum: ["hi", "en"] },
        steps: { type: "array", minItems: 1, items: { $ref: "#/$defs/Step" } },
        pick: { anyOf: [{ type: "integer" }, { type: "null" }] },
        note: { type: ["string", "null"], format: "date-time" },
      },
      $defs: {
        Step: {
          type: "object",
          additionalProperties: false,
          required: ["kind"],
          properties: { kind: { const: "tap" } },
        },
      },
    }),
    [],
  ));

Deno.test("checkStructuredOutputSchema reports every banned keyword, and minItems only above 1", () => {
  const banned = [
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
  for (const keyword of banned) {
    assertEquals(
      checkStructuredOutputSchema({ type: "string", [keyword]: 1 }),
      [`#: ${keyword} is not allowed`],
      keyword,
    );
  }
  assertEquals(checkStructuredOutputSchema({ type: "array", items: { type: "string" }, minItems: 0 }), []);
  assertEquals(checkStructuredOutputSchema({ type: "array", items: { type: "string" }, minItems: 1 }), []);
  assertEquals(checkStructuredOutputSchema({ type: "array", items: { type: "string" }, minItems: 2 }), [
    "#: minItems above 1 is not allowed",
  ]);
});

Deno.test("checkStructuredOutputSchema looks inside properties, items, anyOf and $defs", () =>
  assertEquals(
    checkStructuredOutputSchema({
      type: "object",
      additionalProperties: false,
      required: ["list", "maybe"],
      properties: {
        list: { type: "array", items: { type: "object", properties: {} } },
        maybe: { anyOf: [{ type: "string", pattern: "^a$" }, { type: "null" }] },
      },
      $defs: { Open: { type: "object", additionalProperties: true, properties: {} } },
    }),
    [
      "#/properties/list/items: object without additionalProperties: false",
      "#/properties/maybe/anyOf/0: pattern is not allowed",
      "#/$defs/Open: object without additionalProperties: false",
    ],
  ));

Deno.test("checkStructuredOutputSchema treats a property called pattern as a name, not a keyword", () =>
  assertEquals(
    checkStructuredOutputSchema({
      type: "object",
      additionalProperties: false,
      required: ["pattern"],
      properties: { pattern: { type: "string" } },
    }),
    [],
  ));

// ---------------------------------------------------------------------------------------------
// The Claude request

Deno.test("claude params: model, cached system, schema, effort, fallbacks", () => {
  const p = buildClaudeParams(REQUEST, "claude-sonnet-5-5", "medium");
  assertEquals(p.model, "claude-sonnet-5-5");
  assertEquals(p.max_tokens, 16000);
  assertEquals(p.system, [{ type: "text", text: "S", cache_control: { type: "ephemeral" } }]);
  assertEquals(p.output_config, { effort: "low", format: { type: "json_schema", schema: SMALL } });
  assertEquals(p.betas, ["server-side-fallback-2026-07-01"]);
  assertEquals(p.fallbacks, "default");
  for (const k of ["temperature", "top_p", "top_k", "thinking", "tool_choice", "tools"]) assertEquals(k in p, false, k);
  assertEquals(Object.keys(p).sort(), [
    "betas",
    "fallbacks",
    "max_tokens",
    "messages",
    "model",
    "output_config",
    "system",
  ]);
});

Deno.test("claude params put images before the text", () => {
  const p = buildClaudeParams(
    { ...REQUEST, images: [{ mime: "image/jpeg", b64: "AAAA" }, { mime: "image/png", b64: "BBBB" }] },
    "claude-sonnet-5-5",
    "medium",
  );
  assertEquals(p.messages, [{
    role: "user",
    content: [
      { type: "image", source: { type: "base64", media_type: "image/jpeg", data: "AAAA" } },
      { type: "image", source: { type: "base64", media_type: "image/png", data: "BBBB" } },
      { type: "text", text: "U" },
    ],
  }]);
  assertEquals(buildClaudeParams(REQUEST, "claude-sonnet-5-5", "medium").messages, [
    { role: "user", content: [{ type: "text", text: "U" }] },
  ]);
});

Deno.test("claude params fall back to the default effort", () => {
  const p = buildClaudeParams({ system: "S", user: "U", schema: SMALL }, "claude-sonnet-5-5", "medium");
  assertEquals(p.output_config?.effort, "medium");
});

Deno.test("claude params take maxOutputTokens as max_tokens when given", () =>
  assertEquals(
    buildClaudeParams({ ...REQUEST, maxOutputTokens: 2000 }, "claude-sonnet-5-5", "medium").max_tokens,
    2000,
  ));

Deno.test("claude params reject an image type Claude cannot read", () => {
  const e = assertThrows(
    () =>
      buildClaudeParams({ ...REQUEST, images: [{ mime: "image/bmp", b64: "AAAA" }] }, "claude-sonnet-5-5", "medium"),
    ProviderError,
    "unsupported image type: image/bmp",
  );
  assertEquals([e.provider, e.status], ["claude", 500]);
});

// ---------------------------------------------------------------------------------------------
// The Claude reply

/** A BetaMessage with the given content; every other field is a plain default unless overridden. */
function reply(content: BetaMessage["content"], over: Partial<BetaMessage> = {}): BetaMessage {
  return {
    id: "msg_test",
    type: "message",
    role: "assistant",
    model: "claude-sonnet-5-5",
    content,
    stop_reason: "end_turn",
    stop_sequence: null,
    stop_details: null,
    container: null,
    context_management: null,
    diagnostics: null,
    usage: {
      input_tokens: 12,
      cache_read_input_tokens: 600,
      cache_creation_input_tokens: 0,
      output_tokens: 7,
      cache_creation: null,
      fallback_credit: null,
      inference_geo: null,
      iterations: null,
      output_tokens_details: null,
      server_tool_use: null,
      service_tier: "standard",
      speed: null,
    },
    ...over,
  };
}

const text = (t: string): Anthropic.Beta.BetaTextBlock => ({ type: "text", text: t, citations: null });
const thinking: Anthropic.Beta.BetaThinkingBlock = { type: "thinking", thinking: "", signature: "sig" };
const fallback: Anthropic.Beta.BetaFallbackBlock = {
  type: "fallback",
  from: { model: "claude-sonnet-5-5" },
  to: { model: "claude-sonnet-5" },
  trigger: { type: "refusal", category: "cyber" },
};

const refusal = (category: Anthropic.Beta.BetaRefusalStopDetails["category"]): Partial<BetaMessage> => ({
  stop_reason: "refusal",
  stop_details: {
    type: "refusal",
    category,
    explanation: null,
    fallback_credit_token: null,
    fallback_has_prefill_claim: null,
    recommended_model: null,
  },
});

Deno.test("parse returns JSON from text blocks and skips thinking", () => {
  assertEquals(parseClaudeMessage(reply([thinking, text('{"say":'), text('"hi"}')])), { say: "hi" });
  assertEquals(parseClaudeMessage(reply([fallback, thinking, text('{"say":"hi"}')])), { say: "hi" });
});

Deno.test("parse turns a refusal into ProviderError 422", () => {
  const e = assertThrows(() => parseClaudeMessage(reply([], refusal("cyber"))), ProviderError, "refusal: cyber");
  assertEquals([e.provider, e.status], ["claude", 422]);
  assertThrows(() => parseClaudeMessage(reply([], refusal(null))), ProviderError, "refusal: unspecified");
});

Deno.test("parse turns max_tokens into ProviderError", () => {
  const e = assertThrows(
    () => parseClaudeMessage(reply([text('{"say":"h')], { stop_reason: "max_tokens" })),
    ProviderError,
    "max_tokens",
  );
  assertEquals([e.provider, e.status], ["claude", 502]);
});

Deno.test("parse turns a reply that is not JSON into ProviderError 502", () => {
  for (const content of [[text("Sure! Here it is.")], [thinking]]) {
    const e = assertThrows(() => parseClaudeMessage(reply(content)), ProviderError, "not JSON");
    assertEquals([e.provider, e.status], ["claude", 502]);
  }
});

// ---------------------------------------------------------------------------------------------
// ClaudeLlm, with a fake client

/** A fake SDK client that records every request and answers with `answer` (a message or an error). */
function fakeClaude(answer: BetaMessage | Error): { client: ClaudeClient; calls: ClaudeParams[] } {
  const calls: ClaudeParams[] = [];
  const client: ClaudeClient = {
    beta: {
      messages: {
        create(params) {
          calls.push(params);
          return answer instanceof Error ? Promise.reject(answer) : Promise.resolve(answer);
        },
      },
    },
  };
  return { client, calls };
}

/** Runs fn with console.log captured; returns the logged lines. */
async function captureLog(fn: () => Promise<unknown>): Promise<string[]> {
  const lines: string[] = [];
  const original = console.log;
  console.log = (...args: unknown[]) => lines.push(args.map(String).join(" "));
  try {
    await fn();
  } finally {
    console.log = original;
  }
  return lines;
}

Deno.test("ClaudeLlm calls beta.messages.create once with the built params", async () => {
  const { client, calls } = fakeClaude(reply([text('{"say":"hi"}')]));
  const llm = new ClaudeLlm(client, "claude-sonnet-5-5", "medium");
  assertEquals(await llm.json<{ say: string }>(REQUEST), { say: "hi" });
  assertEquals(calls, [buildClaudeParams(REQUEST, "claude-sonnet-5-5", "medium")]);
});

Deno.test("ClaudeLlm logs input, cache read and output tokens on every call", async () => {
  const { client } = fakeClaude(reply([text('{"say":"hi"}')]));
  const lines = await captureLog(() => new ClaudeLlm(client, "claude-sonnet-5-5", "medium").json(REQUEST));
  assert(
    lines.some((l) =>
      l.includes("input_tokens=12") && l.includes("cache_read_input_tokens=600") && l.includes("output_tokens=7")
    ),
    lines.join("\n"),
  );
  const refused = fakeClaude(reply([], refusal("bio")));
  const refusedLines = await captureLog(() =>
    assertRejects(() => new ClaudeLlm(refused.client, "claude-sonnet-5-5", "medium").json(REQUEST), ProviderError)
  );
  assert(refusedLines.some((l) => l.includes("cache_read_input_tokens=600")), refusedLines.join("\n"));
});

Deno.test("ClaudeLlm rejects an unsafe schema before calling", async () => {
  const { client, calls } = fakeClaude(reply([text('{"say":"hi"}')]));
  const llm = new ClaudeLlm(client, "claude-sonnet-5-5", "medium");
  const schema = { ...SMALL, properties: { say: { oneOf: [{ type: "string" }, { type: "null" }] } } };
  const e = await assertRejects(
    () => llm.json({ ...REQUEST, schema }),
    ProviderError,
    "unsafe schema: #/properties/say: oneOf",
  );
  assertEquals([e.provider, e.status], ["claude", 500]);
  assertEquals(calls.length, 0);
});

Deno.test("ClaudeLlm turns SDK errors into ProviderError, most specific first", async () => {
  const cases: [Error, number][] = [
    [new Anthropic.RateLimitError(429, undefined, "slow down", new Headers()), 429],
    [new Anthropic.APIConnectionError({ message: "offline" }), 503],
    [new Anthropic.APIConnectionTimeoutError(), 503],
    [new Anthropic.AuthenticationError(401, undefined, "bad key", new Headers()), 401],
    [new Anthropic.InternalServerError(529, undefined, "overloaded", new Headers()), 529],
  ];
  for (const [error, status] of cases) {
    const e = await assertRejects(
      () => new ClaudeLlm(fakeClaude(error).client, "m", "low").json(REQUEST),
      ProviderError,
    );
    assertEquals([e.provider, e.status], ["claude", status], error.name);
  }
  const bug = new TypeError("a bug, not a provider failure");
  const thrown = await assertRejects(() => new ClaudeLlm(fakeClaude(bug).client, "m", "low").json(REQUEST));
  assertEquals(thrown, bug);
});

// ---------------------------------------------------------------------------------------------
// The Gemini switch, with a mocked fetchFn

/** A generateContent reply with the given parts and finish reason. */
function geminiReply(parts: { text: string; thought?: boolean }[], finishReason = "STOP"): unknown {
  return {
    candidates: [{ content: { role: "model", parts }, finishReason }],
    usageMetadata: {
      promptTokenCount: 30,
      cachedContentTokenCount: 20,
      candidatesTokenCount: 5,
      thoughtsTokenCount: 9,
    },
  };
}

/** A mocked fetchFn that records each request and answers with `answer`, or throws it if it is an Error. */
function fakeFetch(
  answer: Response | Error,
): { fetchFn: typeof fetch; requests: { url: string; init: RequestInit }[] } {
  const requests: { url: string; init: RequestInit }[] = [];
  const fetchFn: typeof fetch = (input, init) => {
    requests.push({ url: String(input), init: init ?? {} });
    return answer instanceof Error ? Promise.reject(answer) : Promise.resolve(answer.clone());
  };
  return { fetchFn, requests };
}

const jsonResponse = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });

Deno.test("gemini sends the schema and parses JSON", async () => {
  const { fetchFn, requests } = fakeFetch(jsonResponse(geminiReply([{ text: '{"say":"hi"}' }])));
  const llm = new GeminiLlm("test-key", "gemini-test-model", fetchFn);
  const out = await llm.json<{ say: string }>({ ...REQUEST, images: [{ mime: "image/jpeg", b64: "AAAA" }] });
  assertEquals(out, { say: "hi" });
  assertEquals(requests.length, 1);
  const { url, init } = requests[0];
  assertEquals(url, "https://generativelanguage.googleapis.com/v1beta/models/gemini-test-model:generateContent");
  assertEquals(init.method, "POST");
  const headers = new Headers(init.headers);
  assertEquals([headers.get("x-goog-api-key"), headers.get("content-type")], ["test-key", "application/json"]);
  assertEquals(JSON.parse(String(init.body)), {
    systemInstruction: { parts: [{ text: "S" }] },
    contents: [{ role: "user", parts: [{ inlineData: { mimeType: "image/jpeg", data: "AAAA" } }, { text: "U" }] }],
    generationConfig: { responseMimeType: "application/json", responseJsonSchema: SMALL, maxOutputTokens: 16000 },
  });
});

Deno.test("gemini joins the text parts and skips thought parts", async () => {
  const parts = [{ text: "thinking out loud", thought: true }, { text: '{"say":' }, { text: '"hi"}' }];
  const { fetchFn } = fakeFetch(jsonResponse(geminiReply(parts)));
  assertEquals(await new GeminiLlm("test-key", "gemini-test-model", fetchFn).json(REQUEST), { say: "hi" });
});

Deno.test("gemini accepts the model name as GET /v1beta/models lists it", async () => {
  const { fetchFn, requests } = fakeFetch(jsonResponse(geminiReply([{ text: '{"say":"hi"}' }])));
  await new GeminiLlm("test-key", "models/gemini-test-model", fetchFn).json(REQUEST);
  assertEquals(
    requests[0].url,
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-test-model:generateContent",
  );
});

Deno.test("gemini logs input, cached and output tokens on every call", async () => {
  const { fetchFn } = fakeFetch(jsonResponse(geminiReply([{ text: '{"say":"hi"}' }])));
  const lines = await captureLog(() => new GeminiLlm("test-key", "gemini-test-model", fetchFn).json(REQUEST));
  assert(
    lines.some((l) =>
      l.includes("input_tokens=30") && l.includes("cache_read_input_tokens=20") && l.includes("output_tokens=14")
    ),
    lines.join("\n"),
  );
});

Deno.test("gemini turns blocks, cut-offs and HTTP errors into ProviderError", async () => {
  const cases: [Response | Error, number, string][] = [
    [jsonResponse({ promptFeedback: { blockReason: "SAFETY" } }), 422, "refusal: prompt blocked (SAFETY)"],
    [jsonResponse(geminiReply([], "SAFETY")), 422, "refusal: SAFETY"],
    [jsonResponse(geminiReply([{ text: '{"say":"h' }], "MAX_TOKENS")), 502, "max_tokens"],
    [jsonResponse(geminiReply([{ text: "Sure! Here it is." }])), 502, "not JSON"],
    [jsonResponse({ candidates: [] }), 502, "no candidates"],
    [
      jsonResponse({ error: { code: 429, message: "Resource exhausted", status: "RESOURCE_EXHAUSTED" } }, 429),
      429,
      "Resource exhausted",
    ],
    [
      jsonResponse({ error: { code: 400, message: "Invalid JSON payload", status: "INVALID_ARGUMENT" } }, 400),
      400,
      "Invalid JSON payload",
    ],
    [new Response("upstream timeout", { status: 504 }), 504, "upstream timeout"],
    [new TypeError("error sending request: connection refused"), 503, "connection refused"],
  ];
  for (const [answer, status, message] of cases) {
    const llm = new GeminiLlm("test-key", "gemini-test-model", fakeFetch(answer).fetchFn);
    const e = await assertRejects(() => llm.json(REQUEST), ProviderError, message);
    assertEquals([e.provider, e.status], ["gemini", status], message);
  }
});

Deno.test("GeminiLlm rejects an unsafe schema before calling", async () => {
  const { fetchFn, requests } = fakeFetch(jsonResponse(geminiReply([{ text: '{"say":"hi"}' }])));
  const schema = { type: "object", properties: { say: { type: "string" } } };
  const e = await assertRejects(
    () => new GeminiLlm("test-key", "gemini-test-model", fetchFn).json({ ...REQUEST, schema }),
    ProviderError,
    "unsafe schema",
  );
  assertEquals([e.provider, e.status], ["gemini", 500]);
  assertEquals(requests.length, 0);
});

// ---------------------------------------------------------------------------------------------
// llmFromEnv

Deno.test("llmFromEnv defaults to claude", () => {
  const llm = llmFromEnv(envFrom({ ANTHROPIC_API_KEY: "test-key" }));
  assertInstanceOf(llm, ClaudeLlm);
  assertEquals([llm.model, llm.defaultEffort], ["claude-sonnet-5-5", "medium"]);
  const pinned = llmFromEnv(
    envFrom({ LLM_PROVIDER: "claude", ANTHROPIC_API_KEY: "test-key", CLAUDE_MODEL: "claude-test-model" }),
  );
  assertInstanceOf(pinned, ClaudeLlm);
  assertEquals(pinned.model, "claude-test-model");
  const gemini = llmFromEnv(
    envFrom({ LLM_PROVIDER: "gemini", GEMINI_API_KEY: "test-key", GEMINI_MODEL: "gemini-test-model" }),
  );
  assertInstanceOf(gemini, GeminiLlm);
  assertEquals(gemini.model, "gemini-test-model");
});

Deno.test("llmFromEnv fails clearly without a key or model, or with an unknown provider", () => {
  assertThrows(() => llmFromEnv(envFrom({})), Error, "ANTHROPIC_API_KEY is not set");
  assertThrows(
    () => llmFromEnv(envFrom({ LLM_PROVIDER: "gemini", GEMINI_MODEL: "gemini-test-model" })),
    Error,
    "GEMINI_API_KEY is not set",
  );
  // No default Gemini model: it must be pinned to an exact id from GET /v1beta/models.
  assertThrows(
    () => llmFromEnv(envFrom({ LLM_PROVIDER: "gemini", GEMINI_API_KEY: "test-key" })),
    Error,
    "GEMINI_MODEL is not set",
  );
  assertThrows(
    () => llmFromEnv(envFrom({ LLM_PROVIDER: "other", ANTHROPIC_API_KEY: "test-key" })),
    Error,
    "LLM_PROVIDER",
  );
});
