// Language code normalization (plan > Contracts v1 > Language code normalization).
import { assertEquals } from "@std/assert";
import { LANGS } from "../contracts/types.ts";
import { normalizeLanguage } from "../lang.ts";

// The card's cases (CH-03 step 3).
const CARD_CASES: [string | null, string | null][] = [
  ["hin", "hi"], ["hi-IN", "hi"], ["hi", "hi"], ["eng", "en"], ["od-IN", "or"], ["ory", "or"],
  ["ben", "bn"], ["tam", "ta"], ["tel", "te"], ["mar", "mr"], ["guj", "gu"], ["kan", "kn"],
  ["mal", "ml"], ["pan", "pa"], ["pa-IN", "pa"], ["urd", null], [null, null],
];
for (const [raw, want] of CARD_CASES) {
  Deno.test(`normalizeLanguage(${raw})`, () => assertEquals(normalizeLanguage(raw as string | null), want));
}

// The plan's table, copied here so the test does not trust lang.ts's own copy.
const PLAN_TABLE: Record<string, string[]> = {
  hi: ["hi", "hin", "hi-IN"],
  en: ["en", "eng", "en-IN", "en-US", "en-GB"],
  bn: ["bn", "ben", "bn-IN", "bn-BD"],
  ta: ["ta", "tam", "ta-IN"],
  te: ["te", "tel", "te-IN"],
  mr: ["mr", "mar", "mr-IN"],
  gu: ["gu", "guj", "gu-IN"],
  kn: ["kn", "kan", "kn-IN"],
  ml: ["ml", "mal", "ml-IN"],
  pa: ["pa", "pan", "pa-IN", "pa-Guru"],
  or: ["or", "ori", "ory", "od", "od-IN", "or-IN"],
};

Deno.test("normalizeLanguage accepts every provider code in the plan's table", () => {
  assertEquals(Object.keys(PLAN_TABLE).sort(), [...LANGS].sort());
  for (const [lang, codes] of Object.entries(PLAN_TABLE)) {
    for (const code of codes) assertEquals(normalizeLanguage(code), lang, code);
  }
});

Deno.test("normalizeLanguage ignores case, surrounding spaces and underscores", () => {
  assertEquals(normalizeLanguage("HI-in"), "hi");
  assertEquals(normalizeLanguage(" ta "), "ta");
  assertEquals(normalizeLanguage("pa_guru"), "pa");
  assertEquals(normalizeLanguage("EN_us"), "en");
});

Deno.test("normalizeLanguage maps any other code to null", () => {
  for (const raw of ["ur", "urd", "ne", "xx", "hi-PK", "", "   ", undefined]) {
    assertEquals(normalizeLanguage(raw), null, String(raw));
  }
});
