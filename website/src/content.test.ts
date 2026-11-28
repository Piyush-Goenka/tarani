// Guards for the copy in content.ts: the card's six content tests (CH-41, step 3), plus checks
// that keep the flows in step across languages and keep real contact details off the page.
import { describe, expect, test } from "vitest";
import { allContent, flows, footer, phoneLabels, seeItWork, sources, stats } from "./content";
import type { Flow, Lang } from "./types";

const LANGS: Lang[] = ["hi", "en", "bn", "ta", "te", "mr", "gu", "kn", "ml", "pa", "or"];
const HELPLINES = ["1930", "14567"];

/** Every string anywhere in `value`, with its path and the key it sits under. */
function strings(value: unknown, path = "allContent", key = ""): { path: string; key: string; value: string }[] {
  if (typeof value === "string") return [{ path, key, value }];
  if (Array.isArray(value)) return value.flatMap((v, i) => strings(v, `${path}[${i}]`, key));
  if (value && typeof value === "object") {
    return Object.entries(value).flatMap(([k, v]) => strings(v, `${path}.${k}`, k));
  }
  return [];
}

/** Every object anywhere in `value` that has both a `text` and a `lang`. */
function linesWithLang(value: unknown, path = "allContent"): { path: string; text: string; lang: string }[] {
  if (Array.isArray(value)) return value.flatMap((v, i) => linesWithLang(v, `${path}[${i}]`));
  if (value && typeof value === "object") {
    const o = value as Record<string, unknown>;
    const own = typeof o.text === "string" && typeof o.lang === "string" ? [{ path, text: o.text, lang: o.lang }] : [];
    return [...own, ...Object.entries(o).flatMap(([k, v]) => linesWithLang(v, `${path}.${k}`))];
  }
  return [];
}

/** Indic digits (Devanagari to Malayalam) as ASCII, so "৯৮৭৬" is caught like "9876". */
function asciiDigits(s: string): string {
  const zeros = [0x0966, 0x09e6, 0x0a66, 0x0ae6, 0x0b66, 0x0be6, 0x0c66, 0x0ce6, 0x0d66];
  return s.replace(/\p{Nd}/gu, (d) => {
    const cp = d.codePointAt(0)!;
    const zero = zeros.find((z) => cp >= z && cp <= z + 9);
    return zero === undefined ? d : String(cp - zero);
  });
}

const json = JSON.stringify(allContent);
const rides = flows.filter((f) => f.kind === "ride");
const shape = (f: Flow) => f.steps.map((s) => [s.speaker, s.screen ?? null, s.target ?? null, s.confirm === true]);

describe("the card's content tests", () => {
  test("every stat has an https source and a year", () =>
    stats.forEach((s) => {
      expect(s.source.url).toMatch(/^https:\/\//);
      expect(s.source.year).toBeGreaterThan(2015);
    }));

  test("copy has no em dash", () => expect(json).not.toContain("\u2014"));

  test("no APK download link anywhere", () => expect(json.toLowerCase()).not.toMatch(/\.apk|download the app/));

  test("no banned claims", () =>
    ["nobody else operates apps", "nobody else speaks", "cheaper than chatgpt"].forEach((p) =>
      expect(json.toLowerCase()).not.toContain(p),
    ));

  test("ride and grocery flows ask twice before the final step", () =>
    flows
      .filter((f) => f.kind !== "reminder")
      .forEach((f) => {
        expect(f.steps.filter((s) => s.speaker === "parent" && s.confirm).length, f.id).toBe(2);
        const final = f.steps.findIndex((s) => s.screen === "ride-booked" || s.screen === "grocery-placed");
        expect(final, f.id).toBeGreaterThan(0);
        f.steps.forEach((s, i) => {
          if (!s.confirm) return;
          expect(s.speaker, `${f.id} step ${i + 1}`).toBe("parent");
          expect(i, `${f.id} step ${i + 1}`).toBeLessThan(final);
        });
      }));

  test("the reminder flow ends with a family notification", () =>
    expect(flows.find((f) => f.kind === "reminder")!.steps.at(-1)!.speaker).toBe("family"));
});

describe("copy rules", () => {
  test("copy has no en dash", () => expect(json).not.toContain("\u2013"));

  test("every URL and link uses https", () => {
    for (const { path, key, value } of strings(allContent)) {
      if (/^url$|Url$/.test(key)) expect(value, path).toMatch(/^https:\/\//);
      if (/^href$|Href$/.test(key)) expect(value, path).toMatch(/^(#[a-z][\w-]*$|https:\/\/)/);
      for (const m of value.matchAll(/([a-z][a-z0-9+.-]*):\/\//gi)) expect(m[1].toLowerCase(), path).toBe("https");
    }
  });

  test("every listed source has a year and its own URL", () => {
    for (const s of sources) {
      expect(s.url, s.title).toMatch(/^https:\/\//);
      expect(s.year, s.title).toBeGreaterThan(2015);
    }
    expect(new Set(sources.map((s) => s.url)).size).toBe(sources.length);
  });

  test("the contact is a placeholder, and so is every email address", () => {
    expect(footer.contact.endsWith("@example.com")).toBe(true);
    for (const { path, value } of strings(allContent)) {
      for (const m of value.matchAll(/[^\s@]+@[^\s@]+/g)) {
        expect(m[0].replace(/[.,;:)]+$/, ""), path).toMatch(/@example\.com$/);
      }
    }
  });

  test("no phone numbers except the 1930 and 14567 helplines", () => {
    for (const { path, value } of strings(allContent)) {
      const text = asciiDigits(value.replace(/[a-z][a-z0-9+.-]*:\/\/\S+/gi, ""));
      // Seven or more digits, even with a space, dot or dash between them: +91 98765 43210, 1800-180-1253.
      expect(text.match(/\+?\d(?:[\s.-]?\d){6,}/g), path).toBeNull();
      for (const m of text.matchAll(/\btel:\+?([\d-]+)/gi)) expect(HELPLINES, path).toContain(m[1]);
      for (const m of text.matchAll(/\b(?:call|dial|ring|phone|helpline)\b\D{0,25}?(\+?\d[\d -]*\d)/gi)) {
        expect(HELPLINES, path).toContain(m[1]);
      }
    }
  });

  test("every line is written in its own language's script", () => {
    const scripts: Record<string, RegExp> = {
      hi: /[ऀ-ॿ]/, mr: /[ऀ-ॿ]/, pa: /[਀-੿]/, gu: /[઀-૿]/,
      or: /[଀-୿]/, bn: /[ঀ-৿]/, ta: /[஀-௿]/, te: /[ఀ-౿]/,
      kn: /[ಀ-೿]/, ml: /[ഀ-ൿ]/,
    };
    for (const { path, text, lang } of linesWithLang(allContent)) {
      // The danda (U+0964, U+0965) ends sentences in Bengali too, so it belongs to no one script.
      const indic = [...text.matchAll(/[ऀ-ॣ०-ൿ]/g)].map((m) => m[0]);
      if (lang === "en") {
        expect(indic, path).toEqual([]);
        continue;
      }
      const own = scripts[lang];
      expect(own, `${path}: no script for "${lang}"`).toBeDefined();
      expect(text, path).toMatch(own);
      expect(indic.filter((c) => !own.test(c)), path).toEqual([]);
    }
  });
});

describe("flows", () => {
  test("flow ids are unique", () => expect(new Set(flows.map((f) => f.id)).size).toBe(flows.length));

  test("the ride plays in Hindi, Tamil, Bengali and English, one each, Hindi first", () => {
    expect(rides.map((f) => f.lang)).toEqual(["hi", "ta", "bn", "en"]);
    expect(flows[0].id).toBe("ride-hi");
    for (const { lang } of seeItWork.languages) expect(rides.filter((f) => f.lang === lang), lang).toHaveLength(1);
  });

  test("every ride variant has the same speakers, screens, targets and yeses as ride-hi", () => {
    const hindi = flows.find((f) => f.id === "ride-hi")!;
    for (const f of rides) expect(shape(f), f.id).toEqual(shape(hindi));
  });

  test("every line that is not English has an English gloss", () => {
    for (const f of flows) {
      f.steps.forEach((s, i) => {
        if (s.lang !== "en") expect(s.gloss?.trim(), `${f.id} step ${i + 1}`).toBeTruthy();
      });
    }
  });

  test("every flow and step uses a supported reply language", () => {
    for (const f of flows) {
      expect(LANGS, f.id).toContain(f.lang);
      f.steps.forEach((s, i) => expect(LANGS, `${f.id} step ${i + 1}`).toContain(s.lang));
    }
  });

  test("every step keeps the flow's language, except the family's phone", () => {
    for (const f of flows) {
      f.steps.forEach((s, i) => {
        if (s.speaker !== "family") expect(s.lang, `${f.id} step ${i + 1}`).toBe(f.lang);
      });
    }
  });

  test("each See it work tab has a flow", () => {
    for (const tab of seeItWork.tabs) expect(flows.some((f) => f.kind === tab.kind), tab.label).toBe(true);
  });

  test("the phone has labels in Hindi, Bengali, Tamil and English", () => {
    expect(Object.keys(phoneLabels).sort()).toEqual(["bn", "en", "hi", "ta"]);
    for (const [lang, labels] of Object.entries(phoneLabels)) {
      for (const text of Object.values(labels)) expect(text.trim(), lang).not.toBe("");
      expect(labels.step, lang).toContain("{n}");
      expect(labels.step, lang).toContain("{total}");
    }
  });
});
