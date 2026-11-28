// POST /understand (CH-32): what the parent said becomes an intent, typed slots and one sentence in
// their language (plan > Contracts v1 > /understand). Stop words and blank input are answered
// without the model. Otherwise the model fills MODEL_SCHEMA, the server adds reply_language, and
// the result must pass the full contract; one retry tells the model what was wrong. A reply that
// is still invalid, or a refusal, becomes the apology, so the phone always gets a speakable answer.
import { requireDevice } from "../_shared/auth.ts";
import type { Lang, UnderstandRequest, UnderstandResponse } from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { contractErrors, errorResponse, json, ProviderError, readJson } from "../_shared/http.ts";
import type { Effort } from "../_shared/llm.ts";
import { apologyReply, precheck } from "./precheck.ts";
import { buildRetryPrompt, buildSystemPrompt, buildUserPrompt } from "./prompt.ts";
import { MODEL_SCHEMA } from "./schema.ts";

/** The first call and one retry. */
const ATTEMPTS = 2;
const EFFORTS: readonly Effort[] = ["low", "medium", "high"];
/** plan > Decisions 11: /understand runs at low effort unless CLAUDE_UNDERSTAND_EFFORT says otherwise. */
const DEFAULT_EFFORT: Effort = "low";

export async function handle(req: Request, deps: Deps): Promise<Response> {
  try {
    await requireDevice(req, deps.repo);
    const request = await readJson(req, "understand", "request");
    return json(200, precheck(request) ?? await understand(request, deps));
  } catch (err) {
    return errorResponse(err);
  }
}

/**
 * Asks the model, then checks its reply (with the request's reply_language) against the full
 * understand.response contract. An invalid reply is retried once with the problems added; after
 * that the apology goes back. A refusal also gets the apology, because the phone speaks any error
 * response as a network failure; every other provider error propagates, and handle turns it into
 * 502 or 429.
 */
async function understand(request: UnderstandRequest, deps: Deps): Promise<UnderstandResponse> {
  const lang = request.reply_language;
  const system = buildSystemPrompt();
  const user = buildUserPrompt(request);
  const effort = understandEffort(deps.env);
  let prompt = user;
  for (let attempt = 1; attempt <= ATTEMPTS; attempt++) {
    let output: unknown;
    try {
      output = await deps.llm.json<unknown>({ system, user: prompt, schema: MODEL_SCHEMA, effort });
    } catch (err) {
      if (!isRefusal(err)) throw err;
      // The adapter's message names the refusal category, never what the parent said.
      console.warn(`understand: the model declined, answering with the apology: ${err.message}`);
      return apologyReply(lang);
    }
    const reply = withReplyLanguage(output, lang);
    const problems = contractErrors("understand", "response", reply);
    if (problems.length === 0) return inContractOrder(reply as UnderstandResponse);
    // Ajv's problems name paths and rules, not what the parent said, so they are safe to log.
    console.warn(`understand: model reply ${attempt} of ${ATTEMPTS} broke the contract: ${problems.join("; ")}`);
    prompt = buildRetryPrompt(user, output, problems);
  }
  return apologyReply(lang);
}

/** A refusal: CH-30 turns stop_reason "refusal" into ProviderError(provider, 422, "refusal: <category>"). */
function isRefusal(err: unknown): err is ProviderError {
  return err instanceof ProviderError && err.status === 422;
}

/** The model's object with reply_language set from the request; anything else stays as it is, to fail validation. */
function withReplyLanguage(output: unknown, lang: Lang): unknown {
  if (typeof output !== "object" || output === null || Array.isArray(output)) return output;
  return { ...output, reply_language: lang };
}

/** A validated reply with its fields in contract order. */
function inContractOrder(r: UnderstandResponse): UnderstandResponse {
  return {
    intent: r.intent,
    slots: r.slots,
    reply_language: r.reply_language,
    say: r.say,
    needs_confirmation: r.needs_confirmation,
    clarifying_question: r.clarifying_question,
  };
}

/** CLAUDE_UNDERSTAND_EFFORT (any case) when it is low, medium or high, otherwise low. */
function understandEffort(env: Deps["env"]): Effort {
  const raw = env("CLAUDE_UNDERSTAND_EFFORT");
  if (raw === undefined) return DEFAULT_EFFORT;
  const effort = EFFORTS.find((e) => e === raw.toLowerCase());
  if (effort) return effort;
  console.warn(`understand: CLAUDE_UNDERSTAND_EFFORT "${raw}" is not low, medium or high; using ${DEFAULT_EFFORT}`);
  return DEFAULT_EFFORT;
}
