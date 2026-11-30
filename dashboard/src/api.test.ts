import type { ActionRow, FamilyFeedResponse } from "@contracts/types.ts";
import { afterEach, expect, test, vi } from "vitest";
import { DEMO_FEED, DEMO_KEY, DEMO_NOW, demoClock, FEED_REQUEST_TIMEOUT_MS, FeedError, fetchFeed, pollFeed } from "./api.ts";

const BASE = "https://example.supabase.co/functions/v1";

afterEach(() => {
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

function feedResponse(events: ActionRow[]): Response {
  const body: FamilyFeedResponse = { ...DEMO_FEED, events };
  return new Response(JSON.stringify(body), { status: 200, headers: { "content-type": "application/json" } });
}

// Stubs fetch with a fake family-feed that serves `events` after after_seq,
// at most `limit` per call, and records every after_seq it was asked for.
function fakeFeed(events: ActionRow[], limit = 200): number[] {
  const asked: number[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string) => {
      const after = Number(new URL(url).searchParams.get("after_seq"));
      asked.push(after);
      return feedResponse(events.filter((e) => e.seq > after).slice(0, limit));
    }),
  );
  return asked;
}

test("the demo key serves the fixture without a backend", async () => {
  const feed = await fetchFeed("", DEMO_KEY, 0);
  expect(feed.family).toEqual({
    id: "d07dec68-3e86-4f99-9336-584b275077e4",
    parent_name: "Asha",
    home_language: "hi",
  });
  expect(feed.events.map((e) => e.seq)).toEqual([1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13]);
  expect(feed.last_seen).toBe("2026-11-28T06:02:13.448Z");
});

test("the demo feed honours after_seq", async () => {
  expect((await fetchFeed("", DEMO_KEY, 9)).events.map((e) => e.seq)).toEqual([10, 11, 12, 13]);
  expect((await fetchFeed("", DEMO_KEY, 13)).events).toEqual([]);
});

test("the demo clock starts two minutes after the phone was last seen, then runs", () => {
  expect(DEMO_NOW.toISOString()).toBe("2026-11-28T06:04:13.448Z");
  const clock = demoClock(1_000);
  vi.spyOn(Date, "now").mockReturnValue(61_000);
  expect(clock().toISOString()).toBe("2026-11-28T06:05:13.448Z");
  vi.restoreAllMocks();
});

test("a live key calls family-feed with the key and after_seq, uncached", async () => {
  const fetchMock = vi.fn(async () => feedResponse(DEMO_FEED.events));
  vi.stubGlobal("fetch", fetchMock);
  const feed = await fetchFeed(`${BASE}/`, "k/ey 1", 7);
  expect(fetchMock).toHaveBeenCalledWith(`${BASE}/family-feed?key=k%2Fey%201&after_seq=7`, { cache: "no-store", signal: undefined });
  expect(feed.events).toHaveLength(13);
});

test("an unknown key becomes a not_found FeedError", async () => {
  const body = { error: { code: "not_found", message: "unknown key" } };
  vi.stubGlobal("fetch", vi.fn(async () => new Response(JSON.stringify(body), { status: 404 })));
  await expect(fetchFeed(BASE, "nope", 0)).rejects.toMatchObject({ status: 404, code: "not_found" });
});

test("a reply that is not a feed is an error", async () => {
  vi.stubGlobal("fetch", vi.fn(async () => new Response("<html>hello</html>", { status: 200 })));
  await expect(fetchFeed(BASE, "abc", 0)).rejects.toBeInstanceOf(FeedError);
});

test("a live key without a backend URL is an error", async () =>
  expect(fetchFeed("", "abc", 0)).rejects.toMatchObject({ code: "no_backend" }));

test("pollFeed asks every 2 s for the events after the last seq it has", async () => {
  vi.useFakeTimers();
  const events = DEMO_FEED.events.slice(0, 9);
  const asked = fakeFeed(events);
  const pages: number[][] = [];
  const stop = pollFeed(BASE, "abc", { onPage: (p) => pages.push(p.events.map((e) => e.seq)), onError: () => {} });
  await vi.advanceTimersByTimeAsync(0);
  events.push(...DEMO_FEED.events.slice(9)); // four new events are logged
  await vi.advanceTimersByTimeAsync(2000);
  await vi.advanceTimersByTimeAsync(2000);
  stop();
  await vi.advanceTimersByTimeAsync(10_000);
  expect(asked).toEqual([0, 9, 13]);
  expect(pages).toEqual([[1, 2, 3, 4, 5, 6, 7, 8, 9], [10, 11, 12, 13], []]);
});

test("pollFeed fetches again at once while pages come back full", async () => {
  vi.useFakeTimers();
  const many = Array.from({ length: 450 }, (_, i) => ({ ...DEMO_FEED.events[0], seq: i + 1 }));
  const asked = fakeFeed(many);
  const stop = pollFeed(BASE, "abc", { onPage: () => {}, onError: () => {} });
  await vi.advanceTimersByTimeAsync(0);
  expect(asked).toEqual([0, 200, 400]);
  stop();
});

test("pollFeed retries after a network error but stops for an unknown key", async () => {
  vi.useFakeTimers();
  const replies = [
    () => Promise.reject(new TypeError("Failed to fetch")),
    () => Promise.resolve(new Response(JSON.stringify({ error: { code: "not_found", message: "x" } }), { status: 404 })),
  ];
  let calls = 0;
  vi.stubGlobal("fetch", vi.fn(() => replies[Math.min(calls++, replies.length - 1)]()));
  const errors: unknown[] = [];
  const stop = pollFeed(BASE, "abc", { onPage: () => {}, onError: (e) => errors.push(e) });
  await vi.advanceTimersByTimeAsync(0);
  await vi.advanceTimersByTimeAsync(2000);
  await vi.advanceTimersByTimeAsync(10_000);
  stop();
  expect(calls).toBe(2);
  expect(errors[0]).toBeInstanceOf(TypeError);
  expect(errors[1]).toMatchObject({ status: 404, code: "not_found" });
});

test("pollFeed retries a stalled page from its last successful cursor", async () => {
  vi.useFakeTimers();
  const events = Array.from({ length: 201 }, (_, i) => ({ ...DEMO_FEED.events[0], seq: i + 1 }));
  const asked: number[] = [];
  const pages: number[][] = [];
  const onError = vi.fn();
  vi.stubGlobal("fetch", vi.fn((url: string, init: RequestInit) => {
    const after = Number(new URL(url).searchParams.get("after_seq"));
    asked.push(after);
    if (asked.length === 2) {
      return new Promise<Response>((_, reject) => {
        init.signal?.addEventListener("abort", () => reject(init.signal?.reason), { once: true });
      });
    }
    return Promise.resolve(feedResponse(events.filter((e) => e.seq > after).slice(0, 200)));
  }));

  const stop = pollFeed(BASE, "abc", { onPage: (p) => pages.push(p.events.map((e) => e.seq)), onError });
  await vi.advanceTimersByTimeAsync(0);
  expect(asked).toEqual([0, 200]);
  await vi.advanceTimersByTimeAsync(FEED_REQUEST_TIMEOUT_MS);
  expect(onError).toHaveBeenCalledExactlyOnceWith(expect.objectContaining({ name: "TimeoutError" }));
  await vi.advanceTimersByTimeAsync(2000);
  stop();

  expect(asked).toEqual([0, 200, 200]);
  expect(pages).toHaveLength(2);
  expect(pages[1]).toEqual([201]);
});

test("pollFeed times out a stalled response body and retries", async () => {
  vi.useFakeTimers();
  const onPage = vi.fn();
  const onError = vi.fn();
  const fetchMock = vi.fn(async (_url: string, _init: RequestInit) => feedResponse([]));
  fetchMock.mockImplementationOnce(async (_url, init) => {
    const body = new ReadableStream({
      start(controller) {
        init.signal?.addEventListener("abort", () => controller.error(init.signal?.reason), { once: true });
      },
    });
    return new Response(body);
  });
  vi.stubGlobal("fetch", fetchMock);

  const stop = pollFeed(BASE, "abc", { onPage, onError });
  await vi.advanceTimersByTimeAsync(FEED_REQUEST_TIMEOUT_MS);
  expect(onError).toHaveBeenCalledExactlyOnceWith(expect.objectContaining({ name: "TimeoutError" }));
  await vi.advanceTimersByTimeAsync(2000);
  stop();
  expect(onPage).toHaveBeenCalledTimes(1);
});

test("stopping polling aborts the active request without callbacks or a retry", async () => {
  vi.useFakeTimers();
  const fetchMock = vi.fn((_url: string, init: RequestInit) => new Promise<Response>((_, reject) => {
    init.signal?.addEventListener("abort", () => reject(init.signal?.reason), { once: true });
  }));
  vi.stubGlobal("fetch", fetchMock);
  const onPage = vi.fn();
  const onError = vi.fn();

  const stop = pollFeed(BASE, "abc", { onPage, onError });
  const signal = fetchMock.mock.calls[0][1].signal;
  stop();
  expect(signal?.aborted).toBe(true);
  await vi.runAllTimersAsync();

  expect(fetchMock).toHaveBeenCalledTimes(1);
  expect(onPage).not.toHaveBeenCalled();
  expect(onError).not.toHaveBeenCalled();
});
