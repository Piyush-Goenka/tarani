// POST /agent-step (CH-33): the next single action of the agent loop. The model fills FLAT_SCHEMA;
// its reply becomes a contract action, which must pass the contract, the screen and the allowlist.
// An invalid reply is retried once with the errors. A second invalid reply, or a model refusal,
// ends the task with done(false) and the task_failed phrase: the phone never receives an action it
// cannot trust, and a refusal never sounds like a network failure.
import { requireDevice } from "../_shared/auth.ts";
import allowlist from "../_shared/contracts/allowlist.json" with { type: "json" };
import {
  AGENT_ACTION_TYPES,
  type AgentStepResponse,
  type Lang,
  LIMITS,
  type ScreenSnapshot,
} from "../_shared/contracts/types.ts";
import type { Deps } from "../_shared/deps.ts";
import { contractErrors, errorResponse, json, ProviderError, readJson } from "../_shared/http.ts";
import type { Effort, LlmJsonRequest } from "../_shared/llm.ts";
import { phrase } from "../_shared/phrases.ts";
import { buildRetryNote, buildSystemPrompt, buildUserPrompt } from "./prompt.ts";
import { FLAT_SCHEMA, type FlatAction, toContractAction } from "./schema.ts";
import { validateAction } from "./validate.ts";

const ATTEMPTS = 2;
const EFFORTS: readonly string[] = ["low", "medium", "high"] satisfies readonly Effort[];

export async function handle(req: Request, deps: Deps): Promise<Response> {
  try {
    await requireDevice(req, deps.repo);
    const body = await readJson(req, "agent-step", "request");
    const user = buildUserPrompt(body);
    const request: LlmJsonRequest = {
      system: buildSystemPrompt(),
      user,
      schema: FLAT_SCHEMA,
      effort: agentEffort(deps.env("CLAUDE_AGENT_EFFORT")),
    };
    const screenshot = body.snapshot.screenshot_b64;
    if (screenshot) request.images = [{ mime: "image/jpeg", b64: screenshot }];

    let retryNote: string | null = null;
    for (let attempt = 1; attempt <= ATTEMPTS; attempt++) {
      let reply: unknown;
      try {
        reply = await deps.llm.json<unknown>({ ...request, user: retryNote ? `${user}\n\n${retryNote}` : user });
      } catch (err) {
        if (!isRefusal(err)) throw err;
        // The message is "refusal: <category>" (CH-30): it never carries screen text.
        console.warn(`agent-step: model refused: ${err.message}`);
        return json(200, endTask(body.reply_language, "model refused"));
      }
      const checked = checkReply(reply, body.snapshot);
      if ("response" in checked) return json(200, checked.response);
      console.warn(`agent-step: invalid model reply (attempt ${attempt} of ${ATTEMPTS}): ${checked.errors.join("; ")}`);
      retryNote = buildRetryNote(checked.errors, checked.rejected);
    }
    return json(200, endTask(body.reply_language, "invalid model output"));
  } catch (err) {
    return errorResponse(err);
  }
}

/**
 * The model declined, after any server-side fallbacks: the adapter reports that as
 * ProviderError 422 (CH-30). Every other provider error keeps its errorResponse mapping.
 */
function isRefusal(err: unknown): err is ProviderError {
  return err instanceof ProviderError && err.status === 422;
}

/** CLAUDE_AGENT_EFFORT when it names an effort (any case), otherwise "medium" (plan > Decisions 11). */
export function agentEffort(value: string | undefined): Effort {
  if (value === undefined) return "medium";
  const effort = value.toLowerCase();
  if (EFFORTS.includes(effort)) return effort as Effort;
  console.warn(`agent-step: CLAUDE_AGENT_EFFORT "${value}" is not low, medium or high; using medium`);
  return "medium";
}

/**
 * `s` cut to at most `max` code points, as the contract counts them, ending at the last space when
 * one falls in the second half, so a word is not cut in two. Text within the limit is returned as is.
 */
export function clampText(s: string, max: number): string {
  const points = [...s];
  if (points.length <= max) return s;
  const cut = points.slice(0, max).join("");
  const space = cut.lastIndexOf(" ");
  return (space > cut.length / 2 ? cut.slice(0, space) : cut).trimEnd();
}

type Checked = { response: AgentStepResponse } | { errors: string[]; rejected: unknown };

/** The response for a model reply, or what is wrong with it and what to show the model on retry. */
function checkReply(reply: unknown, snapshot: ScreenSnapshot): Checked {
  if (!isFlatAction(reply)) {
    return { errors: [`type must be one of ${AGENT_ACTION_TYPES.join(", ")}`], rejected: reply };
  }
  const action = toContractAction(reply);
  const shape = contractErrors("agent-action", action.type, action);
  const errors = shape.length > 0 ? shape : validateAction(action, snapshot, allowlist);
  if (errors.length > 0) return { errors, rejected: action };
  return {
    response: {
      action,
      narration: clampText(textOf(reply.narration), LIMITS.narrationMaxChars),
      thought: clampText(textOf(reply.thought), LIMITS.thoughtMaxChars),
    },
  };
}

/** An object whose type is one of the twelve action types; toContractAction checks nothing else. */
function isFlatAction(value: unknown): value is FlatAction {
  if (typeof value !== "object" || value === null || Array.isArray(value)) return false;
  return (AGENT_ACTION_TYPES as readonly unknown[]).includes((value as { type?: unknown }).type);
}

function textOf(value: unknown): string {
  return typeof value === "string" ? value : "";
}

/** Ends the task with done(false) and the task_failed phrase in the parent's language. */
function endTask(lang: Lang, thought: string): AgentStepResponse {
  return {
    action: { type: "done", success: false, result: phrase("task_failed", lang) },
    narration: "",
    thought,
  };
}
