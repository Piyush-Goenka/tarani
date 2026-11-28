import { assert, assertEquals, assertNotEquals } from "@std/assert";
import { LANGS } from "../contracts/types.ts";
import { phrase, type PhraseKey } from "../phrases.ts";

const KEYS: Record<PhraseKey, true> = {
  apology: true,
  network: true,
  no_payment: true,
  stopped: true,
  task_failed: true,
};

function placeholders(value: string): string[] {
  return (value.match(/\{\d+\}/g) ?? []).sort();
}

Deno.test("everyLanguageCoversEveryKey", () => {
  for (const key of Object.keys(KEYS) as PhraseKey[]) {
    const english = phrase(key, "en");
    for (const lang of LANGS) {
      const value = phrase(key, lang);
      const label = lang + " " + key;
      assert(value.trim().length > 0, label);
      assertEquals(placeholders(value), placeholders(english), label);
      assert(!value.includes("\u2014"), label);
      if (lang !== "en") assertNotEquals(value, english, label);
    }
  }
});

Deno.test("the no_payment phrase says Co-helper never handles money", () =>
  assert(phrase("no_payment", "en").includes("never handles money")));
