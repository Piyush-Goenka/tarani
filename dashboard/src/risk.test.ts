import { expect, test } from "vitest";
import { DEMO_FEED } from "./api.ts";
import { highRiskNewestFirst, maxRisk, riskLabel } from "./risk.ts";

test("riskLabel names high and low and leaves none empty", () =>
  expect([riskLabel("high"), riskLabel("low"), riskLabel("none")]).toEqual(["High", "Low", ""]));

test("maxRisk picks the highest", () => {
  expect(maxRisk(["none", "low", "none"])).toBe("low");
  expect(maxRisk(["low", "high"])).toBe("high");
  expect(maxRisk([])).toBe("none");
});

test("only high-risk events are alerts, newest first", () => {
  const later = { ...DEMO_FEED.events[3], seq: 20 };
  expect(highRiskNewestFirst(DEMO_FEED.events).map((e) => e.seq)).toEqual([4]);
  expect(highRiskNewestFirst([...DEMO_FEED.events, later]).map((e) => e.seq)).toEqual([20, 4]);
});
