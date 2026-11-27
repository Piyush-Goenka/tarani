import type { ActionRow } from "@contracts/types.ts";
import { expect, test } from "vitest";
import { DEMO_FEED } from "./api.ts";
import { chainStatus } from "./chain.ts";

const demo = DEMO_FEED;

// A copy of the events where the row with this seq has an edited summary but
// keeps its stored hash, as if someone changed that row in the database.
function tamper(events: ActionRow[], seq: number): ActionRow[] {
  return events.map((e) => (e.seq === seq ? { ...e, summary_en: `${e.summary_en} (edited)` } : e));
}

// From the card.
test("chain badge is ok for the demo fixture", async () =>
  expect((await chainStatus(demo.family.id, demo.events)).ok).toBe(true));

// From the card.
test("chain badge finds a tampered event", async () =>
  expect((await chainStatus(demo.family.id, tamper(demo.events, 2))).brokenAtSeq).toBe(2));

test("an edited payload is found too", async () => {
  const edited = demo.events.map((e) =>
    e.seq === 11 ? { ...e, payload: { ...e.payload, amount_inr: 12 } } : e,
  );
  expect(await chainStatus(demo.family.id, edited)).toEqual({ ok: false, brokenAtSeq: 11 });
});

// The page groups steps by task_id and shows client_ts, so both must be covered.
test("a step moved to another task, or given another time, is found too", async () => {
  const moved = demo.events.map((e) => (e.seq === 7 ? { ...e, task_id: "t2" } : e));
  const retimed = demo.events.map((e) => (e.seq === 12 ? { ...e, client_ts: "2026-11-28T07:00:00.000+05:30" } : e));
  expect(await chainStatus(demo.family.id, moved)).toEqual({ ok: false, brokenAtSeq: 7 });
  expect(await chainStatus(demo.family.id, retimed)).toEqual({ ok: false, brokenAtSeq: 12 });
});

test("the family id is part of every hash", async () =>
  expect(await chainStatus("another-family", demo.events)).toEqual({ ok: false, brokenAtSeq: 1 }));

test("a removed row breaks the log at the row after it", async () =>
  expect(await chainStatus(demo.family.id, demo.events.filter((e) => e.seq !== 5))).toEqual({
    ok: false,
    brokenAtSeq: 6,
  }));

test("a log that does not start at seq 1 is not intact", async () =>
  expect(await chainStatus(demo.family.id, demo.events.slice(3))).toEqual({ ok: false, brokenAtSeq: 4 }));

test("an empty log is intact", async () =>
  expect(await chainStatus(demo.family.id, [])).toEqual({ ok: true, brokenAtSeq: null }));
