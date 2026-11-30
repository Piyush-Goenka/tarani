// @vitest-environment node
/// <reference types="node" />
// The fonts in public/fonts/ are subset to the page's own text by scripts/subset-fonts.py.
// When copy changes, these tests say whether the fonts must be regenerated: run `npm run fonts`.
import { readFileSync, readdirSync, statSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { describe, expect, test } from "vitest";

type Coverage = Record<string, { codepoints: number[]; runs: string[] }>;

const srcDir = fileURLToPath(new URL(".", import.meta.url));
const coverage: Coverage = JSON.parse(readFileSync(join(srcDir, "fonts.coverage.json"), "utf8"));

function sourceText(dir: string): string {
  return readdirSync(dir)
    .map((name) => join(dir, name))
    .map((path) => {
      if (statSync(path).isDirectory()) return sourceText(path);
      return /\.tsx?$/.test(path) && !/\.test\.tsx?$/.test(path) ? readFileSync(path, "utf8") : "";
    })
    .join("\n");
}

const text = sourceText(srcDir);

describe("subset fonts cover the page", () => {
  test("every character beyond ASCII is in one of the subset faces", () => {
    const covered = new Set(Object.values(coverage).flatMap((face) => face.codepoints));
    const missing = [...new Set(text)].filter((ch) => ch.codePointAt(0)! > 0x7f && !covered.has(ch.codePointAt(0)!));
    expect(missing, "new characters in the copy: run `npm run fonts`").toEqual([]);
  });

  test("every run of Indic text was shaped when the fonts were made", () => {
    for (const [name, face] of Object.entries(coverage)) {
      if (face.runs.length === 0) continue;
      const charClass = face.codepoints.map((cp) => String.fromCodePoint(cp).replace(/[\]\\^-]/g, "\\$&")).join("");
      const runs = new Set(text.match(new RegExp(`[${charClass}]+`, "gu")) ?? []);
      const unshaped = [...runs].filter((run) => !face.runs.includes(run));
      expect(unshaped, `${name}: new text since the fonts were made: run \`npm run fonts\``).toEqual([]);
    }
  });
});
