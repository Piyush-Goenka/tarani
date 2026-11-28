import { assert, assertEquals } from "@std/assert";
import type {
  ActionRow,
  FamilyFeedResponse,
} from "../_shared/contracts/types.ts";
import type { Family } from "../_shared/repo.ts";
import { buildDigest } from "./digest.ts";

const fixtureUrl = new URL(
  "../../../contracts/fixtures/family-feed.response.demo.json",
  import.meta.url,
);
const feed: FamilyFeedResponse = JSON.parse(Deno.readTextFileSync(fixtureUrl));
const family: Family = {
  ...feed.family,
  pair_code: "ABC234",
  view_key: "demo-view-key",
  spending_cap_inr: 1500,
};
const dashboard = "https://dashboard.example/co-helper";

Deno.test("countsKinds", () => {
  const message = buildDigest(family, feed.events, dashboard);
  assert(message);
  assertEquals(
    message.body.split("\n")[0],
    "Tasks done: 2 | Rides: 1 | Orders: 1 | Reminders taken: 1, missed: 1 | Blocked: 1 | Scam checks: 0",
  );
  assertEquals(message.title, "Today with Co-helper for Asha");
  assertEquals(message.channel, "digest");
  assertEquals(message.data, {
    kind: "digest",
    dashboard_url: "https://dashboard.example/co-helper/?key=demo-view-key",
  });
});

Deno.test("nullWhenEmpty", () => {
  assertEquals(buildDigest(family, [], dashboard), null);
});

Deno.test("counts each scam verdict once even when the check also logs a completed task", () => {
  const row = feed.events[0];
  const rows: ActionRow[] = [
    { ...row, kind: "scam_flagged", payload: { verdict: "looks_safe" } },
    { ...row, kind: "task_done", payload: { intent: "scam_check" } },
  ];
  const message = buildDigest(family, rows, dashboard);
  assert(message);
  assertEquals(
    message.body,
    "Tasks done: 1 | Rides: 0 | Orders: 0 | Reminders taken: 0, missed: 0 | Blocked: 0 | Scam checks: 1",
  );
});

Deno.test("includes up to three nonblank summaries with high risk first", () => {
  const row = feed.events[0];
  const rows: ActionRow[] = [
    { ...row, seq: 6, risk: "high", summary_en: "  " },
    { ...row, seq: 5, risk: "none", summary_en: "No risk" },
    { ...row, seq: 2, risk: "low", summary_en: "Old low risk" },
    { ...row, seq: 3, risk: "low", summary_en: "New\nlow risk" },
    { ...row, seq: 4, risk: "low", summary_en: "Latest low risk" },
    { ...row, seq: 1, risk: "high", summary_en: "High risk" },
  ];
  const message = buildDigest(family, rows, dashboard);
  assert(message);
  assertEquals(message.body.split("\n").slice(1), [
    "High risk",
    "Latest low risk",
    "New low risk",
  ]);
});

Deno.test("keeps the count line and caps the body at 400 characters", () => {
  const row = feed.events[0];
  const rows: ActionRow[] = [
    { ...row, seq: 1, risk: "high", summary_en: "🎵".repeat(100) },
    { ...row, seq: 2, risk: "low", summary_en: "🛒".repeat(100) },
  ];
  const message = buildDigest(family, rows, dashboard);
  assert(message);
  assertEquals(
    message.body.split("\n")[0],
    "Tasks done: 0 | Rides: 0 | Orders: 0 | Reminders taken: 0, missed: 0 | Blocked: 0 | Scam checks: 0",
  );
  assert(message.body.length <= 400);
  assert(message.body.isWellFormed());
  assert(message.body.endsWith("…"));
});

Deno.test("normalizes trailing slashes and escapes the view key", () => {
  const message = buildDigest(
    { ...family, view_key: "demo&key" },
    feed.events,
    `${dashboard}/`,
  );
  assertEquals(
    message?.data.dashboard_url,
    "https://dashboard.example/co-helper/?key=demo%26key",
  );
});

Deno.test("keeps the dashboard link empty when the dashboard is unconfigured", () => {
  const message = buildDigest(family, feed.events, " ");
  assertEquals(message?.data.dashboard_url, "");
});
