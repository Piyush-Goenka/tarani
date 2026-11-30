import { expect, test } from "vitest";
import { DEMO_FEED } from "./api.ts";
import { mergeEvents } from "./merge.ts";

const demo = DEMO_FEED;

// From the card.
test("mergeEvents dedupes by seq", () =>
  expect(mergeEvents(demo.events.slice(0, 3), demo.events.slice(2)).length).toBe(demo.events.length));

test("mergeEvents returns the events ascending by seq", () => {
  const merged = mergeEvents(demo.events.slice(8), demo.events.slice(0, 9).reverse());
  expect(merged.map((e) => e.seq)).toEqual(demo.events.map((e) => e.seq));
});

test("mergeEvents keeps the copy it already had when a seq arrives again", () => {
  const first = demo.events[0];
  const replay = { ...first, summary_en: "replayed" };
  expect(mergeEvents([first], [replay])).toEqual([first]);
});

test("mergeEvents with nothing new keeps every row", () =>
  expect(mergeEvents(demo.events, [])).toEqual(demo.events));
