// What the model fills in for one step (CH-33). Structured outputs cannot express the contract's
// oneOf over twelve action types, so the model fills one flat, closed object instead: `type`, every
// field any action type uses, and narration and thought. Fields the chosen type does not use are
// null. toContractAction turns the reply into the contract's AgentAction, and the handler then
// checks it against the full contract, which carries the numeric limits this schema cannot.
import {
  AGENT_ACTION_TYPES,
  type AgentAction,
  type AgentActionType,
  CATEGORIES,
  type Category,
  SCROLL_DIRECTIONS,
  type ScrollDirection,
} from "../_shared/contracts/types.ts";

/** The model's reply, as FLAT_SCHEMA describes it. */
export interface FlatAction {
  type: AgentActionType;
  node: number | null;
  x: number | null;
  y: number | null;
  text: string | null;
  submit: boolean | null;
  direction: ScrollDirection | null;
  package: string | null;
  url: string | null;
  ms: number | null;
  question: string | null;
  category: Category | null;
  summary: string | null;
  amount_inr: number | null;
  success: boolean | null;
  result: string | null;
  narration: string;
  thought: string;
}

/** A field only some action types use: its type or null. */
function nullable(schema: Record<string, unknown>, usedBy: string): Record<string, unknown> {
  return { description: `${usedBy} Null for every other action type.`, anyOf: [schema, { type: "null" }] };
}

const PROPERTIES: Record<keyof FlatAction, Record<string, unknown>> = {
  type: { description: "The one action to take now.", type: "string", enum: [...AGENT_ACTION_TYPES] },
  node: nullable(
    { type: "integer" },
    "tap and type: a node id from the current screen. scroll: a scrollable node id, or null for the whole screen.",
  ),
  x: nullable({ type: "integer" }, "tap_xy: pixels from the left edge."),
  y: nullable({ type: "integer" }, "tap_xy: pixels from the top edge."),
  text: nullable({ type: "string" }, "type: the text to type."),
  submit: nullable({ type: "boolean" }, "type: true presses the keyboard's search or enter key after typing."),
  direction: nullable({ type: "string", enum: [...SCROLL_DIRECTIONS] }, "scroll: the direction."),
  package: nullable({ type: "string" }, "open_app: the app's package name."),
  url: nullable({ type: "string" }, "open_url: the link or deep link."),
  ms: nullable({ type: "integer" }, "wait: milliseconds, from 100 to 5000."),
  question: nullable({ type: "string" }, "ask_user: one short question, in reply_language."),
  category: nullable({ type: "string", enum: [...CATEGORIES] }, "confirm_consequential: the kind of step."),
  summary: nullable(
    { type: "string" },
    "confirm_consequential: what will happen, with the price, in reply_language.",
  ),
  amount_inr: nullable(
    { type: "integer" },
    "confirm_consequential: the price in whole rupees, or null when no amount applies.",
  ),
  success: nullable({ type: "boolean" }, "done: whether the goal was reached."),
  result: nullable({ type: "string" }, "done: what to tell the parent, in reply_language."),
  narration: {
    description: "In reply_language, at most 80 characters: what is happening now, for the banner. May be empty.",
    type: "string",
  },
  thought: { description: "In English, at most 200 characters: why this action.", type: "string" },
};

/**
 * One closed object that follows the structured-output rules (checkStructuredOutputSchema returns
 * []): every field required, unused fields null through anyOf, and no numeric or length limits.
 */
export const FLAT_SCHEMA: Record<string, unknown> = {
  type: "object",
  properties: PROPERTIES,
  required: Object.keys(PROPERTIES),
  additionalProperties: false,
};

/**
 * The contract action for a flat reply, keeping only the fields its type uses. A field the type
 * needs but the model left null (a tap without a node) is passed through as it is, so the
 * handler's contract check reports it and the model can try again.
 */
export function toContractAction(flat: FlatAction): AgentAction {
  switch (flat.type) {
    case "tap":
      return { type: "tap", node: flat.node as number };
    case "tap_xy":
      return { type: "tap_xy", x: flat.x as number, y: flat.y as number };
    case "type":
      return { type: "type", node: flat.node as number, text: flat.text as string, submit: flat.submit as boolean };
    case "scroll":
      return { type: "scroll", direction: flat.direction as ScrollDirection, node: flat.node };
    case "back":
      return { type: "back" };
    case "home":
      return { type: "home" };
    case "open_app":
      return { type: "open_app", package: flat.package as string };
    case "open_url":
      return { type: "open_url", url: flat.url as string };
    case "wait":
      return { type: "wait", ms: flat.ms as number };
    case "ask_user":
      return { type: "ask_user", question: flat.question as string };
    case "confirm_consequential":
      return {
        type: "confirm_consequential",
        category: flat.category as Category,
        summary: flat.summary as string,
        amount_inr: flat.amount_inr,
      };
    case "done":
      return { type: "done", success: flat.success as boolean, result: flat.result as string };
    default:
      throw new Error(`toContractAction: unknown action type ${JSON.stringify((flat as { type: unknown }).type)}`);
  }
}
