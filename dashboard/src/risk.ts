import type { ActionRow, Risk } from "@contracts/types.ts";

const RANK: Record<Risk, number> = { none: 0, low: 1, high: 2 };

/** The words on a risk chip: "High", "Low", or "" for none (no chip). */
export function riskLabel(r: Risk): string {
  if (r === "high") return "High";
  if (r === "low") return "Low";
  return "";
}

/** The highest risk in the list, "none" when it is empty. */
export function maxRisk(risks: Iterable<Risk>): Risk {
  let top: Risk = "none";
  for (const r of risks) if ((RANK[r] ?? 0) > RANK[top]) top = r;
  return top;
}

/** The alerts: high-risk events, newest first. */
export function highRiskNewestFirst(events: ActionRow[]): ActionRow[] {
  return events.filter((e) => e.risk === "high").sort((a, b) => b.seq - a.seq);
}
