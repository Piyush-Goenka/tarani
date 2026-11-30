// The Gemini switch (CH-30; plan > Global Constraints > Models): with LLM_PROVIDER=gemini, the
// same structured-output call goes to Gemini's REST generateContent. The schema goes in as JSON
// Schema (generationConfig.responseJsonSchema), so it needs no conversion. Gemini ignores effort.
// Google may use free-tier Gemini data to improve its products, so a demo on Gemini uses
// placeholder names and addresses only.
import { type Env, requireEnv } from "./env.ts";
import { ProviderError } from "./http.ts";
import { checkStructuredOutputSchema, type Llm, type LlmJsonRequest } from "./llm.ts";

const API = "https://generativelanguage.googleapis.com/v1beta/models";

/** The same output ceiling as the Claude adapter. A ceiling, not a cost. */
const MAX_OUTPUT_TOKENS = 16000;

/** The parts of a generateContent reply this adapter reads. */
interface GeminiReply {
  candidates?: { content?: { parts?: { text?: string; thought?: boolean }[] }; finishReason?: string }[];
  promptFeedback?: { blockReason?: string };
  usageMetadata?: {
    promptTokenCount?: number;
    cachedContentTokenCount?: number;
    candidatesTokenCount?: number;
    thoughtsTokenCount?: number;
  };
}

/** Gemini through REST generateContent, one structured-output call per json(). */
export class GeminiLlm implements Llm {
  /** `model` is an exact id from GET /v1beta/models, with or without its "models/" prefix. */
  constructor(
    private readonly apiKey: string,
    readonly model: string,
    private readonly fetchFn: typeof fetch = (input, init) => fetch(input, init),
  ) {}

  async json<T>(r: LlmJsonRequest): Promise<T> {
    // The same guard as Claude, so a schema behaves the same whichever provider is switched on.
    const problems = checkStructuredOutputSchema(r.schema);
    if (problems.length > 0) throw new ProviderError("gemini", 500, `unsafe schema: ${problems.join("; ")}`);
    const url = `${API}/${this.model.replace(/^models\//, "")}:generateContent`;
    let res: Response;
    try {
      res = await this.fetchFn(url, {
        method: "POST",
        headers: { "content-type": "application/json", "x-goog-api-key": this.apiKey },
        body: JSON.stringify(geminiBody(r)),
      });
    } catch (e) {
      throw new ProviderError("gemini", 503, `connection error: ${e instanceof Error ? e.message : String(e)}`);
    }
    if (!res.ok) throw new ProviderError("gemini", res.status, await errorMessage(res));
    const reply = await res.json() as GeminiReply;
    const usage = reply.usageMetadata ?? {};
    console.log(
      `gemini ${this.model}: input_tokens=${usage.promptTokenCount ?? 0} ` +
        `cache_read_input_tokens=${usage.cachedContentTokenCount ?? 0} ` +
        `output_tokens=${(usage.candidatesTokenCount ?? 0) + (usage.thoughtsTokenCount ?? 0)}`,
    );
    return parseGeminiReply<T>(reply);
  }
}

/** The generateContent body: the system prompt, one user turn (images first, then the text), JSON output. */
function geminiBody(r: LlmJsonRequest): Record<string, unknown> {
  return {
    systemInstruction: { parts: [{ text: r.system }] },
    contents: [{
      role: "user",
      parts: [...(r.images ?? []).map((i) => ({ inlineData: { mimeType: i.mime, data: i.b64 } })), { text: r.user }],
    }],
    generationConfig: {
      responseMimeType: "application/json",
      responseJsonSchema: r.schema,
      maxOutputTokens: r.maxOutputTokens ?? MAX_OUTPUT_TOKENS,
    },
  };
}

/**
 * The JSON in a reply, checked the way the Claude adapter checks its replies: a blocked prompt or
 * a candidate stopped for any reason but STOP or MAX_TOKENS is a refusal (ProviderError 422), and
 * MAX_TOKENS means the JSON was cut off (502). Thought parts hold no answer text and are skipped.
 */
function parseGeminiReply<T>(reply: GeminiReply): T {
  const blocked = reply.promptFeedback?.blockReason;
  if (blocked) throw new ProviderError("gemini", 422, `refusal: prompt blocked (${blocked})`);
  const candidate = reply.candidates?.[0];
  if (!candidate) throw new ProviderError("gemini", 502, "no candidates in the reply");
  const finish = candidate.finishReason ?? "STOP";
  if (finish === "MAX_TOKENS") throw new ProviderError("gemini", 502, "max_tokens");
  if (finish !== "STOP") throw new ProviderError("gemini", 422, `refusal: ${finish}`);
  const parts = candidate.content?.parts ?? [];
  const text = parts.flatMap((p) => !p.thought && p.text !== undefined ? [p.text] : []).join("");
  try {
    return JSON.parse(text) as T;
  } catch {
    // The length only: the reply may repeat what the parent said, so it stays out of the logs.
    throw new ProviderError("gemini", 502, `the reply is not JSON (${text.length} characters of text)`);
  }
}

/** Google's error message from a failed response ({ error: { message } }), or the start of the body. */
async function errorMessage(res: Response): Promise<string> {
  const body = await res.text();
  try {
    const message = (JSON.parse(body) as { error?: { message?: unknown } }).error?.message;
    if (typeof message === "string" && message) return message.slice(0, 300);
  } catch {
    // Not JSON: fall through to the raw body.
  }
  return body.slice(0, 300) || `HTTP ${res.status}`;
}

/** GeminiLlm for GEMINI_API_KEY and GEMINI_MODEL, both required: the model has no default. */
export function geminiLlmFromEnv(env: Env): GeminiLlm {
  return new GeminiLlm(requireEnv("GEMINI_API_KEY", env), requireEnv("GEMINI_MODEL", env));
}
