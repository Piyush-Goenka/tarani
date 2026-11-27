// The LLM adapters (CH-30): the structured-output schema guard, the Claude request and reply,
// the Gemini switch and llmFromEnv. No test touches the network: Claude gets a fake client with
// the SDK's beta.messages.create shape, and Gemini gets a mocked fetchFn.
import { assertEquals } from "@std/assert";
import { checkStructuredOutputSchema } from "../llm.ts";

// ---------------------------------------------------------------------------------------------
// The schema guard

Deno.test("checkStructuredOutputSchema finds open objects and banned keywords", () =>
  assertEquals(checkStructuredOutputSchema({ type: "object", properties: { a: { type: "string", maxLength: 3 } } }).length, 3));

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
    "oneOf", "if", "then", "else", "not", "pattern", "minimum", "maximum", "exclusiveMinimum",
    "exclusiveMaximum", "multipleOf", "minLength", "maxLength", "maxItems",
  ];
  for (const keyword of banned) {
    assertEquals(checkStructuredOutputSchema({ type: "string", [keyword]: 1 }), [`#: ${keyword} is not allowed`], keyword);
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
