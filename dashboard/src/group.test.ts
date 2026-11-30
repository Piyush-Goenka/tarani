import type { ActionRow } from "@contracts/types.ts";
import { expect, test } from "vitest";
import { DEMO_FEED, DEMO_NOW } from "./api.ts";
import { groupByTask, groupLabel, isRehearsal, remindersToday, taskStatus } from "./group.ts";

const demo = DEMO_FEED;
const demoNow = DEMO_NOW;

// From the card.
test("groups events by task, newest first", () =>
  expect(groupByTask(demo.events).map((g) => g.taskId).slice(0, 2)).toEqual(["t2", "t1"]));

test("events without a task_id stand alone, newest first", () =>
  expect(groupByTask(demo.events).slice(2).map((g) => [g.taskId, g.events.map((e) => e.seq)])).toEqual([
    [null, [4]],
    [null, [3]],
    [null, [2]],
    [null, [1]],
  ]));

test("a task lists its steps oldest first, with a title, its top risk and its last time", () => {
  const [ride, grocery] = groupByTask(demo.events);
  expect(ride).toMatchObject({
    taskId: "t2",
    title: "Auto ride to Hanuman Mandir",
    risk: "low",
    lastTs: "2026-11-28T06:00:59.023Z",
  });
  expect(ride.events.map((e) => e.seq)).toEqual([10, 11, 12, 13]);
  expect(grocery).toMatchObject({
    taskId: "t1",
    title: "Grocery order (rehearsal): 1 kg capsicum on Blinkit",
    risk: "none",
  });
});

test("a task without task_started is titled by its first step", () =>
  expect(groupByTask(demo.events.filter((e) => e.seq >= 11))[0].title).toBe(
    "Asked to confirm the ride: Auto to Hanuman Mandir, ₹120, cash, 3 min away",
  ));

test("a standalone event is titled by its summary and keeps its risk", () =>
  expect(groupByTask(demo.events)[2]).toMatchObject({
    title: "Missed medicine: Sugar ki dawai",
    risk: "high",
    lastTs: "2026-11-28T03:50:00.902Z",
  }));

test("rehearsal tasks are recognised", () => {
  const [ride, grocery] = groupByTask(demo.events);
  expect([isRehearsal(ride), isRehearsal(grocery)]).toEqual([false, true]);
});

test("task status comes from the last terminal event", () => {
  const [ride, , missed] = groupByTask(demo.events);
  const unfinished = groupByTask(demo.events.filter((e) => e.seq <= 11))[0];
  expect([taskStatus(ride), taskStatus(unfinished), taskStatus(missed)]).toEqual(["Done", "In progress", null]);
});

test("groups are labelled by intent or by kind", () =>
  expect(groupByTask(demo.events).slice(0, 3).map(groupLabel)).toEqual(["Ride", "Grocery", "Reminder"]));

// From the card.
test("remindersToday counts taken and missed", () =>
  expect(remindersToday(demo.events, demoNow)).toEqual({ taken: 1, missed: 1, pending: 0 }));

test("a reminder with no answer yet is pending", () =>
  expect(remindersToday(demo.events.slice(0, 3), demoNow)).toEqual({ taken: 1, missed: 0, pending: 1 }));

test("a late answer turns missed into taken", () => {
  const missed = demo.events[3];
  const lateTaken: ActionRow = { ...missed, seq: 14, kind: "reminder_taken", risk: "none" };
  expect(remindersToday([...demo.events, lateTaken], demoNow)).toEqual({ taken: 2, missed: 0, pending: 0 });
});

test("reminders count by the day in India, not in UTC", () =>
  // 18:30 UTC on 28 Nov is already midnight of 29 Nov in India.
  expect(remindersToday(demo.events, new Date("2026-11-28T18:30:00.000Z"))).toEqual({
    taken: 0,
    missed: 0,
    pending: 0,
  }));
