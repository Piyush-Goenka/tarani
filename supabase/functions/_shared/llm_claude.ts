// The Claude Sonnet 5.5 adapter (CH-30; plan > Global Constraints > Models, Decisions 11). Each
// json() call is one structured-output request through the official SDK's beta Messages API, so
// it can carry server-side refusal fallbacks. buildClaudeParams and parseClaudeMessage are pure:
// the tests check the exact request and every kind of reply without a network.
import Anthropic from "@anthropic-ai/sdk";
import { type Env, requireEnv } from "./env.ts";
import { ProviderError } from "./http.ts";
import { checkStructuredOutputSchema, type Effort, type Llm, type LlmJsonRequest } from "./llm.ts";

/** The default model, exactly this id with no date suffix. CLAUDE_MODEL overrides it. */
const DEFAULT_CLAUDE_MODEL = "claude-sonnet-5-5";

/** The effort when a request names none. /understand passes "low" and /agent-step "medium". */
const DEFAULT_EFFORT: Effort = "medium";

/** The claude-api skill's non-streaming default. A ceiling, not a cost. */
const MAX_TOKENS = 16000;

/** The beta that server-side fallbacks in the "default" form need. */
const FALLBACK_BETA = "server-side-fallback-2026-07-01";

type ClaudeImageType = Anthropic.Beta.BetaBase64ImageSource["media_type"];

/** The image types Claude reads, keyed by the SDK's own union so the compiler keeps them in step. */
const IMAGE_TYPES: Record<ClaudeImageType, true> = {
  "image/jpeg": true,
  "image/png": true,
  "image/gif": true,
  "image/webp": true,
};

/** The one SDK call ClaudeLlm makes. A real Anthropic client fits it, and so does a test fake. */
export interface ClaudeClient {
  beta: {
    messages: {
      create(params: Anthropic.Beta.MessageCreateParamsNonStreaming): Promise<Anthropic.Beta.BetaMessage>;
    };
  };
}

/**
 * The request body for one structured-output call (pure). The long, fixed system prompt is a
 * single cached block, so nothing that changes per request may go into r.system. The one user
 * message holds the images first, then the text. There is no thinking field (adaptive thinking is
 * the default), and never temperature, top_p, top_k, tools or tool_choice: Sonnet 5.5 answers
 * sampling parameters and forced tool choice with a 400. With fallbacks "default", a request
 * Sonnet 5.5 declines in some refusal categories is retried on a fallback model in the same call.
 * Throws ProviderError 500 for an image type Claude cannot read (a server bug, not the model's).
 */
export function buildClaudeParams(
  r: LlmJsonRequest,
  model: string,
  defaultEffort: Effort,
): Anthropic.Beta.MessageCreateParamsNonStreaming {
  const images = (r.images ?? []).map((image): Anthropic.Beta.BetaImageBlockParam => ({
    type: "image",
    source: { type: "base64", media_type: claudeImageType(image.mime), data: image.b64 },
  }));
  return {
    model,
    max_tokens: r.maxOutputTokens ?? MAX_TOKENS,
    system: [{ type: "text", text: r.system, cache_control: { type: "ephemeral" } }],
    messages: [{ role: "user", content: [...images, { type: "text", text: r.user }] }],
    output_config: { effort: r.effort ?? defaultEffort, format: { type: "json_schema", schema: r.schema } },
    betas: [FALLBACK_BETA],
    fallbacks: "default",
  };
}

function claudeImageType(mime: string): ClaudeImageType {
  if (Object.hasOwn(IMAGE_TYPES, mime)) return mime as ClaudeImageType;
  throw new ProviderError("claude", 500, `unsupported image type: ${mime}`);
}

/**
 * The JSON in a reply (pure). It checks stop_reason before reading the content: "refusal" means
 * the whole fallback chain declined (ProviderError 422, with the refusal category), and
 * "max_tokens" means the JSON was cut off (ProviderError 502). Otherwise it parses the text
 * blocks joined in order; thinking and fallback blocks hold no answer text and are skipped.
 */
export function parseClaudeMessage<T>(message: Anthropic.Beta.BetaMessage): T {
  if (message.stop_reason === "refusal") {
    throw new ProviderError("claude", 422, `refusal: ${message.stop_details?.category ?? "unspecified"}`);
  }
  if (message.stop_reason === "max_tokens") throw new ProviderError("claude", 502, "max_tokens");
  const text = message.content.flatMap((block) => block.type === "text" ? [block.text] : []).join("");
  try {
    return JSON.parse(text) as T;
  } catch {
    // The length only: the reply may repeat what the parent said, so it stays out of the logs.
    throw new ProviderError("claude", 502, `the reply is not JSON (${text.length} characters of text)`);
  }
}

/** Claude through the SDK's beta Messages API, one structured-output call per json(). */
export class ClaudeLlm implements Llm {
  constructor(private readonly client: ClaudeClient, readonly model: string, readonly defaultEffort: Effort) {}

  async json<T>(r: LlmJsonRequest): Promise<T> {
    const problems = checkStructuredOutputSchema(r.schema);
    if (problems.length > 0) throw new ProviderError("claude", 500, `unsafe schema: ${problems.join("; ")}`);
    let message: Anthropic.Beta.BetaMessage;
    try {
      message = await this.client.beta.messages.create(buildClaudeParams(r, this.model, this.defaultEffort));
    } catch (e) {
      throw providerErrorFrom(e);
    }
    const usage = message.usage;
    console.log(
      `claude ${message.model}: input_tokens=${usage.input_tokens} ` +
        `cache_read_input_tokens=${usage.cache_read_input_tokens ?? 0} output_tokens=${usage.output_tokens}`,
    );
    return parseClaudeMessage<T>(message);
  }
}

/**
 * An SDK error as a ProviderError, most specific class first, as the claude-api skill shows.
 * APIConnectionError is a subclass of APIError in the TypeScript SDK, so it comes before it.
 * Anything that is not an SDK error is a bug here and is rethrown as it is.
 */
function providerErrorFrom(e: unknown): unknown {
  if (e instanceof Anthropic.RateLimitError) return new ProviderError("claude", 429, e.message);
  if (e instanceof Anthropic.APIConnectionError) return new ProviderError("claude", 503, e.message);
  if (e instanceof Anthropic.APIError) return new ProviderError("claude", e.status ?? 502, e.message);
  return e;
}

/** ClaudeLlm for ANTHROPIC_API_KEY (required) and CLAUDE_MODEL (default claude-sonnet-5-5). */
export function claudeLlmFromEnv(env: Env): ClaudeLlm {
  const client = new Anthropic({ apiKey: requireEnv("ANTHROPIC_API_KEY", env) });
  return new ClaudeLlm(client, env("CLAUDE_MODEL") ?? DEFAULT_CLAUDE_MODEL, DEFAULT_EFFORT);
}
