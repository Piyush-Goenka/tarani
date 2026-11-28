import type { PushMessage } from "../_shared/alerter.ts";
import type { ActionRow } from "../_shared/contracts/types.ts";
import type { Family } from "../_shared/repo.ts";

const MAX_BODY_LENGTH = 400;
const MAX_SUMMARIES = 3;

export function buildDigest(
  family: Family,
  rows: ActionRow[],
  dashboardBase: string,
): PushMessage | null {
  if (rows.length === 0) return null;

  let tasksDone = 0;
  let rides = 0;
  let orders = 0;
  let remindersTaken = 0;
  let remindersMissed = 0;
  let blocked = 0;
  let scamChecks = 0;

  for (const row of rows) {
    switch (row.kind) {
      case "task_done":
        tasksDone++;
        if (row.payload.intent === "ride") rides++;
        if (row.payload.intent === "grocery") orders++;
        break;
      case "reminder_taken":
        remindersTaken++;
        break;
      case "reminder_missed":
        remindersMissed++;
        break;
      case "action_blocked":
        blocked++;
        break;
      case "scam_flagged":
        // The scam flow logs this event for every verdict, including looks_safe.
        scamChecks++;
        break;
    }
  }

  const counts = [
    `Tasks done: ${tasksDone}`,
    `Rides: ${rides}`,
    `Orders: ${orders}`,
    `Reminders taken: ${remindersTaken}, missed: ${remindersMissed}`,
    `Blocked: ${blocked}`,
    `Scam checks: ${scamChecks}`,
  ].join(" | ");
  const summaries = rows
    .filter((row) => row.risk === "high" || row.risk === "low")
    .sort((a, b) =>
      Number(b.risk === "high") - Number(a.risk === "high") || b.seq - a.seq
    )
    .map((row) => row.summary_en.replace(/\s+/g, " ").trim())
    .filter(Boolean)
    .slice(0, MAX_SUMMARIES);
  const text = [counts, ...summaries].join("\n");
  // Keep astral characters intact even when the limit falls between their UTF-16 code units.
  const body = text.length <= MAX_BODY_LENGTH
    ? text
    : text.slice(0, MAX_BODY_LENGTH - 1).replace(/[\uD800-\uDBFF]$/, "")
      .trimEnd() + "…";
  const base = dashboardBase.trim().replace(/\/+$/, "");
  return {
    title: `Today with Co-helper for ${family.parent_name}`,
    body,
    channel: "digest",
    data: {
      kind: "digest",
      dashboard_url: base
        ? `${base}/?key=${encodeURIComponent(family.view_key)}`
        : "",
    },
  };
}
