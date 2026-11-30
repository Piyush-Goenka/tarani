import { expect, test } from "vitest";
import { dayKey, eventTime, formatClock, formatDay, relativeTime } from "./time.ts";

const now = new Date("2026-11-28T06:04:13.448Z");

test("relativeTime reads like a person would say it", () => {
  expect(relativeTime("2026-11-28T06:04:00.000Z", now)).toBe("just now");
  expect(relativeTime("2026-11-28T06:03:13.448Z", now)).toBe("1 min ago");
  expect(relativeTime("2026-11-28T06:02:13.448Z", now)).toBe("2 min ago");
  expect(relativeTime("2026-11-28T05:04:13.448Z", now)).toBe("1 hour ago");
  expect(relativeTime("2026-11-28T01:04:13.448Z", now)).toBe("5 hours ago");
  expect(relativeTime("2026-11-26T06:04:13.448Z", now)).toBe("2 days ago");
});

test("relativeTime treats a phone clock slightly ahead as just now", () =>
  expect(relativeTime("2026-11-28T06:05:00.000Z", now)).toBe("just now"));

test("clock times are India time", () => {
  expect(formatClock("2026-11-28T02:30:00.734Z")).toBe("8:00 AM");
  expect(formatClock("2026-11-28T06:00:59.023Z")).toBe("11:30 AM");
  expect(formatClock("2026-11-28T12:45:00.000Z")).toBe("6:15 PM");
});

test("days roll over at midnight in India", () => {
  expect(dayKey(new Date("2026-11-27T18:29:59.000Z"))).toBe("2026-11-27");
  expect(dayKey(new Date("2026-11-27T18:30:00.000Z"))).toBe("2026-11-28");
});

test("eventTime is the phone's time, or the server's when the phone's cannot be read", () => {
  const queued = { client_ts: "2026-11-28T10:15:08.120+05:30", server_ts: "2026-11-28T05:30:00.000Z" };
  expect(formatClock(eventTime(queued))).toBe("10:15 AM"); // sent 45 minutes late, shown when it happened
  expect(eventTime({ ...queued, client_ts: "not a time" })).toBe(queued.server_ts);
});

test("formatDay says Today, Yesterday or the date", () => {
  expect(formatDay("2026-11-28T02:30:00.734Z", now)).toBe("Today");
  expect(formatDay("2026-11-27T02:30:00.000Z", now)).toBe("Yesterday");
  expect(formatDay("2026-11-20T02:30:00.000Z", now)).toBe("20 Nov");
  expect(formatDay("2025-11-20T02:30:00.000Z", now)).toBe("20 Nov 2025");
});
