import type { ActionRow, ErrorBody, FamilyFeedResponse } from "@contracts/types.ts";
import { LIMITS } from "@contracts/types.ts";
import demoJson from "../../contracts/fixtures/family-feed.response.demo.json";

/** The view key that shows the demo fixture, with no backend at all. */
export const DEMO_KEY = "demo";

/** How often the dashboard asks family-feed for new events (plan, Decision 4). */
export const POLL_MS = 2000;

/** The demo family feed: contracts/fixtures/family-feed.response.demo.json. */
export const DEMO_FEED = demoJson as unknown as FamilyFeedResponse;

/**
 * The time the demo pretends it is: two minutes after its phone was last seen,
 * so "last seen" and "today" read the same on any day the demo is opened.
 */
export const DEMO_NOW: Date = new Date(
  Date.parse(DEMO_FEED.last_seen ?? DEMO_FEED.events[DEMO_FEED.events.length - 1].server_ts) + 2 * 60_000,
);

/** A clock for demo mode: it reads DEMO_NOW when the page opens, then runs normally. */
export function demoClock(startedAtMs: number = Date.now()): () => Date {
  return () => new Date(DEMO_NOW.getTime() + (Date.now() - startedAtMs));
}

/**
 * Demo only (?key=demo&tamper=<seq>): a copy of the events where one row's text
 * was edited after it was logged but its stored hash was kept, to show the badge
 * catching a changed log. It changes nothing outside this browser tab.
 */
export function tamperForDemo(events: ActionRow[], seq: number): ActionRow[] {
  return events.map((e) => (e.seq === seq ? { ...e, summary_en: `${e.summary_en} (edited)` } : e));
}

export class FeedError extends Error {
  /** The HTTP status, or 0 when no request was made. */
  readonly status: number;
  /** The ErrorBody code, or "no_backend", "bad_response" or "http_<status>". */
  readonly code: string;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.name = "FeedError";
    this.status = status;
    this.code = code;
  }
}

/**
 * One family-feed call: the events with seq > afterSeq, ascending, at most
 * LIMITS.feedMaxEvents, with the family and when the phone was last seen.
 * The key "demo" answers from the fixture instead, the same way the server would.
 */
export async function fetchFeed(base: string, key: string, afterSeq: number): Promise<FamilyFeedResponse> {
  if (key === DEMO_KEY) {
    return {
      family: { ...DEMO_FEED.family },
      events: DEMO_FEED.events.filter((e) => e.seq > afterSeq),
      last_seen: DEMO_FEED.last_seen,
    };
  }
  if (!base) throw new FeedError(0, "no_backend", "VITE_BACKEND_BASE_URL is not set");
  // A plain GET with no custom headers, so the browser needs no CORS preflight.
  const url = `${base.replace(/\/+$/, "")}/family-feed?key=${encodeURIComponent(key)}&after_seq=${afterSeq}`;
  const res = await fetch(url, { cache: "no-store" });
  const body: unknown = await res.json().catch(() => null);
  if (!res.ok) {
    const error = (body as Partial<ErrorBody> | null)?.error;
    throw new FeedError(res.status, error?.code ?? `http_${res.status}`, error?.message ?? res.statusText);
  }
  if (!isFeed(body)) throw new FeedError(res.status, "bad_response", "family-feed did not return a feed");
  return body;
}

function isFeed(body: unknown): body is FamilyFeedResponse {
  const feed = body as Partial<FamilyFeedResponse> | null;
  return typeof feed === "object" && feed !== null && typeof feed.family?.id === "string" && Array.isArray(feed.events);
}

export interface FeedHandlers {
  /** Every successful call, including pages with no new events (last_seen still changes). */
  onPage(page: FamilyFeedResponse): void;
  onError(error: unknown): void;
}

/**
 * Polls family-feed every `intervalMs`, with after_seq set to the last seq
 * received. A full page is followed at once by the next one, so a long log loads
 * without waiting. Network and server errors are retried on the next tick; an
 * unknown key (404), a bad request (400) or a missing backend URL stop polling.
 * Returns a function that stops it.
 */
export function pollFeed(base: string, key: string, handlers: FeedHandlers, intervalMs: number = POLL_MS): () => void {
  let stopped = false;
  let timer: ReturnType<typeof setTimeout> | undefined;
  let afterSeq = 0;

  const tick = async () => {
    try {
      for (;;) {
        const page = await fetchFeed(base, key, afterSeq);
        if (stopped) return;
        handlers.onPage(page);
        const top = page.events.reduce((max, e) => Math.max(max, e.seq), afterSeq);
        const advanced = top > afterSeq;
        afterSeq = top;
        if (page.events.length < LIMITS.feedMaxEvents || !advanced) break;
      }
    } catch (error) {
      if (stopped) return;
      handlers.onError(error);
      if (isPermanent(error)) return;
    }
    if (!stopped) timer = setTimeout(tick, intervalMs);
  };

  void tick();
  return () => {
    stopped = true;
    clearTimeout(timer);
  };
}

function isPermanent(error: unknown): boolean {
  return error instanceof FeedError && (error.status === 400 || error.status === 404 || error.code === "no_backend");
}
