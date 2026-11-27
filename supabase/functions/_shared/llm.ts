// The model behind /understand and /agent-step (plan > Backend shapes, Decisions 11). CH-30
// replaces llmFromEnv with the Claude Sonnet 5.5 adapter (and the Gemini switch); until then
// every call fails with ProviderError("unwired", 501), which endpoints answer as 502.
import { env as defaultEnv, type Env } from "./env.ts";
import { ProviderError } from "./http.ts";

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

/** The placeholder until CH-30: every call fails with ProviderError("unwired", 501). */
export class UnwiredLlm implements Llm {
  json<T>(_r: LlmJsonRequest): Promise<T> {
    return Promise.reject(new ProviderError("unwired", 501, "the LLM adapter is not wired yet (CH-30)"));
  }
}

/** The configured model. CH-30 replaces this: Claude by default, Gemini with LLM_PROVIDER=gemini. */
export function llmFromEnv(_env: Env = defaultEnv): Llm {
  return new UnwiredLlm();
}
