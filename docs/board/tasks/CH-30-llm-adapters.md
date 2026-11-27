---
id: CH-30
title: LLM adapters (Claude Sonnet 5.5 default, Gemini switch)
status: todo
priority: P0
lane: backend
suggested_owner: teammate-b
owner: none
estimate: M
depends_on: [CH-03]
owns_paths: [supabase/functions/_shared/llm.ts, supabase/functions/_shared/llm_claude.ts, supabase/functions/_shared/llm_gemini.ts, supabase/functions/_shared/gemini_schema.ts, supabase/functions/_shared/tests/llm_test.ts]
---

# CH-30: LLM adapters (Claude Sonnet 5.5 default, Gemini switch)

**Goal:** One `Llm.json<T>()` call that returns schema-valid JSON from Claude Sonnet 5.5 by default, or from Gemini 3.8 Flash when `LLM_PROVIDER=gemini`. It is used by `/understand` and `/agent-step`.

**Read first:**
- Plan: Global Constraints (Models), Decisions 11, Backend shapes (`Llm`, and the structured-output schema rules under it).
- **Before writing `llm_claude.ts`, load the `claude-api` skill with the Skill tool.** Read its TypeScript README (client, vision, prompt caching, stop reasons, refusal fallbacks) and the structured-outputs section of its tool-use file. Use only SDK calls the skill documents. Do not guess names.

**Files**
- Modify (replace the CH-03 stub): `supabase/functions/_shared/llm.ts` (`llmFromEnv`, `checkStructuredOutputSchema`)
- Create: `supabase/functions/_shared/llm_claude.ts`, `supabase/functions/_shared/llm_gemini.ts`, `supabase/functions/_shared/gemini_schema.ts`
- Test: `supabase/functions/_shared/tests/llm_test.ts`

The `@anthropic-ai/sdk` import is already declared in `deno.json` by CH-03.

**Interfaces**
- Consumes: `Llm`, `ProviderError`, `env` (CH-03).
- Produces:
```ts
type Effort = "low" | "medium" | "high";
export function checkStructuredOutputSchema(schema: Record<string, unknown>): string[]   // [] means it follows the rules
export function buildClaudeParams(r: LlmJsonRequest, model: string, defaultEffort: Effort)  // pure: returns the request body
export function parseClaudeMessage<T>(message: unknown): T                                  // pure: throws ProviderError on refusal, max_tokens or bad JSON
export class ClaudeLlm implements Llm {
  constructor(client: { beta: { messages: { create(params: unknown): Promise<unknown> } } }, model: string, defaultEffort: Effort)
}
export class GeminiLlm implements Llm { constructor(apiKey: string, model: string, fetchFn?: typeof fetch) }
export function toGeminiSchema(jsonSchema: Record<string, unknown>): Record<string, unknown>
export function llmFromEnv(env?: (name: string) => string | undefined): Llm   // LLM_PROVIDER: "claude" (default) | "gemini"
```
- **The client.** In production, `llmFromEnv` creates the client with `new Anthropic({ apiKey: env("ANTHROPIC_API_KEY") })` from `@anthropic-ai/sdk`. Tests pass a fake object with the same `beta.messages.create` shape, so no test touches the network.
  - Type the params and the reply with the SDK's exported beta Messages types, not hand-written interfaces. Check the type names against the installed SDK, and let the compiler point out any mistake.
- **The Claude request** (`buildClaudeParams`), sent with `client.beta.messages.create(params)`:
  - `model`: `CLAUDE_MODEL`, default `claude-sonnet-5-5`, exactly that string, with no date suffix.
  - `max_tokens: 16000`. That is the skill's non-streaming default, and it is a ceiling, not a cost.
  - `system: [{ type: "text", text: system, cache_control: { type: "ephemeral" } }]`. This caches the long, fixed system prompt; the minimum cacheable prefix on Sonnet 5.5 is 512 tokens. Nothing that changes per request goes into `system`.
  - `messages`: a single user message. Its content is the images first, each as `{ type: "image", source: { type: "base64", media_type, data } }`, then `{ type: "text", text: user }`.
  - `output_config: { effort: r.effort ?? defaultEffort, format: { type: "json_schema", schema: r.schema } }`.
  - `betas: ["server-side-fallback-2026-07-01"]` and `fallbacks: "default"`. If Sonnet 5.5 declines a request, the API retries it on a fallback model inside the same call.
  - No `thinking` field, because adaptive thinking is the default. Never send `temperature`, `top_p`, `top_k`, `tool_choice` or `tools`: Sonnet 5.5 returns a 400 for sampling parameters and for forced tool choice.
- **Parsing the reply** (`parseClaudeMessage`): check `stop_reason` before reading the content.
  - `"refusal"` throws `ProviderError("claude", 422, "refusal: <stop_details.category>")`. That means the whole fallback chain declined.
  - `"max_tokens"` throws `ProviderError("claude", 502, "max_tokens")`.
  - Otherwise, `JSON.parse` the concatenated `text` blocks, skipping `thinking` and `fallback` blocks.
  - On every call, log `usage.input_tokens`, `usage.cache_read_input_tokens` and `usage.output_tokens` to the console.
- **SDK errors:** catch them most specific first, as the skill shows, using the SDK's typed error classes, never string matching:
  - Rate limit: `ProviderError("claude", 429, ...)`.
  - Connection error: `ProviderError("claude", 503, ...)`.
  - Any other API error: `ProviderError("claude", <its status>, ...)`.
- **The schema guard:** before calling, `ClaudeLlm.json` runs `checkStructuredOutputSchema(r.schema)`. A non-empty result throws `ProviderError("claude", 500, "unsafe schema: ...")`, so a bad schema fails in tests, not on stage. `checkStructuredOutputSchema` reports:
  - Any object without `additionalProperties: false`.
  - Any object whose `required` does not list every property.
  - Any of the keywords `oneOf`, `if`, `then`, `else`, `not`, `pattern`, `minimum`, `maximum`, `exclusiveMinimum`, `exclusiveMaximum`, `multipleOf`, `minLength`, `maxLength` or `maxItems`, and `minItems` above 1.
- **Effort:** `/understand` passes `"low"` and `/agent-step` passes `"medium"`. The env vars `CLAUDE_UNDERSTAND_EFFORT` and `CLAUDE_AGENT_EFFORT` override them (CH-32, CH-33).
- **The Gemini switch:** do this part last. It may be skipped if time is short; `llmFromEnv` then rejects `gemini` with a clear error.
  - The request is `POST https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`, with the `x-goog-api-key` header.
  - The body has `systemInstruction`, the user `contents` (images as `inline_data`), and `generationConfig.responseMimeType: "application/json"`. It also has the schema: `responseJsonSchema` if the current API accepts it, otherwise `responseSchema: toGeminiSchema(schema)`.
  - `GEMINI_MODEL` must be pinned to the exact id that `GET /v1beta/models` lists, never a Gemini 2.5 name.
  - Gemini ignores `effort`.
  - Google may use free-tier Gemini data to improve its products, so the demo uses placeholder names and addresses only.

**Steps**
- [ ] 1. Write the failing `llm_test.ts`. A fake client records the params, and `fetchFn` is mocked for Gemini:
```ts
Deno.test("claude params: model, cached system, schema, effort, fallbacks", () => {
  const p = buildClaudeParams({ system: "S", user: "U", schema: SMALL, effort: "low" }, "claude-sonnet-5-5", "medium");
  assertEquals(p.model, "claude-sonnet-5-5"); assertEquals(p.system[0].cache_control, { type: "ephemeral" });
  assertEquals(p.output_config, { effort: "low", format: { type: "json_schema", schema: SMALL } });
  assertEquals(p.betas, ["server-side-fallback-2026-07-01"]); assertEquals(p.fallbacks, "default");
  for (const k of ["temperature", "top_p", "top_k", "thinking", "tool_choice", "tools"]) assertEquals(k in p, false); });
Deno.test("claude params put images before the text", ...);
Deno.test("claude params fall back to the default effort", ...);          // no r.effort -> defaultEffort
Deno.test("parse returns JSON from text blocks and skips thinking", ...);
Deno.test("parse turns a refusal into ProviderError 422", ...);
Deno.test("parse turns max_tokens into ProviderError", ...);
Deno.test("ClaudeLlm calls beta.messages.create once with the built params", ...);
Deno.test("ClaudeLlm rejects an unsafe schema before calling", ...);      // a schema with oneOf -> throws, the fake is never called
Deno.test("checkStructuredOutputSchema finds open objects and banned keywords", () =>
  assertEquals(checkStructuredOutputSchema({ type: "object", properties: { a: { type: "string", maxLength: 3 } } }).length, 3));
Deno.test("llmFromEnv defaults to claude", ...);                          // LLM_PROVIDER unset -> ClaudeLlm; "gemini" -> GeminiLlm
Deno.test("gemini sends the schema and parses JSON", ...);                // mocked fetch
```
  The `checkStructuredOutputSchema` test expects three findings: the object is open, `a` is not required, and `maxLength` is used.
- [ ] 2. Run `cd supabase/functions && deno task test`. Expected: FAIL. Implement the files, then run again. Expected: PASS.
- [ ] 3. Live check, with the human's key set as a secret and never written to a file:
  1. Call `llmFromEnv().json(...)` twice from a small throwaway script. Use a system prompt longer than 512 tokens (the draft `/understand` prompt works) and a tiny schema.
  2. Record the latency of both calls in the Log.
  3. Check the second call's log line. Expected: `cache_read_input_tokens` above 0.

  Delete the script afterwards. Note for the team: the Claude API needs an Anthropic Console API key with credits. A Claude chat subscription does not cover API usage.
- [ ] 4. Ask the human to approve the commit `feat(backend): claude sonnet 5.5 json adapter with gemini switch`.

**Done when**
- `deno task test` passes.
- The live check shows a cache hit on the second call.

## Log
