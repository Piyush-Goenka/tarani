import type { ActionRow, FamilyFeedResponse, FamilyInfo } from "@contracts/types.ts";
import { useEffect, useMemo, useState } from "react";
import { DEMO_KEY, demoClock, FeedError, POLL_MS, pollFeed, tamperForDemo } from "./api.ts";
import { chainStatus } from "./chain.ts";
import { AlertsPanel } from "./components/AlertsPanel.tsx";
import { type BadgeState, ChainBadge } from "./components/ChainBadge.tsx";
import { LastSeen } from "./components/LastSeen.tsx";
import { RemindersToday } from "./components/RemindersToday.tsx";
import { Timeline } from "./components/Timeline.tsx";
import { groupByTask, remindersToday } from "./group.ts";
import { mergeEvents } from "./merge.ts";
import { highRiskNewestFirst } from "./risk.ts";

const BACKEND_BASE_URL: string = import.meta.env.VITE_BACKEND_BASE_URL ?? "";
const POLL_SECONDS = POLL_MS / 1000;

/** Why the feed is not fully showing: a network blip, a wrong link, or no backend configured. */
export type Problem = "offline" | "bad_key" | "no_backend" | null;

type FeedState = { family: FamilyInfo | null; events: ActionRow[]; lastSeen: string | null; problem: Problem };
const START: FeedState = { family: null, events: [], lastSeen: null, problem: null };

/** The page at /?key=<view_key>. `search` is window.location.search. */
export default function App({ search }: { search: string }) {
  const params = new URLSearchParams(search);
  const key = params.get("key")?.trim() ?? "";
  if (!key) {
    return (
      <Notice
        title="Open this page from the Co-helper app"
        body="It needs the private link from the family view in the Co-helper app, or from the setup QR code."
      />
    );
  }
  const tamper = Number(params.get("tamper"));
  const tamperSeq = key === DEMO_KEY && Number.isInteger(tamper) && tamper > 0 ? tamper : null;
  return <FeedView key={key} viewKey={key} tamperSeq={tamperSeq} />;
}

function FeedView({ viewKey, tamperSeq }: { viewKey: string; tamperSeq: number | null }) {
  const demo = viewKey === DEMO_KEY;
  const clock = useMemo(() => (demo ? demoClock() : () => new Date()), [demo]);
  const [now, setNow] = useState(clock);
  const [feed, setFeed] = useState<FeedState>(START);
  const [chain, setChain] = useState<BadgeState>({ state: "checking" });

  // Poll family-feed (or the demo fixture) every 2 s and merge the new rows in.
  useEffect(
    () =>
      pollFeed(BACKEND_BASE_URL, viewKey, {
        onPage: (page) => setFeed((s) => applyPage(s, page, tamperSeq)),
        onError: (error) => setFeed((s) => (s.problem === problemOf(error) ? s : { ...s, problem: problemOf(error) })),
      }),
    [viewKey, tamperSeq],
  );

  // Keep "last seen 2 min ago" and "today" current.
  useEffect(() => {
    const id = setInterval(() => setNow(clock()), 15_000);
    return () => clearInterval(id);
  }, [clock]);

  // Re-check the whole chain whenever new rows arrive.
  useEffect(() => {
    const family = feed.family;
    if (!family) return;
    const events = feed.events;
    let cancelled = false;
    chainStatus(family.id, events).then(
      (r) => {
        if (!cancelled) {
          setChain(r.ok ? { state: "intact", checked: events.length } : { state: "changed", atSeq: r.brokenAtSeq ?? 0 });
        }
      },
      // No Web Crypto (for example a plain-HTTP page): say so, never claim "intact".
      () => {
        if (!cancelled) setChain({ state: "unavailable" });
      },
    );
    return () => {
      cancelled = true;
    };
  }, [feed.family, feed.events]);

  useEffect(() => {
    if (feed.family) document.title = `${feed.family.parent_name}'s Co-helper`;
  }, [feed.family]);

  if (feed.problem === "bad_key") {
    return (
      <Notice
        title="This link does not work"
        body="It may be mistyped or out of date. Open this page again from the Co-helper app."
      />
    );
  }
  if (feed.problem === "no_backend") {
    return (
      <Notice
        title="This dashboard is not connected yet"
        body="Build it with VITE_BACKEND_BASE_URL set. To see sample data, open it with ?key=demo."
      />
    );
  }
  if (!feed.family) {
    return feed.problem === "offline" ? (
      <Notice
        title="Cannot reach Co-helper"
        body={`Check the internet connection. Trying again every ${POLL_SECONDS} seconds.`}
      />
    ) : (
      <Notice title="Loading" body="Getting the latest from Co-helper." />
    );
  }
  return (
    <Dashboard
      family={feed.family}
      events={feed.events}
      lastSeen={feed.lastSeen}
      chain={chain}
      now={now}
      demo={demo}
      problem={feed.problem}
    />
  );
}

// Returns the same state object when a poll brings nothing new, so nothing re-renders.
function applyPage(s: FeedState, page: FamilyFeedResponse, tamperSeq: number | null): FeedState {
  const incoming = tamperSeq === null ? page.events : tamperForDemo(page.events, tamperSeq);
  const family = s.family && sameFamily(s.family, page.family) ? s.family : page.family;
  const events = incoming.length > 0 ? mergeEvents(s.events, incoming) : s.events;
  if (family === s.family && events === s.events && page.last_seen === s.lastSeen && s.problem === null) return s;
  return { family, events, lastSeen: page.last_seen, problem: null };
}

function sameFamily(a: FamilyInfo, b: FamilyInfo): boolean {
  return a.id === b.id && a.parent_name === b.parent_name && a.home_language === b.home_language;
}

function problemOf(error: unknown): Exclude<Problem, null> {
  if (error instanceof FeedError) {
    if (error.code === "no_backend") return "no_backend";
    if (error.status === 404 || error.status === 400) return "bad_key";
  }
  return "offline";
}

export type DashboardProps = {
  family: FamilyInfo;
  events: ActionRow[];
  lastSeen: string | null;
  chain: BadgeState;
  now: Date;
  demo: boolean;
  problem: Problem;
};

/** The dashboard itself, drawn from data only (App feeds it). */
export function Dashboard({ family, events, lastSeen, chain, now, demo, problem }: DashboardProps) {
  const groups = groupByTask(events);
  const alerts = highRiskNewestFirst(events);
  const counts = remindersToday(events, now);
  const brokenAtSeq = chain.state === "changed" ? chain.atSeq : null;
  return (
    <div className="app">
      {demo && <p className="strip strip-demo">Sample data: a demo family, not a real person.</p>}
      <header className="top">
        <div className="top-inner">
          <p className="brand">Co-helper family view</p>
          <h1>{`${family.parent_name}'s Co-helper`}</h1>
          <LastSeen lastSeen={lastSeen} now={now} />
          <ChainBadge state={chain} />
        </div>
      </header>
      {problem === "offline" && (
        <p className="strip strip-warn" role="status">
          {`Connection lost. Showing what already loaded, and trying again every ${POLL_SECONDS} seconds.`}
        </p>
      )}
      <main className="layout">
        <div className="side">
          <AlertsPanel alerts={alerts} now={now} />
          <RemindersToday counts={counts} />
        </div>
        <Timeline groups={groups} now={now} brokenAtSeq={brokenAtSeq} />
      </main>
      <footer className="foot">
        Times are India time (IST). Each entry is chained to the one before it, and this page re-checks the whole
        chain itself.
      </footer>
    </div>
  );
}

function Notice({ title, body }: { title: string; body: string }) {
  return (
    <main className="notice">
      <div className="notice-card">
        <p className="brand">Co-helper family view</p>
        <h1>{title}</h1>
        <p>{body}</p>
      </div>
    </main>
  );
}
