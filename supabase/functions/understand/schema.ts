// What the model fills in for /understand: a structured-output schema (plan > Backend shapes).
// Structured outputs cannot say everything the full contract (understand.schema.json) says: the
// contract ties each intent to its slot shape with if/then and requires grocery qty > 0. So the
// model gets this looser schema, and the handler checks the assembled reply against the full
// contract with Ajv afterwards (retrying once). reply_language is not here: the server copies it
// from the request.
import { GROCERY_APPS, INTENTS, RIDE_TYPES, ROUTE_MODES, SCAM_VERDICTS } from "../_shared/contracts/types.ts";

type Schema = Record<string, unknown>;

/** A closed object: every property required and nothing else allowed (the structured-output rules). */
function closed(properties: Record<string, Schema>): Schema {
  return { type: "object", properties, required: Object.keys(properties), additionalProperties: false };
}

/** An optional value is required but nullable: the value or null. */
function orNull(schema: Schema): Schema {
  return { anyOf: [schema, { type: "null" }] };
}

function text(): Schema {
  return { type: "string" };
}

function oneWordOf(values: readonly string[]): Schema {
  return { type: "string", enum: [...values] };
}

/** One closed object per row of plan > Contracts v1 > Slot shapes by intent, plus {} for the rest. */
function slotShapes(): Schema[] {
  return [
    // ride
    closed({ place_label: orNull(text()), destination_query: text(), ride_type: oneWordOf(RIDE_TYPES) }),
    // grocery
    closed({
      items: { type: "array", items: closed({ name: text(), qty: { type: "number" }, unit: orNull(text()) }) },
      app: oneWordOf(GROCERY_APPS),
    }),
    // route
    closed({ from_query: orNull(text()), to_query: text(), mode: oneWordOf(ROUTE_MODES) }),
    // form
    closed({ url: orNull(text()) }),
    // scam_check
    closed({ verdict: oneWordOf(SCAM_VERDICTS), reasons: { type: "array", items: text() } }),
    // reminder_ack
    closed({ taken: { type: "boolean" } }),
    // stop, smalltalk, refuse_payment and unknown
    closed({}),
  ];
}

/**
 * The structured-output schema for the model's reply: intent, slots, say, needs_confirmation and
 * clarifying_question, all required. Every branch of `slots` starts with a different key (or is
 * empty), so the model commits to one shape with its first key. checkStructuredOutputSchema
 * (_shared/llm.ts) returns [] for it, and the tests check that every golden response fits it.
 */
export const MODEL_SCHEMA: Record<string, unknown> = closed({
  intent: oneWordOf(INTENTS),
  slots: { anyOf: slotShapes() },
  say: text(),
  needs_confirmation: { type: "boolean" },
  clarifying_question: orNull(text()),
});
